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
        Loupe.log(LoupeLevel.fromPriority(priority), tag, message, t)
    }
}
