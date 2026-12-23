package tech.clinton.vsvid

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.File
import java.io.FileOutputStream

/**
 * Native calls the web page makes: start/stop the background service, and save the finished video.
 *
 * Saving never goes through one big string any more. The page sends the video in pieces into a temp file in the
 * app's own cache (needs no permission), then we copy it to Downloads/VSVid. If that fails for any reason, the
 * person is asked where to save it with the system file picker, which also needs no permission. The page is told
 * the real reason through window.__saved(ok, message).
 */
class Bridge(private val a: Activity) {
    private var tmp: File? = null
    private var out: FileOutputStream? = null
    private var name = "coding-video.webm"
    private var mime = "video/webm"

    @JavascriptInterface
    fun recording(on: Boolean) {
        RecordService.set(a, on)
    }

    @JavascriptInterface
    fun begin(fileName: String, mimeType: String): Boolean = try {
        out?.close()
        name = fileName.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "coding-video.webm" }
        mime = mimeType.substringBefore(';').trim().ifBlank { if (name.endsWith(".mp4")) "video/mp4" else "video/webm" }
        val f = File(a.cacheDir, "vsvid-save.tmp"); tmp = f; out = FileOutputStream(f); true
    } catch (e: Exception) { report(false, "Could not start saving: " + describe(e)); false }

    @JavascriptInterface
    fun chunk(b64: String): Boolean = try { out?.write(Base64.decode(b64, Base64.DEFAULT)); out != null } catch (e: Exception) { report(false, "Could not write the video: " + describe(e)); false }

    /** Copies the finished temp file to Downloads/VSVid; the result comes back through window.__saved. */
    @JavascriptInterface
    fun finish() {
        try { out?.flush(); out?.close() } catch (_: Exception) {}
        out = null
        Thread {
            val err = toDownloads()
            if (err == null) report(true, "Downloads/VSVid: $name")
            else askWhere(err)
        }.start()
    }

    /** Old one-shot call, kept so an old page still works. */
    @JavascriptInterface
    fun save(fileName: String, base64: String, mimeType: String): Boolean {
        return try {
            if (!begin(fileName, mimeType)) return false
            out?.write(Base64.decode(base64, Base64.DEFAULT)); finish(); true
        } catch (e: Throwable) { report(false, "Could not save: " + describe(e)); false }
    }

    private fun describe(e: Throwable) = (e.javaClass.simpleName + ": " + (e.message ?: "")).trim().take(160)

    private fun toDownloads(): String? {
        val f = tmp ?: return "Nothing to save"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/VSVid")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return "Android would not create the file in Downloads"
                try {
                    val os = a.contentResolver.openOutputStream(uri) ?: return "Android would not open the file in Downloads"
                    os.use { o -> f.inputStream().use { it.copyTo(o) } }
                    values.clear(); values.put(MediaStore.Downloads.IS_PENDING, 0); a.contentResolver.update(uri, values, null, null)
                } catch (e: Exception) { try { a.contentResolver.delete(uri, null, null) } catch (_: Exception) {}; throw e }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VSVid")
                if (!dir.exists() && !dir.mkdirs()) return "Storage permission is off, so Downloads cannot be written"
                f.copyTo(File(dir, name), overwrite = true)
            }
            null
        } catch (e: Exception) { describe(e) }
    }

    private fun askWhere(reason: String) {
        pendingReason = reason
        a.runOnUiThread {
            try {
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name)
                a.startActivityForResult(i, REQ_SAVE_AS)
            } catch (e: Exception) { report(false, "Could not save to Downloads ($reason) and the file picker would not open.") }
        }
    }
    private var pendingReason = ""

    /** Called by the activity with the result of the file picker. */
    fun onPicked(resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) { report(false, "Not saved. Downloads said: $pendingReason"); return }
        Thread {
            try {
                val f = tmp ?: throw IllegalStateException("The video is no longer available")
                a.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } } ?: throw IllegalStateException("Could not open the chosen file")
                report(true, "the place you chose")
            } catch (e: Exception) { report(false, "Could not save to the chosen place: " + describe(e)) }
        }.start()
    }

    private fun report(ok: Boolean, msg: String) {
        val js = "window.__saved&&window.__saved(" + ok + "," + org.json.JSONObject.quote(msg) + ")"
        a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
    }

    companion object { const val REQ_SAVE_AS = 31 }
}
