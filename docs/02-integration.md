# 2. Full integration

## Requirements

| | Minimum |
|---|---|
| minSdk | 24 (Android 7.0) |
| App compileSdk | 34 or newer (36 recommended) |
| Kotlin | 2.0+ (Loupe is built with Kotlin 2.3 but emits Kotlin 2.0 metadata and only uses kotlin-stdlib 2.0 APIs, so apps that pin stdlib to 2.0.x for kapt keep working) |
| OkHttp | 4.x or 5.x (optional) |
| Timber | 4.7+ (optional) |
| App UI | Views, Compose, Fragments: all supported |

Loupe brings these dependencies (debug builds only): AndroidX Core, Activity Compose, Lifecycle, Compose UI + Material3 (BOM 2025.09), and kotlinx-coroutines 1.8.1 (Gradle picks your newer version if you have one). The `loupe-noop` artifact only brings `kotlinx-coroutines-core` 1.8.1 (for the `StateFlow` type of `LoupeValue.flow`).

## Gradle

### Standard build types

```kotlin
dependencies {
    debugImplementation("com.github.Fery123321.loupe:loupe:1.0.3")
    releaseImplementation("com.github.Fery123321.loupe:loupe-noop:1.0.3")
}
```

### Extra build types or flavors (`staging`, `qa`, `internal`)

Every configuration QA uses should get `loupe`; everything else gets `loupe-noop`.

```kotlin
android {
    buildTypes {
        create("staging") { initWith(getByName("release")); matchingFallbacks += "release" }
    }
}
dependencies {
    debugImplementation("com.github.Fery123321.loupe:loupe:1.0.3")
    "stagingImplementation"("com.github.Fery123321.loupe:loupe:1.0.3")     // QA tests the staging build
    releaseImplementation("com.github.Fery123321.loupe:loupe-noop:1.0.3")
}
```

For flavors, use the combined configuration name, for example `"qaDebugImplementation"`.

> **Don't** use plain `implementation(loupe)`: Loupe would ship to the Play Store.

### Version catalog

```toml
[versions]
loupe = "1.0.3"
[libraries]
loupe = { module = "com.github.Fery123321.loupe:loupe", version.ref = "loupe" }
loupe-noop = { module = "com.github.Fery123321.loupe:loupe-noop", version.ref = "loupe" }
```

```kotlin
debugImplementation(libs.loupe)
releaseImplementation(libs.loupe.noop)
```

### Multi-module projects

Any module that calls `Loupe.*` (for example a `:core:network` module that builds the `OkHttpClient`) can **compile** against the no-op artifact. The `:app` module decides which artifact is used at runtime:

```kotlin
// :core:network/build.gradle.kts
dependencies { compileOnly("com.github.Fery123321.loupe:loupe-noop:1.0.3") }

// :app/build.gradle.kts
dependencies {
    debugImplementation("com.github.Fery123321.loupe:loupe:1.0.3")
    releaseImplementation("com.github.Fery123321.loupe:loupe-noop:1.0.3")
}
```

This is safe because both artifacts have exactly the same class names and signatures.

## Networking

### OkHttp

```kotlin
OkHttpClient.Builder()
    .addInterceptor(LoupeInterceptor())
    .build()
```

- Use `addInterceptor` (application interceptor), **not** `addNetworkInterceptor`. Only then can the simulator and mocks short-circuit a request before it leaves the device.
- Add it **last** so headers from other interceptors are recorded too.
- If you have several `OkHttpClient`s (API, upload, images), add it to every client you want to watch.

### Retrofit

Retrofit uses OkHttp, so just pass the client above: `Retrofit.Builder().client(client)`.

### Ktor

Use the OkHttp engine:

```kotlin
HttpClient(OkHttp) {
    engine { addInterceptor(LoupeInterceptor()) }
}
```

### Coil / Glide / Picasso

Give the image loader the same `OkHttpClient` if you want image requests to show up. This is usually **not** recommended because it adds a lot of entries; use a separate client without Loupe for images.

### WebSocket, gRPC, Cronet

Not supported yet. Loupe only records HTTP calls that go through OkHttp.

## Logs

| Log source | Integration |
|---|---|
| Timber | `Timber.plant(LoupeTimberTree())`. The tag is filled in automatically with the class name. This tree does **not** write to logcat, so keep `Timber.DebugTree()` if you need that. |
| Your own logger | Call `Loupe.log(level, tag, message, throwable)` from your logger. |
| `android.util.Log` | Not captured directly, but the **app process's logcat** is included in bug reports (`logcat.txt`). |

`WARN` and `ERROR` entries also show up in the Timeline automatically.

## Business events

```kotlin
Loupe.event("Checkout: 2 items, total $12.00")
```

Events appear in the Timeline and in a bug report's **steps to reproduce**. Add them at key points (login succeeded, item added to cart, payment started) so QA reports are easier to follow.

## Jetpack Compose

Nothing to do. The bubble, screenshots and shake all work with Compose. Note: taps on a Compose screen are recorded as `AndroidComposeView`, because Compose has no View per button. Add `Loupe.event(...)` in important `onClick`s to keep the steps to reproduce clear.

## Opening Loupe from code

```kotlin
Loupe.show(context)
```

For example from a hidden menu, a custom gesture, or a debug deep link.

## ProGuard / R8

No extra rules needed. `consumer-rules.pro` is included, and the `loupe-noop` artifact is safe to minify.

## Making sure Loupe doesn't ship in release

```bash
./gradlew :app:assembleRelease
unzip -p app/build/outputs/apk/release/*.apk 'classes*.dex' | LC_ALL=C grep -a -c 'Lio/loupe/internal/'
```

The result must be `0`. In the sample app, the release APK is 384 KB and contains no Loupe internal classes.
