package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.domain.model.AttachmentRecord
import com.google.firebase.Firebase
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

object SitePhotoProcessor {

    private const val TAG = "SitePhotoProcessor"

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    /**
     * Converts decimal lat/lng to EXIF rational DMS format ("deg/1,min/1,sec/1000").
     */
    fun decimalToExifDms(coordinate: Double): String {
        val absVal = abs(coordinate)
        val deg = absVal.toInt()
        val remMin = (absVal - deg) * 60.0
        val min = remMin.toInt()
        val secThousandths = ((remMin - min) * 60.0 * 1000.0).toInt().coerceIn(0, 59_999)
        return "$deg/1,$min/1,$secThousandths/1000"
    }

    suspend fun processAndSaveSitePhoto(
        context: Context,
        sourceUri: Uri? = null,
        sourceFile: File? = null,
        projectId: String,
        projectName: String,
        memberUids: List<String>,
        companyId: String?,
        parentType: String,
        parentId: String,
        assetCode: String,
        fix: GnssFixState,
        targetDirOverride: File? = null
    ): AttachmentRecord? = withContext(Dispatchers.IO) {
        val srcBitmap = when {
            sourceFile != null && sourceFile.exists() -> BitmapFactory.decodeFile(sourceFile.absolutePath)
            sourceUri != null -> context.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it) }
            else -> null
        } ?: return@withContext null

        val mutable = srcBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (mutable !== srcBitmap) srcBitmap.recycle()

        val stampTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val exifDateTime = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
        val attId = "att_${UUID.randomUUID().toString().take(10)}"
        val hasCoords = fix.lat != 0.0 || fix.lng != 0.0
        val coordLine = if (hasCoords) {
            "Lat ${"%.5f".format(Locale.US, fix.lat)} | Lng ${"%.5f".format(Locale.US, fix.lng)} | E=${"%.0f".format(Locale.US, fix.easting)} N=${"%.0f".format(Locale.US, fix.northing)}"
        } else {
            "الموقع الميداني • بدون تثبيت GPS"
        }

        val photosDir = targetDirOverride ?: File(context.filesDir, "site_photos")
        photosDir.mkdirs()
        val outFile = File(photosDir, "${attId}.jpg")

        try {
            val canvas = Canvas(mutable)
            val barH = (mutable.height * 0.14f).coerceAtLeast(88f)
            val bgPaint = Paint().apply { color = Color.argb(196, 15, 23, 42) }
            canvas.drawRect(0f, mutable.height - barH, mutable.width.toFloat(), mutable.height.toFloat(), bgPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(253, 230, 138)
                textSize = (barH * 0.26f).coerceIn(22f, 42f)
            }
            val titleLine = listOf(projectName, assetCode.takeIf { it.isNotBlank() }, stampTime)
                .filterNotNull()
                .joinToString(" | ")
            canvas.drawText(titleLine, 24f, mutable.height - barH * 0.56f, textPaint)
            canvas.drawText(coordLine, 24f, mutable.height - barH * 0.18f, textPaint)

            FileOutputStream(outFile).use { fos ->
                mutable.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
        } finally {
            mutable.recycle()
        }

        val initialHash = sha256Hex(outFile.readBytes())
        runCatching {
            val exif = ExifInterface(outFile.absolutePath)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDateTime)
            exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, "sha256=$initialHash;project=$projectId;asset=$assetCode")
            if (hasCoords) {
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, decimalToExifDms(fix.lat))
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (fix.lat >= 0.0) "N" else "S")
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, decimalToExifDms(fix.lng))
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (fix.lng >= 0.0) "E" else "W")
            }
            exif.saveAttributes()
        }.onFailure { err ->
            Log.w(TAG, "Failed writing EXIF GPS metadata", err)
        }

        // Remove temporary un-stamped camera capture file if it differed from outFile
        if (sourceFile != null && sourceFile.absolutePath != outFile.absolutePath && sourceFile.name.startsWith("CAP_")) {
            sourceFile.delete()
        }

        val finalSha256 = sha256Hex(outFile.readBytes())
        AttachmentRecord(
            id = attId,
            projectId = projectId,
            memberUids = memberUids,
            companyId = companyId,
            parentType = parentType,
            parentId = parentId,
            localPath = outFile.absolutePath,
            remoteUrl = null,
            sha256 = finalSha256,
            gpsLat = fix.lat.takeIf { hasCoords },
            gpsLng = fix.lng.takeIf { hasCoords },
            uploaded = false,
            createdAtMillis = System.currentTimeMillis()
        )
    }

    /**
     * Uploads a permanently stored local photo to Firebase Storage when available.
     * Falls back cleanly to uploaded=false ("غير مرفوعة") when Blaze / network / bucket is unavailable.
     */
    suspend fun uploadAttachmentToStorage(
        attachment: AttachmentRecord,
        uploaderUid: String
    ): AttachmentRecord = withContext(Dispatchers.IO) {
        val file = File(attachment.localPath)
        if (!file.exists() || attachment.projectId.isBlank()) {
            return@withContext attachment.copy(uploaded = false)
        }
        try {
            val ref = Firebase.storage.reference
                .child("projects/${attachment.projectId}/attachments/${attachment.id}.jpg")
            val metadata = storageMetadata {
                contentType = "image/jpeg"
                setCustomMetadata("sha256", attachment.sha256)
                setCustomMetadata("parentType", attachment.parentType)
                setCustomMetadata("parentId", attachment.parentId)
                setCustomMetadata("uploadedBy", uploaderUid)
                attachment.companyId?.takeIf { it.isNotBlank() }?.let {
                    setCustomMetadata("companyId", it)
                }
            }
            ref.putFile(Uri.fromFile(file), metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            attachment.copy(remoteUrl = downloadUrl, uploaded = true)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Firebase Storage upload unavailable/deferred; keeping local evidence (${attachment.id})", e)
            attachment.copy(uploaded = false)
        }
    }
}
