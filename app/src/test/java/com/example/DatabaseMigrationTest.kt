package com.example

import com.example.data.local.AppDatabaseMigrations
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseMigrationTest {

    @Test
    fun schemaV1Exported_andSampleRowsSurviveMigrationChain() {
        val schemaDir = listOf(
            File("schemas/com.example.data.local.AppDatabase"),
            File("app/schemas/com.example.data.local.AppDatabase")
        ).firstOrNull { it.exists() }
            ?: error("Exported Room schema directory not found")

        val v1File = File(schemaDir, "1.json")
        assertTrue("1.json must be exported by Room", v1File.exists())
        val currentSchemaFile = File(schemaDir, "${AppDatabaseMigrations.CURRENT_VERSION}.json")
        assertTrue("${AppDatabaseMigrations.CURRENT_VERSION}.json must be exported by Room", currentSchemaFile.exists())

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val adapter = moshi.adapter<Map<String, Any>>(mapType)
        val v1Root = adapter.fromJson(v1File.readText()) ?: error("Invalid 1.json")

        @Suppress("UNCHECKED_CAST")
        val dbObj = v1Root["database"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val v1Entities = dbObj["entities"] as List<Map<String, Any>>

        val tableNames = mutableSetOf<String>()
        val createSqls = mutableListOf<String>()
        for (e in v1Entities) {
            val name = e["tableName"] as String
            val createSql = e["createSql"] as String
            tableNames.add(name)
            createSqls.add(createSql.replace("\${TABLE_NAME}", name))
        }
        assertTrue(tableNames.containsAll(listOf("projects", "assets", "work_sections", "inspection_requests", "sync_queue")))
        assertTrue(AppDatabaseMigrations.sqlStepsFor(1, AppDatabaseMigrations.CURRENT_VERSION).isNotEmpty())

        // Verify via sqlite3 CLI if present in host/CI environment
        val sqliteBin = listOf("/opt/android/sdk/platform-tools/sqlite3", "sqlite3")
            .firstOrNull { path ->
                runCatching {
                    ProcessBuilder(path, "-version").start().waitFor() == 0
                }.getOrDefault(false)
            } ?: return

        val tmpDb = File.createTempFile("room_mig_test_", ".sqlite")
        try {
            val seedSql = buildString {
                createSqls.forEach { appendLine("$it;") }
                appendLine(
                    "INSERT INTO projects(id,ownerId,memberUidsJson,name,assetKind,crsEpsg,clientName,consultantName,engineerCredit,contactPhone,workItemsJson,defaultWeightsJson,modulesJson,totalTargetLengthM,createdAtMillis,updatedAtMillis) " +
                        "VALUES('p1','u1','u1','مشروع اختبار','road','EPSG:32636','شركة تنمية الريف المصري الجديد','OFFICE OF PROF. DR. HASSAN MAHDY','ENG. AMR HUSSEIN EISSA','01032258579','[]','{}','{}',1000,1000,1000);"
                )
                appendLine(
                    "INSERT INTO assets(id,projectId,memberUidsJson,contractId,code,assetKind,targetLengthM,capacityM3,zone,geometryWgs84Json,updatedAtMillis) " +
                        "VALUES('a1','p1','u1',NULL,'SR10','road',1000,NULL,NULL,'[]',1000);"
                )
                appendLine(
                    "INSERT INTO work_sections(id,projectId,memberUidsJson,contractId,assetId,assetCode,companyName,workItemKey,fromM,toM,volumeOrCount,status,workDate,dedupHash,confidence,note,updatedBy,updatedAtMillis) " +
                        "VALUES('s1','p1','u1',NULL,'a1','SR10','الخليج','form',0,500,NULL,'done','2026-11-01','hash123456','high',NULL,'u1',1000);"
                )
                appendLine(
                    "INSERT INTO inspection_requests(id,projectId,memberUidsJson,assetId,assetCode,companyName,workItemKey,fromM,toM,status,checklistJson,notes,gpsLat,gpsLng,photoSummary,requestedBy,reviewedBy,updatedAtMillis) " +
                        "VALUES('r1','p1','u1','a1','SR10','الخليج','form',0,500,'pending',NULL,NULL,NULL,NULL,NULL,'u1',NULL,1000);"
                )
                appendLine(
                    "INSERT INTO sync_queue(opKey,projectId,entityType,entityId,action,payloadJson,fieldTimestampsJson,retryCount,createdAtMillis,lastAttemptMillis,lastError) " +
                        "VALUES('section:s1','p1','section','s1','upsert','{}','{}',0,1000,0,NULL);"
                )
            }
            val sqlScript = buildString {
                append(seedSql)
                AppDatabaseMigrations.sqlStepsFor(1, AppDatabaseMigrations.CURRENT_VERSION).forEach {
                    appendLine("$it;")
                }
                appendLine("SELECT id || '|' || name FROM projects WHERE id='p1';")
                appendLine("SELECT id || '|' || code || '|' || COALESCE(companyId,'NULL') || '|' || COALESCE(kmzPlacemarkId,'NULL') FROM assets WHERE id='a1';")
                appendLine("SELECT id || '|' || assetCode || '|' || fromM || '-' || toM || '|' || COALESCE(companyId,'NULL') || '|' || COALESCE(kmzPlacemarkId,'NULL') FROM work_sections WHERE id='s1';")
                appendLine("SELECT id || '|' || assetCode || '|' || COALESCE(companyId,'NULL') || '|' || visualStatus || '|' || elevationStatus FROM inspection_requests WHERE id='r1';")
                appendLine("SELECT opKey || '|' || entityType || '|' || status FROM sync_queue WHERE opKey='section:s1';")
                appendLine("INSERT INTO map_overlays(id,projectId,placemarkId,name,geometryType,outerRingJson,holesJson,strokeColorArgb,fillColorArgb,strokeWidthPx,groundImagePath,north,south,east,west,description,updatedAtMillis) VALUES('ov1','p1','pm1','قطاع خريطة','polygon','[]','[]',-16776961,1140850943,4.0,NULL,NULL,NULL,NULL,NULL,NULL,1000);")
                appendLine("SELECT id || '|' || geometryType FROM map_overlays WHERE id='ov1';")
                appendLine("INSERT INTO attachments(id,projectId,memberUidsJson,companyId,parentType,parentId,localPath,remoteUrl,sha256,gpsLat,gpsLng,uploaded,createdAtMillis) VALUES('att1','p1','u1','co1','request','r1','/tmp/a.jpg',NULL,'deadbeef',30.1,31.2,0,1000);")
                appendLine("SELECT id || '|' || sha256 || '|' || uploaded FROM attachments WHERE id='att1';")
            }

            val proc = ProcessBuilder(sqliteBin, tmpDb.absolutePath)
                .redirectErrorStream(true)
                .start()
            proc.outputStream.bufferedWriter().use { it.write(sqlScript) }
            val out = proc.inputStream.bufferedReader().readText()
            val exit = proc.waitFor()
            assertEquals("SQLite migration execution failed: $out", 0, exit)
            assertTrue("Project row lost during migration: $out", out.contains("p1|مشروع اختبار"))
            assertTrue("Asset row lost or missing kmzPlacemarkId during v1->v5: $out", out.contains("a1|SR10|NULL|NULL"))
            assertTrue("WorkSection row lost or missing kmzPlacemarkId during v1->v5: $out", out.contains("s1|SR10|0-500|NULL|NULL"))
            assertTrue("InspectionRequest row lost or missing dual-stage cols during v1->v5: $out", out.contains("r1|SR10|NULL|pending|pending"))
            assertTrue("SyncQueue row lost or missing status='PENDING' after v1->v3 migration: $out", out.contains("section:s1|section|PENDING"))
            assertTrue("map_overlays table missing after v1->v4 migration: $out", out.contains("ov1|polygon"))
            assertTrue("attachments table missing after v1->v5 migration: $out", out.contains("att1|deadbeef|0"))
        } finally {
            tmpDb.delete()
        }
    }
}
