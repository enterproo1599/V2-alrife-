package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CompanyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CompanyEntity)

    @Query("DELETE FROM companies WHERE projectId = :projectId")
    suspend fun deleteByProject(projectId: String)
}

@Dao
interface AssetDao {
    @Query("SELECT * FROM assets WHERE projectId = :projectId ORDER BY code ASC")
    fun observeByProject(projectId: String): Flow<List<AssetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AssetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AssetEntity)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface WorkSectionDao {
    @Query("SELECT * FROM work_sections WHERE projectId = :projectId ORDER BY workDate DESC, assetCode ASC, fromM ASC")
    fun observeByProject(projectId: String): Flow<List<WorkSectionEntity>>

    @Query("SELECT * FROM work_sections WHERE projectId = :projectId AND dedupHash = :hash LIMIT 1")
    suspend fun findByHash(projectId: String, hash: String): WorkSectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WorkSectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WorkSectionEntity)

    @Query("DELETE FROM work_sections WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface InspectionRequestDao {
    @Query("SELECT * FROM inspection_requests WHERE projectId = :projectId ORDER BY updatedAtMillis DESC")
    fun observeByProject(projectId: String): Flow<List<InspectionRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<InspectionRequestEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: InspectionRequestEntity)

    @Query("DELETE FROM inspection_requests WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SurveyPointDao {
    @Query("SELECT * FROM survey_points WHERE projectId = :projectId ORDER BY pointNo ASC")
    fun observeByProject(projectId: String): Flow<List<SurveyPointEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SurveyPointEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SurveyPointEntity)

    @Query("DELETE FROM survey_points WHERE id = :id")
    suspend fun deleteById(id: String)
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
    @Query("SELECT COUNT(*) FROM sync_queue")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_queue ORDER BY createdAtMillis ASC")
    suspend fun getAllPending(): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE opKey = :opKey")
    suspend fun remove(opKey: String)

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()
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
        SyncQueueEntity::class
    ],
    version = 1,
    exportSchema = false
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

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "site_progress_platform.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
