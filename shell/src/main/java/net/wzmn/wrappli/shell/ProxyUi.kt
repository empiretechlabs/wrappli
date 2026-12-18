package net.wzmn.wrappli.shell

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import net.wzmn.wrappli.webmanifest.ProxySetting

/**
 * One-line proxy from the page ⋮ menu: `host:port`, `user:pass@host:port`, or
 * `socks5://user:pass@host:port`. Same format as Wrappli → Advanced → Proxy.
 */
internal object ProxyUi {
    /**
     * Dialog to set or clear. [onSave] gets the normalized value (null = cleared) after Apply /
     * Clear; the caller syncs Wrappli and reloads through the proxy.
     */
    fun show(activity: Activity, initial: String?, onSave: (String?) -> Unit) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val subColor = activity.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary)).let { a ->
            try { a.getColorStateList(0) } finally { a.recycle() }
        }
        val field = EditText(activity).apply {
            setText(initial.orEmpty())
            hint = activity.getString(R.string.proxy_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            maxLines = 2
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(activity).apply {
                setText(R.string.proxy_help)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                subColor?.let(::setTextColor)
            })
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.proxy_title)
            .setView(box)
            .setPositiveButton(R.string.proxy_apply) { _, _ ->
                onSave(ProxySetting.normalize(field.text?.toString()))
            }
            .setNeutralButton(R.string.proxy_clear) { _, _ -> onSave(null) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
