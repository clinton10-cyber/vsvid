package tech.clinton.vsvid

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File

/**
 * Turns a WebM file into an MP4 (H.264, AAC when the sound can be kept).
 * Must be started on the main thread. [done] is also called on the main thread.
 * The error string is null on success. [silent] is true when the sound had to be dropped.
 */
class WebmConvert(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var transformer: Transformer? = null
    private var ticking = false

    fun start(input: File, output: File, onProgress: (Int) -> Unit, done: (error: String?, silent: Boolean) -> Unit) {
        if (output.exists()) output.delete()
        go(input, output, dropAudio = false, onProgress, done)
    }

    fun cancel() {
        ticking = false
        handler.removeCallbacksAndMessages(null)
        try { transformer?.cancel() } catch (_: Exception) {}
        transformer = null
    }

    private fun go(input: File, output: File, dropAudio: Boolean, onProgress: (Int) -> Unit, done: (String?, Boolean) -> Unit) {
        if (output.exists()) output.delete()
        val holder = ProgressHolder()
        val t = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopTick()
                    transformer = null
                    done(null, dropAudio)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    stopTick()
                    transformer = null
                    if (output.exists()) output.delete()
                    if (!dropAudio) {
                        go(input, output, dropAudio = true, onProgress, done)
                    } else {
                        val why = (exportException.message ?: "Could not convert").replace(Regex("\\s+"), " ").take(180)
                        done(why, false)
                    }
                }
            })
            .build()
        transformer = t
        val item = MediaItem.fromUri(Uri.fromFile(input))
        ticking = true
        val started = android.os.SystemClock.elapsedRealtime()
        val tick = object : Runnable {
            override fun run() {
                if (!ticking || transformer !== t) return
                if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress.coerceIn(0, 99))
                // Recorded WebM often has no duration, so no percentage exists: report seconds spent, as -(seconds + 1).
                else onProgress(-((android.os.SystemClock.elapsedRealtime() - started) / 1000).toInt() - 1)
                handler.postDelayed(this, 400)
            }
        }
        handler.post(tick)
        if (dropAudio) t.start(EditedMediaItem.Builder(item).setRemoveAudio(true).build(), output.absolutePath)
        else t.start(item, output.absolutePath)
    }

    private fun stopTick() {
        ticking = false
        handler.removeCallbacksAndMessages(null)
    }
}
