package io.loupe

/**
 * Everything that can be tuned when calling [Loupe.install]. All values have sensible defaults,
 * so `Loupe.install(this)` is enough for most apps.
 */
data class LoupeConfig @JvmOverloads constructor(
    /** Draggable floating button on every screen. Tap = open Loupe, long-press = screenshot + bug report. */
    val showBubble: Boolean = true,
    /** Persistent notification with live request/error counters and a "Report bug" action. */
    val showNotification: Boolean = true,
    /** Shake the device to open Loupe. */
    val shakeToOpen: Boolean = true,
    /** Record taps (view id + text) in the timeline so bug reports get steps to reproduce for free. */
    val recordTaps: Boolean = true,
    /** Write a crash snapshot (logs, network, timeline) to disk before the app dies. */
    val catchCrashes: Boolean = true,
    /** Header values replaced by "•••" before they are stored. Case-insensitive. */
    val redactHeaders: Set<String> = setOf("Authorization", "Proxy-Authorization", "Cookie", "Set-Cookie"),
    /** JSON keys and form fields whose values are replaced by "•••" in request/response bodies. Case-insensitive. */
    val redactBodyKeys: Set<String> = setOf("password", "access_token", "refresh_token", "client_secret"),
    /** Bodies larger than this are truncated in the inspector. */
    val maxBodyBytes: Long = 256L * 1024,
    val maxTransactions: Int = 500,
    val maxLogs: Int = 3000,
    val maxTimelineEvents: Int = 300,
)

/** Log levels, mirroring android.util.Log. */
enum class LoupeLevel(val letter: String) {
    VERBOSE("V"), DEBUG("D"), INFO("I"), WARN("W"), ERROR("E");

    companion object {
        /** Maps an android.util.Log priority (2..7) to a level. */
        @JvmStatic
        fun fromPriority(priority: Int): LoupeLevel = when {
            priority <= 2 -> VERBOSE
            priority == 3 -> DEBUG
            priority == 4 -> INFO
            priority == 5 -> WARN
            else -> ERROR
        }
    }
}
