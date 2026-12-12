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
        prefs?.let { bind(v, it) }
        _items.value = _items.value + item(v)
        v
    }

    fun add(item: PanelItem) = synchronized(lock) {
        // Replace an action/info with the same section+title instead of duplicating it.
        _items.value = _items.value.filterNot { it.key == null && it.section == item.section && it.title == item.title } + item
    }

    fun attach(preferences: SharedPreferences) = synchronized(lock) {
        prefs = preferences
        _items.value.forEach { item ->
            when (item) {
                is PanelItem.Toggle -> bind(item.value, preferences)
                is PanelItem.Choice -> bind(item.value, preferences)
                is PanelItem.Text -> bind(item.value, preferences)
                is PanelItem.Slider -> bind(item.value, preferences)
                else -> Unit
            }
        }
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
    private fun <T> bind(v: LoupeValue<T>, p: SharedPreferences) {
        val k = "value." + v.key
        val stored: Any? = if (p.contains(k)) {
            when (v.default) {
                is Boolean -> p.getBoolean(k, v.default)
                is Int -> p.getInt(k, v.default)
                is String -> p.getString(k, v.default)
                else -> null
            }
        } else null
        if (stored != null) v.state.value = stored as T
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
