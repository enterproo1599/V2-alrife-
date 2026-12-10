package com.example

import com.example.data.local.SyncQueueEntity
import com.example.data.sync.SyncPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncCoordinatorTest {

    private fun sampleOp(
        opKey: String = "section:s1",
        retryCount: Int = 0,
        lastAttemptMillis: Long = 0L,
        status: String = "PENDING"
    ) = SyncQueueEntity(
        opKey = opKey,
        projectId = "p1",
        entityType = "section",
        entityId = "s1",
        action = "upsert",
        payloadJson = "{}",
        fieldTimestampsJson = "{}",
        retryCount = retryCount,
        createdAtMillis = 1000L,
        lastAttemptMillis = lastAttemptMillis,
        lastError = null,
        status = status
    )

    @Test
    fun exponentialBackoff_scalesAndCapsAtFiveMinutes() {
        assertEquals(1_000L, SyncPolicy.backoffDelayMs(0))
        assertEquals(1_000L, SyncPolicy.backoffDelayMs(1))
        assertEquals(2_000L, SyncPolicy.backoffDelayMs(2))
        assertEquals(4_000L, SyncPolicy.backoffDelayMs(3))
        assertEquals(8_000L, SyncPolicy.backoffDelayMs(4))
        assertEquals(256_000L, SyncPolicy.backoffDelayMs(9))
        assertEquals(300_000L, SyncPolicy.backoffDelayMs(10))
        assertEquals(300_000L, SyncPolicy.backoffDelayMs(25))
    }

    @Test
    fun retryReadiness_respectsStatusAndBackoffWindow() {
        val fresh = sampleOp(retryCount = 0, lastAttemptMillis = 0L, status = "PENDING")
        assertTrue(SyncPolicy.isReadyToRetry(fresh, 5_000L))

        val blocked = sampleOp(retryCount = 0, lastAttemptMillis = 0L, status = "BLOCKED")
        assertFalse(SyncPolicy.isReadyToRetry(blocked, 5_000L))

        val retryingTooSoon = sampleOp(retryCount = 2, lastAttemptMillis = 10_000L, status = "PENDING")
        assertFalse(SyncPolicy.isReadyToRetry(retryingTooSoon, 11_500L))
        assertTrue(SyncPolicy.isReadyToRetry(retryingTooSoon, 12_000L))
    }

    @Test
    fun nextRetryWaitMs_computesMinimumPositiveDelayAcrossPendingOps() {
        val ops = listOf(
            sampleOp("section:s1", retryCount = 3, lastAttemptMillis = 10_000L, status = "PENDING"), // needs +4000 => 14000
            sampleOp("section:s2", retryCount = 1, lastAttemptMillis = 12_500L, status = "PENDING"), // needs +1000 => 13500
            sampleOp("section:s3", retryCount = 1, lastAttemptMillis = 12_500L, status = "BLOCKED")  // ignored
        )
        assertEquals(500L, SyncPolicy.nextRetryWaitMs(ops, 13_000L))
        assertNull(SyncPolicy.nextRetryWaitMs(ops, 15_000L))
    }

    @Test
    fun permissionDeniedDetection_handlesCauseChainAndMessages() {
        val directPermDenied = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        val wrappedPermDenied = RuntimeException("Sync failed", IllegalStateException("Missing or insufficient permissions"))
        val unavailable = RuntimeException("UNAVAILABLE: Network offline")

        assertTrue(SyncPolicy.isPermissionDeniedError(directPermDenied))
        assertTrue(SyncPolicy.isPermissionDeniedError(wrappedPermDenied))
        assertTrue(SyncPolicy.isPermissionDeniedError(IllegalStateException("permission_denied: contractor scope")))
        assertFalse(SyncPolicy.isPermissionDeniedError(unavailable))
        assertFalse(SyncPolicy.isPermissionDeniedError(null))
    }

    @Test
    fun protectedIdsFor_extractsOnlyMatchingEntityPrefix() {
        val keys = listOf("section:s1", "section:s2", "asset:a1", "request:r9")
        assertEquals(setOf("s1", "s2"), SyncPolicy.protectedIdsFor(keys, "section"))
        assertEquals(setOf("a1"), SyncPolicy.protectedIdsFor(keys, "asset"))
        assertTrue(SyncPolicy.protectedIdsFor(keys, "company").isEmpty())
    }
}
