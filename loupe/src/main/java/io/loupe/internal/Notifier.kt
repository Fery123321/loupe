package io.loupe.internal

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.loupe.R
import io.loupe.ui.LoupeActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import java.io.File

internal class Notifier(private val core: LoupeCore) {
    private val ctx = core.app
    private val nm = NotificationManagerCompat.from(ctx)
    private val _permission = MutableStateFlow(hasPermission())

    /** Whether Loupe may post notifications. Call [refreshPermission] after the user may have changed it. */
    val permission: StateFlow<Boolean> = _permission.asStateFlow()

    fun refreshPermission() {
        _permission.value = hasPermission()
    }

    fun start() {
        if (Build.VERSION.SDK_INT >= 26) {
            val m = ctx.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel(CH_STATUS, "Loupe status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Live request and error counters"
                setShowBadge(false)
            })
            m.createNotificationChannel(NotificationChannel(CH_ALERTS, "Loupe alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Crashes and saved recordings"
            })
        }
        if (!core.config.showNotification) return
        // Counting entries and posting the notification are not UI work: keep them off the main thread.
        core.scope.launch(Dispatchers.Default) {
            // permission is a trigger too, so the status notification appears as soon as it is granted.
            combine(core.networkStore.items, core.simulator.state, core.logs.items, permission) { tx, sim, logs, _ ->
                Triple(tx, sim, logs.count { it.level >= io.loupe.LoupeLevel.ERROR })
            }.conflate().collect { (tx, sim, errors) ->
                postStatus(tx.size, tx.count { it.isError }, errors, sim.describe())
                delay(800)
            }
        }
    }

    private fun postStatus(requests: Int, failed: Int, logErrors: Int, simulator: String) {
        val text = buildList {
            add("$requests request${if (requests == 1) "" else "s"}")
            if (failed > 0) add("$failed failed")
            if (logErrors > 0) add("$logErrors log error${if (logErrors == 1) "" else "s"}")
        }.joinToString(" · ")
        val n = NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.loupe_ic_lens)
            .setContentTitle(if (simulator.isNotEmpty()) "Loupe · Simulator: $simulator" else "Loupe · tap to open")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setColor(0xFF4F46E5.toInt())
            .setContentIntent(open(null, 1))
            .addAction(0, "Report bug", open(LoupeActivity.ROUTE_BUG_REPORT, 2))
            .addAction(0, "Network", open(LoupeActivity.ROUTE_NETWORK, 3))
            .build()
        notify(ID_STATUS, n)
    }

    fun crashFromLastSession(report: CrashReport) {
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.loupe_ic_lens)
            .setContentTitle("The app crashed in the last session")
            .setContentText(report.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(report.title + "\nTap to see the crash and create a bug report."))
            .setColor(0xFFE5484D.toInt())
            .setAutoCancel(true)
            .setContentIntent(open(LoupeActivity.ROUTE_CRASH + report.file.absolutePath, 4))
            .build()
        notify(ID_CRASH, n)
    }

    fun recordingNotification(): Notification = NotificationCompat.Builder(ctx, CH_STATUS)
        .setSmallIcon(R.drawable.loupe_ic_lens)
        .setContentTitle("Loupe is recording the screen")
        .setContentText("Tap the red bubble or \"Stop\" to finish")
        .setOngoing(true)
        .setColor(0xFFE5484D.toInt())
        .addAction(0, "Stop", PendingIntent.getBroadcast(ctx, 5, Intent(ctx, LoupeReceiver::class.java).setAction(LoupeReceiver.STOP_RECORDING), FLAGS))
        .build()

    fun recordingSaved(file: File) {
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.loupe_ic_lens)
            .setContentTitle("Screen recording saved")
            .setContentText("Tap to view it or attach it to a bug report")
            .setAutoCancel(true)
            .setContentIntent(open(LoupeActivity.ROUTE_CAPTURE + file.absolutePath, 6))
            .build()
        notify(ID_SAVED, n)
    }

    fun hasPermission() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun notify(id: Int, n: Notification) {
        if (!hasPermission()) return
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    private fun open(route: String?, requestCode: Int): PendingIntent {
        val i = Intent(ctx, LoupeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (route != null) i.putExtra(LoupeActivity.EXTRA_ROUTE, route)
        return PendingIntent.getActivity(ctx, requestCode, i, FLAGS)
    }

    companion object {
        const val CH_STATUS = "loupe_status"
        const val CH_ALERTS = "loupe_alerts"
        const val ID_STATUS = 0xDE1
        const val ID_CRASH = 0xDE2
        const val ID_RECORDING = 0xDE3
        const val ID_SAVED = 0xDE4
        private val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}

internal class LoupeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == STOP_RECORDING) ScreenRecordService.stop(context)
    }

    companion object {
        const val STOP_RECORDING = "io.loupe.STOP_RECORDING"
    }
}

/** Long-press the app icon → "Loupe". */
internal object Shortcuts {
    fun publish(context: Context) {
        runCatching {
            val shortcut = ShortcutInfoCompat.Builder(context, "loupe")
                .setShortLabel("Loupe")
                .setLongLabel("Open Loupe")
                .setIcon(IconCompat.createWithResource(context, R.drawable.loupe_launcher))
                .setIntent(Intent(context, LoupeActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }
}
