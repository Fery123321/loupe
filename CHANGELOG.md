# Changelog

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
