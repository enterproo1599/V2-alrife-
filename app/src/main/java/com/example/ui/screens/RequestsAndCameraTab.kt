package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.domain.model.ChainageEngine
import com.example.domain.model.RequestStatus
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.Gravel1Amber
import com.example.ui.theme.Gravel2Emerald
import com.example.ui.theme.RejectedCrimson
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RequestsAndCameraTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onCreateProject: () -> Unit
) {
    val context = LocalContext.current
    val digitPref = state.settings.digitPreference
    var showCreateRequestDialog by remember { mutableStateOf(false) }
    var lastPhotoSummary by remember { mutableStateOf<String?>(null) }
    var pendingCamUri by remember { mutableStateOf<Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        if (saved && pendingCamUri != null) {
            val stamp = stampSitePhoto(
                context = context,
                sourceUri = pendingCamUri!!,
                project = state.activeProject?.name ?: "مشروع",
                fix = state.gnssFix
            )
            lastPhotoSummary = stamp
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val photoFile = File(File(context.cacheDir, "site_photos").apply { mkdirs() }, "IMG_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCamUri = uri
            takePictureLauncher.launch(uri)
        } else {
            viewModel.showToast("يرجى منح صلاحية الكاميرا لالتقاط صورة مختومة بالإحداثيات")
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            lastPhotoSummary = stampSitePhoto(
                context = context,
                sourceUri = uri,
                project = state.activeProject?.name ?: "مشروع",
                fix = state.gnssFix
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("طلبات الفحص والتصوير الميداني المختوم", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (state.activeProject == null) onCreateProject() else showCreateRequestDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepSlate, contentColor = ChampagneGold),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("new_request_button")
                            ) {
                                Icon(Icons.Rounded.AddTask, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("طلب استلام")
                            }
                            OutlinedButton(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("field_camera_button")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("كاميرا مختومة")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اختيار صورة من المعرض وختمها بالإحداثيات")
                        }

                        lastPhotoSummary?.let { stampTxt ->
                            Surface(
                                color = Gravel2Emerald.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Gravel2Emerald),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("📸 $stampTxt", modifier = Modifier.padding(10.dp), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item {
                Text("سجل الطلبات (${state.requests.size})", style = MaterialTheme.typography.titleLarge)
            }

            if (state.requests.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("لا توجد طلبات فحص حالياً. يمكن للمقاول أو مهندس الموقع إرسال طلب ليتم اعتماده وتحويله لقطاع منفذ تلقائياً.", modifier = Modifier.padding(16.dp))
                    }
                }
            } else {
                items(state.requests, key = { it.id }) { req ->
                    val statusEnum = RequestStatus.fromKey(req.status)
                    val sColor = when (statusEnum) {
                        RequestStatus.ACCEPTED -> Gravel2Emerald
                        RequestStatus.REJECTED -> RejectedCrimson
                        RequestStatus.NEEDS_FIX -> Gravel1Amber
                        RequestStatus.PENDING -> ChampagneGold
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${req.assetCode} • ${req.companyName}", fontWeight = FontWeight.Bold)
                                Surface(color = sColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                    Text(statusEnum.arabicLabel, color = sColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                            }
                            Text(
                                "البند: ${req.workItemKey} | من ${ChainageEngine.formatMetersToChainage(req.fromM, digitPref)} إلى ${ChainageEngine.formatMetersToChainage(req.toM, digitPref)}"
                            )
                            if (!req.checklistJson.isNullOrBlank()) {
                                Text("فحص: ${req.checklistJson}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (!req.photoSummary.isNullOrBlank()) {
                                Text("مرفق مصور: ${req.photoSummary}", style = MaterialTheme.typography.bodyMedium, color = Gravel2Emerald)
                            }
                            if (statusEnum == RequestStatus.PENDING || statusEnum == RequestStatus.NEEDS_FIX) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.updateRequestStatus(req, RequestStatus.ACCEPTED) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Gravel2Emerald),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("اعتماد واستلام")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.updateRequestStatus(req, RequestStatus.REJECTED) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = RejectedCrimson)
                                        Spacer(Modifier.width(4.dp))
                                        Text("رفض", color = RejectedCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateRequestDialog) {
        var road by remember { mutableStateOf(state.assets.firstOrNull()?.code ?: "SR1") }
        var company by remember { mutableStateOf(state.companies.firstOrNull()?.canonicalName ?: "") }
        var itemKey by remember { mutableStateOf(state.workItems.firstOrNull()?.key ?: "form") }
        var fromCh by remember { mutableStateOf("0+000") }
        var toCh by remember { mutableStateOf("0+400") }
        var notes by remember { mutableStateOf("") }
        var chkCompaction by remember { mutableStateOf(true) }
        var chkLevel by remember { mutableStateOf(true) }
        var chkWidth by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateRequestDialog = false },
            title = { Text("تقديم طلب فحص واستلام", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = road, onValueChange = { road = it }, label = { Text("الطريق / الأصل") }, singleLine = true)
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("الشركة") }, singleLine = true)
                    OutlinedTextField(value = itemKey, onValueChange = { itemKey = it }, label = { Text("البند") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = fromCh, onValueChange = { fromCh = it }, label = { Text("من") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = toCh, onValueChange = { toCh = it }, label = { Text("إلى") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkCompaction, onCheckedChange = { chkCompaction = it })
                        Text("اجتياز الدمك / القرص الدوار")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkLevel, onCheckedChange = { chkLevel = it })
                        Text("مراجعة المناسيب والميول")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkWidth, onCheckedChange = { chkWidth = it })
                        Text("مراجعة العرض التصميمي")
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val checks = buildList {
                        if (chkCompaction) add("دمك")
                        if (chkLevel) add("مناسيب")
                        if (chkWidth) add("عرض")
                    }.joinToString(" + ")
                    viewModel.submitInspectionRequest(road, company, itemKey, fromCh, toCh, notes, checks, lastPhotoSummary)
                    showCreateRequestDialog = false
                }) { Text("إرسال الطلب") }
            },
            dismissButton = { TextButton(onClick = { showCreateRequestDialog = false }) { Text("إلغاء") } }
        )
    }
}

private fun stampSitePhoto(
    context: Context,
    sourceUri: Uri,
    project: String,
    fix: com.example.services.GnssFixState
): String {
    val stampTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    val coordLine = if (fix.lat != 0.0) {
        "Lat ${"%.5f".format(Locale.US, fix.lat)} | Lng ${"%.5f".format(Locale.US, fix.lng)} | E=${"%.0f".format(Locale.US, fix.easting)} N=${"%.0f".format(Locale.US, fix.northing)}"
    } else "الموقع الميداني"

    runCatching {
        context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            val src = BitmapFactory.decodeStream(stream) ?: return@runCatching
            val mutable = src.copy(Bitmap.Config.ARGB_8888, true)
            if (mutable !== src) src.recycle()
            try {
                val canvas = Canvas(mutable)
                val barH = (mutable.height * 0.14f).coerceAtLeast(80f)
                val bgPaint = Paint().apply { color = Color.argb(190, 15, 23, 42) }
                canvas.drawRect(0f, mutable.height - barH, mutable.width.toFloat(), mutable.height.toFloat(), bgPaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(253, 230, 138)
                    textSize = (barH * 0.28f).coerceIn(22f, 44f)
                }
                canvas.drawText("$project | $stampTime", 24f, mutable.height - barH * 0.55f, textPaint)
                canvas.drawText(coordLine, 24f, mutable.height - barH * 0.18f, textPaint)

                val outFile = File(File(context.cacheDir, "site_photos").apply { mkdirs() }, "STAMPED_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos -> mutable.compress(Bitmap.CompressFormat.JPEG, 90, fos) }
            } finally {
                mutable.recycle()
            }
        }
    }
    return "تم ختم الصورة ($stampTime • $coordLine)"
}
