# 3. Configuration

All settings are passed once at install time. They all have sensible defaults, so `Loupe.install(this)` is enough.

```kotlin
Loupe.install(
    this,
    LoupeConfig(
        showBubble = true,
        showNotification = true,
        shakeToOpen = true,
        recordTaps = true,
        catchCrashes = true,
        redactHeaders = LoupeConfig().redactHeaders + "X-Api-Key",
        redactBodyKeys = LoupeConfig().redactBodyKeys + setOf("pin", "otp", "card_number"),
        maxBodyBytes = 256L * 1024,
        maxTransactions = 500,
        maxLogs = 3000,
        maxTimelineEvents = 300,
    ),
)
```

From Java, `new LoupeConfig()` is available thanks to `@JvmOverloads`.

## Options

| Option | Default | What it does |
|---|---|---|
| `showBubble` | `true` | A draggable round button on every Activity. Tap to open, long-press for a screenshot. No overlay permission needed. |
| `showNotification` | `true` | A persistent low-priority notification with request/error counters and *Report bug* and *Network* buttons. Android 13+ needs the notification permission; Loupe shows a banner to ask for it. |
| `shakeToOpen` | `true` | Shake the phone to open Loupe. The sensor is only active while the app is in the foreground. |
| `recordTaps` | `true` | Records taps (button text, view id, class) in the Timeline for steps to reproduce. `EditText` contents are **never** recorded. |
| `catchCrashes` | `true` | Saves a crash snapshot (stack trace + logs + requests + timeline) **before** the process dies, then passes the crash on to the previous handler (Crashlytics and similar keep working). |
| `redactHeaders` | `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie` | These header values are replaced with `•••` before being stored. These header names are **also** redacted when they appear as JSON keys in a body. |
| `redactBodyKeys` | `password`, `access_token`, `refresh_token`, `client_secret` | JSON keys and form fields whose values are replaced with `•••`. Case-insensitive, and also applies to JSON embedded inside a string. |
| `maxBodyBytes` | 256 KB | Larger bodies are truncated in the inspector. The real request is **not** changed. |
| `maxTransactions` | 500 | Number of requests kept in memory (newest first). |
| `maxLogs` | 3000 | Number of log entries kept in memory. |
| `maxTimelineEvents` | 300 | Number of Timeline events kept in memory. |

## The Loupe launcher icon

Loupe adds a second "Loupe" icon to the launcher (debug builds only) so QA can open Loupe directly. To turn it off, add this to `app/src/debug/res/values/loupe.xml`:

```xml
<resources>
    <bool name="loupe_add_launcher_icon">false</bool>
</resources>
```

To rename the icon, override the `loupe_launcher_label` string.

## Permissions added (debug builds only)

| Permission | Used for |
|---|---|
| `POST_NOTIFICATIONS` | The status notification (Android 13+; requested through a banner, never automatically) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Screen recording |
| `REORDER_TASKS` | Bringing the app back to the front before a screenshot |

`loupe-noop` adds **no** permissions or components to the manifest.

## Storage

All data lives in the app's private storage and is deleted when the app's data is cleared.

| Data | Location | Survives a restart? |
|---|---|---|
| Requests, logs, timeline | Memory | No (except in crash snapshots) |
| Crash snapshots (max 20) | `files/loupe/crashes/` | Yes |
| Screenshots and recordings | `files/loupe/captures/` | Yes |
| Bug report ZIPs | `cache/loupe/reports/` | Until the cache is cleared |
| Network simulator and mocks | SharedPreferences `loupe_simulator` | Yes |
| Developer panel values | SharedPreferences `loupe_values` | Yes |
| Bubble position, crash state | SharedPreferences `loupe` | Yes |
