package app.unscroll

import java.util.Locale

/**
 * Pure, in-memory URL matching. The address-bar text is parsed, compared and then
 * discarded: it is never stored, logged or sent anywhere.
 */
object UrlMatcher {

    data class Parsed(val host: String, val path: String)

    private val HOST_CHARS = Regex("^[a-z0-9.-]+$")

    /**
     * Parses what a browser shows in its address bar, e.g. "youtube.com/shorts/abc",
     * "https://m.youtube.com/shorts/abc?feature=x" or "www.tiktok.com".
     * Returns null for anything that isn't a web address (e.g. a search being typed).
     */
    fun parse(raw: String?): Parsed? {
        if (raw.isNullOrBlank()) return null
        var s = raw.trim().lowercase(Locale.ROOT)
        if (s.contains(' ')) return null
        s = s.removePrefix("view-source:")
        val schemeIdx = s.indexOf("://")
        if (schemeIdx >= 0) {
            val scheme = s.substring(0, schemeIdx)
            if (scheme != "http" && scheme != "https") return null
            s = s.substring(schemeIdx + 3)
        }
        // Drop credentials ("user@host") if present.
        val firstSlash = s.indexOfFirst { it == '/' || it == '?' || it == '#' }
        var hostPart = if (firstSlash >= 0) s.substring(0, firstSlash) else s
        val rest = if (firstSlash >= 0) s.substring(firstSlash) else "/"
        hostPart = hostPart.substringAfterLast('@').substringBefore(':').trimEnd('.')
        if (hostPart.isEmpty() || !hostPart.contains('.') || !HOST_CHARS.matches(hostPart)) return null
        val path = when {
            rest.startsWith("/") -> rest
            else -> "/$rest"
        }
        return Parsed(hostPart, path)
    }

    /** True if [host] is [domain] or a sub-domain of it ("m.youtube.com" matches "youtube.com"). */
    fun hostMatches(host: String, domain: String): Boolean {
        val d = domain.trim().lowercase(Locale.ROOT).trimStart('.').removePrefix("www.")
        if (d.isEmpty()) return false
        return host == d || host.endsWith(".$d")
    }

    /** Returns the category if the URL is a short-form page (Mode 1 web protection). */
    fun matchShortForm(raw: String?): Category? {
        val p = parse(raw) ?: return null
        for (rule in Rules.shortFormWeb) {
            if (!hostMatches(p.host, rule.hostSuffix)) continue
            if (rule.firstSegments.isEmpty() || firstSegment(p.path) in rule.firstSegments) {
                return rule.category
            }
        }
        return null
    }

    /** "/shorts/abc?x=1" -> "shorts". */
    fun firstSegment(path: String): String =
        path.trimStart('/').substringBefore('/').substringBefore('?').substringBefore('#')

    /** True if the URL belongs to one of the user's blocked sites (Mode 3). */
    fun matchBlockedSite(raw: String?, blockedSites: Collection<String>): Boolean {
        val p = parse(raw) ?: return false
        return blockedSites.any { hostMatches(p.host, it) }
    }

    /**
     * Cleans what the user types in the "add website" box into a bare domain, or null
     * if it isn't one. "https://www.Reddit.com/r/foo" -> "reddit.com".
     */
    fun normalizeDomain(input: String): String? {
        val p = parse(input) ?: return null
        return p.host.removePrefix("www.").takeIf { it.contains('.') }
    }
}
