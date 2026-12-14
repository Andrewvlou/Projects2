package app.unscroll

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Tiny 7-day bar chart of blocked attempts (today on the right). */
class WeekChart @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var days: List<Pair<LocalDate, Int>> = emptyList()
    private val density = resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        color = context.getColor(R.color.text_secondary)
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        color = context.getColor(R.color.text_primary)
    }
    private val rect = RectF()

    fun setData(data: List<Pair<LocalDate, Int>>) {
        days = data
        contentDescription = data.joinToString { (d, n) ->
            "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}: $n"
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (days.isEmpty()) return
        val max = days.maxOf { it.second }.coerceAtLeast(1)
        val labelH = labelPaint.textSize + 6 * density
        val valueH = valuePaint.textSize + 4 * density
        val chartTop = paddingTop + valueH
        val chartBottom = height - paddingBottom - labelH
        val slot = (width - paddingLeft - paddingRight) / days.size.toFloat()
        val barW = minOf(slot * 0.55f, 28 * density)
        val radius = 6 * density

        days.forEachIndexed { i, (date, n) ->
            val cx = paddingLeft + slot * i + slot / 2
            val h = if (n == 0) 4 * density else (chartBottom - chartTop) * n / max
            rect.set(cx - barW / 2, chartBottom - h, cx + barW / 2, chartBottom)
            barPaint.color = context.getColor(
                when {
                    n == 0 -> R.color.bar_empty
                    i == days.lastIndex -> R.color.brand_accent
                    else -> R.color.brand
                },
            )
            canvas.drawRoundRect(rect, radius, radius, barPaint)
            if (n > 0) canvas.drawText(n.toString(), cx, rect.top - 4 * density, valuePaint)
            val label = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            canvas.drawText(label, cx, height - paddingBottom - 2 * density, labelPaint)
        }
    }
}
