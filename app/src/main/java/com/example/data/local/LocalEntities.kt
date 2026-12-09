package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.AssetRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val memberUidsJson: String,
    val name: String,
    val assetKind: String,
    val crsEpsg: String,
    val clientName: String,
    val consultantName: String,
    val engineerCredit: String,
    val contactPhone: String,
    val workItemsJson: String,
    val defaultWeightsJson: String,
    val modulesJson: String,
    val totalTargetLengthM: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "companies")
data class CompanyEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val canonicalName: String,
    val aliasesJson: String,
    val colorHex: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val contractId: String?,
    val code: String,
    val assetKind: String,
    val targetLengthM: Long,
    val capacityM3: Long?,
    val zone: String?,
    val geometryWgs84Json: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "work_sections")
data class WorkSectionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val contractId: String?,
    val assetId: String,
    val assetCode: String,
    val companyName: String,
    val workItemKey: String,
    val fromM: Long,
    val toM: Long,
    val volumeOrCount: Double?,
    val status: String,
    val workDate: String,
    val dedupHash: String,
    val confidence: String?,
    val note: String?,
    val updatedBy: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "inspection_requests")
data class InspectionRequestEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val assetId: String,
    val assetCode: String,
    val companyName: String,
    val workItemKey: String,
    val fromM: Long,
    val toM: Long,
    val status: String,
    val checklistJson: String?,
    val notes: String?,
    val gpsLat: Double?,
    val gpsLng: Double?,
    val photoSummary: String?,
    val requestedBy: String,
    val reviewedBy: String?,
    val updatedAtMillis: Long
)

@Entity(tableName = "survey_points")
data class SurveyPointEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val assetCode: String?,
    val pointNo: String,
    val eastX: Double,
    val northY: Double,
    val elevZ: Double,
    val code: String?,
    val source: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "invite_codes")
data class InviteCodeEntity(
    @PrimaryKey val code: String,
    val ownerId: String,
    val projectId: String,
    val projectName: String,
    val role: String,
    val scopedCompanyId: String?,
    val label: String,
    val active: Boolean,
    val updatedAtMillis: Long
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val memberUidsJson: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val summary: String,
    val actorUid: String,
    val createdAtMillis: Long
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey val opKey: String, // e.g., "section:sec_123"
    val projectId: String,
    val entityType: String, // project | company | asset | section | request | survey_point | invite_code | audit_log
    val entityId: String,
    val action: String, // upsert | delete
    val payloadJson: String,
    val fieldTimestampsJson: String,
    val retryCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastAttemptMillis: Long = 0L,
    val lastError: String? = null
)

object LocalEntityMappers {
    fun splitUids(raw: String): List<String> =
        raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()

    fun joinUids(list: List<String>): String =
        list.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(",")

    fun ProjectEntity.toDomain(): ProjectRecord = ProjectRecord(
        id = id,
        ownerId = ownerId,
        memberUids = splitUids(memberUidsJson),
        name = name,
        assetKind = assetKind,
        crsEpsg = crsEpsg,
        clientName = clientName,
        consultantName = consultantName,
        engineerCredit = engineerCredit,
        contactPhone = contactPhone,
        workItemsJson = workItemsJson,
        defaultWeightsJson = defaultWeightsJson,
        modulesJson = modulesJson,
        totalTargetLengthM = totalTargetLengthM
    )

    fun ProjectRecord.toEntity(now: Long = System.currentTimeMillis()): ProjectEntity = ProjectEntity(
        id = id,
        ownerId = ownerId,
        memberUidsJson = joinUids(memberUids),
        name = name,
        assetKind = assetKind,
        crsEpsg = crsEpsg,
        clientName = clientName,
        consultantName = consultantName,
        engineerCredit = engineerCredit,
        contactPhone = contactPhone,
        workItemsJson = workItemsJson,
        defaultWeightsJson = defaultWeightsJson,
        modulesJson = modulesJson,
        totalTargetLengthM = totalTargetLengthM,
        createdAtMillis = createdAt?.toDate()?.time ?: now,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun CompanyEntity.toDomain(): CompanyRecord = CompanyRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        canonicalName = canonicalName,
        aliasesJson = aliasesJson,
        colorHex = colorHex
    )

