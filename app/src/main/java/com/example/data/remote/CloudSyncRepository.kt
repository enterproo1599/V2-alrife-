package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.AssetRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.ProjectMemberRecord
import com.example.domain.model.ProjectRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud Firestore.")
    }

    private fun safeFirestoreId(raw: String, fallbackPrefix: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .trim('_')
            .take(110)
        return if (cleaned.isNotBlank()) cleaned else "${fallbackPrefix}_${UUID.randomUUID().toString().take(8)}"
    }

    private fun mapOfNonNull(vararg pairs: Pair<String, Any?>): Map<String, Any> = buildMap {
        for ((k, v) in pairs) {
            if (v != null) put(k, v)
        }
    }

    private inline fun <reified T> observeMemberScopedCollection(
        collectionPath: String,
        uid: String
    ): Flow<List<T>> = flow {
        val query = db.collection(collectionPath)
            .whereArrayContains("memberUids", uid)
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, collectionPath)
                    }
                    throw error
                }
        )
    }

    fun observeProjects(uid: String): Flow<List<ProjectRecord>> = flow {
        val path = "projects"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(ProjectRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCompanies(projectId: String, uid: String): Flow<List<CompanyRecord>> =
        observeMemberScopedCollection("projects/$projectId/companies", uid)

    fun observeAssets(projectId: String, uid: String): Flow<List<AssetRecord>> =
        observeMemberScopedCollection("projects/$projectId/assets", uid)

    fun observeSections(projectId: String, uid: String): Flow<List<WorkSectionRecord>> =
        observeMemberScopedCollection("projects/$projectId/sections", uid)

    fun observeRequests(projectId: String, uid: String): Flow<List<InspectionRequestRecord>> =
        observeMemberScopedCollection("projects/$projectId/requests", uid)

    fun observeSurveyPoints(projectId: String, uid: String): Flow<List<SurveyPointRecord>> =
        observeMemberScopedCollection("projects/$projectId/survey_points", uid)

    fun observeOwnerInviteCodes(uid: String): Flow<List<InviteCodeRecord>> = flow {
        val path = "invite_codes"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(InviteCodeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(displayName: String, email: String, activeProjectId: String?): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "anon"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = mapOfNonNull(
                    "displayName" to displayName.ifBlank { "مهندس" }.take(100),
                    "email" to email.take(200),
                    "activeProjectId" to activeProjectId?.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            } else {
                val createMap = mapOfNonNull(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "مهندس" }.take(100),
                    "email" to email.take(200),
                    "activeProjectId" to activeProjectId?.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProject(project: ProjectRecord, displayName: String): Result<Unit> {
        val pid = safeFirestoreId(project.id, "proj")
        val path = "projects/$pid"
        return try {
            val uid = requireUserId()
            val projRef = db.collection("projects").document(pid)
            val snap = projRef.get().await()
            val members = (project.memberUids + uid).distinct().take(50)

            if (snap.exists()) {
                val updates = mapOf(
                    "memberUids" to members,
                    "name" to project.name.take(160),
                    "assetKind" to project.assetKind,
                    "crsEpsg" to project.crsEpsg.take(40),
                    "clientName" to project.clientName.take(160),
                    "consultantName" to project.consultantName.take(160),
                    "engineerCredit" to project.engineerCredit.take(160),
                    "contactPhone" to project.contactPhone.take(40),
                    "workItemsJson" to project.workItemsJson.take(29000),
                    "defaultWeightsJson" to project.defaultWeightsJson.take(9000),
                    "modulesJson" to project.modulesJson.take(9000),
                    "totalTargetLengthM" to project.totalTargetLengthM.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                projRef.update(updates).await()
            } else {
                val batch = db.batch()
                val projPayload = mapOf(
                    "ownerId" to uid,
                    "memberUids" to members,
                    "name" to project.name.take(160),
                    "assetKind" to project.assetKind,
                    "crsEpsg" to project.crsEpsg.take(40),
                    "clientName" to project.clientName.take(160),
                    "consultantName" to project.consultantName.take(160),
                    "engineerCredit" to project.engineerCredit.take(160),
                    "contactPhone" to project.contactPhone.take(40),
                    "workItemsJson" to project.workItemsJson.take(29000),
                    "defaultWeightsJson" to project.defaultWeightsJson.take(9000),
                    "modulesJson" to project.modulesJson.take(9000),
                    "totalTargetLengthM" to project.totalTargetLengthM.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val memberRef = projRef.collection("members").document(uid)
                val memberPayload = mapOf(
                    "projectId" to pid,
                    "userId" to uid,
                    "memberUids" to members,
                    "role" to ProjectRole.OWNER.key,
                    "displayName" to displayName.ifBlank { "المالك" }.take(100),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(projRef, projPayload)
                batch.set(memberRef, memberPayload)
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCompany(company: CompanyRecord): Result<Unit> {
        val pid = safeFirestoreId(company.projectId, "proj")
        val cid = safeFirestoreId(company.id, "co")
        val path = "projects/$pid/companies/$cid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (company.memberUids + uid).distinct().take(50)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "memberUids" to members,
                        "canonicalName" to company.canonicalName.take(120),
                        "aliasesJson" to company.aliasesJson.take(3900),
                        "colorHex" to company.colorHex.take(16),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "projectId" to pid,
                        "memberUids" to members,
                        "canonicalName" to company.canonicalName.take(120),
                        "aliasesJson" to company.aliasesJson.take(3900),
                        "colorHex" to company.colorHex.take(16),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAsset(asset: AssetRecord): Result<Unit> {
        val pid = safeFirestoreId(asset.projectId, "proj")
        val aid = safeFirestoreId(asset.id, "asset")
        val path = "projects/$pid/assets/$aid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (asset.memberUids + uid).distinct().take(50)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "contractId" to asset.contractId?.take(128),
                "code" to asset.code.take(80),
                "assetKind" to asset.assetKind.take(40),
                "targetLengthM" to asset.targetLengthM.coerceAtLeast(0L),
                "capacityM3" to asset.capacityM3?.coerceAtLeast(0L),
                "zone" to asset.zone?.take(80),
                "geometryWgs84Json" to asset.geometryWgs84Json.take(190000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(mapOfNonNull(*commonPairs)).await()
            } else {
                ref.set(
                    mapOfNonNull(
                        *commonPairs,
                        "projectId" to pid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSection(section: WorkSectionRecord): Result<Unit> {
        val pid = safeFirestoreId(section.projectId, "proj")
        val sid = safeFirestoreId(section.id, "sec")
        val path = "projects/$pid/sections/$sid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (section.memberUids + uid).distinct().take(50)
            val lo = minOf(section.fromM, section.toM).coerceAtLeast(0L)
            val hi = maxOf(section.fromM, section.toM).coerceAtLeast(lo)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "contractId" to section.contractId?.take(128),
                "assetId" to safeFirestoreId(section.assetId, "asset"),
                "assetCode" to section.assetCode.ifBlank { "ROAD" }.take(80),
                "companyName" to section.companyName.ifBlank { "عام" }.take(120),
                "workItemKey" to section.workItemKey.ifBlank { "form" }.take(60),
                "fromM" to lo,
                "toM" to hi,
                "volumeOrCount" to section.volumeOrCount,
                "status" to section.status,
                "workDate" to section.workDate.ifBlank { "2026-11-01" }.take(40),
                "dedupHash" to section.dedupHash.padEnd(8, '0').take(128),
                "confidence" to section.confidence?.take(40),
                "note" to section.note?.take(1000),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(mapOfNonNull(*commonPairs)).await()
            } else {
                ref.set(
                    mapOfNonNull(
                        *commonPairs,
                        "projectId" to pid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSection(projectId: String, sectionId: String): Result<Unit> {
        val pid = safeFirestoreId(projectId, "proj")
        val sid = safeFirestoreId(sectionId, "sec")
        val path = "projects/$pid/sections/$sid"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertRequest(req: InspectionRequestRecord): Result<Unit> {
        val pid = safeFirestoreId(req.projectId, "proj")
        val rid = safeFirestoreId(req.id, "req")
        val path = "projects/$pid/requests/$rid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (req.memberUids + uid).distinct().take(50)
            val lo = minOf(req.fromM, req.toM).coerceAtLeast(0L)
            val hi = maxOf(req.fromM, req.toM).coerceAtLeast(lo)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "assetId" to safeFirestoreId(req.assetId, "asset"),
                "assetCode" to req.assetCode.ifBlank { "ROAD" }.take(80),
                "companyName" to req.companyName.ifBlank { "عام" }.take(120),
                "workItemKey" to req.workItemKey.ifBlank { "form" }.take(60),
                "fromM" to lo,
                "toM" to hi,
                "status" to req.status,
                "checklistJson" to req.checklistJson?.take(9900),
                "notes" to req.notes?.take(1000),
                "gpsLat" to req.gpsLat,
                "gpsLng" to req.gpsLng,
                "photoSummary" to req.photoSummary?.take(1000),
                "reviewedBy" to req.reviewedBy?.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(mapOfNonNull(*commonPairs)).await()
            } else {
                ref.set(
                    mapOfNonNull(
                        *commonPairs,
                        "projectId" to pid,
                        "requestedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSurveyPoint(pt: SurveyPointRecord): Result<Unit> {
        val pid = safeFirestoreId(pt.projectId, "proj")
        val ptId = safeFirestoreId(pt.id, "pt")
        val path = "projects/$pid/survey_points/$ptId"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (pt.memberUids + uid).distinct().take(50)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "assetCode" to pt.assetCode?.take(80),
                "pointNo" to pt.pointNo.ifBlank { "P1" }.take(40),
                "eastX" to pt.eastX,
                "northY" to pt.northY,
                "elevZ" to pt.elevZ,
                "code" to pt.code?.take(60),
                "source" to pt.source.ifBlank { "csv" }.take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(mapOfNonNull(*commonPairs)).await()
            } else {
                ref.set(
                    mapOfNonNull(
                        *commonPairs,
                        "projectId" to pid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createInviteCode(invite: InviteCodeRecord): Result<Unit> {
        val code = safeFirestoreId(invite.id, "INV")
        val path = "invite_codes/$code"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val payload = mapOfNonNull(
                "ownerId" to uid,
                "projectId" to safeFirestoreId(invite.projectId, "proj"),
                "projectName" to invite.projectName.ifBlank { "مشروع" }.take(160),
                "role" to (invite.role.takeIf { it in listOf("consultant", "site_eng", "surveyor", "contractor", "viewer") }
                    ?: ProjectRole.SITE_ENG.key),
                "scopedCompanyId" to invite.scopedCompanyId?.take(128),
                "label" to invite.label.take(120),
                "active" to invite.active,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun redeemInviteCode(code: String, displayName: String): Result<InviteCodeRecord> {
        val cleanCode = safeFirestoreId(code, "INV")
        val path = "invite_codes/$cleanCode"
        return try {
            val uid = requireUserId()
            val inviteSnap = db.document(path).get().await()
            val invite = inviteSnap.toObject(InviteCodeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("كود الدخول غير موجود في السحابة"))
            if (!invite.active) {
                return Result.failure(IllegalStateException("كود الدخول معطل حالياً"))
            }

            val projRef = db.collection("projects").document(invite.projectId)
            val memberRef = projRef.collection("members").document(uid)
            val existingMember = memberRef.get().await()
            if (!existingMember.exists()) {
                val batch = db.batch()
                batch.update(
                    projRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val memberPayload = mapOfNonNull(
                    "projectId" to invite.projectId,
                    "userId" to uid,
                    "memberUids" to listOf(invite.ownerId, uid).distinct(),
                    "role" to invite.role,
                    "displayName" to displayName.ifBlank { "عضو فريق" }.take(100),
                    "scopedCompanyId" to invite.scopedCompanyId,
                    "inviteCode" to cleanCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(memberRef, memberPayload)
                batch.commit().await()
            }
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun appendAuditLog(log: AuditLogRecord): Result<Unit> {
        val pid = safeFirestoreId(log.projectId, "proj")
        val lid = safeFirestoreId(log.id, "log")
        val path = "projects/$pid/audit_logs/$lid"
        return try {
            val uid = requireUserId()
            val members = (log.memberUids + uid).distinct().take(50)
            db.document(path).set(
                mapOf(
                    "projectId" to pid,
                    "memberUids" to members,
                    "entityType" to log.entityType.take(60),
                    "entityId" to log.entityId.take(128),
                    "action" to log.action.take(40),
                    "summary" to log.summary.take(1000),
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
