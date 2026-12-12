package io.loupe

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** No-op: [value] is always the default given at declaration; [set] is ignored. */
class LoupeValue<T> internal constructor(val key: String, private val default: T) {
    private val state = MutableStateFlow(default)
    val value: T get() = default
    val flow: StateFlow<T> get() = state.asStateFlow()
    @Suppress("UNUSED_PARAMETER")
    fun set(value: T) = Unit
    override fun toString(): String = "LoupeValue($key=$default)"
}
