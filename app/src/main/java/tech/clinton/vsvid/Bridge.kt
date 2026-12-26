package tech.clinton.vsvid

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject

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
    private var converting = false
    private var converter: WebmConvert? = null
    private var picked: File? = null
    private var pickedName = "video.webm"

    /**
     * Network for the page, done natively so fonts, images and the AI API are not blocked by CORS.
     * The answer comes back through window.__http(id, status, mime, base64, error).
     */
    @JavascriptInterface
    fun http(id: Int, method: String, url: String, headers: String, body: String) {
        Thread {
            var status = 0; var mime = ""; var b64 = ""; var err = ""
            try {
                if (!url.startsWith("https://") && !url.startsWith("http://")) throw IllegalArgumentException("Only http and https links are allowed")
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.requestMethod = method.ifBlank { "GET" }
                c.connectTimeout = 15000; c.readTimeout = 60000; c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
                if (headers.isNotBlank()) { val h = JSONObject(headers); val it = h.keys(); while (it.hasNext()) { val k = it.next(); c.setRequestProperty(k, h.getString(k)) } }
                if (body.isNotEmpty()) { c.doOutput = true; c.outputStream.use { o -> o.write(body.toByteArray(Charsets.UTF_8)) } }
                status = c.responseCode
                mime = c.contentType ?: ""
                val stream = if (status >= 400) c.errorStream else c.inputStream
                val bytes = if (stream == null) ByteArray(0) else stream.use { readCapped(it, 7_000_000) }
                b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            } catch (e: Exception) { err = describe(e) }
            val js = "window.__http&&window.__http(" + id + "," + status + "," + JSONObject.quote(mime) + "," + JSONObject.quote(b64) + "," + JSONObject.quote(err) + ")"
            a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
        }.start()
    }

    private fun readCapped(i: java.io.InputStream, cap: Int): ByteArray {
        val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384); var n = i.read(buf)
        while (n >= 0) { o.write(buf, 0, n); if (o.size() > cap) throw java.io.IOException("That file is too large"); n = i.read(buf) }
        return o.toByteArray()
    }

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

    /** Copies the finished temp file to Downloads/VSVid. WebM is converted to MP4 first. */
    @JavascriptInterface
    fun finish() {
        try { out?.flush(); out?.close() } catch (_: Exception) {}
        out = null
        val f = tmp
        if (f == null || !f.exists()) { report(false, "Nothing to save"); return }
        if (isWebm()) convertThenSave(f, File(name).nameWithoutExtension.ifBlank { "coding-video" })
        else Thread { publish() }.start()
    }

    /** Opens the system picker so a WebM file can be chosen. */
    @JavascriptInterface
    fun pickWebm() {
        if (converting) { phase("Already converting a video. Wait for it to finish."); return }
        a.runOnUiThread {
            try {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
                i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/webm", "video/*"))
                a.startActivityForResult(i, REQ_PICK_WEBM)
            } catch (e: Exception) { phase("Could not open the file picker: " + describe(e)) }
        }
    }

    /** Converts the WebM chosen with [pickWebm] and saves the MP4. */
    @JavascriptInterface
    fun convertPicked() {
        val f = picked
        if (f == null || !f.exists()) { phase("Choose a WebM file first."); return }
        convertThenSave(f, File(pickedName).nameWithoutExtension.ifBlank { "video" })
    }

    fun cancelConvert() {
        converting = false
        try { converter?.cancel() } catch (_: Exception) {}
        converter = null
    }

    fun onWebmChosen(resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) { phase("No file chosen."); return }
        val shown = displayName(uri)
        phase("Reading " + shown + "…")
        Thread {
            try {
                val dest = File(a.cacheDir, "vsvid-picked.webm")
                a.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
                    ?: throw IllegalStateException("Could not read that file")
                if (dest.length() < 32) throw IllegalStateException("That file is empty")
                picked = dest
                pickedName = shown
                val js = "window.__picked&&window.__picked(" + JSONObject.quote(shown) + ")"
                a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
            } catch (e: Exception) { phase("Could not read that file: " + describe(e)) }
        }.start()
    }

    private fun isWebm() = mime.contains("webm") || name.endsWith(".webm", true)

    private fun displayName(uri: Uri): String {
        var n = "video.webm"
        try {
            a.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) n = c.getString(0) ?: n
            }
        } catch (_: Exception) {}
        return n.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "video.webm" }
    }

    private fun convertThenSave(input: File, base: String) {
        if (converting) { phase("Already converting a video. Wait for it to finish."); return }
        converting = true
        val safe = base.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim('.', ' ').take(80).ifBlank { "video" }
        a.runOnUiThread {
            phase("Converting WebM to MP4…")
            val outMp4 = File(a.cacheDir, "vsvid-out.mp4")
            val c = WebmConvert(a)
            converter = c
            val t0 = android.os.SystemClock.elapsedRealtime()
            c.start(input, outMp4, { p -> progress(p, (android.os.SystemClock.elapsedRealtime() - t0) / 1000, outMp4.length()) }) { err, silent ->
                converter = null
                converting = false
                if (err != null) report(false, "Could not convert to MP4: $err")
                else {
                    tmp = outMp4
                    name = "$safe.mp4"
                    mime = "video/mp4"
                    Thread {
                        val note = if (silent) " (picture only, the sound could not be converted)" else ""
                        publish(note)
                    }.start()
                }
            }
        }
    }

    private fun publish(note: String = "") {
        val err = toDownloads()
        if (err == null) report(true, "Downloads/VSVid: $name$note")
        else askWhere(err)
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

    /** percent (or -1 when unknown), seconds spent so far, bytes of MP4 written so far */
    private fun progress(p: Int, secs: Long, bytes: Long) {
        val js = "window.__convProgress&&window.__convProgress($p,$secs,$bytes)"
        a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
    }

    private fun phase(msg: String) {
        val js = "window.__convert&&window.__convert(" + JSONObject.quote(msg) + ")"
        a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
    }

    private fun report(ok: Boolean, msg: String) {
        val js = "window.__saved&&window.__saved(" + ok + "," + org.json.JSONObject.quote(msg) + ")"
        a.runOnUiThread { (a as? MainActivity)?.web?.evaluateJavascript(js, null) }
    }

    companion object {
        const val REQ_SAVE_AS = 31
        const val REQ_PICK_WEBM = 32
    }
}
