package net.wzmn.wrappli.manager

import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.util.UUID

/**
 * Admin broadcast: Wrappli holds the message; each installed Wrappli-made app fetches it and
 * posts a notification under **its own** icon (not Wrappli's). Optional ntfy topic for remote /
 * Telegram-bot delivery to every phone running this Wrappli.
 */
object EmpireBroadcast {
    data class Message(
        val id: String,
        val title: String,
        val body: String,
        val url: String?,
        val at: Long,
    )

    private const val PREFS = "empire_broadcast"
    private const val KEY_ID = "id"
    private const val KEY_TITLE = "title"
    private const val KEY_BODY = "body"
    private const val KEY_URL = "url"
    private const val KEY_AT = "at"
    private const val KEY_TOPIC = "ntfy_topic"
    private const val KEY_LAST_REMOTE = "last_remote_id"

    const val ACTION = "net.wzmn.wrappli.shell.action.EMPIRE_BROADCAST"
    private const val RECEIVER = SiteReports.READ_SITE_RECEIVER

    fun current(ctx: Context): Message? {
        val p = prefs(ctx)
        val id = p.getString(KEY_ID, null) ?: return null
        val title = p.getString(KEY_TITLE, null) ?: return null
        val body = p.getString(KEY_BODY, null) ?: return null
        return Message(id, title, body, p.getString(KEY_URL, null), p.getLong(KEY_AT, 0L))
    }

    fun bundle(ctx: Context): Bundle? {
        val m = current(ctx) ?: return null
        return Bundle().apply {
            putString("id", m.id)
            putString("title", m.title)
            putString("body", m.body)
            m.url?.let { putString("url", it) }
            putLong("at", m.at)
        }
    }

    /**
     * Saves [title]/[body] and asks every installed Wrappli app to show it with that app's icon.
     * @return how many apps were pinged.
     */
    fun send(ctx: Context, title: String, body: String, url: String? = null): Int {
        val t = title.trim().take(120)
        val b = body.trim().take(2000)
        if (t.isEmpty() && b.isEmpty()) return 0
        val id = UUID.randomUUID().toString()
        prefs(ctx).edit()
            .putString(KEY_ID, id)
            .putString(KEY_TITLE, t.ifEmpty { ctx.getString(R.string.bcast_default_title) })
            .putString(KEY_BODY, b.ifEmpty { t })
            .putString(KEY_URL, url?.trim()?.takeIf { it.startsWith("https://") })
            .putLong(KEY_AT, System.currentTimeMillis())
            .apply()
        return fanOut(ctx)
    }

    /** Pings installed apps to fetch [current] from Wrappli and notify. */
    fun fanOut(ctx: Context): Int {
        if (current(ctx) == null) return 0
        var n = 0
        for (r in AppStore.all(ctx)) {
            if (!PushListenerService.isInstalled(ctx, r.packageName)) continue
            runCatching {
                ctx.sendBroadcast(Intent(ACTION).setClassName(r.packageName, RECEIVER))
                n++
            }
        }
        return n
    }

    fun ntfyTopic(ctx: Context): String =
        prefs(ctx).getString(KEY_TOPIC, null).orEmpty()

    fun setNtfyTopic(ctx: Context, topic: String) {
        val t = topic.trim().removePrefix("https://ntfy.sh/").removePrefix("http://ntfy.sh/").trim('/')
        prefs(ctx).edit().putString(KEY_TOPIC, t.take(120)).apply()
        BroadcastRemote.schedule(ctx)
    }

    fun lastRemoteId(ctx: Context): String? = prefs(ctx).getString(KEY_LAST_REMOTE, null)
    fun setLastRemoteId(ctx: Context, id: String) {
        prefs(ctx).edit().putString(KEY_LAST_REMOTE, id).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
