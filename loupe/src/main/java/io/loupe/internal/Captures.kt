package io.loupe.internal

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import androidx.core.app.ServiceCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream

/** Screenshots (.png) and recordings (.mp4) in app-private storage, newest first. */
internal class CaptureStore(val dir: File) {
    private val _items = MutableStateFlow<List<File>>(emptyList())
    val items: StateFlow<List<File>> = _items

    fun newFile(ext: String): File {
        dir.mkdirs()
        return File(dir, "${if (ext == "mp4") "video" else "screenshot"}-${Format.fileStamp()}-${System.currentTimeMillis() % 1000}.$ext")
    }

    fun refresh() {
        _items.value = dir.listFiles { f -> f.length() > 0 && (f.name.endsWith(".png") || f.name.endsWith(".mp4")) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun delete(file: File) {
        file.delete()
        refresh()
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        refresh()
    }
}

/** Copies an activity window to a PNG. PixelCopy also captures SurfaceView/TextureView content (maps, video). */
internal object Screenshotter {
    fun capture(core: LoupeCore, activity: Activity, out: File, done: (File?) -> Unit) {
        val window = activity.window
        val decor = window.decorView
        if (decor.width == 0 || decor.height == 0) return done(null)
        val bubble = Overlays.bubbleOf(activity)
        val oldVisibility = bubble?.visibility
        bubble?.visibility = View.INVISIBLE
        val main = Handler(Looper.getMainLooper())
        // Wait one frame so the hidden bubble is not in the picture.
        decor.postOnAnimation {
            main.post {
                val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                val finish: (Boolean) -> Unit = { ok ->
                    // Drawing the view fails on hardware bitmaps; an empty picture beats crashing the app.
                    if (!ok) runCatching { decor.draw(Canvas(bitmap)) }
                    bubble?.visibility = oldVisibility ?: View.VISIBLE
                    Thread {
                        val saved = runCatching {
                            FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            out
                        }.getOrNull()
                        main.post { done(saved) }
                    }.start()
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    try {
                        PixelCopy.request(window, bitmap, { result -> finish(result == PixelCopy.SUCCESS) }, main)
                    } catch (e: IllegalArgumentException) {
                        finish(false)
                    }
                } else finish(false)
            }
        }
    }
}

/**
 * Screen recording as a foreground service of type mediaProjection.
 * Follows the Android 14 rules (foreground service started first, MediaProjection.Callback registered
 * before createVirtualDisplay) — the part Finch 2.x gets wrong.
 */
internal class ScreenRecordService : Service() {
    private var projection: MediaProjection? = null
    private var recorder: MediaRecorder? = null
    private var display: VirtualDisplay? = null
    private var output: File? = null
    private var startedAt = 0L
    private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent)
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        val core = LoupeCore.instance ?: return stopSelf()
        stopping = false
        val notification = core.notifier.recordingNotification()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        ServiceCompat.startForeground(this, Notifier.ID_RECORDING, notification, type)

        val resultCode = intent.getIntExtra(EXTRA_CODE, 0)
        @Suppress("DEPRECATION")
        val data: Intent = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else intent.getParcelableExtra(EXTRA_DATA))
            ?: return stopSelf()
        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val mp = mpm.getMediaProjection(resultCode, data) ?: return stopSelf()
            projection = mp
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { if (projection === mp) stopRecording() } // not a newer recording's
            }, Handler(Looper.getMainLooper()))

            val metrics = resources.displayMetrics
            // 720 px wide keeps files small and playable on every decoder (incl. emulators).
            val width = 720
            val height = ((metrics.heightPixels.toFloat() / metrics.widthPixels * width) / 16).toInt() * 16
            val file = core.captures.newFile("mp4")
            output = file
            val rec = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(width, height)
                setVideoFrameRate(30)
                setVideoEncodingBitRate(3_000_000)
                setOutputFile(file.absolutePath)
                prepare()
            }
            recorder = rec
            display = mp.createVirtualDisplay("Loupe", width, height, metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rec.surface, null, null)
            rec.start()
            startedAt = System.currentTimeMillis()
            core.recording.value = true
            core.timeline.add(TimelineEvent.Type.APP, "Screen recording started")
        } catch (e: Exception) {
            Log.e("Loupe", "Screen recording failed", e)
            core.toast("Screen recording failed: ${e.message}")
            cleanup()
            stopSelf()
        }
    }

    /** Runs once per recording: stopping the projection calls [MediaProjection.Callback.onStop], which lands here again. */
    private fun stopRecording() {
        if (stopping) return
        stopping = true
        val core = LoupeCore.instance
        val rec = recorder
        val disp = display
        val proj = projection
        val file = output
        val seconds = (System.currentTimeMillis() - startedAt) / 1000
        recorder = null; display = null; projection = null; output = null
        core?.recording?.value = false
        // MediaRecorder.stop waits for the encoder to finish the file: over a second on a slow phone, so not on the main thread.
        Thread {
            val ok = runCatching { rec?.stop() }.isSuccess
            release(rec, disp, proj)
            if (core != null && file != null) {
                if (!ok || file.length() == 0L) file.delete()
                core.captures.refresh()
                if (!file.exists()) {
                    core.toast("Nothing was recorded")
                } else {
                    core.timeline.add(TimelineEvent.Type.APP, "Screen recording saved ($seconds s)")
                    core.notifier.recordingSaved(file)
                }
            }
            Handler(Looper.getMainLooper()).post {
                if (recorder == null) { // unless a new recording started meanwhile
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }.start()
    }

    private fun cleanup() {
        release(recorder, display, projection)
        recorder = null; display = null; projection = null
    }

    private fun release(rec: MediaRecorder?, disp: VirtualDisplay?, proj: MediaProjection?) {
        runCatching { rec?.release() }
        runCatching { disp?.release() }
        runCatching { proj?.stop() }
    }

    override fun onDestroy() {
        if (recorder != null) stopRecording()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "io.loupe.record.START"
        const val ACTION_STOP = "io.loupe.record.STOP"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val i = Intent(context, ScreenRecordService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_CODE, resultCode).putExtra(EXTRA_DATA, data)
            androidx.core.content.ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ScreenRecordService::class.java).setAction(ACTION_STOP))
        }

        fun consentIntent(context: Context): Intent =
            context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()
    }
}

