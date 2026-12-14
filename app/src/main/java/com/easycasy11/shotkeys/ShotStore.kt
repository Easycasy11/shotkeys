package com.easycasy11.shotkeys

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves, lists and deletes screenshots. Everything stays on the device. */
object ShotStore {

    private fun dir(c: Context): File {
        val d = File(c.filesDir, "shots")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun newName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "shot_$stamp.png"
    }

    /** Writes the PNG into app storage and returns the file. */
    fun saveToApp(context: Context, bitmap: Bitmap, name: String = newName()): File? {
        return try {
            val f = File(dir(context), name)
            FileOutputStream(f).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            f
        } catch (e: Exception) {
            null
        }
    }

    /** Also puts the picture in the phone's own gallery (Pictures/ShotKeys). */
    fun saveToDeviceGallery(context: Context, bitmap: Bitmap, name: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ShotKeys")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val target = File(pictures, "ShotKeys")
                if (!target.exists()) target.mkdirs()
                val f = File(target, name)
                FileOutputStream(f).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), arrayOf("image/png"), null)
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    fun list(context: Context): List<File> {
        val files = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".png") } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }
    }

    fun load(file: File): Bitmap? {
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            null
        }
    }

    fun delete(file: File): Boolean = try {
        file.delete()
    } catch (e: Exception) {
        false
    }

    fun uriFor(context: Context, file: File): Uri = ShotProvider.uriFor(context, file)
}
