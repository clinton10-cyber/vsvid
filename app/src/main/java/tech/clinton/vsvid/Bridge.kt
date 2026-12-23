package tech.clinton.vsvid

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.File

/** Native calls the web page makes: start/stop the background service, and save the finished video to Downloads. */
class Bridge(private val ctx: Context) {

    @JavascriptInterface
    fun recording(on: Boolean) {
        RecordService.set(ctx, on)
    }

    @JavascriptInterface
    fun save(name: String, base64: String, mime: String): Boolean {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val type = if (mime.isBlank()) "video/webm" else mime
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, type)
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/VSVid")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                ctx.contentResolver.update(uri, values, null, null)
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VSVid")
                dir.mkdirs()
                File(dir, name).writeBytes(bytes)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
