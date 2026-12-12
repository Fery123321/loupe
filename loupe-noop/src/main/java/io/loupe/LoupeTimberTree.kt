package io.loupe

import timber.log.Timber

/**
 * Forwards every Timber log to Loupe (no-op in release: Loupe.log does nothing).
 * Only needs Timber on the app's classpath; Loupe itself does not depend on it.
 */
class LoupeTimberTree : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        Loupe.log(LoupeLevel.fromPriority(priority), tag, message, t)
    }
}
