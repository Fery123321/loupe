package io.loupe

import android.app.Application
import android.content.Context

/**
 * No-op Loupe for release builds. Same API as the real artifact; every call does nothing and
 * developer-panel values always return their defaults. Nothing is recorded, no UI, no permissions.
 */
object Loupe {

    @JvmStatic
    val isEnabled: Boolean get() = false

    @JvmStatic
    val isInstalled: Boolean get() = false

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun install(application: Application, config: LoupeConfig = LoupeConfig()) = Unit

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun show(context: Context) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun log(level: LoupeLevel, tag: String?, message: String, throwable: Throwable? = null) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun d(message: String, tag: String? = null) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun i(message: String, tag: String? = null) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun w(message: String, tag: String? = null, throwable: Throwable? = null) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun e(message: String, tag: String? = null, throwable: Throwable? = null) = Unit

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun event(text: String) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun toggle(
        key: String,
        title: String,
        default: Boolean = false,
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<Boolean> = LoupeValue(key, default)

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun choice(
        key: String,
        title: String,
        options: List<String>,
        default: String = options.first(),
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<String> = LoupeValue(key, default)

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun text(
        key: String,
        title: String,
        default: String = "",
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<String> = LoupeValue(key, default)

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun slider(
        key: String,
        title: String,
        range: IntRange,
        default: Int = range.first,
        section: String = "General",
        description: String? = null,
        unit: String = "",
        requiresRestart: Boolean = false,
    ): LoupeValue<Int> = LoupeValue(key, default)

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun action(title: String, section: String = "General", description: String? = null, action: Runnable) = Unit

    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun info(title: String, section: String = "General", value: () -> String) = Unit
}
