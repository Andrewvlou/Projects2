package app.unscroll

/**
 * A narrow window onto the current app's UI. Implementations may only look up elements by
 * their internal ID; there is intentionally no way to read arbitrary text or pixels.
 */
interface ScreenProbe {
    /** True if an element with this full ID ("pkg:id/name") is currently visible. */
    fun isVisible(fullId: String): Boolean

    /** True if an element with this full ID is visible and in the selected state (e.g. a tab). */
    fun isSelected(fullId: String): Boolean

    /**
     * The URL shown in the browser address bar with one of these full IDs, or null.
     * Returns null while the user is typing in it.
     */
    fun addressBarUrl(fullIds: List<String>): String?
}

data class BlockerConfig(
    val enabled: Boolean,
    val mode: Mode,
    val blockedApps: Set<String>,
    val blockedSites: Set<String>,
    val checkBrowsers: Boolean,
)

enum class Action {
    /** Leave the short-form section but stay in the app (tap another tab, or Back). */
    LEAVE_SECTION,

    /** Leave the app entirely (go to the home screen). */
    LEAVE_APP,
}

sealed class Verdict {
    data object Allow : Verdict()
    data class Block(
        val category: Category,
        val action: Action,
        val escapeFullIds: List<String> = emptyList(),
    ) : Verdict()
}

object Detector {

    /** Packages the service needs to receive events from for this configuration. */
    fun watchedPackages(cfg: BlockerConfig): Set<String> {
        if (!cfg.enabled) return emptySet()
        val out = HashSet<String>()
        out += Rules.shortFormPackages()
        if (cfg.checkBrowsers) out += Rules.browserUrlBarIds.keys
        if (cfg.mode.blocksApps) out += cfg.blockedApps
        out -= Rules.neverBlock
        return out
    }

    fun evaluate(pkg: String, cfg: BlockerConfig, probe: ScreenProbe): Verdict {
        if (!cfg.enabled || pkg in Rules.neverBlock) return Verdict.Allow

        // Mode 2 & 3: whole apps the user chose.
        if (cfg.mode.blocksApps && pkg in cfg.blockedApps) {
            return Verdict.Block(Category.BLOCKED_APP, Action.LEAVE_APP)
        }

        // Apps that are nothing but a short-form feed (TikTok & co).
        Rules.shortFormOnlyApps[pkg]?.let { return Verdict.Block(it, Action.LEAVE_APP) }

        // Short-form sections inside otherwise-useful apps (Reels, Shorts...).
        for (rule in Rules.sectionRules) {
            if (pkg !in rule.packages) continue
            val resPkgs = linkedSetOf(pkg, rule.packages.first())
            fun ids(names: List<String>) = resPkgs.flatMap { rp -> names.map { "$rp:id/$it" } }

            val inViewer = ids(rule.viewerIds).any(probe::isVisible)
            val onTab = !inViewer && ids(rule.tabIds).any(probe::isSelected)
            if (inViewer || onTab) {
                val escape = rule.escapeTabId?.let { ids(listOf(it)) } ?: emptyList()
                return Verdict.Block(rule.category, Action.LEAVE_SECTION, escape)
            }
            return Verdict.Allow
        }

        // Browsers: short-form pages (all modes) and blocked websites (Mode 3).
        if (cfg.checkBrowsers) {
            val barIds = Rules.browserUrlBarIds[pkg]
            if (barIds != null) {
                val url = probe.addressBarUrl(barIds.map { "$pkg:id/$it" }) ?: return Verdict.Allow
                if (cfg.mode.blocksSites && UrlMatcher.matchBlockedSite(url, cfg.blockedSites)) {
                    return Verdict.Block(Category.BLOCKED_SITE, Action.LEAVE_SECTION)
                }
                UrlMatcher.matchShortForm(url)?.let { return Verdict.Block(it, Action.LEAVE_SECTION) }
            }
        }
        return Verdict.Allow
    }
}
