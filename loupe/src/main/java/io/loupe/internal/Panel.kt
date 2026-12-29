package io.loupe.internal

import android.content.SharedPreferences
import io.loupe.LoupeValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One row of the Developer panel. */
internal sealed class PanelItem(val section: String, val title: String, val description: String?) {
    abstract val requiresRestart: Boolean

    class Toggle(section: String, title: String, description: String?, override val requiresRestart: Boolean, val value: LoupeValue<Boolean>) :
        PanelItem(section, title, description)

    class Choice(section: String, title: String, description: String?, override val requiresRestart: Boolean, val value: LoupeValue<String>, val options: List<String>) :
        PanelItem(section, title, description)

    class Text(section: String, title: String, description: String?, override val requiresRestart: Boolean, val value: LoupeValue<String>) :
        PanelItem(section, title, description)

    class Slider(section: String, title: String, description: String?, override val requiresRestart: Boolean, val value: LoupeValue<Int>, val range: IntRange, val unit: String) :
        PanelItem(section, title, description)

    class Action(section: String, title: String, description: String?, val action: Runnable) : PanelItem(section, title, description) {
        override val requiresRestart get() = false
    }

    class Info(section: String, title: String, description: String?, val value: () -> String) : PanelItem(section, title, description) {
        override val requiresRestart get() = false
    }

    val key: String?
        get() = when (this) {
            is Toggle -> value.key
            is Choice -> value.key
            is Text -> value.key
            is Slider -> value.key
            else -> null
        }
}

/**
 * Holds the Developer panel items. Values can be declared before [io.loupe.Loupe.install];
 * they start at their default and are loaded from disk once Loupe is installed.
 */
internal object PanelRegistry {
    private val lock = Any()
    private val _items = MutableStateFlow<List<PanelItem>>(emptyList())
    val items: StateFlow<List<PanelItem>> = _items
    private var prefs: SharedPreferences? = null

    @Suppress("UNCHECKED_CAST")
    fun <T> value(key: String, default: T, item: (LoupeValue<T>) -> PanelItem): LoupeValue<T> = synchronized(lock) {
        _items.value.firstOrNull { it.key == key }?.let { existing ->
            return when (existing) {
                is PanelItem.Toggle -> existing.value as LoupeValue<T>
                is PanelItem.Choice -> existing.value as LoupeValue<T>
                is PanelItem.Text -> existing.value as LoupeValue<T>
                is PanelItem.Slider -> existing.value as LoupeValue<T>
                else -> error("unreachable")
            }
        }
        val v = LoupeValue(key, default)
        val row = item(v)
        prefs?.let { bind(row, it) }
        _items.value = _items.value + row
        v
    }

    fun add(item: PanelItem) = synchronized(lock) {
        // Replace an action/info with the same section+title instead of duplicating it.
        _items.value = _items.value.filterNot { it.key == null && it.section == item.section && it.title == item.title } + item
    }

    fun attach(preferences: SharedPreferences) = synchronized(lock) {
        prefs = preferences
        _items.value.forEach { bind(it, preferences) }
    }

    /** A stored value may come from an older build: options removed and ranges changed since then must not reach the app. */
    private fun bind(item: PanelItem, p: SharedPreferences) = when (item) {
        is PanelItem.Toggle -> bind(item.value, p) { it }
        is PanelItem.Choice -> bind(item.value, p) { v -> v.takeIf { it in item.options } }
        is PanelItem.Text -> bind(item.value, p) { it }
        is PanelItem.Slider -> bind(item.value, p) { it.coerceIn(item.range) }
        else -> Unit
    }

    /** Resets every value to its default. */
    fun resetAll() {
        _items.value.forEach { item ->
            when (item) {
                is PanelItem.Toggle -> item.value.set(item.value.default)
                is PanelItem.Choice -> item.value.set(item.value.default)
                is PanelItem.Text -> item.value.set(item.value.default)
                is PanelItem.Slider -> item.value.set(item.value.default)
                else -> Unit
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> bind(v: LoupeValue<T>, p: SharedPreferences, valid: (T) -> T?) {
        val k = "value." + v.key
        val stored = p.all[k]
        // The same key may have held another type before.
        if (stored != null && stored.javaClass == v.default.javaClass) valid(stored as T)?.let { v.state.value = it }
        v.writer = { newValue ->
            v.state.value = newValue
            p.edit().apply {
                when (newValue) {
                    is Boolean -> putBoolean(k, newValue)
                    is Int -> putInt(k, newValue)
                    is String -> putString(k, newValue)
                }
            }.apply()
        }
    }

    /** For tests. */
    fun clearForTest() = synchronized(lock) {
        _items.value = emptyList()
        prefs = null
    }
}
