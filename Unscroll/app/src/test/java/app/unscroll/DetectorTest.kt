package app.unscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorTest {

    private class FakeProbe(
        val visible: Set<String> = emptySet(),
        val selected: Set<String> = emptySet(),
        val urls: Map<String, String> = emptyMap(),
        val typing: Boolean = false,
    ) : ScreenProbe {
        val asked = mutableListOf<String>()
        override fun isVisible(fullId: String) = fullId.also { asked += it } in visible
        override fun isSelected(fullId: String) = fullId.also { asked += it } in selected
        override fun addressBarUrl(fullIds: List<String>): String? {
            asked += fullIds
            if (typing) return null
            return fullIds.firstNotNullOfOrNull { urls[it] }
        }
    }

    private fun cfg(
        mode: Mode = Mode.SHORT_FORM,
        enabled: Boolean = true,
        apps: Set<String> = emptySet(),
        sites: Set<String> = Rules.defaultBlockedSites,
        browsers: Boolean = true,
    ) = BlockerConfig(enabled, mode, apps, sites, browsers)

    @Test fun instagramReelsViewerIsBlockedButFeedIsNot() {
        val reels = FakeProbe(visible = setOf("com.instagram.android:id/clips_viewer_view_pager"))
        val v = Detector.evaluate("com.instagram.android", cfg(), reels)
        assertTrue(v is Verdict.Block)
        v as Verdict.Block
        assertEquals(Category.INSTAGRAM_REELS, v.category)
        assertEquals(Action.LEAVE_SECTION, v.action) // stays inside Instagram
        assertEquals(listOf("com.instagram.android:id/feed_tab"), v.escapeFullIds)

        val feed = FakeProbe(visible = setOf("com.instagram.android:id/feed_tab", "com.instagram.android:id/row_feed_photo"))
        assertEquals(Verdict.Allow, Detector.evaluate("com.instagram.android", cfg(), feed))
    }

    @Test fun instagramReelsTabSelected() {
        val tab = FakeProbe(selected = setOf("com.instagram.android:id/clips_tab"))
        val v = Detector.evaluate("com.instagram.android", cfg(), tab) as Verdict.Block
        assertEquals(Category.INSTAGRAM_REELS, v.category)
    }

    @Test fun youtubeShortsPlayerBlockedEvenInRevanced() {
        val probe = FakeProbe(visible = setOf("com.google.android.youtube:id/reel_recycler"))
        val v = Detector.evaluate("app.revanced.android.youtube", cfg(), probe) as Verdict.Block
        assertEquals(Category.YOUTUBE_SHORTS, v.category)
        assertEquals(Action.LEAVE_SECTION, v.action)
        assertEquals(Verdict.Allow, Detector.evaluate("com.google.android.youtube", cfg(), FakeProbe()))
    }

    @Test fun tiktokIsLeftEntirely() {
        val v = Detector.evaluate("com.zhiliaoapp.musically", cfg(), FakeProbe()) as Verdict.Block
        assertEquals(Action.LEAVE_APP, v.action)
        assertEquals(Category.TIKTOK, v.category)
    }

    @Test fun appBlockerOnlyInMode2And3() {
        val apps = setOf("com.reddit.frontpage")
        assertEquals(Verdict.Allow, Detector.evaluate("com.reddit.frontpage", cfg(Mode.SHORT_FORM, apps = apps), FakeProbe()))
        val v = Detector.evaluate("com.reddit.frontpage", cfg(Mode.APPS, apps = apps), FakeProbe()) as Verdict.Block
        assertEquals(Category.BLOCKED_APP, v.category)
        assertEquals(Action.LEAVE_APP, v.action)
    }

    @Test fun settingsCanNeverBeBlocked() {
        val c = cfg(Mode.APPS_AND_SITES, apps = setOf("com.android.settings"))
        assertEquals(Verdict.Allow, Detector.evaluate("com.android.settings", c, FakeProbe()))
        assertFalse("com.android.settings" in Detector.watchedPackages(c))
    }

    @Test fun browserShortsAndSites() {
        val bar = "com.android.chrome:id/url_bar"
        val shorts = FakeProbe(urls = mapOf(bar to "m.youtube.com/shorts/xyz"))
        val v = Detector.evaluate("com.android.chrome", cfg(), shorts) as Verdict.Block
        assertEquals(Category.YOUTUBE_SHORTS, v.category)

        val reddit = FakeProbe(urls = mapOf(bar to "reddit.com/r/all"))
        val sites = setOf("reddit.com")
        assertEquals(Verdict.Allow, Detector.evaluate("com.android.chrome", cfg(Mode.APPS, sites = sites), reddit))
        val v3 = Detector.evaluate("com.android.chrome", cfg(Mode.APPS_AND_SITES, sites = sites), reddit) as Verdict.Block
        assertEquals(Category.BLOCKED_SITE, v3.category)
    }

    @Test fun browserCheckCanBeTurnedOffAndRespectsTyping() {
        val bar = "com.android.chrome:id/url_bar"
        val p = FakeProbe(urls = mapOf(bar to "youtube.com/shorts/x"))
        assertEquals(Verdict.Allow, Detector.evaluate("com.android.chrome", cfg(browsers = false), p))
        assertTrue(p.asked.isEmpty()) // didn't even look

        val typing = FakeProbe(urls = mapOf(bar to "youtube.com/shorts/x"), typing = true)
        assertEquals(Verdict.Allow, Detector.evaluate("com.android.chrome", cfg(), typing))
    }

    @Test fun disabledDoesNothingAndWatchesNothing() {
        val p = FakeProbe(visible = setOf("com.instagram.android:id/clips_viewer_view_pager"))
        assertEquals(Verdict.Allow, Detector.evaluate("com.instagram.android", cfg(enabled = false), p))
        assertTrue(p.asked.isEmpty())
        assertTrue(Detector.watchedPackages(cfg(enabled = false)).isEmpty())
    }

    @Test fun unrelatedAppsAreNeverProbed() {
        val p = FakeProbe()
        assertEquals(Verdict.Allow, Detector.evaluate("com.bank.app", cfg(Mode.APPS_AND_SITES), p))
        assertTrue(p.asked.isEmpty())
        assertFalse("com.bank.app" in Detector.watchedPackages(cfg(Mode.APPS_AND_SITES)))
    }

    @Test fun watchedPackagesPerMode() {
        val m1 = Detector.watchedPackages(cfg(Mode.SHORT_FORM, apps = setOf("com.reddit.frontpage")))
        assertTrue("com.instagram.android" in m1)
        assertTrue("com.android.chrome" in m1)
        assertFalse("com.reddit.frontpage" in m1)
        val m2 = Detector.watchedPackages(cfg(Mode.APPS, apps = setOf("com.reddit.frontpage"), browsers = false))
        assertTrue("com.reddit.frontpage" in m2)
        assertFalse("com.android.chrome" in m2)
    }
}
