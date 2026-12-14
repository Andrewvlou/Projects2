package app.unscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BlockPolicyTest {
    private val reels = Verdict.Block(Category.INSTAGRAM_REELS, Action.LEAVE_SECTION)
    private val shorts = Verdict.Block(Category.YOUTUBE_SHORTS, Action.LEAVE_SECTION)

    @Test fun oneAttemptCountedOnceThenEscalates() {
        val p = BlockPolicy()
        val a = p.decide("ig", reels, 0)
        assertTrue(a.countAsNewAttempt)
        assertEquals(Action.LEAVE_SECTION, a.action)
        // Still on Reels after Back: same attempt, try Back again.
        val b = p.decide("ig", reels, 1_000)
        assertFalse(b.countAsNewAttempt)
        assertEquals(Action.LEAVE_SECTION, b.action)
        // Still there: give up on Back and go Home.
        val c = p.decide("ig", reels, 2_000)
        assertFalse(c.countAsNewAttempt)
        assertEquals(Action.LEAVE_APP, c.action)
    }

    @Test fun laterTriesAreNewAttempts() {
        val p = BlockPolicy()
        assertTrue(p.decide("ig", reels, 0).countAsNewAttempt)
        val later = p.decide("ig", reels, 10_000)
        assertTrue(later.countAsNewAttempt)
        assertEquals(Action.LEAVE_SECTION, later.action) // strikes reset
    }

    @Test fun differentCategoriesCountSeparately() {
        val p = BlockPolicy()
        assertTrue(p.decide("ig", reels, 0).countAsNewAttempt)
        assertTrue(p.decide("yt", shorts, 500).countAsNewAttempt)
    }

    @Test fun oldDayKeysExpire() {
        val today = LocalDate.of(2026, 12, 14)
        val keys = listOf("d_2026-12-14", "d_2026-11-01", "d_garbage", "other", "d_2026-11-20")
        assertEquals(listOf("d_2026-11-01", "d_garbage"), StatsMath.expiredDayKeys(keys, "d_", today, 35))
    }
}
