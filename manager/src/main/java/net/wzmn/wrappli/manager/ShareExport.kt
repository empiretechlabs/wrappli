package net.wzmn.wrappli.manager

import android.content.Context

/** File names and captions when sharing a built APK. */
object ShareExport {
    /** Safe base name for the share sheet (no path separators). */
    fun baseName(label: String): String =
        label.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_').ifEmpty { "app" }.take(40)

    /** Caption that travels with the APK in WhatsApp / Telegram. */
    fun shareCaption(ctx: Context, label: String, startUrl: String): String =
        ctx.getString(R.string.main_share_caption, label, startUrl)
}
