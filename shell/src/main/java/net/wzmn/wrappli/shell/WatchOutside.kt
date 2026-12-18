package net.wzmn.wrappli.shell

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast

/**
 * Protected video (Netflix and similar) needs Widevine levels Android's WebView does not have.
 * Desktop site only changes how the page looks; it cannot make those titles play inside the app.
 * This opens the site's own app when installed, else the phone's browser (Chrome), which may.
 */
object WatchOutside {
    private const val PREFS = "wrappli"
    private const val KEY_ASKED = "watchOutsideAsked"

    /** Hosts where in-app play is known to fail for DRM, even with a desktop browser identity. */
    private val DRM_HOSTS = listOf(
        "netflix.com", "nflxso.net", "nflximg.net",
        "disneyplus.com", "primevideo.com", "amazon.com",
        "hulu.com", "max.com", "play.hbomax.com",
        "spotify.com", "tv.apple.com",
    )

    fun isDrmSite(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return DRM_HOSTS.any { h == it || h.endsWith(".$it") }
    }

    /** Watch / play URLs where handing off is most useful. */
    fun isWatchUrl(url: Uri): Boolean {
        if (!isDrmSite(url.host)) return false
        val path = url.path.orEmpty().lowercase()
        return path.contains("/watch") || path.contains("/video") || path.contains("/play") ||
            path.contains("/title/") || "watch" in url.getQueryParameterNames()
    }

    /**
     * Opens [url] in the site's Android app when one is installed, otherwise in a browser.
     * @return true if something opened.
     */
    fun open(activity: Activity, url: Uri): Boolean {
        val app = preferredApp(activity, url)
        if (app != null && launch(activity, url, app)) return true
        return launchBrowser(activity, url)
    }

    /**
     * Once per app: when the user opens a watch URL, offer to leave for video.
     * @return true if a dialog was shown (caller should not load the URL itself).
     */
    fun maybeAsk(activity: Activity, url: Uri, openHere: () -> Unit): Boolean {
        if (!isWatchUrl(url)) return false
        val prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED, false)) return false
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        val app = preferredApp(activity, url)
        val title = if (app != null) activity.getString(R.string.watch_outside_title_app, app.label)
        else activity.getString(R.string.watch_outside_title_browser)
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(R.string.watch_outside_message)
            .setPositiveButton(if (app != null) R.string.watch_outside_open_app else R.string.watch_outside_open_browser) { _, _ ->
                if (!open(activity, url)) Toast.makeText(activity, R.string.watch_outside_failed, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.watch_outside_stay) { _, _ -> openHere() }
            .setOnCancelListener { openHere() }
            .show()
        return true
    }

    private data class App(val pkg: String, val label: String)

    private fun preferredApp(activity: Activity, url: Uri): App? {
        val pm = activity.packageManager
        val browsers = browserPackages(pm)
        val own = activity.packageName
        val handlers = try {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
        } catch (_: Exception) {
            emptyList()
        }
        return handlers.map { it.activityInfo }
            .filter { it.packageName != own && it.packageName !in browsers }
            .distinctBy { it.packageName }
            .map { App(it.packageName, it.applicationInfo.loadLabel(pm).toString()) }
            .firstOrNull()
            ?: netflixFallback(pm)
    }

    /** Netflix often only registers deep links; still prefer its app for any netflix.com URL. */
    private fun netflixFallback(pm: PackageManager): App? {
        val pkg = "com.netflix.mediaclient"
        return try {
            val info = pm.getApplicationInfo(pkg, 0)
            App(pkg, info.loadLabel(pm).toString())
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun browserPackages(pm: PackageManager): Set<String> = try {
        pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_DEFAULT_ONLY,
        ).map { it.activityInfo.packageName }.toSet()
    } catch (_: Exception) {
        emptySet()
    }

    private fun launch(activity: Activity, url: Uri, app: App): Boolean {
        var flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) flags = flags or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER
        return try {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app.pkg).addFlags(flags),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun launchBrowser(activity: Activity, url: Uri): Boolean = try {
        activity.startActivity(
            Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
