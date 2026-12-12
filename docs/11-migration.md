# 11. Migrating from Chucker / Beagle

## From Chucker

| Chucker | Loupe |
|---|---|
| `debugImplementation("com.github.chuckerteam.chucker:library")` + `releaseImplementation(...library-no-op)` | `debugImplementation("com.github.Fery123321.loupe:loupe")` + `releaseImplementation("com.github.Fery123321.loupe:loupe-noop")` |
| `ChuckerInterceptor.Builder(context).collector(...).redactHeaders("Auth").build()` | `LoupeInterceptor()` (configured through `LoupeConfig`) |
| `.redactHeaders(...)` | `LoupeConfig(redactHeaders = ...)`, plus body redaction with `redactBodyKeys` |
| `.maxContentLength(...)` | `LoupeConfig(maxBodyBytes = ...)` |
| `ChuckerCollector(retentionPeriod = ...)` | `LoupeConfig(maxTransactions = ...)` (count-based, in memory) |
| `.alwaysReadResponseBody(true)` | Always (through `peekBody`, safe for streaming) |
| `Chucker.getLaunchIntent(context)` | `Loupe.show(context)` |
| Chucker notification | Loupe notification (counters + Report bug + Network) |
| `.txt`/HAR export | Share HAR from the list, text/cURL from the detail screen |

Steps:
1. Swap the dependencies.
2. Replace `ChuckerInterceptor(...)` with `LoupeInterceptor()` as the **last** `addInterceptor`.
3. Move your `redactHeaders` list into `LoupeConfig`.
4. Add `Loupe.install(this)` to your `Application`.

Not in Loupe: storing requests in a database across restarts (Loupe keeps them in memory; crash snapshots are still saved to disk), and GraphQL operation names.

## From Beagle

| Beagle | Loupe |
|---|---|
| `Beagle.initialize(application, behavior = Behavior(...))` | `Loupe.install(application, LoupeConfig(...))` |
| `Beagle.set(HeaderModule(...), SwitchModule(...), ...)` | Declare items one by one: `Loupe.toggle/choice/text/slider/action/info` |
| `SwitchModule(text = "X", onValueChanged = { … })` | `val x = Loupe.toggle("x", "X")`, then read `x.value` or `x.flow` |
| `SingleSelectionListModule` / `MultipleSelectionListModule` | `Loupe.choice(...)` (multiple: several `toggle`s in one `section`) |
| `TextInputModule` | `Loupe.text(...)` |
| `SliderModule` | `Loupe.slider(...)` |
| `TextModule(type = BUTTON)` / `ItemListModule` | `Loupe.action(...)` |
| `KeyValueListModule` / `TextModule` | `Loupe.info(...)` |
| `NetworkLogListModule` + `BeagleOkHttpLogger` | `LoupeInterceptor` + the Network screen |
| `LogListModule` + `Beagle.log(...)` | `LoupeTimberTree` / `Loupe.log(...)` |
| `ScreenCaptureToolboxModule` | Screenshot (long-press the bubble) + Record screen |
| `BugReportButtonModule` | **Report a bug** (full ZIP + automatic steps) |
| `AnimationDurationSwitchModule` | Tools › Slow animations |
| `KeylineOverlaySwitchModule` | Tools › Grid overlay |
| `DeviceInfoModule` / `AppInfoButtonModule` | App & device info, Tools › App settings |
| `DeveloperOptionsButtonModule` | Tools › Developer options |
| `ForceCrashButtonModule` | Not needed: add `Loupe.action("Crash") { throw … }` if you want one |
| `LoremIpsumGeneratorModule`, `GalleryModule` | Gallery: Screenshots & recordings |
| Shake / drawer | Bubble, shake, notification, launcher icon |

Design difference: Beagle keeps UI state inside modules (callbacks). Loupe returns **saved, typed values**, so app code just reads `.value`, and the release version uses the defaults automatically.

## Running side by side

During a migration, Loupe can be installed alongside Chucker/Beagle. Once the QA team is comfortable, remove the old ones to shrink the debug APK and avoid duplicate notifications.
