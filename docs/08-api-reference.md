# 8. API reference

The whole public API lives in the `io.loupe` package. The `loupe` and `loupe-noop` artifacts have **identical** signatures. The "No-op" column describes release behaviour.

## `object Loupe`

Every function is `@JvmStatic`, so from Java you call `Loupe.install(app)`.

### Lifecycle

| Member | Notes | No-op |
|---|---|---|
| `val isEnabled: Boolean` | `true` in the real artifact | `false` |
| `val isInstalled: Boolean` | `true` after `install` | `false` |
| `fun install(application: Application, config: LoupeConfig = LoupeConfig())` | Call once in `Application.onCreate()`. Later calls are ignored. Never throws. | does nothing |
| `fun show(context: Context)` | Opens the Loupe home screen | does nothing |

### Logs and timeline

| Member | Notes |
|---|---|
| `fun log(level: LoupeLevel, tag: String?, message: String, throwable: Throwable? = null)` | A log entry. `WARN`/`ERROR` also go to the Timeline. |
| `fun d(message, tag = null)`, `i(...)` | Debug / Info |
| `fun w(message, tag = null, throwable = null)`, `e(...)` | Warn / Error |
| `fun event(text: String)` | A business event in the Timeline and steps to reproduce |

All are safe to call from any thread, before or after `install` (calls before `install` are ignored).

### Developer panel

| Function | Returns |
|---|---|
| `toggle(key, title, default = false, section = "General", description = null, requiresRestart = false)` | `LoupeValue<Boolean>` |
| `choice(key, title, options: List<String>, default = options.first(), section, description, requiresRestart)` | `LoupeValue<String>` (throws `IllegalArgumentException` if `options` is empty) |
| `text(key, title, default = "", section, description, requiresRestart)` | `LoupeValue<String>` |
| `slider(key, title, range: IntRange, default = range.first, section, description, unit = "", requiresRestart)` | `LoupeValue<Int>` (`default` is clamped to `range`) |
| `action(title, section = "General", description = null, action: Runnable)` | `Unit` |
| `info(title, section = "General", value: () -> String)` | `Unit` |

No-op: value functions return a `LoupeValue` that always holds `default`; `action`/`info` are ignored.

## `class LoupeValue<T>`

| Member | Notes | No-op |
|---|---|---|
| `val key: String` | Storage key | same |
| `val value: T` | Current value | always `default` |
| `val flow: StateFlow<T>` | For observing | constant `StateFlow` |
| `fun set(value: T)` | Changes and saves the value | ignored |

## `data class LoupeConfig`

See [Configuration](03-configuration.md). `@JvmOverloads` constructor.

## `enum class LoupeLevel(val letter: String)`

`VERBOSE("V")`, `DEBUG("D")`, `INFO("I")`, `WARN("W")`, `ERROR("E")`.
`LoupeLevel.fromPriority(priority: Int)` maps `android.util.Log` priorities (2..7).

## `class LoupeInterceptor : okhttp3.Interceptor`

Application interceptor for recording, the simulator and mocks. Needs OkHttp 4.x/5.x on the app's classpath.
No-op: `chain.proceed(chain.request())`.

## `class LoupeTimberTree : Timber.DebugTree`

Forwards Timber logs to `Loupe.log` with automatic tags. Doesn't write to logcat. Needs Timber on the app's classpath.

## Java example

```java
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Loupe.install(this);
        LoupeValue<Boolean> flag = Loupe.toggle("new_home", "New home screen");
        Loupe.action("Clear cache", () -> cache.clear());
    }
}
```

For `info`, call `Loupe.info("SHA", "Build", () -> BuildConfig.SHA)` from Java. The Kotlin lambda `() -> String` appears as `Function0<String>`.
