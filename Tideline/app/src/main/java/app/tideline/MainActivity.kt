package app.tideline

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private enum class Tab { HOME, STATS, SETTINGS }

    private lateinit var prefs: Prefs
    private lateinit var pages: Map<Tab, View>
    private lateinit var navItems: Map<Tab, View>
    private lateinit var modeCards: Map<Mode, View>
    private lateinit var modeRadios: Map<Mode, RadioButton>

    private lateinit var hero: View
    private lateinit var masterSwitch: Switch
    private lateinit var status: TextView
    private lateinit var heroToday: TextView
    private lateinit var strictBanner: TextView
    private lateinit var strictChips: View
    private lateinit var strictState: TextView
    private lateinit var accessCard: View
    private lateinit var tamperNotice: TextView
    private lateinit var countToday: TextView
    private lateinit var countTotal: TextView
    private lateinit var weekChart: WeekChart
    private lateinit var breakdown: LinearLayout
    private lateinit var chooseApps: TextView
    private lateinit var chooseSites: TextView
    private lateinit var optBrowsers: Switch
    private lateinit var accessRow: TextView

    private var tab = Tab.HOME

    /** Launchable apps, refreshed each time the screen is shown. */
    private var installed: Set<String> = emptySet()

    /** True while we are changing widgets from code, so their listeners ignore it. */
    private var binding = false
    private val handler = Handler(Looper.getMainLooper())
    private var countdown: Runnable? = null
    private val minuteTick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        pages = mapOf(
            Tab.HOME to findViewById(R.id.page_home),
            Tab.STATS to findViewById(R.id.page_stats),
            Tab.SETTINGS to findViewById(R.id.page_settings),
        )
        navItems = mapOf(
            Tab.HOME to findViewById(R.id.nav_home),
            Tab.STATS to findViewById(R.id.nav_stats),
            Tab.SETTINGS to findViewById(R.id.nav_settings),
        )
        modeCards = mapOf(
            Mode.SHORT_FORM to findViewById(R.id.mode1),
            Mode.APPS to findViewById(R.id.mode2),
            Mode.APPS_AND_SITES to findViewById(R.id.mode3),
        )
        modeRadios = mapOf(
            Mode.SHORT_FORM to findViewById(R.id.mode1_radio),
            Mode.APPS to findViewById(R.id.mode2_radio),
            Mode.APPS_AND_SITES to findViewById(R.id.mode3_radio),
        )
        hero = findViewById(R.id.hero)
        masterSwitch = findViewById(R.id.master_switch)
        masterSwitch.setFilterTouchesWhenObscured(true) // no tap-jacking via overlays
        status = findViewById(R.id.status)
        heroToday = findViewById(R.id.hero_today)
        strictBanner = findViewById(R.id.strict_banner)
        strictChips = findViewById(R.id.strict_chips)
        strictState = findViewById(R.id.strict_state)
        accessCard = findViewById(R.id.access_card)
        tamperNotice = findViewById(R.id.tamper_notice)
        countToday = findViewById(R.id.count_today)
        countTotal = findViewById(R.id.count_total)
        weekChart = findViewById(R.id.week_chart)
        breakdown = findViewById(R.id.breakdown)
        chooseApps = findViewById(R.id.choose_apps)
        chooseSites = findViewById(R.id.choose_sites)
        optBrowsers = findViewById(R.id.opt_browsers)
        accessRow = findViewById(R.id.access_row)
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        // First launch: pre-select installed short-video apps for the app blocker.
        if (!prefs.blockedAppsInitialized) {
            prefs.blockedApps = installedLauncherPackages().intersect(Rules.suggestedBlockedApps)
        }

        navItems.forEach { (t, v) -> v.setOnClickListener { showTab(t) } }
        savedInstanceState?.getString(STATE_TAB)?.let { name -> Tab.entries.firstOrNull { it.name == name } }?.let { tab = it }

        masterSwitch.setOnCheckedChangeListener { _, checked ->
            if (binding) return@setOnCheckedChangeListener
            if (checked) turnOn() else confirmTurnOff()
        }
        hero.setOnClickListener { masterSwitch.toggle() }
        findViewById<Button>(R.id.access_button).setOnClickListener { showDisclosure() }
        findViewById<View>(R.id.app_info_link).setOnClickListener { openAppInfo() }
        accessRow.setOnClickListener { if (isServiceEnabled()) openAccessibilitySettings() else showDisclosure() }

        modeCards.forEach { (mode, card) -> card.setOnClickListener { selectMode(mode) } }

        findViewById<View>(R.id.strict_1h).setOnClickListener { confirmStrict(HOUR, R.string.strict_1h) }
        findViewById<View>(R.id.strict_4h).setOnClickListener { confirmStrict(4 * HOUR, R.string.strict_4h) }
        findViewById<View>(R.id.strict_1d).setOnClickListener { confirmStrict(24 * HOUR, R.string.strict_1d) }

        chooseApps.setOnClickListener { startActivity(Intent(this, AppPickerActivity::class.java)) }
        chooseSites.setOnClickListener { startActivity(Intent(this, SitesActivity::class.java)) }
        optBrowsers.setOnCheckedChangeListener { _, checked ->
            if (binding) return@setOnCheckedChangeListener
            if (!checked && Strict.isActive(this, prefs)) {
                showStrictBlocked()
                refresh()
            } else {
                prefs.checkBrowsers = checked
            }
        }
        findViewById<View>(R.id.opt_battery).setOnClickListener { openBatterySettings() }
        findViewById<View>(R.id.reset).setOnClickListener { confirmReset() }
        showTab(tab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, tab.name)
    }

    override fun onResume() {
        super.onResume()
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        installed = installedLauncherPackages()
        refresh()
        handler.postDelayed(minuteTick, 30_000L)
    }

    override fun onPause() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
        handler.removeCallbacks(minuteTick)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) = refresh()

    private fun showTab(t: Tab) {
        tab = t
        pages.forEach { (k, v) -> v.visibility = if (k == t) View.VISIBLE else View.GONE }
        navItems.forEach { (k, v) -> v.isSelected = k == t }
    }

    // ---- State -> UI ------------------------------------------------------------------

    private fun refresh() {
        binding = true
        val enabled = prefs.enabled
        val access = isServiceEnabled()
        val strict = Strict.isActive(this, prefs)
        val stats = prefs.stats()

        masterSwitch.isChecked = enabled
        hero.setBackgroundResource(if (enabled) R.drawable.hero_bg else R.drawable.hero_off_bg)
        status.text = when {
            !enabled -> getString(R.string.status_off)
            !access -> getString(R.string.status_needs_access)
            else -> Detector.watchedPackages(prefs.config()).count { it in installed }.let {
                resources.getQuantityString(R.plurals.status_on, it, it)
            }
        }
        heroToday.text = resources.getQuantityString(R.plurals.hero_today, stats.today, stats.today)
        accessCard.visibility = if (enabled && !access) View.VISIBLE else View.GONE

        val stoppedAt = prefs.serviceStoppedAt
        if (enabled && !access && stoppedAt > 0) {
            val whenText = DateFormat.getMediumDateFormat(this).format(Date(stoppedAt)) + " " +
                DateFormat.getTimeFormat(this).format(Date(stoppedAt))
            tamperNotice.text = getString(R.string.tamper_notice, whenText)
            tamperNotice.visibility = View.VISIBLE
        } else {
            tamperNotice.visibility = View.GONE
        }

        // Strict mode
        if (strict) {
            val label = getString(R.string.strict_active, Strict.endLabel(this, prefs))
            strictBanner.text = label
            strictState.text = label
        }
        strictBanner.visibility = if (strict) View.VISIBLE else View.GONE
        strictState.visibility = if (strict) View.VISIBLE else View.GONE
        strictChips.visibility = if (strict) View.GONE else View.VISIBLE

        // Mode cards
        val mode = prefs.mode
        modeCards.forEach { (m, card) ->
            card.isSelected = m == mode
            card.alpha = if (strict && m.id < mode.id) 0.45f else 1f
        }
        modeRadios.forEach { (m, radio) -> radio.isChecked = m == mode }

        // Stats
        countToday.text = String.format(Locale.getDefault(), "%d", stats.today)
        countTotal.text = resources.getQuantityString(R.plurals.counter_total, stats.total, stats.total)
        weekChart.setData(stats.last7Days)
        renderBreakdown(stats)

        // Settings
        prefs.blockedApps.size.let { chooseApps.text = resources.getQuantityString(R.plurals.choose_apps, it, it) }
        prefs.blockedSites.size.let { chooseSites.text = resources.getQuantityString(R.plurals.choose_sites, it, it) }
        optBrowsers.isChecked = prefs.checkBrowsers
        accessRow.setText(if (access) R.string.access_row_on else R.string.access_row_off)
        binding = false
    }

    private fun renderBreakdown(stats: Prefs.Stats) {
        breakdown.removeAllViews()
        val rows = stats.perCategory.filterValues { it > 0 }.entries.sortedByDescending { it.value }
        if (rows.isEmpty()) {
            breakdown.addView(TextView(this).apply {
                setText(R.string.counter_empty)
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(6), 0, dp(6))
            })
            return
        }
        val max = rows.first().value.toFloat()
        for ((cat, n) in rows) {
            breakdown.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(TextView(context).apply {
                        text = cat.label
                        textSize = 15f
                        setTextColor(getColor(R.color.text_primary))
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(TextView(context).apply {
                        text = String.format(Locale.getDefault(), "%d", n)
                        textSize = 15f
                        setTextColor(getColor(R.color.text_primary))
                        setTypeface(typeface, Typeface.BOLD)
                    })
                })
                // Proportional bar (weights, so no measuring is needed).
                val share = n / max
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(View(context).apply {
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = dp(4).toFloat()
                            setColor(getColor(R.color.brand))
                        }
                    }, LinearLayout.LayoutParams(0, dp(6), share))
                    addView(View(context), LinearLayout.LayoutParams(0, dp(6), 1f - share))
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6)).apply { topMargin = dp(6) })
            })
        }
    }

    // ---- Modes & strict mode ----------------------------------------------------------

    private fun selectMode(mode: Mode) {
        if (Strict.isActive(this, prefs) && mode.id < prefs.mode.id) {
            showStrictBlocked()
            return
        }
        prefs.mode = mode
    }

    private fun confirmStrict(durationMs: Long, label: Int) {
        AlertDialog.Builder(this)
            .setTitle(R.string.strict_confirm_title)
            .setMessage(getString(R.string.strict_confirm_body, getString(label)))
            .setPositiveButton(R.string.strict_start) { _, _ ->
                Strict.start(this, prefs, durationMs)
                if (!isServiceEnabled()) showDisclosure()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showStrictBlocked() {
        AlertDialog.Builder(this)
            .setTitle(R.string.strict_blocked_title)
            .setMessage(getString(R.string.strict_blocked_body, Strict.endLabel(this, prefs)))
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    // ---- Switching on / off -----------------------------------------------------------

    private fun turnOn() {
        if (isServiceEnabled()) {
            prefs.enabled = true
        } else {
            showDisclosure()
        }
    }

    /** Prominent disclosure of what the Accessibility permission is used for, before asking. */
    private fun showDisclosure() {
        AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_body)
            .setPositiveButton(R.string.disclosure_agree) { _, _ ->
                prefs.enabled = true
                openAccessibilitySettings()
            }
            .setNegativeButton(R.string.cancel) { _, _ -> refresh() }
            .setOnCancelListener { refresh() }
            .show()
    }

    /** Turning off takes a few seconds of patience — and is impossible in strict mode. */
    private fun confirmTurnOff() {
        refresh() // keep the switch on until confirmed
        if (Strict.isActive(this, prefs)) {
            showStrictBlocked()
            return
        }
        val today = prefs.stats().today
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.turn_off_title)
            .setMessage(resources.getQuantityString(R.plurals.turn_off_body, today, today))
            .setPositiveButton(getString(R.string.turn_off_wait, TURN_OFF_DELAY_S)) { _, _ -> prefs.enabled = false }
            .setNegativeButton(R.string.keep_on, null)
            .create()
        dialog.setOnShowListener {
            val btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btn.setFilterTouchesWhenObscured(true) // no tap-jacking via overlays
            btn.isEnabled = false
            var left = TURN_OFF_DELAY_S
            val tick = object : Runnable {
                override fun run() {
                    if (left <= 0) {
                        btn.text = getString(R.string.turn_off_now)
                        btn.isEnabled = true
                    } else {
                        btn.text = getString(R.string.turn_off_wait, left)
                        left--
                        handler.postDelayed(this, 1_000L)
                    }
                }
            }
            countdown?.let(handler::removeCallbacks)
            countdown = tick
            tick.run()
        }
        dialog.setOnDismissListener { countdown?.let(handler::removeCallbacks) }
        dialog.show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setMessage(R.string.counter_reset_confirm)
            .setPositiveButton(R.string.counter_reset) { _, _ -> prefs.resetStats() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---- System settings --------------------------------------------------------------

    private fun isServiceEnabled(): Boolean {
        val am = getSystemService(AccessibilityManager::class.java) ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            val si = it.resolveInfo?.serviceInfo
            si?.packageName == packageName && si.name == BlockerService::class.java.name
        }
    }

    private fun openAccessibilitySettings() =
        safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun openAppInfo() =
        safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private fun openBatterySettings() {
        if (!safeStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppInfo()
    }

    private fun safeStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val TURN_OFF_DELAY_S = 10
        const val HOUR = 60L * 60L * 1000L
        const val STATE_TAB = "tab"
    }
}
