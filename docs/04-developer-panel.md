# 4. Developer panel

The developer panel is where QA changes how the app behaves **without a new build**: switch the backend environment, turn on a feature flag, log in as a specific user, or trigger rare conditions.

## Concept

Each item is declared once and returns a `LoupeValue<T>`:

```kotlin
object DebugSettings {
    val environment = Loupe.choice(
        key = "env",
        title = "Backend environment",
        options = listOf("Production", "Staging", "Local"),
        default = "Staging",
        section = "Backend",
        requiresRestart = true,
    )
    val newCheckout = Loupe.toggle("new_checkout", "New checkout flow", default = false, section = "Feature flags")
}

// anywhere:
if (DebugSettings.newCheckout.value) showNewCheckout() else showOldCheckout()
```

- Values are **saved** and survive restarts.
- In **release builds** (no-op), `.value` always returns `default`. So `default` must be the correct production value.
- `key` must be unique and stable. Changing a `key` creates a new item.
- Items can be declared before or after `Loupe.install`.
- Calling a function twice with the same `key` returns the same object.

## Item types

| Function | Type | UI | Example |
|---|---|---|---|
| `toggle(key, title, default=false, section, description, requiresRestart)` | `Boolean` | Switch | Feature flag, "Premium user" |
| `choice(key, title, options, default=options.first(), …)` | `String` | Radio buttons | Environment, language, A/B variant |
| `text(key, title, default="", …)` | `String` | Text field + Save button | User id, custom base URL, promo code |
| `slider(key, title, range, default=range.first, …, unit="")` | `Int` | Slider | Page size, timeout, item count |
| `action(title, section, description) { … }` | – | Button | "Expire token", "Clear cache", "Trigger sync" |
| `info(title, section) { "value" }` | – | Read-only row | Git SHA, logged-in user, FCM token |

`section` groups items (default `"General"`). Items appear in declaration order.

## Reading and observing values

```kotlin
val v = DebugSettings.environment.value          // read directly, safe from any thread

lifecycleScope.launch {                          // reactive
    DebugSettings.newCheckout.flow.collect { enabled -> render(enabled) }
}

DebugSettings.environment.set("Production")      // change from code (also saved)
```

In Compose: `val enabled by DebugSettings.newCheckout.flow.collectAsState()`.

## `requiresRestart`

For values that are only read at startup (base URL, DI graph), set `requiresRestart = true`. When QA changes one, Loupe shows a **"applies after a restart · Restart now"** snackbar. The button restarts the app cleanly.

Example base URL pattern:

```kotlin
val baseUrl = when (DebugSettings.environment.value) {
    "Production" -> "https://api.example.com"
    "Staging" -> "https://staging.api.example.com"
    else -> "http://10.0.2.2:8080"
}
```

## Actions

```kotlin
Loupe.action("Expire access token", section = "Account", description = "The next request gets a 401") {
    tokenStore.accessToken = "expired"
    Loupe.event("Token expired from Loupe")
}
```

Actions run on the main thread. If one throws, Loupe shows a `"<title> failed: …"` toast and the app does **not** crash. For heavy work, launch a coroutine inside it.

## Info

```kotlin
Loupe.info("Git SHA", section = "Build") { BuildConfig.GIT_SHA }
Loupe.info("User", section = "Account") { session.user?.email ?: "(not logged in)" }
```

The lambda is evaluated every time the panel is shown.

## What goes into bug reports

Every toggle/choice/text/slider value is listed in the bug report's `device.txt`, so developers know which configuration QA was using when they found the bug.

## Reset

The ⟳ button in the panel's top-right corner resets every value to its default (after a confirmation).

## Tips

- Keep all declarations in one `object DebugSettings` so they're easy to find.
- Call `DebugSettings.register()` (or touch the object) in `Application.onCreate()` so the items appear in the panel even before the screen that uses them has been opened.
- Don't store secrets in `text()`: the values are listed in bug reports.
