package net.wzmn.wrappli.shell

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log

/**
 * Wrappli admin broadcast: fetched from the verified manager, then posted as a notification from
 * **this** app (launcher name + icon in the shade), not from Wrappli.
 */
object EmpireNotify {
    private const val CHANNEL = "empire_broadcast"
    private const val PREFS = "empire_broadcast"
    private const val KEY_SEEN = "seen_id"
    private const val TAG = "EmpireNotify"

    fun fetchAndShow(ctx: Context) {
        val app = ctx.applicationContext
        val config = ShellConfig.load(app)
        val b = ManagerLink(app, config).call("empireBroadcast") ?: return
        val id = b.getString("id") ?: return
        val title = b.getString("title").orEmpty()
        val body = b.getString("body").orEmpty()
        if (title.isEmpty() && body.isEmpty()) return
        val seen = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SEEN, null)
        if (id == seen) return
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SEEN, id).apply()
        show(app, config, id, title.ifEmpty { config.name }, body, b.getString("url"))
    }

    private fun show(ctx: Context, config: ShellConfig, id: String, title: String, body: String, url: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.i(TAG, "notifications permission off; skip broadcast")
            return
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.empire_broadcast_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        url?.let(Uri::parse)?.takeIf { it.scheme.equals("https", true) }?.let { open.data = it }
        val nid = id.hashCode()
        val builder = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(NotificationIcon.get(ctx))
            .setContentTitle(title.take(120))
            .setContentText(body.take(500))
            .setStyle(Notification.BigTextStyle().bigText(body.take(2000)))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(ctx, nid, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        NotificationIcon.color?.let(builder::setColor)
        runCatching { nm.notify("empire", nid, builder.build()) }
            .onFailure { Log.w(TAG, "notify: $it") }
    }
}
