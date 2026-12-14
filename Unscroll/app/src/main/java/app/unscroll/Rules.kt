package app.unscroll

/** What kind of thing was blocked, used for the attempt counter breakdown. */
enum class Category(val label: String) {
    INSTAGRAM_REELS("Instagram Reels"),
    YOUTUBE_SHORTS("YouTube Shorts"),
    TIKTOK("TikTok & short-video apps"),
    FACEBOOK_REELS("Facebook Reels"),
    SNAPCHAT_SPOTLIGHT("Snapchat Spotlight"),
    BLOCKED_APP("Blocked apps"),
    BLOCKED_SITE("Blocked websites"),
}

/** The three protection modes. Each mode includes everything the previous one does. */
enum class Mode(val id: Int) {
    SHORT_FORM(1),
    APPS(2),
    APPS_AND_SITES(3);

    val blocksApps get() = this != SHORT_FORM
    val blocksSites get() = this == APPS_AND_SITES

    companion object {
        fun fromId(id: Int) = entries.firstOrNull { it.id == id } ?: SHORT_FORM
    }
}

/**
 * Identifies the short-form *section* of an app by the app's own internal element IDs.
 * Matching is done on structural IDs only — never on text, images or video — so the
 * service never needs to "read" what is on the screen.
 *
 * @param viewerIds IDs that only exist while the short-form player is open (the vertical
 *                  swipe feed). Matching any of these means the user is in short-form content,
 *                  no matter how they got there (tab, DM, notification, shared link, search...).
 * @param tabIds    Bottom-navigation tab IDs that mean short-form when *selected*.
 * @param escapeTabId A tab to tap to leave the short-form section (falls back to Back).
 */
data class SectionRule(
    val category: Category,
    val packages: Set<String>,
    val viewerIds: List<String>,
    val tabIds: List<String> = emptyList(),
    val escapeTabId: String? = null,
)

object Rules {

