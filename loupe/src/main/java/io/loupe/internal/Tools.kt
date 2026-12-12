package io.loupe.internal

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/** One-tap actions QA otherwise needs adb or the Settings app for. */
internal object Tools {

    /** Slows every animator in this process (same idea as Developer options › Animator duration scale, app-only). */
    fun setAnimationScale(scale: Float): Boolean = runCatching {
        ValueAnimator::class.java.methods.first { it.name == "setDurationScale" }.invoke(null, scale)
        true
    }.getOrDefault(false)

    fun openAppSettings(context: Context) = start(
        context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )

    fun openDeveloperOptions(context: Context) = start(context, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))

    fun openLanguageSettings(context: Context) = start(
        context,
        if (Build.VERSION.SDK_INT >= 33) Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
        else Intent(Settings.ACTION_LOCALE_SETTINGS),
    )

    /** Night mode for this app only (Android 12+). 0 = follow system, 1 = light, 2 = dark. */
    fun setNightMode(context: Context, mode: Int): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        val m = context.getSystemService(UiModeManager::class.java)
        m.setApplicationNightMode(
            when (mode) {
                1 -> UiModeManager.MODE_NIGHT_NO
                2 -> UiModeManager.MODE_NIGHT_YES
                else -> UiModeManager.MODE_NIGHT_AUTO
            },
        )
        return true
    }

    fun nightMode(context: Context): Int {
        if (Build.VERSION.SDK_INT < 31) return 0
        return when (context.getSystemService(UiModeManager::class.java).nightMode) {
            UiModeManager.MODE_NIGHT_NO -> 1
            UiModeManager.MODE_NIGHT_YES -> 2
            else -> 0
        }
    }

    /** Kills the process and starts the app again from its launcher activity. */
    fun restartApp(context: Context) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        val target = pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.name }
            .firstOrNull { !it.startsWith("io.loupe.") }
        val intent = if (target != null) Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(context.packageName, target)
        else pm.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
        @Suppress("UNREACHABLE_CODE") exitProcess(0)
    }

    /** Wipes all app data (like Settings › Storage › Clear data). The app is killed by the system. */
    fun clearAppData(context: Context) {
        context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
    }

    /** This app's own logcat output (apps can always read their own process logs). */
    fun logcat(maxLines: Int = 3000): String = runCatching {
        val pid = android.os.Process.myPid()
        val p = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", maxLines.toString(), "--pid=$pid")
            .redirectErrorStream(true).start()
        val text = InputStreamReader(p.inputStream).use { it.readText() }
        p.waitFor(5, TimeUnit.SECONDS)
        text
    }.getOrElse { "logcat unavailable: ${it.message}" }

    private fun start(context: Context, intent: Intent) = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    @Suppress("unused")
    private fun touch(f: File) = f
}
