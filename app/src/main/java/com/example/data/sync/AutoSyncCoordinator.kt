package com.example.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferencesStore
import com.example.data.local.LocalEntityMappers.toDomain
import com.example.data.local.LocalEntityMappers.toEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.remote.CloudSyncRepository
import com.example.domain.model.AssetRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SyncStatusUi(
    val isOnline: Boolean = true,
    val isCloudLinked: Boolean = false,
    val isSyncing: Boolean = false,
    val pendingOps: Int = 0,
    val lastSyncedMillis: Long = 0L,
    val lastError: String? = null
)

/**
 * Zero-intervention automatic background sync coordinator:
 * - Every edit writes immediately to Room (100% offline-first instant UI)
 * - Enqueues compact sync operations in Room SyncQueue
 * - Automatically drains to Firestore (live website + multi-device realtime) and optional webhook
 *   whenever online & signed in, without requiring any button press from field engineers.
 */
class AutoSyncCoordinator(
    private val context: Context,
    val db: AppDatabase,
    val cloudRepo: CloudSyncRepository,
    val prefs: AppPreferencesStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val drainMutex = Mutex()
    private val okHttp = OkHttpClient()
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private val _syncStatus = MutableStateFlow(SyncStatusUi())
    val syncStatus: StateFlow<SyncStatusUi> = _syncStatus.asStateFlow()

    private var webhookUrlCache: String = ""
    private var autoSyncEnabledCache: Boolean = true
    private var displayNameCache: String = "مهندس الموقع"

    init {
        scope.launch {
            prefs.settingsFlow.collectLatest { s ->
                webhookUrlCache = s.webhookUrl
                autoSyncEnabledCache = s.autoSyncEnabled
                displayNameCache = s.offlineUserName.ifBlank { s.engineerCredit }
            }
        }
        scope.launch {
            combine(
                observeNetworkOnline(),
                db.syncQueueDao().observePendingCount()
            ) { online, pending -> online to pending }.collectLatest { (online, pending) ->
                val user = Firebase.auth.currentUser
                _syncStatus.value = _syncStatus.value.copy(
                    isOnline = online,
                    isCloudLinked = user != null,
                    pendingOps = pending
                )
                if (online && user != null && pending > 0 && autoSyncEnabledCache) {
                    drainPendingQueue()
                }
            }
        }
    }

    private fun observeNetworkOnline(): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun isNowConnected(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        trySend(isNowConnected())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            override fun onLost(network: Network) { trySend(isNowConnected()) }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }

    suspend fun saveProject(project: ProjectRecord, actorDisplayName: String) {
        val normalized = if (project.id.isBlank()) {
            project.copy(id = "proj_${UUID.randomUUID().toString().take(8)}")
        } else project
        db.projectDao().upsert(normalized.toEntity())
        enqueue("project", normalized.id, normalized.id, "upsert", normalized.toPlainJson())
        if (normalized.ownerId.isNotBlank()) {
            appendAudit(normalized.id, "project", normalized.id, "upsert", "حفظ مشروع: ${normalized.name}", normalized.memberUids, normalized.ownerId)
        }
        displayNameCache = actorDisplayName
        triggerBackgroundDrain()
    }

    suspend fun saveCompany(company: CompanyRecord) {
        val normalized = if (company.id.isBlank()) {
            company.copy(id = "co_${UUID.randomUUID().toString().take(8)}")
        } else company
        db.companyDao().upsert(normalized.toEntity())
        enqueue("company", normalized.projectId, normalized.id, "upsert", moshi.adapter(CompanyDto::class.java).toJson(CompanyDto.from(normalized)))
        triggerBackgroundDrain()
    }

    suspend fun saveAssets(assets: List<AssetRecord>) {
        if (assets.isEmpty()) return
        db.assetDao().upsertAll(assets.map { it.toEntity() })
        for (a in assets) {
            enqueue("asset", a.projectId, a.id, "upsert", moshi.adapter(AssetDto::class.java).toJson(AssetDto.from(a)))
        }
        triggerBackgroundDrain()
    }

    suspend fun saveSections(sections: List<WorkSectionRecord>) {
        if (sections.isEmpty()) return
        db.sectionDao().upsertAll(sections.map { it.toEntity() })
        for (s in sections) {
            enqueue("section", s.projectId, s.id, "upsert", moshi.adapter(SectionDto::class.java).toJson(SectionDto.from(s)))
        }
        triggerBackgroundDrain()
    }

    suspend fun deleteSection(projectId: String, sectionId: String) {
        db.sectionDao().deleteById(sectionId)
        enqueue("section", projectId, sectionId, "delete", "{\"projectId\":\"$projectId\",\"id\":\"$sectionId\"}")
        triggerBackgroundDrain()
    }

    suspend fun saveRequests(requests: List<InspectionRequestRecord>) {
        if (requests.isEmpty()) return
        db.requestDao().upsertAll(requests.map { it.toEntity() })
        for (r in requests) {
            enqueue("request", r.projectId, r.id, "upsert", moshi.adapter(RequestDto::class.java).toJson(RequestDto.from(r)))
        }
        triggerBackgroundDrain()
    }

    suspend fun saveSurveyPoints(points: List<SurveyPointRecord>) {
        if (points.isEmpty()) return
        db.surveyPointDao().upsertAll(points.map { it.toEntity() })
        for (p in points) {
            enqueue("survey_point", p.projectId, p.id, "upsert", moshi.adapter(SurveyPointDto::class.java).toJson(SurveyPointDto.from(p)))
        }
        triggerBackgroundDrain()
    }

    suspend fun saveInviteCode(invite: InviteCodeRecord) {
        db.inviteCodeDao().upsert(invite.toEntity())
        enqueue("invite_code", invite.projectId, invite.id, "upsert", moshi.adapter(InviteCodeDto::class.java).toJson(InviteCodeDto.from(invite)))
        triggerBackgroundDrain()
    }

    suspend fun appendAudit(
        projectId: String,
        entityType: String,
        entityId: String,
        action: String,
        summary: String,
        memberUids: List<String>,
        actorUid: String
    ) {
        val log = AuditLogRecord(
            id = "log_${UUID.randomUUID().toString().take(10)}",
            projectId = projectId,
            memberUids = memberUids,
            entityType = entityType,
            entityId = entityId,
            action = action,
            summary = summary,
            actorUid = actorUid
        )
        db.auditLogDao().upsert(log.toEntity())
    }

    /**
     * Pulls remote Firestore snapshots for this user's projects directly into local Room cache
     * whenever the device is connected via Google Auth. Zero manual intervention needed.
     */
    suspend fun syncFromCloudToLocal(uid: String) {
        cloudRepo.observeProjects(uid).collectLatest { remoteProjects ->
            if (remoteProjects.isNotEmpty()) {
                db.projectDao().upsertAll(remoteProjects.map { it.toEntity() })
                for (p in remoteProjects) {
                    launchProjectSubStreams(p.id, uid)
                }
            }
        }
    }

    private val observedProjectStreams = ConcurrentHashMap.newKeySet<String>()

    fun ensureProjectCloudMirror(projectId: String, uid: String) {
        if (projectId.isBlank() || uid.isBlank()) return
        if (!observedProjectStreams.add("$uid:$projectId")) return

        scope.launch {
            runCatching {
                cloudRepo.observeCompanies(projectId, uid).collectLatest { list ->
                    if (list.isNotEmpty()) db.companyDao().upsertAll(list.map { it.toEntity() })
                }
            }
        }
        scope.launch {
            runCatching {
                cloudRepo.observeAssets(projectId, uid).collectLatest { list ->
                    if (list.isNotEmpty()) db.assetDao().upsertAll(list.map { it.toEntity() })
                }
            }
        }
        scope.launch {
            runCatching {
                cloudRepo.observeSections(projectId, uid).collectLatest { list ->
                    if (list.isNotEmpty()) db.sectionDao().upsertAll(list.map { it.toEntity() })
                }
            }
        }
        scope.launch {
            runCatching {
                cloudRepo.observeRequests(projectId, uid).collectLatest { list ->
                    if (list.isNotEmpty()) db.requestDao().upsertAll(list.map { it.toEntity() })
                }
            }
        }
        scope.launch {
            runCatching {
                cloudRepo.observeSurveyPoints(projectId, uid).collectLatest { list ->
                    if (list.isNotEmpty()) db.surveyPointDao().upsertAll(list.map { it.toEntity() })
                }
            }
        }
    }

    private fun launchProjectSubStreams(projectId: String, uid: String) {
        ensureProjectCloudMirror(projectId, uid)
    }

    fun triggerBackgroundDrain() {
        scope.launch { drainPendingQueue() }
    }

    suspend fun drainPendingQueue() {
        drainMutex.withLock {
            val user = Firebase.auth.currentUser ?: return
            val pending = db.syncQueueDao().getAllPending()
                .sortedWith(compareBy<SyncQueueEntity> { syncPriority(it) }.thenBy { it.createdAtMillis })
            if (pending.isEmpty()) return

            _syncStatus.value = _syncStatus.value.copy(isSyncing = true, lastError = null)
            var lastErr: String? = null

            for (op in pending) {
                try {
                    val res = dispatchToCloud(op, user.displayName ?: displayNameCache)
                    if (res.isSuccess) {
                        db.syncQueueDao().remove(op.opKey)
                        pushWebhookIfConfigured(op)
                    } else {
                        lastErr = res.exceptionOrNull()?.localizedMessage
                        db.syncQueueDao().enqueue(
                            op.copy(
                                retryCount = op.retryCount + 1,
                                lastAttemptMillis = System.currentTimeMillis(),
                                lastError = lastErr
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("AutoSync", "Sync item failed: ${op.opKey}", e)
                    lastErr = e.localizedMessage
                }
            }

            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                lastSyncedMillis = if (lastErr == null) System.currentTimeMillis() else _syncStatus.value.lastSyncedMillis,
                lastError = lastErr
            )
        }
    }

    private fun syncPriority(op: SyncQueueEntity): Int = when {
        op.entityType == "project" -> 0
        op.entityType == "company" -> 1
        op.entityType == "asset" -> 2
        op.entityType == "section" && op.action != "delete" -> 3
        op.entityType == "request" -> 4
        op.entityType == "survey_point" -> 5
        op.entityType == "invite_code" -> 6
        else -> 7
    }

    private suspend fun dispatchToCloud(op: SyncQueueEntity, displayName: String): Result<Unit> {
        return when (op.entityType) {
            "project" -> {
                val dto = moshi.adapter(ProjectDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad project JSON"))
                cloudRepo.upsertProject(dto.toDomain(), displayName)
            }
            "company" -> {
                val dto = moshi.adapter(CompanyDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad company JSON"))
                cloudRepo.upsertCompany(dto.toDomain())
            }
            "asset" -> {
                val dto = moshi.adapter(AssetDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad asset JSON"))
                cloudRepo.upsertAsset(dto.toDomain())
            }
            "section" -> {
                if (op.action == "delete") {
                    cloudRepo.deleteSection(op.projectId, op.entityId)
                } else {
                    val dto = moshi.adapter(SectionDto::class.java).fromJson(op.payloadJson)
                        ?: return Result.failure(IllegalArgumentException("Bad section JSON"))
                    cloudRepo.upsertSection(dto.toDomain())
                }
            }
            "request" -> {
                val dto = moshi.adapter(RequestDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad request JSON"))
                cloudRepo.upsertRequest(dto.toDomain())
            }
            "survey_point" -> {
                val dto = moshi.adapter(SurveyPointDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad point JSON"))
                cloudRepo.upsertSurveyPoint(dto.toDomain())
            }
            "invite_code" -> {
                val dto = moshi.adapter(InviteCodeDto::class.java).fromJson(op.payloadJson)
                    ?: return Result.failure(IllegalArgumentException("Bad invite JSON"))
                cloudRepo.createInviteCode(dto.toDomain())
            }
            else -> Result.success(Unit)
        }
    }

    private fun pushWebhookIfConfigured(op: SyncQueueEntity) {
        val url = webhookUrlCache
        if (url.isBlank() || (!url.startsWith("https://") && !url.startsWith("http://"))) return
        runCatching {
            val body = JSONObject().apply {
                put("event", "${op.entityType}:${op.action}")
                put("projectId", op.projectId)
                put("entityId", op.entityId)
                put("payload", JSONObject(op.payloadJson))
                put("timestamp", System.currentTimeMillis())
            }.toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(url).post(body).build()
            okHttp.newCall(req).execute().close()
        }
    }

    private suspend fun enqueue(
        entityType: String,
        projectId: String,
        entityId: String,
        action: String,
        payloadJson: String
    ) {
        val now = System.currentTimeMillis()
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                opKey = "$entityType:$entityId",
                projectId = projectId,
                entityType = entityType,
                entityId = entityId,
                action = action,
                payloadJson = payloadJson,
                fieldTimestampsJson = "{\"updatedAt\":$now}",
                createdAtMillis = now
            )
        )
    }

    private fun ProjectRecord.toPlainJson(): String =
        moshi.adapter(ProjectDto::class.java).toJson(ProjectDto.from(this))
}

// Lightweight serializable DTOs avoiding Firebase Timestamp reflection issues inside SyncQueue JSON
data class ProjectDto(
    val id: String,
    val ownerId: String,
    val memberUids: List<String>,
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
    val totalTargetLengthM: Long
) {
    fun toDomain() = ProjectRecord(
        id = id, ownerId = ownerId, memberUids = memberUids, name = name,
        assetKind = assetKind, crsEpsg = crsEpsg, clientName = clientName,
        consultantName = consultantName, engineerCredit = engineerCredit,
        contactPhone = contactPhone, workItemsJson = workItemsJson,
        defaultWeightsJson = defaultWeightsJson, modulesJson = modulesJson,
        totalTargetLengthM = totalTargetLengthM
    )
    companion object {
        fun from(r: ProjectRecord) = ProjectDto(
            r.id, r.ownerId, r.memberUids, r.name, r.assetKind, r.crsEpsg,
            r.clientName, r.consultantName, r.engineerCredit, r.contactPhone,
            r.workItemsJson, r.defaultWeightsJson, r.modulesJson, r.totalTargetLengthM
        )
    }
}

data class CompanyDto(
    val id: String,
    val projectId: String,
    val memberUids: List<String>,
    val canonicalName: String,
    val aliasesJson: String,
    val colorHex: String
) {
    fun toDomain() = CompanyRecord(id, projectId, memberUids, canonicalName, aliasesJson, colorHex)
    companion object {
        fun from(r: CompanyRecord) = CompanyDto(r.id, r.projectId, r.memberUids, r.canonicalName, r.aliasesJson, r.colorHex)
    }
}

data class AssetDto(
    val id: String,
    val projectId: String,
    val memberUids: List<String>,
    val contractId: String?,
    val code: String,
    val assetKind: String,
    val targetLengthM: Long,
    val capacityM3: Long?,
    val zone: String?,
    val geometryWgs84Json: String
) {
    fun toDomain() = AssetRecord(id, projectId, memberUids, contractId, code, assetKind, targetLengthM, capacityM3, zone, geometryWgs84Json)
    companion object {
        fun from(r: AssetRecord) = AssetDto(r.id, r.projectId, r.memberUids, r.contractId, r.code, r.assetKind, r.targetLengthM, r.capacityM3, r.zone, r.geometryWgs84Json)
    }
}

data class SectionDto(
    val id: String,
    val projectId: String,
    val memberUids: List<String>,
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
    val updatedBy: String
) {
    fun toDomain() = WorkSectionRecord(
        id, projectId, memberUids, contractId, assetId, assetCode, companyName,
        workItemKey, fromM, toM, volumeOrCount, status, workDate, dedupHash, confidence, note, updatedBy
    )
    companion object {
        fun from(r: WorkSectionRecord) = SectionDto(
            r.id, r.projectId, r.memberUids, r.contractId, r.assetId, r.assetCode,
            r.companyName, r.workItemKey, r.fromM, r.toM, r.volumeOrCount,
            r.status, r.workDate, r.dedupHash, r.confidence, r.note, r.updatedBy
        )
    }
}

data class RequestDto(
    val id: String,
    val projectId: String,
    val memberUids: List<String>,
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
    val reviewedBy: String?
) {
    fun toDomain() = InspectionRequestRecord(
        id, projectId, memberUids, assetId, assetCode, companyName, workItemKey,
        fromM, toM, status, checklistJson, notes, gpsLat, gpsLng, photoSummary, requestedBy, reviewedBy
    )
    companion object {
        fun from(r: InspectionRequestRecord) = RequestDto(
            r.id, r.projectId, r.memberUids, r.assetId, r.assetCode, r.companyName,
            r.workItemKey, r.fromM, r.toM, r.status, r.checklistJson, r.notes,
            r.gpsLat, r.gpsLng, r.photoSummary, r.requestedBy, r.reviewedBy
        )
    }
}

data class SurveyPointDto(
    val id: String,
    val projectId: String,
    val memberUids: List<String>,
    val assetCode: String?,
    val pointNo: String,
    val eastX: Double,
    val northY: Double,
    val elevZ: Double,
    val code: String?,
    val source: String
) {
    fun toDomain() = SurveyPointRecord(id, projectId, memberUids, assetCode, pointNo, eastX, northY, elevZ, code, source)
    companion object {
        fun from(r: SurveyPointRecord) = SurveyPointDto(r.id, r.projectId, r.memberUids, r.assetCode, r.pointNo, r.eastX, r.northY, r.elevZ, r.code, r.source)
    }
}

data class InviteCodeDto(
    val id: String,
    val ownerId: String,
    val projectId: String,
    val projectName: String,
    val role: String,
    val scopedCompanyId: String?,
    val label: String,
    val active: Boolean
) {
    fun toDomain() = InviteCodeRecord(id, ownerId, projectId, projectName, role, scopedCompanyId, label, active)
    companion object {
        fun from(r: InviteCodeRecord) = InviteCodeDto(r.id, r.ownerId, r.projectId, r.projectName, r.role, r.scopedCompanyId, r.label, r.active)
    }
}
