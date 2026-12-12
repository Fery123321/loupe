package io.loupe

import android.app.Application
import android.content.Context
import io.loupe.internal.LoupeCore
import io.loupe.internal.PanelItem
import io.loupe.internal.PanelRegistry

/**
 * Entry point of Loupe.
 *
 * ```
 * class App : Application() {
 *     override fun onCreate() {
 *         super.onCreate()
 *         Loupe.install(this)
 *     }
 * }
 * ```
 * Use `debugImplementation("…:loupe")` and `releaseImplementation("…:loupe-noop")`:
 * the no-op artifact has the same API, so no `if (BuildConfig.DEBUG)` is needed anywhere.
 */
object Loupe {

    /** `true` in the real artifact, `false` in loupe-noop. */
    @JvmStatic
    val isEnabled: Boolean get() = true

    /** `true` after [install] was called. */
    @JvmStatic
    val isInstalled: Boolean get() = LoupeCore.instance != null

    /** Call once, in `Application.onCreate()`. Calling it again is ignored. */
    @JvmStatic
    @JvmOverloads
    fun install(application: Application, config: LoupeConfig = LoupeConfig()) {
        LoupeCore.install(application, config)
    }

    /** Opens the Loupe home screen. */
    @JvmStatic
    fun show(context: Context) {
        LoupeCore.instance?.open(context)
    }

    // ---------------------------------------------------------------- Logs & timeline

    /** Adds a log entry (shown in Logs, included in bug reports and crash snapshots). */
    @JvmStatic
    @JvmOverloads
    fun log(level: LoupeLevel, tag: String?, message: String, throwable: Throwable? = null) {
        LoupeCore.instance?.logs?.add(level, tag, message, throwable)
    }

    @JvmStatic
    @JvmOverloads
    fun d(message: String, tag: String? = null) = log(LoupeLevel.DEBUG, tag, message)

    @JvmStatic
    @JvmOverloads
    fun i(message: String, tag: String? = null) = log(LoupeLevel.INFO, tag, message)

    @JvmStatic
    @JvmOverloads
    fun w(message: String, tag: String? = null, throwable: Throwable? = null) = log(LoupeLevel.WARN, tag, message, throwable)

    @JvmStatic
    @JvmOverloads
    fun e(message: String, tag: String? = null, throwable: Throwable? = null) = log(LoupeLevel.ERROR, tag, message, throwable)

    /**
     * Adds a business event to the timeline, e.g. `Loupe.event("Added item 42 to cart")`.
     * Timeline events become the "Steps to reproduce" of a bug report.
     */
    @JvmStatic
    fun event(text: String) {
        LoupeCore.instance?.timeline?.custom(text)
    }

    // ---------------------------------------------------------------- Developer panel

    /** On/off switch. */
    @JvmStatic
    @JvmOverloads
    fun toggle(
        key: String,
        title: String,
        default: Boolean = false,
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<Boolean> = PanelRegistry.value(key, default) { v ->
        PanelItem.Toggle(section, title, description, requiresRestart, v)
    }

    /** One value out of a list, e.g. the backend environment. */
    @JvmStatic
    @JvmOverloads
    fun choice(
        key: String,
        title: String,
        options: List<String>,
        default: String = options.first(),
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<String> {
        require(options.isNotEmpty()) { "Loupe.choice($key): options must not be empty" }
        return PanelRegistry.value(key, default) { v ->
            PanelItem.Choice(section, title, description, requiresRestart, v, options)
        }
    }

    /** Free text, e.g. a user id or a custom base URL. */
    @JvmStatic
    @JvmOverloads
    fun text(
        key: String,
        title: String,
        default: String = "",
        section: String = "General",
        description: String? = null,
        requiresRestart: Boolean = false,
    ): LoupeValue<String> = PanelRegistry.value(key, default) { v ->
        PanelItem.Text(section, title, description, requiresRestart, v)
    }

    /** Whole number in [range], e.g. a fake latency in ms. */
    @JvmStatic
    @JvmOverloads
    fun slider(
        key: String,
        title: String,
        range: IntRange,
        default: Int = range.first,
        section: String = "General",
        description: String? = null,
        unit: String = "",
        requiresRestart: Boolean = false,
    ): LoupeValue<Int> = PanelRegistry.value(key, default.coerceIn(range)) { v ->
        PanelItem.Slider(section, title, description, requiresRestart, v, range, unit)
    }

    /** Button that runs [action] on the main thread, e.g. "Clear session" or "Expire token". */
    @JvmStatic
    @JvmOverloads
    fun action(title: String, section: String = "General", description: String? = null, action: Runnable) {
        PanelRegistry.add(PanelItem.Action(section, title, description, action))
    }

    /** Read-only line, e.g. git SHA or the logged-in user. [value] is evaluated every time the panel is shown. */
    @JvmStatic
    @JvmOverloads
    fun info(title: String, section: String = "General", value: () -> String) {
        PanelRegistry.add(PanelItem.Info(section, title, null, value))
    }
}
