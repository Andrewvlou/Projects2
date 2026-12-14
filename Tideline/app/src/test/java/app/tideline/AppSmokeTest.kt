package app.tideline

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper

/** Runs the real screens, service and overlay on a simulated Android to catch crashes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppSmokeTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Before fun clean() {
        ctx.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun mainScreenStartsOffAndModesWork() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val sw = a.findViewById<Switch>(R.id.master_switch)
        assertFalse(sw.isChecked)
        assertTrue(a.findViewById<TextView>(R.id.status).text.toString().startsWith("Off"))

        a.findViewById<View>(R.id.mode3).performClick()
        assertEquals(Mode.APPS_AND_SITES, Prefs(ctx).mode)
        assertTrue(a.findViewById<RadioButton>(R.id.mode3_radio).isChecked)
        assertTrue(a.findViewById<View>(R.id.mode3).isSelected)

        a.findViewById<View>(R.id.mode1).performClick()
        assertEquals(Mode.SHORT_FORM, Prefs(ctx).mode)
        assertFalse(a.findViewById<RadioButton>(R.id.mode3_radio).isChecked)

        // Bottom navigation switches pages.
        a.findViewById<View>(R.id.nav_stats).performClick()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.page_stats).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.page_home).visibility)
        a.findViewById<View>(R.id.nav_settings).performClick()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.page_settings).visibility)
    }

    @Test fun turningOnWithoutAccessShowsDisclosureFirst() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.findViewById<Switch>(R.id.master_switch).performClick()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)
        assertFalse(Prefs(ctx).enabled) // nothing changes until the user agrees
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        assertTrue(Prefs(ctx).enabled)
        val next = shadowOf(a).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, next.action)
    }

    @Test fun turningOffRequiresWaiting() {
        Prefs(ctx).enabled = true
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val sw = a.findViewById<Switch>(R.id.master_switch)
        assertTrue(sw.isChecked)
        sw.performClick()
        ShadowLooper.idleMainLooper()
        assertTrue("switch must stay on until confirmed", sw.isChecked)
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        val off = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
        assertFalse(off.isEnabled)
        ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.SECONDS)
        assertFalse("still counting down after 5s", off.isEnabled)
        repeat(30) { ShadowLooper.idleMainLooper(250, java.util.concurrent.TimeUnit.MILLISECONDS) }
        assertTrue("text=" + off.text + " showing=" + dialog.isShowing + " same=" + (dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE) === off), off.isEnabled)
        off.performClick()
        ShadowLooper.idleMainLooper()
        assertFalse(Prefs(ctx).enabled)
    }

    @Test fun strictModeLocksProtectionOn() {
        val p = Prefs(ctx)
        p.mode = Mode.APPS
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.findViewById<View>(R.id.strict_1h).performClick()
        ShadowAlertDialog.getLatestAlertDialog().getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        assertTrue(p.enabled)
        assertTrue(Strict.isActive(ctx, p))
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.strict_banner).visibility)

        // Can't turn off...
        val sw = a.findViewById<Switch>(R.id.master_switch)
        sw.performClick()
        ShadowLooper.idleMainLooper()
        assertTrue(sw.isChecked)
        assertTrue(p.enabled)
        // ...can't lower the mode, but can raise it.
        a.findViewById<View>(R.id.mode1).performClick()
        assertEquals(Mode.APPS, p.mode)
        a.findViewById<View>(R.id.mode3).performClick()
        assertEquals(Mode.APPS_AND_SITES, p.mode)
        // ...can't turn off the browser check.
        a.findViewById<Switch>(R.id.opt_browsers).performClick()
        ShadowLooper.idleMainLooper()
        assertTrue(p.checkBrowsers)
    }

    @Test fun counterShowsAttempts() {
        val p = Prefs(ctx)
        repeat(3) { p.recordAttempt(Category.INSTAGRAM_REELS) }
        p.recordAttempt(Category.YOUTUBE_SHORTS)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals("4", a.findViewById<TextView>(R.id.count_today).text.toString())
        assertEquals(2, a.findViewById<LinearLayout>(R.id.breakdown).childCount)
        assertEquals("4", a.findViewById<TextView>(R.id.count_today).text.toString())
        assertEquals(3, p.stats().perCategory[Category.INSTAGRAM_REELS])
    }

    @Test fun appPickerAndSitesScreensWork() {
        Robolectric.buildActivity(AppPickerActivity::class.java).setup().destroy()

        val s = Robolectric.buildActivity(SitesActivity::class.java).setup().get()
        val root = s.window.decorView
        val input = findAll(root, EditText::class.java).single()
        input.setText("https://www.Reddit.com/r/all")
        findAll(root, Button::class.java).single().performClick()
        assertTrue("reddit.com" in Prefs(ctx).blockedSites)
        input.setText("not a website")
        findAll(root, Button::class.java).single().performClick()
        assertFalse(Prefs(ctx).blockedSites.any { it.contains(" ") })
    }

    @Test fun serviceListensOnlyToGuardedApps() {
        val controller = Robolectric.buildService(BlockerService::class.java).create()
        val service = controller.get()
        connect(service)
        // Protection off: listens to nothing else.
        val offInfo = BlockerService.configure(android.accessibilityservice.AccessibilityServiceInfo(), service.watched, ctx.packageName)
        assertEquals(listOf(ctx.packageName), offInfo.packageNames.toList())
        assertTrue(service.watched.isEmpty())

        Prefs(ctx).enabled = true
        val onInfo = BlockerService.configure(android.accessibilityservice.AccessibilityServiceInfo(), service.watched, ctx.packageName)
        assertEquals(service.watched, onInfo.packageNames.toSet())
        val watched = service.watched
        assertTrue("com.instagram.android" in watched)
        assertTrue("com.google.android.youtube" in watched)
        assertFalse("com.android.settings" in watched)
        assertFalse(watched.any { it.contains("bank") || it == "com.google.android.gm" })

        Prefs(ctx).mode = Mode.APPS
        Prefs(ctx).blockedApps = setOf("com.reddit.frontpage")
        assertTrue("com.reddit.frontpage" in service.watched)

        // Stopped while protection is on -> remembered for the tamper notice.
        controller.destroy()
        assertTrue(Prefs(ctx).serviceStoppedAt > 0)
    }

    @Test fun overlayShowsAndHides() {
        val service = Robolectric.buildService(BlockerService::class.java).create().get()
        val overlay = BlockOverlay(service)
        overlay.show(Category.INSTAGRAM_REELS, 3, 10)
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        overlay.hide() // idempotent
    }

    private fun connect(service: AccessibilityService) {
        val m = AccessibilityService::class.java.getDeclaredMethod("onServiceConnected")
        m.isAccessible = true
        m.invoke(service)
    }

    private fun <T : View> findAll(v: View, cls: Class<T>): List<T> {
        val out = ArrayList<T>()
        if (cls.isInstance(v)) out += cls.cast(v)!!
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) out += findAll(v.getChildAt(i), cls)
        return out
    }
}
