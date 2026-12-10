package com.example.domain.security

/**
 * Enforces 5-attempt / 60-second lockout on invite code redemption attempts.
 */
class InviteCodeAttemptLimiter(
    private val maxAttempts: Int = 5,
    private val lockoutDurationMs: Long = 60_000L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var failedAttempts: Int = 0
    private var lockedUntilMs: Long = 0L

    fun isLockedOut(): Boolean = remainingLockoutSeconds() > 0

    fun remainingLockoutSeconds(): Int {
        val now = clock()
        if (lockedUntilMs <= now) {
            if (lockedUntilMs != 0L) {
                lockedUntilMs = 0L
                failedAttempts = 0
            }
            return 0
        }
        return ((lockedUntilMs - now + 999L) / 1000L).toInt()
    }

    fun recordFailure(): Int {
        val now = clock()
        if (lockedUntilMs > now) return remainingLockoutSeconds()
        failedAttempts += 1
        if (failedAttempts >= maxAttempts) {
            lockedUntilMs = now + lockoutDurationMs
        }
        return remainingLockoutSeconds()
    }

    fun recordSuccess() {
        failedAttempts = 0
        lockedUntilMs = 0L
    }

    fun currentFailedAttempts(): Int = failedAttempts
}
