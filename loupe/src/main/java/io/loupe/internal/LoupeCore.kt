package io.loupe.internal

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import io.loupe.LoupeConfig
import io.loupe.ui.LoupeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Everything Loupe owns at runtime. Created once by [install]. */
internal class LoupeCore private constructor(val app: Application, val config: LoupeConfig) {

    val main = Handler(Looper.getMainLooper())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = app.getSharedPreferences("loupe", Context.MODE_PRIVATE)

    val timeline = TimelineStore(config.maxTimelineEvents)
    val logs = LogStore(config.maxLogs, timeline)
    val networkStore = NetworkStore(config.maxTransactions)
    val simulator = Simulator(app.getSharedPreferences("loupe_simulator", Context.MODE_PRIVATE))
    val redactor = Redactor(config.redactHeaders, config.redactBodyKeys)
    val network = NetworkRecorder(networkStore, simulator, redactor, config.maxBodyBytes, timeline)
    val crashes = CrashStore(File(app.filesDir, "loupe/crashes"), prefs)
    val captures = CaptureStore(File(app.filesDir, "loupe/captures"))
    val tracker = ActivityTracker(this)
    val notifier = Notifier(this)

    /** UI toggles that live for the process lifetime. */
    val bubbleHidden = MutableStateFlow(!config.showBubble)
    val gridOverlay = MutableStateFlow(false)
    val slowAnimations = MutableStateFlow(false)
    val recording = MutableStateFlow(false)

    /** Dark mode chosen in Tools (see [Tools.setNightMode]). The system keeps an app's choice but has no way to read it back. */
    var nightMode: Int
        get() = prefs.getInt("night", 0)
        set(value) = prefs.edit().putInt("night", value).apply()

    private fun start() {
        PanelRegistry.attach(app.getSharedPreferences("loupe_values", Context.MODE_PRIVATE))
        app.registerActivityLifecycleCallbacks(tracker)
        if (config.catchCrashes) CrashHandler.install(this)
        captures.refresh()
        timeline.add(TimelineEvent.Type.APP, "App started")
        // Saved crashes (JSON parsing), notification channels and the launcher shortcut take milliseconds: keep them off app startup.
        scope.launch(Dispatchers.IO) {
            try {
                crashes.load()
                notifier.start()
                Shortcuts.publish(app)
                crashes.unseen()?.let { notifier.crashFromLastSession(it) }
            } catch (t: Throwable) {
                Log.e("Loupe", "Loupe failed to finish starting", t) // Loupe must never break the host app.
            }
        }
    }

    /** Opens the Loupe UI, optionally on a specific [route] (see [LoupeActivity.EXTRA_ROUTE]). */
    fun open(context: Context, route: String? = null) {
        val intent = Intent(context, LoupeActivity::class.java)
        if (route != null) intent.putExtra(LoupeActivity.EXTRA_ROUTE, route)
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * Takes a screenshot of the app screen behind Loupe (or the current screen when [from] is null),
     * then opens the annotate screen. No MediaProjection consent is needed: the window is copied with PixelCopy.
     */
    fun screenshotFlow(from: Activity?) {
        val hostBefore = tracker.currentHost
        if (hostBefore == null) {
            toast("Open an app screen first, then take the screenshot.")
            return
        }
        if (from != null) {
            if (from.taskId != hostBefore.taskId) {
                runCatching { app.getSystemService(ActivityManager::class.java).moveTaskToFront(hostBefore.taskId, 0) }
            }
            from.finish()
        }
        main.postDelayed({
            val host = tracker.currentHost
            if (host == null || host.isFinishing) {
                toast("Screenshot failed: the app screen is not visible.")
                return@postDelayed
            }
            Screenshotter.capture(this, host, captures.newFile("png")) { file ->
                if (file == null) toast("Screenshot failed") else {
                    captures.refresh()
                    timeline.add(TimelineEvent.Type.APP, "Screenshot taken")
                    open(host, LoupeActivity.ROUTE_ANNOTATE + file.absolutePath)
                }
            }
        }, if (from != null) 700L else 60L)
    }

    /** Brings the app back to the front (used after starting a screen recording from Loupe). */
    fun returnToApp(from: Activity) {
        val host = tracker.currentHost
        if (host != null && from.taskId != host.taskId) {
            runCatching { app.getSystemService(ActivityManager::class.java).moveTaskToFront(host.taskId, 0) }
        }
        from.finish()
    }

    fun toast(message: String) = main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }

    companion object {
        @Volatile
        var instance: LoupeCore? = null
            private set

        fun install(app: Application, config: LoupeConfig) {
            if (instance != null) return
            synchronized(this) {
                if (instance != null) return
                val core = LoupeCore(app, config)
                instance = core
                try {
                    core.start()
                } catch (t: Throwable) {
                    // Loupe must never break the host app.
                    Log.e("Loupe", "Loupe failed to start", t)
                }
            }
        }
    }
}
