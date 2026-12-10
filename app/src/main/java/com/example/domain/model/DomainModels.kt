package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.squareup.moshi.JsonClass

enum class ProjectRole(val key: String, val arabicLabel: String) {
    OWNER("owner", "مالك المكتب"),
    OWNER_ENGINEER("owner_engineer", "مهندس المالك"),
    CONSULTANT("consultant", "استشاري"),
    SITE_ENG("site_eng", "مهندس موقع"),
    SURVEYOR("surveyor", "مهندس مساحة"),
    CONTRACTOR("contractor", "مقاول"),
    VIEWER("viewer", "قارئ");

    companion object {
        fun fromKey(raw: String?): ProjectRole =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: VIEWER
    }
}

enum class AssetKind(val key: String, val arabicLabel: String) {
    ROAD("road", "طرق / مدقات"),
    BASIN("basin", "أحواض / برك"),
    CUSTOM("custom", "مخصص");

    companion object {
        fun fromKey(raw: String?): AssetKind =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ROAD
    }
}

enum class SectionStatus(val key: String, val arabicLabel: String) {
    DONE("done", "مستلم"),
    NEEDS_FIX("needs_fix", "يحتاج تعديل / مرفوض"),
    DELIVERED_ONLY("delivered_only", "توريد بدون تشغيل"),
    MAINTENANCE("maintenance", "صيانة");

    companion object {
        fun fromKey(raw: String?): SectionStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DONE
    }
}

enum class RequestStatus(val key: String, val arabicLabel: String) {
    PENDING("pending", "قيد المراجعة"),
    ACCEPTED("accepted", "مقبول"),
    REJECTED("rejected", "مرفوض"),
    NEEDS_FIX("needs_fix", "يحتاج تعديل");