/** FileProvider subclass so it never clashes with the host app's own provider. */
internal class LoupeFileProvider : FileProvider()

internal object Files {
    fun uri(context: Context, file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.loupe.files", file)

    /** A file to share. It must outlive the share sheet, so old ones are cleaned up by the next call. */
    fun temp(context: Context, name: String): File {
        val dir = File(context.cacheDir, "loupe").apply { mkdirs() }
        dir.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L }?.forEach { it.delete() }
        return File(dir, name)
    }

    fun share(context: Context, files: List<File>, subject: String, text: String? = null) {
        val uris = ArrayList(files.map { uri(context, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first()).setType(mime(files.first()))
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        }
        intent.putExtra(Intent.EXTRA_SUBJECT, subject)
        text?.let { intent.putExtra(Intent.EXTRA_TEXT, it) }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, subject).apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }

    /** Long texts go as a file: an intent over about 500 KB is dropped by the system or crashes the app. */
    fun shareText(context: Context, subject: String, text: String) {
        if (text.length > MAX_INTENT_CHARS) {
            val shared = runCatching {
                val name = subject.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "loupe" }
                val file = temp(context, "$name-${Format.fileStamp()}.txt")
                file.writeText(text)
                share(context, listOf(file), subject)
            }
            if (shared.isFailure) LoupeCore.instance?.toast("Could not share: ${shared.exceptionOrNull()?.message}")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, subject).apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }

    private const val MAX_INTENT_CHARS = 50_000

    fun mime(f: File) = when (f.extension.lowercase()) {
        "png" -> "image/png"
        "mp4" -> "video/mp4"
        "zip" -> "application/zip"
        "har", "json" -> "application/json"
        else -> "text/plain"
    }
}
