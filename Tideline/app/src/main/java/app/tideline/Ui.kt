package app.tideline

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

internal fun Context.dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

/** Launchable apps (visible to us through the <queries> element in the manifest). */
internal fun Context.launcherActivities(): List<ResolveInfo> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return if (Build.VERSION.SDK_INT >= 33) {
        packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(intent, 0)
    }
}

internal fun Context.installedLauncherPackages(): Set<String> =
    launcherActivities().map { it.activityInfo.packageName }.toSet()

/** Simple screen header with a back button, for the secondary screens. */
internal fun Activity.header(title: Int): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(8), dp(8), dp(16), dp(8))
    addView(TextView(context).apply {
        text = "‹"
        textSize = 30f
        gravity = Gravity.CENTER
        setTextColor(getColor(R.color.text_primary))
        contentDescription = getString(R.string.back)
        minWidth = dp(48)
        minHeight = dp(48)
        setOnClickListener { finish() }
    })
    addView(TextView(context).apply {
        setText(title)
        textSize = 22f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(getColor(R.color.text_primary))
        setPadding(dp(4), 0, 0, 0)
    })
}
