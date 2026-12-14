package app.tideline

import android.app.Activity
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

/** Lets the user choose which whole apps are blocked in modes 2 and 3. */
class AppPickerActivity : Activity() {

    private data class AppRow(val pkg: String, val label: String, val icon: Drawable?)

    private lateinit var prefs: Prefs
    private val selected = HashSet<String>()
    private var rows: List<AppRow> = emptyList()
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var adapter: BaseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        selected += prefs.blockedApps

        val list = ListView(this).apply {
            divider = null
            setPadding(dp(8), 0, dp(8), dp(16))
            clipToPadding = false
        }
        val loading = TextView(this).apply {
            setText(R.string.loading)
            gravity = Gravity.CENTER
            setPadding(0, dp(32), 0, 0)
            setTextColor(getColor(R.color.text_secondary))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(header(R.string.pick_apps_title))
            addView(TextView(context).apply {
                setText(R.string.pick_apps_hint)
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(20), 0, dp(20), dp(8))
            })
            addView(loading)
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)

        adapter = object : BaseAdapter() {
            override fun getCount() = rows.size
            override fun getItem(position: Int) = rows[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val row = (convertView as? LinearLayout) ?: newRow()
                val item = rows[position]
                (row.getChildAt(0) as ImageView).setImageDrawable(item.icon)
                (row.getChildAt(1) as TextView).text = item.label
                (row.getChildAt(2) as CheckBox).isChecked = item.pkg in selected
                return row
            }
        }
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val pkg = rows[position].pkg
            if (pkg in selected && Strict.isActive(this, prefs)) {
                Toast.makeText(this, R.string.strict_no_unblock, Toast.LENGTH_SHORT).show()
                return@setOnItemClickListener
            }
            if (!selected.add(pkg)) selected.remove(pkg)
            prefs.blockedApps = selected
            adapter.notifyDataSetChanged()
        }

        executor.execute {
            val pm = packageManager
            val loaded = launcherActivities()
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName !in Rules.neverBlock }
                .map { AppRow(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
                .sortedWith(
                    compareByDescending<AppRow> { it.pkg in selected || it.pkg in Rules.suggestedBlockedApps }
                        .thenBy { it.label.lowercase() },
                )
            main.post {
                if (isDestroyed) return@post
                rows = loaded
                loading.visibility = View.GONE
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun newRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(60)
        setPadding(dp(12), dp(6), dp(4), dp(6))
        addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(TextView(context).apply {
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(14), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(CheckBox(context).apply {
            isClickable = false
            isFocusable = false
        })
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
