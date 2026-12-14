package app.unscroll

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The background blocking engine.
 *
 * Privacy design:
 *  - It only receives events from the specific apps being guarded (set via
 *    [AccessibilityServiceInfo.packageNames]); every other app is invisible to it.
 *  - It recognises short-form screens purely by the app's internal element IDs. It never
 *    takes screenshots, never reads posts/messages/captions, and never stores or logs what
 *    it checks. The only data written is a +1 on the attempt counter.
 *  - The app has no INTERNET permission, so nothing can leave the device.
 */
class BlockerService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    private val handler = Handler(Looper.getMainLooper())
    private val policy = BlockPolicy()
    private lateinit var prefs: Prefs
    private lateinit var overlay: BlockOverlay

    private var cfg = BlockerConfig(false, Mode.SHORT_FORM, emptySet(), emptySet(), true)
    internal var watched: Set<String> = emptySet()
        private set
    private var checkScheduled = false
    private var suppressUntil = 0L

    private val checkRunnable = Runnable {
        checkScheduled = false
        checkNow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = Prefs(this)
        overlay = BlockOverlay(this)
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        prefs.serviceStoppedAt = 0L
        reloadConfig()
        isRunning = true
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        if (key == null || key in Prefs.CONFIG_KEYS) reloadConfig()
    }

    private fun reloadConfig() {
        cfg = prefs.config()
        watched = Detector.watchedPackages(cfg)
        if (watched.isEmpty()) overlay.hide()
        serviceInfo?.let { serviceInfo = configure(it, watched, packageName) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in watched) return
        scheduleCheck(CHECK_DELAY_MS)
    }

    private fun scheduleCheck(delayMs: Long) {
        // Coalesce bursts of events (video players fire many) into one check.
        if (checkScheduled) return
        checkScheduled = true
        handler.postDelayed(checkRunnable, delayMs)
    }

    private fun checkNow() {
        if (!cfg.enabled) return
        val now = SystemClock.uptimeMillis()
        if (now < suppressUntil) {
            scheduleCheck(suppressUntil - now)
            return
        }
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg !in watched) return

        val verdict = Detector.evaluate(pkg, cfg, NodeProbe(root))
        if (verdict is Verdict.Block) block(pkg, verdict, root, now)
    }

    private fun block(pkg: String, verdict: Verdict.Block, root: AccessibilityNodeInfo, now: Long) {
        val decision = policy.decide(pkg, verdict, now)
        when (decision.action) {
            Action.LEAVE_SECTION -> {
                if (!tapEscape(root, verdict.escapeFullIds)) performGlobalAction(GLOBAL_ACTION_BACK)
            }
            Action.LEAVE_APP -> performGlobalAction(GLOBAL_ACTION_HOME)
        }
        val stats = if (decision.countAsNewAttempt) prefs.recordAttempt(verdict.category) else prefs.stats()
        if (decision.countAsNewAttempt) overlay.show(verdict.category, stats.today, stats.total)

        // Give the app a moment to react, then look again in case the user is still there.
        suppressUntil = now + SETTLE_MS
        scheduleCheck(SETTLE_MS + CHECK_DELAY_MS)
    }

    /** Taps e.g. Instagram's "Home" tab to leave Reels without leaving the app. */
    private fun tapEscape(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                var n: AccessibilityNodeInfo? = node
                var depth = 0
                while (n != null && depth < 4) {
                    if (n.isClickable && n.isVisibleToUser) {
                        return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    n = n.parent
                    depth++
                }
            }
        }
        return false
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hide()
        if (::prefs.isInitialized) {
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            // Remember that protection was switched off behind the app's back.
            if (prefs.enabled) prefs.serviceStoppedAt = System.currentTimeMillis()
        }
        super.onDestroy()
    }

    /** Element-ID-only view of the active window. See [ScreenProbe]. */
    private class NodeProbe(private val root: AccessibilityNodeInfo) : ScreenProbe {
        private val cache = HashMap<String, List<AccessibilityNodeInfo>>()
        private fun find(id: String) = cache.getOrPut(id) {
            root.findAccessibilityNodeInfosByViewId(id).filter { it.isVisibleToUser }
        }

        override fun isVisible(fullId: String) = find(fullId).isNotEmpty()
        override fun isSelected(fullId: String) = find(fullId).any { it.isSelected }
        override fun addressBarUrl(fullIds: List<String>): String? {
            for (id in fullIds) {
                val node = find(id).firstOrNull() ?: continue
                if (node.isFocused) return null // user is typing; don't interfere
                return node.text?.toString()
            }
            return null
        }
    }

    companion object {
        /** Narrows which apps' events the system delivers to this service. */
        fun configure(info: AccessibilityServiceInfo, watched: Set<String>, ownPackage: String): AccessibilityServiceInfo {
            if (watched.isEmpty()) {
                // Protection off: listen to nothing but our own app.
                info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                info.packageNames = arrayOf(ownPackage)
            } else {
                info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                info.packageNames = watched.sorted().toTypedArray()
            }
            return info
        }

        /** True while the system has the service bound (same process as the UI). */
        @Volatile
        var isRunning = false
            private set

        private const val CHECK_DELAY_MS = 200L
        private const val SETTLE_MS = 900L
    }
}
