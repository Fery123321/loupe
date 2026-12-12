# Loupe Sample

A sample app that shows the whole Loupe integration:

| File | Contents |
|---|---|
| `build.gradle.kts` | `debugImplementation(:loupe)` + `releaseImplementation(:loupe-noop)` |
| `SampleApp.kt` | `Loupe.install` with extra redaction rules, Timber |
| `DebugSettings.kt` | Developer panel: environment (restart), user id, flags, slider, actions, info |
| `Api.kt` | OkHttp + `LoupeInterceptor` (last), 10 sample requests (200/401/404/422/500, slow, image, gzip, form, unknown host) |
| `MainActivity.kt` | Buttons for requests, logs, events, a crash, and opening Loupe |
| `CheckoutActivity.kt` | A second Activity with 2 Fragments (screen/fragment timeline) |

```bash
./gradlew :sample:installDebug     # with Loupe
./gradlew :sample:installRelease   # no-op (signed with the debug key, for testing only)
```
