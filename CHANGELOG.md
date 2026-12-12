# Changelog

## 1.0.1 — 2026-12-12

- Usable from apps on Kotlin 2.0: the library now emits Kotlin 2.0 metadata (`languageVersion`/`apiVersion` 2.0) and depends on kotlin-stdlib 2.0.21. 1.0.0 could not be compiled against from Kotlin 2.0 projects.
- Fixed `NoClassDefFoundError: kotlin/coroutines/jvm/internal/SpillingKt` in the bug report, annotate, capture viewer and thumbnail screens when the app pins kotlin-stdlib below 2.2 (common with kapt for Room/Dagger).
- kotlinx-coroutines dependency lowered to 1.8.1 so Loupe no longer upgrades the app's coroutines version.

## 1.0.0 — 2026-12-12

First release, published through JitPack as `com.github.Fery123321.loupe:loupe` and `com.github.Fery123321.loupe:loupe-noop`.

- Network inspector: list, search, filters, detail (headers/body/images/gzip), cURL, HAR 1.2.
- Header and body redaction (JSON, escaped JSON, forms); secret header names are also redacted in bodies.
- Network simulator: offline, delay, random failures, mock responses per method + URL; persisted across restarts.
- Log viewer (Timber with automatic tags, `Loupe.log`), Timeline (screens, taps, network, logs, events).
- Screenshots via PixelCopy + annotation; screen recording that's safe on Android 14+.
- Bug report ZIP: report.md, device.txt, timeline, logs, HAR, network.txt, logcat, crash, attachments; automatic steps to reproduce.
- Crash snapshots written synchronously with logs/requests/timeline; "crashed in the last session" notification and banner.
- Typed developer panel: toggle, choice, text, slider, action, info; restart prompt.
- Access: bubble (status colour + badge), live notification, launcher icon, shortcuts, shake.
- Tools: grid overlay, slow animations, per-app dark mode, restart, clear data, settings shortcuts.
- `loupe-noop` artifact with an identical API.
