package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit SQLite schema migrations for [AppDatabase].
 * Never use fallbackToDestructiveMigration; un-synced SyncQueue operations and
 * local project caches must survive every schema upgrade intact.
 */
object AppDatabaseMigrations {

    const val CURRENT_VERSION = 6

    val MIGRATION_1_2_SQL = listOf(
        "ALTER TABLE assets ADD COLUMN companyId TEXT",
        "ALTER TABLE work_sections ADD COLUMN companyId TEXT",
        "ALTER TABLE inspection_requests ADD COLUMN companyId TEXT"
    )

    val MIGRATION_2_3_SQL = listOf(
        "ALTER TABLE sync_queue ADD COLUMN status TEXT NOT NULL DEFAULT 'PENDING'"
    )

    val MIGRATION_3_4_SQL = listOf(
        """
        CREATE TABLE IF NOT EXISTS `map_overlays` (
            `id` TEXT NOT NULL,
            `projectId` TEXT NOT NULL,
            `placemarkId` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `geometryType` TEXT NOT NULL,
            `outerRingJson` TEXT NOT NULL,
            `holesJson` TEXT NOT NULL,
            `strokeColorArgb` INTEGER NOT NULL,
            `fillColorArgb` INTEGER NOT NULL,
            `strokeWidthPx` REAL NOT NULL,
            `groundImagePath` TEXT,
            `north` REAL,
            `south` REAL,
            `east` REAL,
            `west` REAL,
            `description` TEXT,
            `updatedAtMillis` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )

    val MIGRATION_4_5_SQL = listOf(
        "ALTER TABLE assets ADD COLUMN kmzPlacemarkId TEXT",
        "ALTER TABLE work_sections ADD COLUMN kmzPlacemarkId TEXT",
        "ALTER TABLE inspection_requests ADD COLUMN visualStatus TEXT NOT NULL DEFAULT 'pending'",
        "ALTER TABLE inspection_requests ADD COLUMN elevationStatus TEXT NOT NULL DEFAULT 'pending'",
        "ALTER TABLE inspection_requests ADD COLUMN elevationPass INTEGER",
        "ALTER TABLE inspection_requests ADD COLUMN kmzPlacemarkId TEXT",
        """
        CREATE TABLE IF NOT EXISTS `attachments` (
            `id` TEXT NOT NULL,
            `projectId` TEXT NOT NULL,
            `memberUidsJson` TEXT NOT NULL,
            `companyId` TEXT,
            `parentType` TEXT NOT NULL,
            `parentId` TEXT NOT NULL,
            `localPath` TEXT NOT NULL,
            `remoteUrl` TEXT,
            `sha256` TEXT NOT NULL,
            `gpsLat` REAL,
            `gpsLng` REAL,
            `uploaded` INTEGER NOT NULL,
            `createdAtMillis` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )

    val MIGRATION_5_6_SQL = listOf(
        """
        CREATE TABLE IF NOT EXISTS `chat_messages` (
            `id` TEXT NOT NULL,
            `projectId` TEXT NOT NULL,
            `memberUidsJson` TEXT NOT NULL,
            `senderUid` TEXT NOT NULL,
            `senderName` TEXT NOT NULL,
            `senderRole` TEXT NOT NULL,
            `text` TEXT NOT NULL,
            `imageLocalPath` TEXT,
            `imageRemoteUrl` TEXT,
            `audioLocalPath` TEXT,
            `audioRemoteUrl` TEXT,
            `audioDurationSec` INTEGER NOT NULL,
            `uploaded` INTEGER NOT NULL,
            `createdAtMillis` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            execAll(db, MIGRATION_1_2_SQL)
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            execAll(db, MIGRATION_2_3_SQL)
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            execAll(db, MIGRATION_3_4_SQL)
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            execAll(db, MIGRATION_4_5_SQL)
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            execAll(db, MIGRATION_5_6_SQL)
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6
    )

    /**
     * Ordered SQL statements matching [ALL_MIGRATIONS] for offline JVM SQLite verification.
     */
    fun sqlStepsFor(fromVersion: Int, toVersion: Int): List<String> = buildList {
        if (fromVersion < 2 && toVersion >= 2) addAll(MIGRATION_1_2_SQL)
        if (fromVersion < 3 && toVersion >= 3) addAll(MIGRATION_2_3_SQL)
        if (fromVersion < 4 && toVersion >= 4) addAll(MIGRATION_3_4_SQL)
        if (fromVersion < 5 && toVersion >= 5) addAll(MIGRATION_4_5_SQL)
        if (fromVersion < 6 && toVersion >= 6) addAll(MIGRATION_5_6_SQL)
    }

    internal fun execAll(db: SupportSQLiteDatabase, statements: List<String>) {
        statements.forEach { sql -> db.execSQL(sql) }
    }
}
