package app.tideline

/**
 * Strict mode: protection is locked on until a deadline.
 *
 * Changing the phone's clock must not end it early, so the deadline is tracked on the
 * monotonic "time since boot" clock while the phone stays on, and only falls back to the
 * wall clock after a reboot (when the monotonic clock restarts).
 */
data class StrictLock(
    val endWallMs: Long,
    val endElapsedMs: Long,
    val bootCount: Int,
) {
    fun remainingMs(nowWallMs: Long, nowElapsedMs: Long, currentBootCount: Int): Long {
        if (endWallMs <= 0L) return 0L
        val left = if (bootCount >= 0 && currentBootCount == bootCount) {
            endElapsedMs - nowElapsedMs
        } else {
            endWallMs - nowWallMs
        }
        return left.coerceAtLeast(0L)
    }

    companion object {
        val NONE = StrictLock(0L, 0L, -1)

        fun start(durationMs: Long, nowWallMs: Long, nowElapsedMs: Long, bootCount: Int) =
            StrictLock(nowWallMs + durationMs, nowElapsedMs + durationMs, bootCount)

        /** A new lock may only extend an existing one, never shorten it. */
        fun extend(
            current: StrictLock,
            durationMs: Long,
            nowWallMs: Long,
            nowElapsedMs: Long,
            bootCount: Int,
        ): StrictLock {
            val left = current.remainingMs(nowWallMs, nowElapsedMs, bootCount)
            return start(maxOf(left, durationMs), nowWallMs, nowElapsedMs, bootCount)
        }
    }
}
