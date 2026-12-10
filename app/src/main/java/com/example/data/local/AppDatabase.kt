package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CompanyDao {
    @Query("SELECT * FROM companies WHERE projectId = :projectId ORDER BY canonicalName ASC")
    fun observeByProject(projectId: String): Flow<List<CompanyEntity>>

    @Query("SELECT id FROM companies WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CompanyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CompanyEntity)

    @Query("DELETE FROM companies WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Query("DELETE FROM companies WHERE projectId = :projectId")
    suspend fun deleteByProject(projectId: String)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<CompanyEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface AssetDao {
    @Query("SELECT * FROM assets WHERE projectId = :projectId ORDER BY code ASC")
    fun observeByProject(projectId: String): Flow<List<AssetEntity>>

    @Query("SELECT id FROM assets WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AssetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AssetEntity)

    @Query("DELETE FROM assets WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<AssetEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface WorkSectionDao {
    @Query("SELECT * FROM work_sections WHERE projectId = :projectId ORDER BY workDate DESC, assetCode ASC, fromM ASC")
    fun observeByProject(projectId: String): Flow<List<WorkSectionEntity>>

    @Query("SELECT id FROM work_sections WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Query("SELECT * FROM work_sections WHERE projectId = :projectId AND dedupHash = :hash LIMIT 1")
    suspend fun findByHash(projectId: String, hash: String): WorkSectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WorkSectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WorkSectionEntity)

    @Query("DELETE FROM work_sections WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Query("DELETE FROM work_sections WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<WorkSectionEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface InspectionRequestDao {
    @Query("SELECT * FROM inspection_requests WHERE projectId = :projectId ORDER BY updatedAtMillis DESC")
    fun observeByProject(projectId: String): Flow<List<InspectionRequestEntity>>

    @Query("SELECT id FROM inspection_requests WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<InspectionRequestEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: InspectionRequestEntity)

    @Query("DELETE FROM inspection_requests WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Query("DELETE FROM inspection_requests WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<InspectionRequestEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface SurveyPointDao {
    @Query("SELECT * FROM survey_points WHERE projectId = :projectId ORDER BY pointNo ASC")
    fun observeByProject(projectId: String): Flow<List<SurveyPointEntity>>

    @Query("SELECT id FROM survey_points WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SurveyPointEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SurveyPointEntity)

    @Query("DELETE FROM survey_points WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Query("DELETE FROM survey_points WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<SurveyPointEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface InviteCodeDao {
    @Query("SELECT * FROM invite_codes ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<InviteCodeEntity>>

    @Query("SELECT * FROM invite_codes WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): InviteCodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<InviteCodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: InviteCodeEntity)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE projectId = :projectId ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeByProject(projectId: String): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AuditLogEntity)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'BLOCKED'")
    fun observeBlockedCount(): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE status = 'PENDING' ORDER BY createdAtMillis ASC")
    suspend fun getAllPending(): List<SyncQueueEntity>

    @Query("SELECT opKey FROM sync_queue WHERE projectId = :projectId")
    suspend fun getActiveOpKeysForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity)

    @Query("UPDATE sync_queue SET status = 'PENDING', retryCount = 0, lastError = NULL WHERE status = 'BLOCKED'")
    suspend fun retryAllBlocked()

    @Query("DELETE FROM sync_queue WHERE opKey = :opKey")
    suspend fun remove(opKey: String)

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()
}

@Dao
interface MapOverlayDao {
    @Query("SELECT * FROM map_overlays WHERE projectId = :projectId ORDER BY updatedAtMillis DESC")
    fun observeByProject(projectId: String): Flow<List<MapOverlayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MapOverlayEntity>)

    @Query("DELETE FROM map_overlays WHERE projectId = :projectId")
    suspend fun deleteByProject(projectId: String)
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE projectId = :projectId ORDER BY createdAtMillis DESC")
    fun observeByProject(projectId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE projectId = :projectId AND parentType = :parentType AND parentId = :parentId ORDER BY createdAtMillis DESC")
    suspend fun getForParent(projectId: String, parentType: String, parentId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE projectId = :projectId AND uploaded = 0")
    suspend fun getPendingUploads(projectId: String): List<AttachmentEntity>

    @Query("SELECT id FROM attachments WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AttachmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<AttachmentEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) {
            val localById = getIdsForProject(projectId).toSet()
            val merged = remote.map { item ->
                if (item.id in localById) {
                    val existingLocal = getForParent(projectId, item.parentType, item.parentId)
                        .firstOrNull { it.id == item.id }
                    if (existingLocal != null && existingLocal.localPath.isNotBlank() && item.localPath.isBlank()) {
                        item.copy(localPath = existingLocal.localPath)
                    } else item
                } else item
            }
            upsertAll(merged)
        }
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE projectId = :projectId ORDER BY createdAtMillis ASC")
    fun observeByProject(projectId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT id FROM chat_messages WHERE projectId = :projectId")
    suspend fun getIdsForProject(projectId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE projectId = :projectId AND id IN (:ids)")
    suspend fun deleteByIds(projectId: String, ids: List<String>)

    @Transaction
    suspend fun reconcileProject(projectId: String, remote: List<ChatMessageEntity>, protectedIds: Set<String>) {
        if (remote.isNotEmpty()) upsertAll(remote)
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val toDelete = getIdsForProject(projectId).filter { it !in remoteIds && it !in protectedIds }
        toDelete.chunked(400).forEach { chunk -> deleteByIds(projectId, chunk) }
    }
}

@Database(
    entities = [
        ProjectEntity::class,
        CompanyEntity::class,
        AssetEntity::class,
        WorkSectionEntity::class,
        InspectionRequestEntity::class,
        SurveyPointEntity::class,
        InviteCodeEntity::class,
        AuditLogEntity::class,
        SyncQueueEntity::class,
        MapOverlayEntity::class,
        AttachmentEntity::class,
        ChatMessageEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun companyDao(): CompanyDao
    abstract fun assetDao(): AssetDao
    abstract fun sectionDao(): WorkSectionDao
    abstract fun requestDao(): InspectionRequestDao
    abstract fun surveyPointDao(): SurveyPointDao
    abstract fun inviteCodeDao(): InviteCodeDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun mapOverlayDao(): MapOverlayDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "site_progress_platform.db"
                ).addMigrations(*AppDatabaseMigrations.ALL_MIGRATIONS).build().also { INSTANCE = it }
            }
        }
    }
}
