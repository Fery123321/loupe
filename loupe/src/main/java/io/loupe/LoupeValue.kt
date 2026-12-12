package io.loupe

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A typed value that QA can change from the Loupe "Developer panel" screen.
 * Create one with [Loupe.toggle], [Loupe.choice], [Loupe.text] or [Loupe.slider].
 *
 * In release builds (loupe-noop) [value] always returns the default.
 */
class LoupeValue<T> internal constructor(
    val key: String,
    internal val default: T,
) {
    internal val state = MutableStateFlow(default)
    internal var writer: ((T) -> Unit)? = null

    /** Current value. Cheap to read from any thread. */
    val value: T get() = state.value

    /** Observe changes, e.g. `flag.flow.collect { … }`. */
    val flow: StateFlow<T> get() = state

    /** Change the value from code (it is persisted, like a change made in the UI). */
    fun set(value: T) {
        val w = writer
        if (w != null) w(value) else state.value = value
    }

    override fun toString(): String = "LoupeValue($key=${state.value})"
}
