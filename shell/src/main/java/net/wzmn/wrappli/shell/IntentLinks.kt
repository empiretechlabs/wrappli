package net.wzmn.wrappli.shell

import android.content.Intent
import android.net.Uri

/**
 * `intent://…#Intent;…;S.browser_fallback_url=…;end` links, which sites use to open their own
 * Android app (Facebook sends story links there when it sees an in-app browser). Like Chrome
 * without that app, we go to the link's fallback web address instead, in this app. The intent
 * itself is only read, never started — so Netflix stays in this app instead of jumping to the
 * phone Netflix app.
 */
object IntentLinks {
    fun fallback(url: Uri): String? = try {
        Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
    } catch (_: Exception) {
        null
    }
}
