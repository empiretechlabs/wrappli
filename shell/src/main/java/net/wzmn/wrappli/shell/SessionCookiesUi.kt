package net.wzmn.wrappli.shell

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.webkit.CookieManager
import android.webkit.WebView
import net.wzmn.wrappli.webmanifest.SessionCookies

/**
 * Paste session cookies from the page menu so the site can open already signed in. Kept in this
 * app (and in Wrappli when it is available); applied before the next page load.
 */
internal object SessionCookiesUi {
    private const val KEY = "sessionCookies"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("wrappli", Context.MODE_PRIVATE)

    /** Paste kept here, or null. */
    fun raw(ctx: Context): String? = prefs(ctx).getString(KEY, null)?.takeIf { it.isNotEmpty() }

    fun save(ctx: Context, text: String?) {
        val n = SessionCookies.normalize(text)
        prefs(ctx).edit().apply {
            if (n == null) remove(KEY) else putString(KEY, n)
        }.apply()
    }

    /** Puts [raw] into the WebView cookie jar for [siteUrl]. */
    fun apply(raw: String?, siteUrl: String, web: WebView?) {
        val text = SessionCookies.normalize(raw) ?: return
        val rows = SessionCookies.parse(text, siteUrl)
        if (rows.isEmpty()) return
        val cm = CookieManager.getInstance()
        for (row in rows) cm.setCookie(row.url, row.setCookie)
        cm.flush()
        web?.let { cm.setAcceptThirdPartyCookies(it, true) }
    }

    /** Expires cookies from a previous paste so a Clear does something visible. */
    fun clearApplied(raw: String?, siteUrl: String) {
        val text = SessionCookies.normalize(raw) ?: return
        val rows = SessionCookies.parse(text, siteUrl)
        val cm = CookieManager.getInstance()
        for (row in rows) {
            val name = row.setCookie.substringBefore('=', "").trim()
            if (name.isEmpty()) continue
            cm.setCookie(row.url, "$name=; Max-Age=0; Path=/")
        }
        cm.flush()
    }

    /**
     * Dialog to paste or clear. [onSave] receives the new paste (null = cleared) after it is kept
     * locally; the caller syncs Wrappli and reloads.
     */
    fun show(activity: Activity, siteUrl: String, initial: String?, onSave: (String?) -> Unit) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val subColor = activity.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary)).let { a ->
            try { a.getColorStateList(0) } finally { a.recycle() }
        }
        val field = EditText(activity).apply {
            setText(initial.orEmpty())
            hint = activity.getString(R.string.session_cookies_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 5
            maxLines = 12
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(activity).apply {
                setText(R.string.session_cookies_help)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                subColor?.let(::setTextColor)
            })
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.session_cookies)
            .setView(box)
            .setPositiveButton(R.string.session_cookies_apply) { _, _ ->
                val next = SessionCookies.normalize(field.text?.toString())
                val prev = initial
                if (prev != null && prev != next) clearApplied(prev, siteUrl)
                save(activity, next)
                onSave(next)
            }
            .setNeutralButton(R.string.session_cookies_clear) { _, _ ->
                clearApplied(initial ?: raw(activity), siteUrl)
                save(activity, null)
                onSave(null)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
