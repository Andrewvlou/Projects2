package app.tideline

import org.junit.Assert.assertEquals
import org.junit.Test

class StrictLockTest {
    private val hour = 3_600_000L

    @Test fun countsDownOnMonotonicClockSoChangingTheClockDoesNotHelp() {
        val lock = StrictLock.start(hour, nowWallMs = 1_000_000, nowElapsedMs = 5_000, bootCount = 7)
        // User moves the wall clock a day forward: still locked.
        assertEquals(hour - 60_000, lock.remainingMs(1_000_000 + 24 * hour, 5_000 + 60_000, 7))
        assertEquals(0L, lock.remainingMs(1_000_000, 5_000 + hour + 1, 7))
    }

    @Test fun afterRebootFallsBackToWallClock() {
        val lock = StrictLock.start(hour, 1_000_000, 5_000, 7)
        assertEquals(hour - 1_000, lock.remainingMs(1_000_000 + 1_000, 10, 8))
    }

    @Test fun noneIsInactive() {
        assertEquals(0L, StrictLock.NONE.remainingMs(1, 1, 1))
    }

    @Test fun extendingNeverShortens() {
        val four = StrictLock.start(4 * hour, 0, 0, 1)
        val tryOne = StrictLock.extend(four, hour, 0, 0, 1)
        assertEquals(4 * hour, tryOne.remainingMs(0, 0, 1))
        val day = StrictLock.extend(four, 24 * hour, 0, 0, 1)
        assertEquals(24 * hour, day.remainingMs(0, 0, 1))
    }
}