    private val YOUTUBE_PACKAGES = setOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",      // ReVanced (patched YouTube, same internals)
        "com.vanced.android.youtube",        // Vanced
        "app.rvx.android.youtube",           // ReVanced Extended
    )

    private val INSTAGRAM_PACKAGES = setOf("com.instagram.android")

    /** Rules that block only the short-form part of an app (Mode 1+). */
    val sectionRules: List<SectionRule> = listOf(
        SectionRule(
            category = Category.INSTAGRAM_REELS,
            packages = INSTAGRAM_PACKAGES,
            viewerIds = listOf("clips_viewer_view_pager", "clips_viewer_fragment_container", "root_clips_layout"),
            tabIds = listOf("clips_tab"),
            escapeTabId = "feed_tab",
        ),
        SectionRule(
            category = Category.YOUTUBE_SHORTS,
            packages = YOUTUBE_PACKAGES,
            viewerIds = listOf("reel_recycler", "reel_player_page_container", "reel_watch_player", "reel_time_bar"),
        ),
    )

    /**
     * Apps whose whole content *is* a short-form feed. In Mode 1 these are blocked as
     * short-form content (there is no non-short-form part to keep).
     */
    val shortFormOnlyApps: Map<String, Category> = mapOf(
        "com.zhiliaoapp.musically" to Category.TIKTOK,          // TikTok
        "com.ss.android.ugc.trill" to Category.TIKTOK,          // TikTok (Asia)
        "com.zhiliaoapp.musically.go" to Category.TIKTOK,       // TikTok Lite
        "com.ss.android.ugc.tiktok.lite" to Category.TIKTOK,    // TikTok Lite
        "com.ss.android.ugc.aweme" to Category.TIKTOK,          // Douyin
        "video.like" to Category.TIKTOK,                        // Likee
        "com.kwai.video" to Category.TIKTOK,                    // Kwai
        "com.kwai.bulldog" to Category.TIKTOK,                  // Snack Video
        "co.triller.droid" to Category.TIKTOK,                  // Triller
        "in.mohalla.video" to Category.TIKTOK,                  // Moj
        "com.eterno.shortvideos" to Category.TIKTOK,            // Josh
        "com.funnypuri.client" to Category.TIKTOK,              // Chingari
    )

    /** Apps pre-selected in the App blocker picker (only if installed). */
    val suggestedBlockedApps: Set<String> = shortFormOnlyApps.keys

    /** Apps the user must never be able to block, so they can't lock themselves out. */
    val neverBlock: Set<String> = setOf(
        BuildConfigCompat.APPLICATION_ID,
        "com.android.settings",
        "com.android.systemui",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.android.phone",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
    )

    /**
     * Browsers and the internal ID of their address bar. Only that single field is looked at,
     * and only to compare it against the short-form URL patterns below.
     */
    val browserUrlBarIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("url_bar"),
        "com.chrome.beta" to listOf("url_bar"),
        "com.chrome.dev" to listOf("url_bar"),
        "com.chrome.canary" to listOf("url_bar"),
        "com.brave.browser" to listOf("url_bar"),
        "com.brave.browser_beta" to listOf("url_bar"),
        "com.microsoft.emmx" to listOf("url_bar"),
        "com.kiwibrowser.browser" to listOf("url_bar"),
        "com.vivaldi.browser" to listOf("url_bar"),
        "org.bromite.bromite" to listOf("url_bar"),
        "org.cromite.cromite" to listOf("url_bar"),
        "com.opera.browser" to listOf("url_field"),
        "com.opera.mini.native" to listOf("url_field"),
        "com.opera.gx" to listOf("url_field", "addressbarEdit"),
        "org.mozilla.firefox" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.firefox_beta" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.fenix" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.focus" to listOf("mozac_browser_toolbar_url_view", "display_url"),
        "org.mozilla.fennec_fdroid" to listOf("mozac_browser_toolbar_url_view"),
        "io.github.forkmaintainers.iceraven" to listOf("mozac_browser_toolbar_url_view"),
        "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
        "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text"),
        "com.sec.android.app.sbrowser.beta" to listOf("location_bar_edit_text"),
        "com.mi.globalbrowser" to listOf("url"),
        "com.android.browser" to listOf("url"),
        "com.yandex.browser" to listOf("bro_omnibar_address_title_text"),
        "com.ecosia.android" to listOf("url_bar"),
    )

    /**
     * Short-form pages on the web (Mode 1+): a site plus the first path segment that marks
     * short-form content. An empty segment list means the whole site is short-form.
     */
    val shortFormWeb: List<WebRule> = listOf(
        WebRule("youtube.com", setOf("shorts"), Category.YOUTUBE_SHORTS),
        WebRule("instagram.com", setOf("reels", "reel"), Category.INSTAGRAM_REELS),
        WebRule("facebook.com", setOf("reel", "reels"), Category.FACEBOOK_REELS),
        WebRule("snapchat.com", setOf("spotlight"), Category.SNAPCHAT_SPOTLIGHT),
        WebRule("tiktok.com", emptySet(), Category.TIKTOK),
        WebRule("likee.video", emptySet(), Category.TIKTOK),
        WebRule("triller.co", emptySet(), Category.TIKTOK),
        WebRule("kwai.com", emptySet(), Category.TIKTOK),
    )

    /** Default list for the website blocker (Mode 3). The user can edit it. */
    val defaultBlockedSites: Set<String> = setOf("tiktok.com", "likee.video", "triller.co")

    /** Every package that needs events in Mode 1 (excluding user-chosen apps). */
    fun shortFormPackages(): Set<String> =
        sectionRules.flatMap { it.packages }.toSet() + shortFormOnlyApps.keys
}

data class WebRule(val hostSuffix: String, val firstSegments: Set<String>, val category: Category)

/** Avoids generating BuildConfig just for the application id. */
object BuildConfigCompat {
    const val APPLICATION_ID = "app.unscroll"
}
