package app.tideline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlMatcherTest {

    @Test fun youtubeShortsInAllForms() {
        listOf(
            "youtube.com/shorts/abc123",
            "m.youtube.com/shorts/abc123",
            "https://www.youtube.com/shorts/abc123?feature=share",
            "HTTPS://M.YOUTUBE.COM/shorts",
            "youtube.com/shorts",
        ).forEach { assertEquals(it, Category.YOUTUBE_SHORTS, UrlMatcher.matchShortForm(it)) }
    }

    @Test fun normalYoutubeIsAllowed() {
        listOf(
            "youtube.com",
            "youtube.com/watch?v=abc",
            "youtube.com/@channel/shorts-are-bad",  // channel page, not the Shorts player
            "youtube.com/results?search_query=shorts",
            "notyoutube.com/shorts/abc",
        ).forEach { assertNull(it, UrlMatcher.matchShortForm(it)) }
    }

    @Test fun instagramReelsButNotProfilesNamedReel() {
        assertEquals(Category.INSTAGRAM_REELS, UrlMatcher.matchShortForm("instagram.com/reels/xyz/"))
        assertEquals(Category.INSTAGRAM_REELS, UrlMatcher.matchShortForm("https://www.instagram.com/reel/Cabc/?igsh=1"))
        assertNull(UrlMatcher.matchShortForm("instagram.com/reelfan"))
        assertNull(UrlMatcher.matchShortForm("instagram.com/p/Cabc"))
        assertNull(UrlMatcher.matchShortForm("instagram.com/direct/inbox"))
    }

    @Test fun tiktokWholeSite() {
        assertEquals(Category.TIKTOK, UrlMatcher.matchShortForm("tiktok.com"))
        assertEquals(Category.TIKTOK, UrlMatcher.matchShortForm("vm.tiktok.com/ZMabc/"))
        assertNull(UrlMatcher.matchShortForm("tiktok.com.evil.example"))
    }

    @Test fun searchTextIsNotAUrl() {
        assertNull(UrlMatcher.parse("youtube shorts funny"))
        assertNull(UrlMatcher.parse(""))
        assertNull(UrlMatcher.parse(null))
        assertNull(UrlMatcher.parse("javascript:alert(1)"))
        assertNull(UrlMatcher.parse("chrome://settings"))
    }

    @Test fun parseStripsCredentialsAndPort() {
        assertEquals(UrlMatcher.Parsed("youtube.com", "/shorts/x"), UrlMatcher.parse("https://user:pw@youtube.com:443/shorts/x"))
        assertEquals(UrlMatcher.Parsed("tiktok.com", "/"), UrlMatcher.parse("tiktok.com"))
    }

    @Test fun blockedSitesMatchSubdomainsOnly() {
        val sites = setOf("reddit.com")
        assertTrue(UrlMatcher.matchBlockedSite("old.reddit.com/r/all", sites))
        assertTrue(UrlMatcher.matchBlockedSite("https://www.reddit.com", sites))
        assertFalse(UrlMatcher.matchBlockedSite("notreddit.com", sites))
        assertFalse(UrlMatcher.matchBlockedSite("reddit.com.example.org", sites))
    }

    @Test fun normalizeDomain() {
        assertEquals("reddit.com", UrlMatcher.normalizeDomain("https://www.Reddit.com/r/foo"))
        assertEquals("x.com", UrlMatcher.normalizeDomain("  x.com "))
        assertNull(UrlMatcher.normalizeDomain("not a site"))
        assertNull(UrlMatcher.normalizeDomain("localhost"))
    }
}
