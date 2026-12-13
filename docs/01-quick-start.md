# 1. Quick start (5 minutes)

Goal: Loupe running in your app's debug build, with the network inspector and logs active.

## Step 1: Add the dependency

Pick **one** source.

**A. From JitPack (recommended)**

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// app/build.gradle.kts
dependencies {
    debugImplementation("com.github.Fery123321.loupe:loupe:1.0.2")
    releaseImplementation("com.github.Fery123321.loupe:loupe-noop:1.0.2")
}
```

Older projects that declare repositories in the root `build.gradle(.kts)` add `maven("https://jitpack.io")` under `allprojects { repositories { … } }` instead.

To try an unreleased change locally, run `./gradlew publishToMavenLocal` in the Loupe repository and add `mavenLocal()` to `repositories`.

**B. As modules in your repository**

Copy the `loupe/` and `loupe-noop/` folders to your project root, then:

```kotlin
// settings.gradle.kts
include(":loupe", ":loupe-noop")

// app/build.gradle.kts
dependencies {
    debugImplementation(project(":loupe"))
    releaseImplementation(project(":loupe-noop"))
}
```

> Both artifacts have an **identical API**. Your code calls `Loupe.*` without `if (BuildConfig.DEBUG)`. In release builds every call does nothing.

## Step 2: Install it in `Application`

```kotlin
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Loupe.install(this)
    }
}
```

No `Application` class yet? Create one like the above and register it in `AndroidManifest.xml` with `android:name=".App"`.

## Step 3: Add the OkHttp interceptor

```kotlin
val client = OkHttpClient.Builder()
    .addInterceptor(AuthInterceptor())   // your own interceptors first
    .addInterceptor(LoupeInterceptor())  // Loupe last
    .build()
```

Add Loupe's interceptor **last** so it sees the final request, including auth headers (which are redacted automatically).

## Step 4 (optional): Timber

```kotlin
Timber.plant(Timber.DebugTree(), LoupeTimberTree())
```

Without Timber, use `Loupe.d/i/w/e("message")`.

## Step 5: Run it

Run the debug build. You will see:

1. A **purple bubble** on the right edge of the screen. Tap it to open Loupe.
2. On Android 13+, tap "Allow" on the banner inside Loupe so the **notification** can appear.
3. A new **Loupe** icon in the launcher.

Done. Next:
- [Developer panel](04-developer-panel.md) to add toggles and flags that QA can change.
- [QA guide](07-qa-guide.md) to share with your QA team.
