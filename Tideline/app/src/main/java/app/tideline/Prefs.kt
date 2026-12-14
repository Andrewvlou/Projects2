package app.tideline

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/**
 * All app state lives in one private SharedPreferences file on the device. It holds only
 * settings and *numbers* (how many attempts were blocked, per day and per category) —
 * never URLs, app content, or anything you looked at.
 */
class Prefs(context: Context) {

    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean(K_ENABLED, false)
        set(v) = sp.edit().putBoolean(K_ENABLED, v).apply()

    var mode: Mode
        get() = Mode.fromId(sp.getInt(K_MODE, Mode.SHORT_FORM.id))
        set(v) = sp.edit().putInt(K_MODE, v.id).apply()

    var checkBrowsers: Boolean
        get() = sp.getBoolean(K_BROWSERS, true)
        set(v) = sp.edit().putBoolean(K_BROWSERS, v).apply()

    var blockedApps: Set<String>
        get() = HashSet(sp.getStringSet(K_APPS, null) ?: emptySet())
        set(v) = sp.edit().putStringSet(K_APPS, HashSet(v - Rules.neverBlock)).putBoolean(K_APPS_INIT, true).apply()

    val blockedAppsInitialized: Boolean get() = sp.getBoolean(K_APPS_INIT, false)

    var blockedSites: Set<String>
        get() = HashSet(sp.getStringSet(K_SITES, null) ?: Rules.defaultBlockedSites)
        set(v) = sp.edit().putStringSet(K_SITES, HashSet(v)).apply()

    /** When the system (or the user, in Settings) stopped the service while protection was on. */
    var serviceStoppedAt: Long
        get() = sp.getLong(K_STOPPED_AT, 0L)
        set(v) = sp.edit().putLong(K_STOPPED_AT, v).apply()

    var strictLock: StrictLock
        get() = StrictLock(
            sp.getLong(K_STRICT_END_WALL, 0L),
            sp.getLong(K_STRICT_END_ELAPSED, 0L),
            sp.getInt(K_STRICT_BOOT, -1),
        )
        set(v) = sp.edit()
            .putLong(K_STRICT_END_WALL, v.endWallMs)
            .putLong(K_STRICT_END_ELAPSED, v.endElapsedMs)
            .putInt(K_STRICT_BOOT, v.bootCount)
            .apply()

    fun config() = BlockerConfig(
        enabled = enabled,
        mode = mode,
        blockedApps = blockedApps,
        blockedSites = blockedSites,
        checkBrowsers = checkBrowsers,
    )

    // ---- Attempt counter --------------------------------------------------------------

    data class Stats(
        val today: Int,
        val total: Int,
        val perCategory: Map<Category, Int>,
        /** Oldest first, 7 entries, today last. */
        val last7Days: List<Pair<LocalDate, Int>>,
    )

    @Synchronized
    fun recordAttempt(category: Category, today: LocalDate = LocalDate.now()): Stats {
        val e = sp.edit()
        val dayKey = K_DAY + today
        e.putInt(dayKey, sp.getInt(dayKey, 0) + 1)
        e.putInt(K_TOTAL, sp.getInt(K_TOTAL, 0) + 1)
        val catKey = K_CAT + category.name
        e.putInt(catKey, sp.getInt(catKey, 0) + 1)
        // Keep only the last few weeks of daily numbers.
        StatsMath.expiredDayKeys(sp.all.keys, K_DAY, today, KEEP_DAYS).forEach { e.remove(it) }
        e.apply()
        return stats(today)
    }

    fun stats(today: LocalDate = LocalDate.now()): Stats {
        val days = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            d to sp.getInt(K_DAY + d, 0)
        }
        val perCat = Category.entries.associateWith { sp.getInt(K_CAT + it.name, 0) }
        return Stats(
            today = sp.getInt(K_DAY + today, 0),
            total = sp.getInt(K_TOTAL, 0),
            perCategory = perCat,
            last7Days = days,
        )
    }

    fun resetStats() {
        val e = sp.edit()
        sp.all.keys.filter { it.startsWith(K_DAY) || it.startsWith(K_CAT) || it == K_TOTAL }.forEach { e.remove(it) }
        e.apply()
    }

    companion object {
        const val FILE = "tideline"
        const val K_ENABLED = "enabled"
        const val K_MODE = "mode"
        const val K_BROWSERS = "check_browsers"
        const val K_APPS = "blocked_apps"
        const val K_APPS_INIT = "blocked_apps_init"
        const val K_SITES = "blocked_sites"
        const val K_STOPPED_AT = "service_stopped_at"
        const val K_STRICT_END_WALL = "strict_end_wall"
        const val K_STRICT_END_ELAPSED = "strict_end_elapsed"
        const val K_STRICT_BOOT = "strict_boot"
        const val K_TOTAL = "count_total"
        const val K_DAY = "count_day_"
        const val K_CAT = "count_cat_"
        const val KEEP_DAYS = 35L

        /** Keys whose change requires the blocking engine to reload its configuration. */
        val CONFIG_KEYS = setOf(K_ENABLED, K_MODE, K_BROWSERS, K_APPS, K_SITES)
    }
}

object StatsMath {
    /** Daily-count keys ("prefix2026-01-31") older than [keepDays] before [today]. */
    fun expiredDayKeys(keys: Collection<String>, prefix: String, today: LocalDate, keepDays: Long): List<String> {
        val cutoff = today.minusDays(keepDays)
        return keys.filter { key ->
            if (!key.startsWith(prefix)) return@filter false
            val date = runCatching { LocalDate.parse(key.removePrefix(prefix)) }.getOrNull()
            date == null || date.isBefore(cutoff)
        }
    }
}