    fun CompanyRecord.toEntity(now: Long = System.currentTimeMillis()): CompanyEntity = CompanyEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        canonicalName = canonicalName,
        aliasesJson = aliasesJson,
        colorHex = colorHex,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun AssetEntity.toDomain(): AssetRecord = AssetRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        contractId = contractId,
        code = code,
        assetKind = assetKind,
        targetLengthM = targetLengthM,
        capacityM3 = capacityM3,
        zone = zone,
        geometryWgs84Json = geometryWgs84Json
    )

    fun AssetRecord.toEntity(now: Long = System.currentTimeMillis()): AssetEntity = AssetEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        contractId = contractId,
        code = code,
        assetKind = assetKind,
        targetLengthM = targetLengthM,
        capacityM3 = capacityM3,
        zone = zone,
        geometryWgs84Json = geometryWgs84Json,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun WorkSectionEntity.toDomain(): WorkSectionRecord = WorkSectionRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        contractId = contractId,
        assetId = assetId,
        assetCode = assetCode,
        companyName = companyName,
        workItemKey = workItemKey,
        fromM = fromM,
        toM = toM,
        volumeOrCount = volumeOrCount,
        status = status,
        workDate = workDate,
        dedupHash = dedupHash,
        confidence = confidence,
        note = note,
        updatedBy = updatedBy
    )

    fun WorkSectionRecord.toEntity(now: Long = System.currentTimeMillis()): WorkSectionEntity = WorkSectionEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        contractId = contractId,
        assetId = assetId,
        assetCode = assetCode,
        companyName = companyName,
        workItemKey = workItemKey,
        fromM = fromM,
        toM = toM,
        volumeOrCount = volumeOrCount,
        status = status,
        workDate = workDate,
        dedupHash = dedupHash,
        confidence = confidence,
        note = note,
        updatedBy = updatedBy,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun InspectionRequestEntity.toDomain(): InspectionRequestRecord = InspectionRequestRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        assetId = assetId,
        assetCode = assetCode,
        companyName = companyName,
        workItemKey = workItemKey,
        fromM = fromM,
        toM = toM,
        status = status,
        checklistJson = checklistJson,
        notes = notes,
        gpsLat = gpsLat,
        gpsLng = gpsLng,
        photoSummary = photoSummary,
        requestedBy = requestedBy,
        reviewedBy = reviewedBy
    )

    fun InspectionRequestRecord.toEntity(now: Long = System.currentTimeMillis()): InspectionRequestEntity = InspectionRequestEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        assetId = assetId,
        assetCode = assetCode,
        companyName = companyName,
        workItemKey = workItemKey,
        fromM = fromM,
        toM = toM,
        status = status,
        checklistJson = checklistJson,
        notes = notes,
        gpsLat = gpsLat,
        gpsLng = gpsLng,
        photoSummary = photoSummary,
        requestedBy = requestedBy,
        reviewedBy = reviewedBy,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun SurveyPointEntity.toDomain(): SurveyPointRecord = SurveyPointRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        assetCode = assetCode,
        pointNo = pointNo,
        eastX = eastX,
        northY = northY,
        elevZ = elevZ,
        code = code,
        source = source
    )

    fun SurveyPointRecord.toEntity(now: Long = System.currentTimeMillis()): SurveyPointEntity = SurveyPointEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        assetCode = assetCode,
        pointNo = pointNo,
        eastX = eastX,
        northY = northY,
        elevZ = elevZ,
        code = code,
        source = source,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun InviteCodeEntity.toDomain(): InviteCodeRecord = InviteCodeRecord(
        id = code,
        ownerId = ownerId,
        projectId = projectId,
        projectName = projectName,
        role = role,
        scopedCompanyId = scopedCompanyId,
        label = label,
        active = active
    )

    fun InviteCodeRecord.toEntity(now: Long = System.currentTimeMillis()): InviteCodeEntity = InviteCodeEntity(
        code = id,
        ownerId = ownerId,
        projectId = projectId,
        projectName = projectName,
        role = role,
        scopedCompanyId = scopedCompanyId,
        label = label,
        active = active,
        updatedAtMillis = updatedAt?.toDate()?.time ?: now
    )

    fun AuditLogEntity.toDomain(): AuditLogRecord = AuditLogRecord(
        id = id,
        projectId = projectId,
        memberUids = splitUids(memberUidsJson),
        entityType = entityType,
        entityId = entityId,
        action = action,
        summary = summary,
        actorUid = actorUid
    )

    fun AuditLogRecord.toEntity(now: Long = System.currentTimeMillis()): AuditLogEntity = AuditLogEntity(
        id = id,
        projectId = projectId,
        memberUidsJson = joinUids(memberUids),
        entityType = entityType,
        entityId = entityId,
        action = action,
        summary = summary,
        actorUid = actorUid,
        createdAtMillis = createdAt?.toDate()?.time ?: now
    )
}
