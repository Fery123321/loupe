# Loupe

**One Android debugging tool for QA and developers**: network inspector, network simulator and mocks, logs, timeline, annotated screenshots, screen recording, crash reports, a developer panel, and **one-tap bug reports** in a single ZIP. Inspired by [Chucker](https://github.com/ChuckerTeam/chucker) and [Beagle](https://github.com/pandulapeter/beagle).

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// build.gradle.kts (app)
debugImplementation("com.github.Fery123321.loupe:loupe:1.0.3")
releaseImplementation("com.github.Fery123321.loupe:loupe-noop:1.0.3")

// Application.onCreate()
Loupe.install(this)

// OkHttpClient
OkHttpClient.Builder().addInterceptor(LoupeInterceptor()).build()
```

![Loupe: home, network, bug report, crash](docs/img/overview.png)

Three lines (plus the JitPack repository) and you're done. No `if (BuildConfig.DEBUG)`, no overlay permission, no changes to your Activities.

---

## Why Loupe?

| Need | Chucker | Beagle | **Loupe** |
|---|:-:|:-:|:-:|
| Network inspector (headers, body, images, gzip) | ✅ | ✅ | ✅ |
| Header redaction | ✅ | – | ✅ |
| **Body redaction** (JSON, JSON inside strings, forms) | – | – | ✅ |
| cURL / HAR export | cURL | – | **cURL + HAR 1.2** |
| **Network simulator** (offline, delay, % failures) | – | – | ✅ |
| **Mock responses without a backend** ("Mock this") | – | – | ✅ |
| Log viewer + Timber | – | ✅ | ✅ (automatic tags) |
| **Timeline → automatic "Steps to reproduce"** | – | – | ✅ |
| Screenshots + **annotation** | – | ✅ | ✅ |
| Screen recording that's **safe on Android 14+** | – | ✅ | ✅ |
| Crash reports **with the latest logs and requests** | – | partial | ✅ |
| **One-tap bug report ZIP** (md + HAR + logs + logcat + attachments) | – | partial | ✅ |
| Typed developer panel (toggle/choice/text/slider/action/info) | – | ✅ | ✅ (+ restart prompt) |
| QA access: bubble, notification, launcher icon, shake | notification | bubble / shake | **all of them** |
| Empty release build (no-op) | ✅ | ✅ | ✅ (384 KB sample, 0 internal classes) |

## For QA (no developer needed)

- A **round bubble** on every screen (draggable). **Tap** to open Loupe, **long-press** to take a screenshot, draw on it, and report a bug.
  - Bubble colours: **purple** normal, **orange** while the network simulator is on, **red** while recording.
  - The badge number = failed requests + crashes not yet viewed.
- A **persistent notification** with live counters and *Report bug* and *Network* buttons.
- A **"Loupe" launcher icon**, app shortcuts, and **shake to open**.
- **Report a bug**: title, severity, steps to reproduce **filled in automatically** from the timeline, screenshot/video attachments, then *Share* to Slack, Jira, email or anywhere else.
- **Network simulator**: offline mode, extra delay, random failures, and mocked status/body for specific URLs. Settings survive an app restart.
- **Tools**: 8dp grid overlay, 5× slow animations (this app only), per-app dark mode, restart, clear data, shortcuts to settings.

## For developers

- A small, fully documented API: [`Loupe`](docs/08-api-reference.md).
- **Typed developer panel**: `val env = Loupe.choice("env", "Environment", listOf("Prod", "Staging"))`, then read `env.value` or observe `env.flow`.
- Works with **OkHttp 4 and 5**, Retrofit, Ktor (OkHttp engine), Coil, and Glide-OkHttp.
- OkHttp, Timber and Fragment are **optional** (`compileOnly`): Loupe doesn't force any versions on your app.
- Never crashes your app: every hook is wrapped in `try/catch`.
- Runs on **minSdk 24**, tested on Android 16 (API 36) with edge-to-edge.

## Documentation

| # | Document | For |
|---|---|---|
| 1 | [Quick start (5 minutes)](docs/01-quick-start.md) | Developers |
| 2 | [Full integration: Gradle, OkHttp, Retrofit, Ktor, Timber, multi-module, flavors](docs/02-integration.md) | Developers |
| 3 | [Configuration with `LoupeConfig`](docs/03-configuration.md) | Developers |
| 4 | [Developer panel](docs/04-developer-panel.md) | Developers |
| 5 | [Network inspector and simulator/mocks](docs/05-network-and-simulator.md) | Developers + QA |
| 6 | [Bug reports, screenshots, recordings, crashes](docs/06-bug-reports-and-crashes.md) | Developers + QA |
| 7 | [**QA guide** (no technical jargon)](docs/07-qa-guide.md) | QA |
| 8 | [API reference](docs/08-api-reference.md) | Developers |
| 9 | [Privacy and security](docs/09-privacy-and-security.md) | Developers, Security |
| 10 | [Troubleshooting and FAQ](docs/10-troubleshooting-faq.md) | Everyone |
| 11 | [Migrating from Chucker / Beagle](docs/11-migration.md) | Developers |
| 12 | [Architecture and contributing](docs/12-architecture.md) | Contributors |

## Repository layout

```
loupe/          main library (debug)
loupe-noop/     empty version for release (identical API)
sample/         sample app: a real book-chart app, plus a playground with every feature
docs/           documentation
```

## Build and test

```bash
./gradlew :loupe:testDebugUnitTest      # 24 unit tests (Robolectric + MockWebServer)
./gradlew :sample:installDebug          # sample app with Loupe
./gradlew :sample:installRelease        # sample app with the no-op
./gradlew publishToMavenLocal           # com.github.Fery123321.loupe:loupe(-noop):1.0.3 in ~/.m2
```

Requires JDK 17 and Android SDK 36.

## Releasing

Loupe is published through [JitPack](https://jitpack.io/#Fery123321/loupe). Push a git tag (for example `1.0.3`) and JitPack builds the version the first time someone asks for it, using [`jitpack.yml`](jitpack.yml). The tag becomes the version: `com.github.Fery123321.loupe:loupe:1.0.3`.

## Acknowledgements

Loupe is inspired by [Chucker](https://github.com/ChuckerTeam/chucker), the go-to HTTP inspector for Android, and [Beagle](https://github.com/pandulapeter/beagle), which showed how much a well-organised debug menu helps QA. Both are great projects; Loupe builds on their ideas and adds what we needed most for QA bug reports.
