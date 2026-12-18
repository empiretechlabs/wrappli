package net.wzmn.wrappli.shell

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * `intent://…#Intent;…;package=…;S.browser_fallback_url=…;end` links: sites use them to open
 * their own Android app (Netflix "Open App", Facebook, …). Try that app first; only if it is
 * missing, use the HTTPS fallback (often the Play Store page).
 */
object IntentLinks {
    /** HTTPS fallback only (for callers that still load it in the WebView). */
    fun fallback(url: Uri): String? = try {
        Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
    } catch (_: Exception) {
        null
    }

    /**
     * Opens the target app when installed. @return true if something was started (app or store /
     * fallback). false = caller may load [fallback] in the WebView.
     */
    fun open(activity: Activity, url: Uri): Boolean {
        val intent = try {
            Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } catch (_: Exception) {
            return false
        }
        // Prefer the named package (Netflix, etc.).
        if (launch(activity, Intent(intent))) return true
        // Same link without a forced package, in case visibility blocked the first try.
        if (intent.`package` != null) {
            val loose = Intent(intent).setPackage(null)
            if (launch(activity, loose)) return true
        }
        // Package known but no matching activity: open its launcher if installed.
        intent.`package`?.let { pkg ->
            val launch = activity.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launch(activity, launch)) return true
            }
        }
        // Missing app: Play Store / web fallback outside, so "Open App" reaches the store app.
        val fallback = intent.getStringExtra("browser_fallback_url")
            ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        if (fallback != null) {
            return launch(activity, Intent(Intent.ACTION_VIEW, Uri.parse(fallback)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        intent.`package`?.let { pkg ->
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch(activity, market)) return true
            return launch(
                activity,
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        return false
    }

    private fun launch(activity: Activity, intent: Intent): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            intent.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
        }
        activity.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        // REQUIRE_NON_BROWSER can refuse a store/browser-only target: try once without it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && intent.flags and Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER != 0) {
            intent.flags = intent.flags and Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER.inv()
            return try {
                activity.startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
        false
    } catch (_: SecurityException) {
        false
    }
}
