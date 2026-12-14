package app.unscroll

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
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
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var prefs: Prefs
    private lateinit var masterSwitch: Switch
    private lateinit var status: TextView
    private lateinit var accessCard: View
    private lateinit var tamperNotice: TextView
    private lateinit var countToday: TextView
    private lateinit var countTotal: TextView
    private lateinit var weekChart: WeekChart
    private lateinit var breakdown: LinearLayout
    private lateinit var modeGroup: RadioGroup
    private lateinit var chooseApps: TextView
    private lateinit var chooseSites: TextView
    private lateinit var modeDivider: View
    private lateinit var optBrowsers: Switch

    /** Launchable apps, refreshed each time the screen is shown. */
    private var installed: Set<String> = emptySet()

    /** True while we are changing widgets from code, so their listeners ignore it. */
    private var binding = false
    private val handler = Handler(Looper.getMainLooper())
    private var countdown: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        masterSwitch = findViewById(R.id.master_switch)
        masterSwitch.setFilterTouchesWhenObscured(true) // no tap-jacking via overlays
        status = findViewById(R.id.status)
        accessCard = findViewById(R.id.access_card)
        tamperNotice = findViewById(R.id.tamper_notice)
        countToday = findViewById(R.id.count_today)
        countTotal = findViewById(R.id.count_total)
        weekChart = findViewById(R.id.week_chart)
        breakdown = findViewById(R.id.breakdown)
        modeGroup = findViewById(R.id.mode_group)
        chooseApps = findViewById(R.id.choose_apps)
        chooseSites = findViewById(R.id.choose_sites)
        modeDivider = findViewById(R.id.mode_divider)
        optBrowsers = findViewById(R.id.opt_browsers)

        // First launch: pre-select installed short-video apps for the App blocker.
        if (!prefs.blockedAppsInitialized) {
            prefs.blockedApps = installedLauncherPackages().intersect(Rules.suggestedBlockedApps)
        }

        masterSwitch.setOnCheckedChangeListener { _, checked ->
            if (binding) return@setOnCheckedChangeListener
            if (checked) turnOn() else confirmTurnOff()
        }
        findViewById<View>(R.id.hero).setOnClickListener { masterSwitch.toggle() }
        findViewById<Button>(R.id.access_button).setOnClickListener { showDisclosure() }
        findViewById<View>(R.id.app_info_link).setOnClickListener { openAppInfo() }

        modeGroup.setOnCheckedChangeListener { _, id ->
            if (binding) return@setOnCheckedChangeListener
            prefs.mode = when (id) {
                R.id.mode2 -> Mode.APPS
                R.id.mode3 -> Mode.APPS_AND_SITES
                else -> Mode.SHORT_FORM
            }
        }
        chooseApps.setOnClickListener { startActivity(Intent(this, AppPickerActivity::class.java)) }
        chooseSites.setOnClickListener { startActivity(Intent(this, SitesActivity::class.java)) }
        optBrowsers.setOnCheckedChangeListener { _, checked ->
            if (!binding) prefs.checkBrowsers = checked
        }
        findViewById<View>(R.id.opt_battery).setOnClickListener { openBatterySettings() }
        findViewById<View>(R.id.reset).setOnClickListener { confirmReset() }
    }

    override fun onResume() {
        super.onResume()
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        installed = installedLauncherPackages()
        refresh()
    }

    override fun onPause() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) = refresh()

    // ---- State -> UI ------------------------------------------------------------------

    private fun refresh() {
        binding = true
        val enabled = prefs.enabled
        val access = isServiceEnabled()
        masterSwitch.isChecked = enabled

        status.text = when {
            !enabled -> getString(R.string.status_off)
            !access -> getString(R.string.status_needs_access)
            else -> {
                Detector.watchedPackages(prefs.config()).count { it in installed }.let {
                    resources.getQuantityString(R.plurals.status_on, it, it)
                }
            }
        }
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

        val stats = prefs.stats()
        countToday.text = String.format(Locale.getDefault(), "%d", stats.today)
        countTotal.text = resources.getQuantityString(R.plurals.counter_total, stats.total, stats.total)
        weekChart.setData(stats.last7Days)
        renderBreakdown(stats)

        val mode = prefs.mode
        modeGroup.check(
            when (mode) {
                Mode.SHORT_FORM -> R.id.mode1
                Mode.APPS -> R.id.mode2
                Mode.APPS_AND_SITES -> R.id.mode3
            },
        )
        chooseApps.visibility = if (mode.blocksApps) View.VISIBLE else View.GONE
        chooseSites.visibility = if (mode.blocksSites) View.VISIBLE else View.GONE
        modeDivider.visibility = if (mode.blocksApps) View.VISIBLE else View.GONE
        prefs.blockedApps.size.let { chooseApps.text = resources.getQuantityString(R.plurals.choose_apps, it, it) }
        prefs.blockedSites.size.let { chooseSites.text = resources.getQuantityString(R.plurals.choose_sites, it, it) }
        optBrowsers.isChecked = prefs.checkBrowsers
        binding = false
    }

    private fun renderBreakdown(stats: Prefs.Stats) {
        breakdown.removeAllViews()
        val rows = stats.perCategory.filterValues { it > 0 }.entries.sortedByDescending { it.value }
        if (rows.isEmpty()) {
            breakdown.addView(TextView(this).apply {
                setText(R.string.counter_empty)
                setTextColor(getColor(R.color.text_secondary))
            })
            return
        }
        for ((cat, n) in rows) {
            breakdown.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6), 0, dp(6))
                addView(TextView(context).apply {
                    text = cat.label
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(context).apply {
                    text = String.format(Locale.getDefault(), "%d", n)
                    textSize = 15f
                    setTextColor(getColor(R.color.text_primary))
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
            })
        }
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

    /** Turning off takes a few seconds of patience — a small speed bump against impulse. */
    private fun confirmTurnOff() {
        refresh() // keep the switch on until confirmed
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
    }
}
