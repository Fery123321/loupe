package io.loupe.internal

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import java.util.Locale
import java.util.TimeZone

internal data class InfoSection(val title: String, val rows: List<Pair<String, String>>)

/** App, device, system and permission facts that QA usually has to collect by hand. */
internal object DeviceInfo {

    fun sections(context: Context): List<InfoSection> {
        val pm = context.packageManager
        val pkg: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        val ai = context.applicationInfo
        val dm = context.resources.displayMetrics
        val cfg = context.resources.configuration
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val stat = StatFs(Environment.getDataDirectory().path)
        val versionCode = if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else @Suppress("DEPRECATION") pkg.versionCode.toLong()

        val app = InfoSection(
            "App", listOf(
                "Name" to ai.loadLabel(pm).toString(),
                "Package" to context.packageName,
                "Version" to "${pkg.versionName} ($versionCode)",
                "Debuggable" to ((ai.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0).toString(),
                "Target / min SDK" to "${ai.targetSdkVersion} / ${if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else "?"}",
                "Installed" to Format.dateTime(pkg.firstInstallTime),
                "Updated" to Format.dateTime(pkg.lastUpdateTime),
                "Installer" to (runCatching {
                    if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
                    else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
                }.getOrNull() ?: "adb / unknown"),
                "Process uptime" to "${(SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()) / 1000} s",
            ),
        )
        val device = InfoSection(
            "Device", listOf(
                "Model" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "Device / product" to "${Build.DEVICE} / ${Build.PRODUCT}",
                "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "Security patch" to (if (Build.VERSION.SDK_INT >= 23) Build.VERSION.SECURITY_PATCH else "?"),
                "ABI" to Build.SUPPORTED_ABIS.joinToString(),
                "Emulator" to isEmulator().toString(),
            ),
        )
        val display = InfoSection(
            "Display", listOf(
                "Resolution" to "${dm.widthPixels} × ${dm.heightPixels} px",
                "Size" to "${(dm.widthPixels / dm.density).toInt()} × ${(dm.heightPixels / dm.density).toInt()} dp",
                "Density" to "${dm.densityDpi} dpi (${dm.density}x)",
                "Font scale" to cfg.fontScale.toString(),
                "Orientation" to if (cfg.orientation == Configuration.ORIENTATION_LANDSCAPE) "Landscape" else "Portrait",
                "Dark mode" to ((cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES).toString(),
            ),
        )
        val system = InfoSection(
            "System", listOf(
                "Locale" to (if (Build.VERSION.SDK_INT >= 24) cfg.locales.toLanguageTags() else Locale.getDefault().toLanguageTag()),
                "Time zone" to TimeZone.getDefault().id,
                "Network" to network(context),
                "Battery" to battery(context),
                "Memory (free / total)" to "${Format.bytes(mem.availMem)} / ${Format.bytes(mem.totalMem)}${if (mem.lowMemory) " (LOW)" else ""}",
                "Storage free" to Format.bytes(stat.availableBytes),
                "Animator scale" to Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f).toString(),
                "Developer options" to (Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1).toString(),
            ),
        )
        val requested = pkg.requestedPermissions?.toList() ?: emptyList()
        val flags = pkg.requestedPermissionsFlags
        val permissions = InfoSection(
            "Permissions", requested.mapIndexed { i, p ->
                val granted = flags != null && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                p.removePrefix("android.permission.") to if (granted) "granted" else "denied"
            }.sortedBy { it.second },
        )
        return listOf(app, device, display, system, permissions)
    }

    fun text(context: Context): String = sections(context).joinToString("\n\n") { s ->
        "## ${s.title}\n" + s.rows.joinToString("\n") { (k, v) -> "$k: $v" }
    }

    private fun network(context: Context): String = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        "$type${if (validated) "" else " (no internet)"}, ${caps.linkDownstreamBandwidthKbps / 1000} Mbps down"
    }.getOrDefault("unknown")

    private fun battery(context: Context): String = runCatching {
        val bm = context.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val sticky = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val saver = context.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
        "$level%${if (plugged) ", charging" else ""}${if (saver) ", power saver ON" else ""}"
    }.getOrDefault("unknown")

    private fun isEmulator() = Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk_gphone") ||
        Build.MODEL.contains("Emulator") || Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")

    @Suppress("unused")
    private fun uiModeManager(context: Context) = context.getSystemService(UiModeManager::class.java)
}
