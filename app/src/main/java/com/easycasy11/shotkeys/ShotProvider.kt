package com.easycasy11.shotkeys

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.widget.Toast
import java.io.File
import java.io.FileNotFoundException

/**
 * Tiny read-only content provider so other apps (share sheet, gallery apps) can
 * open a screenshot file without us handing out a file:// path.
 */
class ShotProvider : ContentProvider() {

    companion object {
        fun uriFor(context: Context, file: File): Uri =
            Uri.parse("content://${context.packageName}.shots/${file.name}")
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val name = uri.lastPathSegment ?: throw FileNotFoundException("no file name")
        if (name.contains('/') || name.contains("..")) throw FileNotFoundException("bad name")
        val ctx = context ?: throw FileNotFoundException("no context")
        val file = File(File(ctx.filesDir, "shots"), name)
        if (!file.exists()) throw FileNotFoundException("missing $name")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/png"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

/** Small bitmap and share helpers. */
object Utils {

    fun toast(context: Context, message: String) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            // ignore
        }
    }

    fun shareImage(context: Context, file: File, chooserTitle: String) {
        try {
            val uri = ShotProvider.uriFor(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            toast(context, "…")
        }
    }
}