    companion object {
        fun fromKey(raw: String?): RequestStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class DigitPreference(val key: String, val label: String) {
    WESTERN("western", "أرقام إنجليزية (123)"),
    ARABIC_INDIC("arabic_indic", "أرقام عربية (١٢٣)")
}

enum class AppLanguage(val key: String, val label: String) {
    AR("ar", "العربية (RTL)"),
    EN("en", "English")
}

@JsonClass(generateAdapter = true)
data class GeoPoint(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val easting: Double = 0.0,
    val northing: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class WorkItemSpec(
    val key: String,
    val labelAr: String,
    val unitType: String = "linear_m", // linear_m | volume_m3 | count
    val weightPercent: Double = 0.0,
    val colorHex: String = "#2563EB"
)

@JsonClass(generateAdapter = true)
data class ProjectModulesConfig(
    val mapEnabled: Boolean = true,
    val requestsEnabled: Boolean = true,
    val cameraEnabled: Boolean = true,
    val gnssEnabled: Boolean = true,
    val aiEnabled: Boolean = true,
    val pdfExportEnabled: Boolean = true,
    val kmzExportEnabled: Boolean = true,
    val webSyncEnabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class ProjectRecord(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val assetKind: String = AssetKind.ROAD.key,
    val crsEpsg: String = "EPSG:32636",
    val clientName: String = BrandConstants.CLIENT_SUBTITLE,
    val consultantName: String = BrandConstants.OFFICE_ENGLISH,
    val engineerCredit: String = BrandConstants.ENGINEER_ENGLISH,
    val contactPhone: String = BrandConstants.CONTACT_PHONE,
    val workItemsJson: String = "",
    val defaultWeightsJson: String = "",
    val modulesJson: String = "",
    val totalTargetLengthM: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectMemberRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = ProjectRole.VIEWER.key,
    val displayName: String = "",
    val scopedCompanyId: String? = null,
    val inviteCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCodeRecord(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val role: String = ProjectRole.SITE_ENG.key,
    val scopedCompanyId: String? = null,
    val label: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CompanyRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val canonicalName: String = "",
    val aliasesJson: String = "[]",
    val colorHex: String = "#D97706",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssetRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val contractId: String? = null,
    val companyId: String? = null,
    val code: String = "",
    val assetKind: String = AssetKind.ROAD.key,
    val targetLengthM: Long = 0L,
    val capacityM3: Long? = null,
    val zone: String? = null,
    val geometryWgs84Json: String = "[]",
    val kmzPlacemarkId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkSectionRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val contractId: String? = null,
    val companyId: String? = null,
    val assetId: String = "",
    val assetCode: String = "",
    val companyName: String = "",
    val workItemKey: String = "form",
    val fromM: Long = 0L,
    val toM: Long = 0L,
    val volumeOrCount: Double? = null,
    val status: String = SectionStatus.DONE.key,
    val workDate: String = "",
    val dedupHash: String = "",
    val confidence: String? = "high",
    val note: String? = null,
    val kmzPlacemarkId: String? = null,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InspectionRequestRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val companyId: String? = null,
    val assetId: String = "",
    val assetCode: String = "",
    val companyName: String = "",
    val workItemKey: String = "form",
    val fromM: Long = 0L,
    val toM: Long = 0L,
    val status: String = RequestStatus.PENDING.key,
    val visualStatus: String = "pending", // pending | approved | rejected
    val elevationStatus: String = "pending", // pending | approved | rejected
    val elevationPass: Boolean? = null,
    val kmzPlacemarkId: String? = null,
    val checklistJson: String? = null,
    val notes: String? = null,
    val gpsLat: Double? = null,
    val gpsLng: Double? = null,
    val photoSummary: String? = null,
    val requestedBy: String = "",
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttachmentRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val companyId: String? = null,
    val parentType: String = "request", // request | section | chat
    val parentId: String = "",
    val localPath: String = "",
    val remoteUrl: String? = null,
    val sha256: String = "",
    val gpsLat: Double? = null,
    val gpsLng: Double? = null,
    val uploaded: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class ChatMessageRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val text: String = "",
    val imageLocalPath: String? = null,
    val imageRemoteUrl: String? = null,
    val audioLocalPath: String? = null,
    val audioRemoteUrl: String? = null,
    val audioDurationSec: Int = 0,
    val uploaded: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class AccessRequestRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val requestedRole: String = ProjectRole.SITE_ENG.key,
    val requestedCompanyName: String = "",
    val status: String = "pending", // pending | approved | rejected
    val approvedProjectId: String? = null,
    val assignedRole: String? = null,
    val assignedCompanyId: String? = null,
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SurveyPointRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val assetCode: String? = null,
    val pointNo: String = "",
    val eastX: Double = 0.0,
    val northY: Double = 0.0,
    val elevZ: Double = 0.0,
    val code: String? = null,
    val source: String = "csv",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val memberUids: List<String> = emptyList(),
    val entityType: String = "",
    val entityId: String = "",
    val action: String = "",
    val summary: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class OverlapConflict(
    val assetCode: String,
    val companyName: String,
    val workItemKey: String,
    val sectionA: WorkSectionRecord,
    val sectionB: WorkSectionRecord,
    val overlapMeters: Long
)

data class CompanyProgressSummary(
    val companyName: String,
    val assetCount: Int,
    val totalTargetMeters: Long,
    val coveredByWorkItemMeters: Map<String, Long>,
    val weightedPercent: Double
)

data class AiActionProposal(
    val answerArabic: String,
    val actionType: String, // "none" | "add_section" | "add_request" | "update_weights"
    val impactLevel: String, // "minor" | "major"
    val assetCode: String = "",
    val companyName: String = "",
    val workItemKey: String = "form",
    val fromM: Int = 0,
    val toM: Int = 0,
    val status: String = "done",
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class MapOverlayRecord(
    val id: String = "",
    val projectId: String = "",
    val placemarkId: String = "",
    val name: String = "",
    val geometryType: String = "polyline", // polyline | polygon | point | ground_overlay
    val outerRing: List<GeoPoint> = emptyList(),
    val holes: List<List<GeoPoint>> = emptyList(),
    val strokeColorArgb: Long = 0xFF2563EB,
    val fillColorArgb: Long = 0x442563EB,
    val strokeWidthPx: Float = 4f,
    val groundImagePath: String? = null,
    val north: Double? = null,
    val south: Double? = null,
    val east: Double? = null,
    val west: Double? = null,
    val description: String? = null
)
