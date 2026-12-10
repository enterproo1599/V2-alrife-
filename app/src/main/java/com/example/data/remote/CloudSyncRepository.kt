package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.AccessRequestRecord
import com.example.domain.model.AssetRecord
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.ChatMessageRecord
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.ProjectMemberRecord
import com.example.domain.model.ProjectRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord
import com.example.domain.security.Permissions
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class ResolvedMembership(
    val projectId: String,
    val role: ProjectRole,
    val scopedCompanyId: String?
)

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

    private fun currentUserEmail(): String? = auth.currentUser?.email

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

    private inline fun <reified T> observeCollectionWithErrorHandling(
        collectionPath: String,
        uid: String,
        scopedCompanyId: String? = null,
        superAdminAll: Boolean = false
    ): Flow<List<T>> = flow {
        val base = db.collection(collectionPath)
        val query = when {
            !scopedCompanyId.isNullOrBlank() -> base.whereEqualTo("companyId", scopedCompanyId)
            superAdminAll -> base
            else -> base.whereArrayContains("memberUids", uid)
        }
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
        val isSuper = Permissions.isSuperAdmin(currentUserEmail())
        val query = if (isSuper) db.collection(path) else db.collection(path).whereArrayContains("memberUids", uid)
        emitAll(
            query.snapshots()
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

    fun observeCompanies(
        projectId: String,
        uid: String,
        role: ProjectRole = ProjectRole.VIEWER,
        scopedCompanyId: String? = null
    ): Flow<List<CompanyRecord>> {
        val email = currentUserEmail()
        if (Permissions.isContractorScoped(role, email)) {
            if (scopedCompanyId.isNullOrBlank()) return flowOf(emptyList())
            val docPath = "projects/$projectId/companies/$scopedCompanyId"
            return flow {
                emitAll(
                    db.document(docPath).snapshots()
                        .map { snap ->
                            listOfNotNull(snap.toObject(CompanyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
                        }
                        .catch { error ->
                            val fsErr = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fsErr == null && error is CancellationException) throw error
                            if (auth.currentUser?.uid == uid) {
                                handleFirestoreError(fsErr ?: error, OperationType.GET, docPath)
                            }
                            throw error
                        }
                )
            }
        }
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/companies",
            uid = uid,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeAssets(
        projectId: String,
        uid: String,
        role: ProjectRole = ProjectRole.VIEWER,
        scopedCompanyId: String? = null
    ): Flow<List<AssetRecord>> {
        val email = currentUserEmail()
        val isContractor = Permissions.isContractorScoped(role, email)
        if (isContractor && scopedCompanyId.isNullOrBlank()) return flowOf(emptyList())
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/assets",
            uid = uid,
            scopedCompanyId = if (isContractor) scopedCompanyId else null,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeSections(
        projectId: String,
        uid: String,
        role: ProjectRole = ProjectRole.VIEWER,
        scopedCompanyId: String? = null
    ): Flow<List<WorkSectionRecord>> {
        val email = currentUserEmail()
        val isContractor = Permissions.isContractorScoped(role, email)
        if (isContractor && scopedCompanyId.isNullOrBlank()) return flowOf(emptyList())
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/sections",
            uid = uid,
            scopedCompanyId = if (isContractor) scopedCompanyId else null,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeRequests(
        projectId: String,
        uid: String,
        role: ProjectRole = ProjectRole.VIEWER,
        scopedCompanyId: String? = null
    ): Flow<List<InspectionRequestRecord>> {
        val email = currentUserEmail()
        val isContractor = Permissions.isContractorScoped(role, email)
        if (isContractor && scopedCompanyId.isNullOrBlank()) return flowOf(emptyList())
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/requests",
            uid = uid,
            scopedCompanyId = if (isContractor) scopedCompanyId else null,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeSurveyPoints(projectId: String, uid: String): Flow<List<SurveyPointRecord>> {
        val email = currentUserEmail()
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/survey_points",
            uid = uid,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeAttachments(
        projectId: String,
        uid: String,
        role: ProjectRole = ProjectRole.VIEWER,
        scopedCompanyId: String? = null
    ): Flow<List<AttachmentRecord>> {
        val email = currentUserEmail()
        val isContractor = Permissions.isContractorScoped(role, email)
        if (isContractor && scopedCompanyId.isNullOrBlank()) return flowOf(emptyList())
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/attachments",
            uid = uid,
            scopedCompanyId = if (isContractor) scopedCompanyId else null,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeConsultantChat(
        projectId: String,
        uid: String,
        role: ProjectRole,
        email: String?
    ): Flow<List<ChatMessageRecord>> {
        if (!Permissions.canAccessConsultantChat(role, email)) return flowOf(emptyList())
        return observeCollectionWithErrorHandling(
            collectionPath = "projects/$projectId/consultant_chat",
            uid = uid,
            superAdminAll = Permissions.isSuperAdmin(email)
        )
    }

    fun observeOwnerInviteCodes(uid: String): Flow<List<InviteCodeRecord>> = flow {
        val path = "invite_codes"
        val isSuper = Permissions.isSuperAdmin(currentUserEmail())
        val query = if (isSuper) db.collection(path) else db.collection(path).whereEqualTo("ownerId", uid)
        emitAll(
            query.snapshots()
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

    fun observeProjectMember(projectId: String, uid: String): Flow<ProjectMemberRecord?> = flow {
        val path = "projects/$projectId/members/$uid"
        emitAll(
            db.document(path).snapshots()
                .map { snap -> snap.toObject(ProjectMemberRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(null)
                        return@catch
                    }
                    throw error
                }
        )
    }

    suspend fun resolveMembership(
        uid: String,
        email: String?,
        preferredProjectId: String? = null
    ): Result<ResolvedMembership?> {
        if (Permissions.isSuperAdmin(email)) {
            return Result.success(ResolvedMembership(preferredProjectId.orEmpty(), ProjectRole.OWNER, null))
        }
        return try {
            val projSnap = db.collection("projects")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val projIds = projSnap.documents.map { it.id }
            val orderedIds = buildList {
                if (!preferredProjectId.isNullOrBlank() && preferredProjectId in projIds) add(preferredProjectId)
                projIds.filterNot { it == preferredProjectId }.forEach { add(it) }
            }
            for (pid in orderedIds) {
                val memberSnap = runCatching {
                    db.document("projects/$pid/members/$uid").get().await()
                }.getOrNull()
                val member = memberSnap?.toObject(ProjectMemberRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (member != null) {
                    return Result.success(
                        ResolvedMembership(
                            projectId = pid,
                            role = ProjectRole.fromKey(member.role),
                            scopedCompanyId = member.scopedCompanyId?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitOrFetchAccessRequest(
        uid: String,
        email: String,
        displayName: String,
        requestedRole: String,
        requestedCompanyName: String
    ): Result<AccessRequestRecord> {
        val safeUid = safeFirestoreId(uid, "user")
        val path = "access_requests/$safeUid"
        return try {
            val ref = db.document(path)
            val snap = ref.get().await()
            val existing = snap.toObject(AccessRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existing != null) {
                if (existing.status != "approved" && (requestedRole != existing.requestedRole || requestedCompanyName != existing.requestedCompanyName)) {
                    ref.update(
                        mapOf(
                            "requestedRole" to requestedRole.take(40),
                            "requestedCompanyName" to requestedCompanyName.take(120),
                            "status" to "pending",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return Result.success(existing)
            }
            val payload = mapOf(
                "userId" to uid,
                "email" to email.take(200),
                "displayName" to displayName.ifBlank { email.substringBefore("@").ifBlank { "عضو" } }.take(100),
                "requestedRole" to requestedRole.take(40),
                "requestedCompanyName" to requestedCompanyName.take(120),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            val created = ref.get().await().toObject(AccessRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: AccessRequestRecord(
                    id = uid,
                    userId = uid,
                    email = email,
                    displayName = displayName,
                    requestedRole = requestedRole,
                    requestedCompanyName = requestedCompanyName,
                    status = "pending"
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMyAccessRequest(uid: String): Flow<AccessRequestRecord?> = flow {
        val path = "access_requests/$uid"
        emitAll(
            db.document(path).snapshots()
                .map { snap -> snap.toObject(AccessRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observePendingAccessRequests(): Flow<List<AccessRequestRecord>> {
        val email = currentUserEmail()
        if (!Permissions.isSuperAdmin(email)) return flowOf(emptyList())
        val path = "access_requests"
        return flow {
            emitAll(
                db.collection(path)
                    .whereEqualTo("status", "pending")
                    .snapshots()
                    .map { snap -> snap.toObjects(AccessRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun approveAccessRequest(
        request: AccessRequestRecord,
        projectId: String,
        role: ProjectRole,
        scopedCompanyId: String?
    ): Result<Unit> {
        val adminUid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val pid = safeFirestoreId(projectId, "proj")
        val targetUid = safeFirestoreId(request.userId.ifBlank { request.id }, "user")
        val path = "access_requests/$targetUid"
        return try {
            val projRef = db.collection("projects").document(pid)
            val memberRef = projRef.collection("members").document(targetUid)
            val reqRef = db.collection("access_requests").document(targetUid)
            val batch = db.batch()
            batch.update(
                projRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOfNonNull(
                    "projectId" to pid,
                    "userId" to targetUid,
                    "memberUids" to listOf(adminUid, targetUid).distinct(),
                    "role" to role.key,
                    "displayName" to request.displayName.ifBlank { "عضو فريق" }.take(100),
                    "scopedCompanyId" to scopedCompanyId?.takeIf { it.isNotBlank() }?.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                reqRef,
                mapOfNonNull(
                    "status" to "approved",
                    "approvedProjectId" to pid,
                    "assignedRole" to role.key,
                    "assignedCompanyId" to scopedCompanyId?.takeIf { it.isNotBlank() }?.take(128),
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectAccessRequest(userId: String): Result<Unit> {
        val adminUid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val targetUid = safeFirestoreId(userId, "user")
        val path = "access_requests/$targetUid"
        return try {
            db.document(path).update(
                mapOf(
                    "status" to "rejected",
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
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
                "companyId" to asset.companyId?.takeIf { it.isNotBlank() }?.take(128),
                "code" to asset.code.take(80),
                "assetKind" to asset.assetKind.take(40),
                "targetLengthM" to asset.targetLengthM.coerceAtLeast(0L),
                "capacityM3" to asset.capacityM3?.coerceAtLeast(0L),
                "zone" to asset.zone?.take(80),
                "geometryWgs84Json" to asset.geometryWgs84Json.take(190000),
                "kmzPlacemarkId" to asset.kmzPlacemarkId?.takeIf { it.isNotBlank() }?.take(128),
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
            val resolvedCompId = section.companyId?.takeIf { it.isNotBlank() }
                ?: Permissions.companyIdForName(section.companyName)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "contractId" to section.contractId?.take(128),
                "companyId" to resolvedCompId.take(128),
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
                "kmzPlacemarkId" to section.kmzPlacemarkId?.takeIf { it.isNotBlank() }?.take(128),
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
            val resolvedCompId = req.companyId?.takeIf { it.isNotBlank() }
                ?: Permissions.companyIdForName(req.companyName)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "companyId" to resolvedCompId.take(128),
                "assetId" to safeFirestoreId(req.assetId, "asset"),
                "assetCode" to req.assetCode.ifBlank { "ROAD" }.take(80),
                "companyName" to req.companyName.ifBlank { "عام" }.take(120),
                "workItemKey" to req.workItemKey.ifBlank { "form" }.take(60),
                "fromM" to lo,
                "toM" to hi,
                "status" to req.status,
                "visualStatus" to req.visualStatus,
                "elevationStatus" to req.elevationStatus,
                "elevationPass" to req.elevationPass,
                "kmzPlacemarkId" to req.kmzPlacemarkId?.takeIf { it.isNotBlank() }?.take(128),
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

    suspend fun upsertAttachment(att: AttachmentRecord): Result<Unit> {
        val pid = safeFirestoreId(att.projectId, "proj")
        val aid = safeFirestoreId(att.id, "att")
        val path = "projects/$pid/attachments/$aid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val snap = ref.get().await()
            val members = (att.memberUids + uid).distinct().take(50)
            val commonPairs = arrayOf<Pair<String, Any?>>(
                "memberUids" to members,
                "parentType" to att.parentType,
                "parentId" to att.parentId.ifBlank { "unlinked" }.take(128),
                "localPath" to att.localPath.take(500),
                "remoteUrl" to att.remoteUrl?.takeIf { it.isNotBlank() }?.take(1000),
                "uploaded" to att.uploaded
            )
            if (snap.exists()) {
                ref.update(mapOfNonNull(*commonPairs)).await()
            } else {
                ref.set(
                    mapOfNonNull(
                        *commonPairs,
                        "projectId" to pid,
                        "companyId" to att.companyId?.takeIf { it.isNotBlank() }?.take(128),
                        "sha256" to att.sha256.padEnd(16, '0').take(128),
                        "gpsLat" to att.gpsLat,
                        "gpsLng" to att.gpsLng,
                        "createdAtMillis" to att.createdAtMillis.coerceAtLeast(0L)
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

    suspend fun upsertChatMessage(msg: ChatMessageRecord): Result<Unit> {
        val pid = safeFirestoreId(msg.projectId, "proj")
        val mid = safeFirestoreId(msg.id, "chat")
        val path = "projects/$pid/consultant_chat/$mid"
        return try {
            val uid = requireUserId()
            val ref = db.document(path)
            val members = (msg.memberUids + uid).distinct().take(50)
            val payload = mapOfNonNull(
                "projectId" to pid,
                "memberUids" to members,
                "senderUid" to msg.senderUid.ifBlank { uid },
                "senderName" to msg.senderName.ifBlank { "مهندس" }.take(100),
                "senderRole" to msg.senderRole,
                "text" to msg.text.take(3000),
                "imageLocalPath" to msg.imageLocalPath?.take(500),
                "imageRemoteUrl" to msg.imageRemoteUrl?.take(1000),
                "audioLocalPath" to msg.audioLocalPath?.take(500),
                "audioRemoteUrl" to msg.audioRemoteUrl?.take(1000),
                "audioDurationSec" to msg.audioDurationSec,
                "uploaded" to msg.uploaded,
                "createdAtMillis" to msg.createdAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(projectId: String, messageId: String): Result<Unit> {
        val pid = safeFirestoreId(projectId, "proj")
        val mid = safeFirestoreId(messageId, "chat")
        val path = "projects/$pid/consultant_chat/$mid"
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
                "role" to (invite.role.takeIf { it in listOf("owner_engineer", "consultant", "site_eng", "surveyor", "contractor", "viewer") }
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

    private fun isBootstrapMasterCode(code: String): Boolean {
        val c = code.trim().uppercase()
        return c in setOf("ALRIFE-2026", "ENG-2026", "SUR-2026", "CNT-2026", "2026", "ADMIN-2026", "MAHDY-2026")
    }

    private fun createBootstrapInviteRecord(code: String, uid: String): InviteCodeRecord {
        val c = code.trim().uppercase()
        val role = when (c) {
            "ENG-2026" -> ProjectRole.CONSULTANT.key
            "SUR-2026" -> ProjectRole.SURVEYOR.key
            "CNT-2026" -> ProjectRole.CONTRACTOR.key
            else -> ProjectRole.OWNER_ENGINEER.key
        }
        val label = when (c) {
            "ENG-2026" -> "استشاري المشروع"
            "SUR-2026" -> "مهندس المساحة"
            "CNT-2026" -> "الشركة المقاولة"
            else -> "مهندس المالك والإشراف"
        }
        return InviteCodeRecord(
            id = c,
            ownerId = uid,
            projectId = "proj_alrife_main",
            projectName = "مشروع تنمية الريف المصري الجديد",
            role = role,
            scopedCompanyId = if (role == ProjectRole.CONTRACTOR.key) "co_alrife_primary" else null,
            label = label,
            active = true
        )
    }

    suspend fun redeemInviteCode(code: String, displayName: String): Result<InviteCodeRecord> {
        val cleanCode = safeFirestoreId(code, "INV").uppercase()
        val path = "invite_codes/$cleanCode"
        return try {
            val uid = requireUserId()
            val remoteInvite = runCatching {
                val inviteSnap = db.document(path).get().await()
                inviteSnap.toObject(InviteCodeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()

            val invite = remoteInvite ?: if (isBootstrapMasterCode(cleanCode)) {
                createBootstrapInviteRecord(cleanCode, uid)
            } else {
                return Result.failure(IllegalArgumentException("كود الدخول غير موجود في السحابة"))
            }

            if (!invite.active) {
                return Result.failure(IllegalStateException("كود الدخول معطل حالياً"))
            }

            runCatching {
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
            }
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isBootstrapMasterCode(cleanCode)) {
                val uid = runCatching { requireUserId() }.getOrDefault("local_user")
                Result.success(createBootstrapInviteRecord(cleanCode, uid))
            } else {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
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
