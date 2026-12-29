package io.loupe

import timber.log.Timber

/**
 * Forwards every Timber log to Loupe: `Timber.plant(LoupeTimberTree())`.
 * Extends DebugTree only to get automatic tags (class name); it does NOT write to logcat itself,
 * so keep planting your own `Timber.DebugTree()` if you want logcat output.
 * Only needs Timber on the app's classpath; Loupe itself does not depend on it.
 */
class LoupeTimberTree : Timber.DebugTree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        // Timber appends the stack trace to the message; Loupe keeps and shows it separately.
        val text = if (t == null) message else message.removeSuffix(t.stackTraceToString()).trimEnd().ifEmpty { t.toString() }
        Loupe.log(LoupeLevel.fromPriority(priority), tag, text, t)
    }
}
