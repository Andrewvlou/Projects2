package app.tideline

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A small notification-style card shown for a couple of seconds after a block.
 * It is deliberately NOT touchable and does not cover the screen: touches pass straight
 * through to whatever is underneath, so it can never capture input from another app.
 */
class BlockOverlay(private val service: AccessibilityService) {

    private val wm = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val hideRunnable = Runnable { hide() }

    fun show(category: Category, today: Int, total: Int) {
        hide()
        val ctx = service
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(ctx.getColor(R.color.card))
            }
            elevation = dp(12).toFloat()
        }
        card.addView(ImageView(ctx).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = null
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        card.addView(text(ctx.getString(R.string.overlay_title, category.label), 18f, true, R.color.text_primary).apply {
            setPadding(0, dp(10), 0, dp(4))
        })
        card.addView(text(ctx.getString(R.string.overlay_body), 14f, false, R.color.text_secondary))
        card.addView(text(ctx.resources.getQuantityString(R.plurals.overlay_count, today, today, total), 15f, true, R.color.brand_accent).apply {
            setPadding(0, dp(10), 0, 0)
        })

        val root = LinearLayout(ctx).apply {
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = dp(32)
        }
        try {
            wm.addView(root, lp)
            view = root
            handler.postDelayed(hideRunnable, SHOW_MS)
        } catch (_: RuntimeException) {
            // Window could not be added (e.g. during a configuration change); blocking still worked.
            view = null
        }
    }

    private fun text(s: String, sizeSp: Float, bold: Boolean, colorRes: Int) = TextView(service).apply {
        text = s
        textSize = sizeSp
        gravity = Gravity.CENTER
        setTextColor(service.getColor(colorRes))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    fun hide() {
        handler.removeCallbacks(hideRunnable)
        val v = view ?: return
        view = null
        try {
            wm.removeViewImmediate(v)
        } catch (_: RuntimeException) {
            // Already gone.
        }
    }

    private companion object {
        const val SHOW_MS = 2_600L
    }
}
