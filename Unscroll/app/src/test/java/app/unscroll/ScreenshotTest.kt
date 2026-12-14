package app.unscroll

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders screens to PNG for a visual check. Run with -Dunscroll.screenshots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1600dp-xhdpi")
class ScreenshotTest {

    private fun save(v: View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val out = File(System.getProperty("unscroll.out", "build/screens"), "$name.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(name: String, night: Boolean) {
        assumeTrue(System.getProperty("unscroll.screenshots") == "true")
        if (night) RuntimeEnvironment.setQualifiers("+night")
        val ctx: Context = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        val p = Prefs(ctx)
        p.enabled = true
        p.mode = Mode.APPS_AND_SITES
        repeat(5) { p.recordAttempt(Category.INSTAGRAM_REELS) }
        repeat(3) { p.recordAttempt(Category.YOUTUBE_SHORTS) }
        repeat(2) { p.recordAttempt(Category.TIKTOK, java.time.LocalDate.now().minusDays(1)) }
        repeat(6) { p.recordAttempt(Category.INSTAGRAM_REELS, java.time.LocalDate.now().minusDays(3)) }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = a.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(3200, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 822, 3200)
        save(root, name)
    }

    @Test fun mainLight() = shoot("main_light", false)
    @Test fun mainDark() = shoot("main_dark", true)
}
