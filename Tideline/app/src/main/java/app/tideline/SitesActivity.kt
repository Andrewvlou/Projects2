package app.tideline

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/** Edits the list of websites blocked in mode 3. */
class SitesActivity : Activity() {

    private lateinit var prefs: Prefs
    private val sites = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        sites += prefs.blockedSites.sorted()

        val input = EditText(this).apply {
            setHint(R.string.sites_input_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_DONE
            isSingleLine = true
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val add = Button(this, null, 0, R.style.PillButton).apply { setText(R.string.add) }
        val list = ListView(this)
        adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, sites) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup) =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(getColor(R.color.text_primary))
                    minHeight = dp(52)
                    setPadding(dp(20), 0, dp(20), 0)
                }
        }
        list.adapter = adapter

        fun submit() {
            val domain = UrlMatcher.normalizeDomain(input.text.toString())
            if (domain == null) {
                Toast.makeText(this, R.string.sites_invalid, Toast.LENGTH_SHORT).show()
                return
            }
            if (domain !in sites) {
                sites += domain
                sites.sort()
                save()
            }
            input.text.clear()
        }
        add.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        list.setOnItemClickListener { _, _, position, _ ->
            val site = sites[position]
            if (Strict.isActive(this, prefs)) {
                Toast.makeText(this, R.string.strict_no_unblock, Toast.LENGTH_SHORT).show()
                return@setOnItemClickListener
            }
            AlertDialog.Builder(this)
                .setMessage(getString(R.string.sites_remove, site))
                .setPositiveButton(R.string.remove) { _, _ ->
                    sites.remove(site)
                    save()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(8))
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10)
            })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(header(R.string.sites_title))
            addView(TextView(context).apply {
                setText(R.string.sites_hint)
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(20), 0, dp(20), dp(8))
            })
            addView(inputRow)
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    private fun save() {
        prefs.blockedSites = sites.toSet()
        adapter.notifyDataSetChanged()
    }
}
