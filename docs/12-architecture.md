# 12. Architecture and contributing

## Modules

```
loupe/
  io.loupe                 Public API: Loupe, LoupeConfig, LoupeValue, LoupeLevel,
                           LoupeInterceptor, LoupeTimberTree
  io.loupe.internal        Core (not stable, don't use directly)
    LoupeCore              singleton: owns every store, UI flows, start()
    Stores                 RingStore (thread-safe, StateFlow, newest-first),
                           LogStore, TimelineStore (+ steps()), NetworkStore, HttpTransaction
    NetworkRecorder        interceptor logic: simulator → mock → proceed → record (peekBody, gzip, images, redaction)
    Simulator              SimulatorState + MockRule, stored as JSON in SharedPreferences
    Format / Redactor      time/size/JSON/cURL formatting; header, JSON, escaped JSON and form redaction
    Panel                  PanelItem + PanelRegistry (dedupe by key, persisted as "value.<key>")
    ActivityTracker        lifecycle callbacks: screen timeline, bubble, TapRecorder (Window.Callback), FragmentTracker
    Overlays               BubbleView (drag/snap/long-press/badge/colour), GridView, ShakeDetector
    Crashes                CrashHandler (synchronous write, chains to the old handler), CrashStore, CrashReport
    Captures               Screenshotter (PixelCopy), ScreenRecordService (MediaProjection), CaptureStore, FileProvider
    Notifier               status/alert channels, live notification (combine + conflate), shortcuts
    BugReport              markdown, ZIP, HAR 1.2
    DeviceInfo, Tools      device info, slow animations, night mode, restart, clear data, logcat
  io.loupe.ui              Compose: LoupeActivity (simple back stack) + screens
loupe-noop/                identical API, everything empty
sample/                    sample app: book chart (Compose, BookRank API) + playground (Views + Fragments, OkHttp, Timber, panel)
```

## Design decisions

| Decision | Why |
|---|---|
| One Compose Activity with its own back stack, no Navigation library | Adds no dependencies to the host app |
| Separate task affinity (`<applicationId>.loupe`) | Loupe doesn't disturb the app's back stack; screenshots can bring the app back to the front |
| `configChanges` on LoupeActivity | Switching dark mode or rotating doesn't reset the Loupe screen |
| Bubble as a view on the `decorView` | No overlay permission; follows the Activity lifecycle |
| Taps recorded through `Window.Callback` | No accessibility service, no changes to app code |
| OkHttp/Timber/Fragment as `compileOnly` | Doesn't force versions; features switch off when the classes are missing |
| Redact when storing | Secrets never exist in Loupe's memory, HAR or ZIP |
| Crash snapshot written with `commit()` and synchronous IO | The process is about to die; async work would never run |
| Screenshots with `PixelCopy` | No permission dialog; MediaProjection is only for video |
| MediaProjection callback before `createVirtualDisplay` | Required on Android 14+ (the cause of Finch's crash) |
| Every hook wrapped in `runCatching` | Loupe must never crash the host app |

## Request flow

```
App → [other interceptors] → LoupeInterceptor
        ├─ record a "pending" transaction (StateFlow → live UI)
        ├─ offline?          → throw UnknownHostException
        ├─ delay?            → Thread.sleep
        ├─ random failure?   → throw IOException
        ├─ matching mock?    → synthetic Response (X-Loupe-Mock)
        └─ chain.proceed()   → peekBody(maxBodyBytes) → gunzip → redact → update transaction → timeline
```

## Tests

```bash
./gradlew :loupe:testDebugUnitTest
```

| Suite | Covers |
|---|---|
| `RedactorTest` (6) | headers, JSON, escaped JSON, header names in bodies, forms, similar keys left alone |
| `SimulatorTest` (5) | rule matching, ordering, persistence across instances, upsert |
| `NetworkRecorderTest` (7) | MockWebServer: success + redaction, POST + 4xx, gzip, offline, mock, 100% failure, HAR |
| `StoresTest` (3) | ring buffer, timeline steps, warn → timeline |
| `LoupeApiTest` (3) | panel persistence + dedupe + reset, action/info, end-to-end install |

Manual testing on an API 36 emulator (see the sample): every screen, mocks, simulator, screenshot + annotation, ZIP, crashes, screen recording, dark mode, release no-op.

## Adding a feature

1. Put the logic in `internal/`, with unit tests.
2. Put screens in `ui/`, using `LoupeScreen`, `SectionTitle`, `KeyValue`, `CodeBlock` and `EmptyState` from `Components.kt`.
3. Register a `Route` in `LoupeActivity.kt`.
4. New public API: add it to `loupe-noop` too with an identical signature, then document it in the [API reference](08-api-reference.md).
5. Run the unit tests, `:sample:assembleDebug` and `:sample:assembleRelease`.

## Releasing

1. Bump the fallback `version` in the root `build.gradle.kts` and record the changes in `CHANGELOG.md`.
2. Run `./gradlew :loupe:testDebugUnitTest :sample:assembleDebug :sample:assembleRelease`.
3. Commit, then tag and push: `git tag 1.0.3 && git push origin main 1.0.3`.
4. Open `https://jitpack.io/#Fery123321/loupe`, click **Get it** next to the tag, and check the build log. JitPack runs the command in `jitpack.yml` and sets `VERSION` to the tag.
