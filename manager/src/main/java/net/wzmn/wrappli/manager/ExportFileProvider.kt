package net.wzmn.wrappli.manager

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Serves APKs from [cache/export] for the share sheet. A plain [androidx.core.content.FileProvider]
 * failed on some phones with "Missing android.support.FILE_PROVIDER_PATHS meta-data" even when the
 * meta-data was in the APK, so this provider does not rely on that XML.
 */
class ExportFileProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun attachInfo(context: Context, info: ProviderInfo) {
        check(!info.exported) { "Provider must not be exported" }
        check(info.grantUriPermissions) { "Provider must grant uri permissions" }
        super.attachInfo(context, info)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        require(mode == "r") { "read-only" }
        val name = requireNotNull(uri.lastPathSegment) { "no file" }
        require(name == File(name).name && '/' !in name && '\\' !in name) { "bad name" }
        val dir = File(context!!.cacheDir, "export").canonicalFile
        val file = File(dir, name).canonicalFile
        require(file.parentFile == dir && file.isFile) { "not an export file" }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    companion object {
        fun authority(context: Context) = "${context.packageName}.files"
        fun uriFor(context: Context, file: File): Uri =
            Uri.Builder().scheme("content").authority(authority(context)).appendPath(file.name).build()
    }
}
