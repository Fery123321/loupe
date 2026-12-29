# Changelog

## Unreleased

Look and feel

- Calmer interface: neutral white and near-black surfaces, with colour kept for status (errors, warnings, success) and for things you can tap. The home screen is one list instead of a grid of cards, and labels are shorter.
- Dark mode has its own status colours, and the status bar icons stay visible.
- Filters, search text and scroll position are kept when you go back from a detail screen.

Fixed: data that was wrong or missing

- Formatted JSON shows the body as it was sent: `10.00` is no longer turned into `10` and long ids keep all their digits. Text that only starts like JSON (`[ERROR] ...`) is left alone.
- Log entries and crashes caused by `UnknownHostException` now have a stack trace, and Timber errors no longer contain the trace twice.
- "Copy as cURL" includes the body's `Content-Type`. HAR exports keep repeated query parameters.
- A body exactly as long as the limit is no longer marked as truncated, and a truncated gzip body shows the part that was captured.
- Scrolling and pinching are no longer recorded as taps, and coming back from Loupe no longer adds an "Open ..." step to bug reports.

Fixed: privacy

- Taps on a text field record its hint, never what was typed in it.
- Secrets cut off by the body limit are masked too, and a secret in a URL inside a JSON or XML body no longer hides the rest of that body.

Fixed: crashes and hangs in the host app

- Server-sent event streams are passed through without waiting for the stream; their body is not captured.
- Large uploads are no longer kept in memory in full, only the part that is shown.
- Redacting very long values could overflow the stack.
- Sharing many logs did nothing (`TransactionTooLargeException`). Text over 50,000 characters is now shared as a file, and copying a text that is too large for the clipboard no longer crashes.
- Developer panel values that were saved by an older build with another type or range no longer crash or leak through.

Fixed: screens

- The dark mode choice in Tools is remembered. The bubble stays on the screen after a rotation and works with TalkBack.
- Shaking the phone while Loupe is open no longer opens it again.

## 1.0.4 — 2026-12-14

- Saved crash reports are loaded in the background instead of during app startup: with 20 saved crashes this took 75–113 ms of the main thread on an emulator every time the app started. Deleting a crash no longer re-reads all the others.
- Stopping a screen recording no longer freezes the app: the recorder finishes the video on a background thread (it held the main thread for 1.4 s on a Xiaomi Mi A1). A stopped recording is also saved once, instead of running the stop twice (and possibly adding the timeline entry and notification twice).
- Adding a log line no longer copies the whole log list item by item. With a full store (3000 logs), `Loupe.d` costs about 77 µs instead of 375 µs on a Xiaomi Mi A1 (Android 9), and about 15 µs instead of 93 µs on an Android 36 emulator. The same applies to network and timeline entries.
- Bug reports and HAR exports are written to the file one entry at a time instead of being built in memory first: with 500 requests (100 of them 256 KB), building a report took 0.7 s instead of 2.2 s and peaked at about 12 MB of memory instead of about 100 MB, which could run small phones out of memory. In the text network log, bodies over 64 KB are kept as captured instead of re-formatted.
- The bubble redraws only when what it shows changes (badge, colour, visibility), not on every network update: 1 redraw instead of 17 while opening a few screens of the sample app.
- Less work inside the app: redacting a 256 KB response takes a quarter of the time (one pass per body format instead of one per key), and `Loupe.install` no longer makes system calls on the main thread (notification channels and the launcher shortcut are set up in the background), cutting its time by about two thirds.
- The Logs screen filters off the main thread, and the status notification counts entries off the main thread.
- Faster request detail on slow phones: bodies are formatted and coloured off the main thread, the detail no longer redraws when other requests come in, and very large bodies show their first 40,000 characters (Copy and Share still give everything). On a Xiaomi Mi A1, janky frames while opening and scrolling a 256 KB response dropped from about 57% to about 7%.
- Network search runs off the main thread, so searching inside bodies stays smooth with many large requests.
- Request detail: swipe left or right to switch between Overview, Request and Response. A body that scrolls sideways scrolls first, and the page turns once it reaches its edge.
- The keyboard no longer covers the field you are typing in: the mock editor, the bug report form and the Developer panel's text options scroll it into view above the keyboard and the bottom button. The mock body field fits the space left above the keyboard and scrolls inside itself.

## 1.0.3 — 2026-12-13

- Selecting a long body now follows your finger: dragging a selection handle down scrolls the body (request/response detail and the mock editor) instead of stopping at the bottom of the screen. Line numbers are never part of the copied text.

## 1.0.2 — 2026-12-13

- Request detail is easier to read: headers are compact `name: value` lines with the name coloured, lists of more than 4 headers start collapsed, tap one to copy its value, or copy all of them at once.
- JSON bodies are syntax-coloured (keys, strings, numbers, literals), with line numbers, no wrapping by default so the structure stays intact, and a Wrap toggle. Form bodies are coloured too.
- Copy buttons for headers and bodies, and a new "Copy request body" item in the ⋮ menu. Copied bodies are pretty-printed.
- Overview tab now matches Chucker: host IP, SSL, TLS version, cipher suite, response time and total size, grouped into Request, Result, Security, Timing and Size. The shared/copied text includes them too.
- Changed: **Turn off** / **Turn all off** in the network simulator now disables mocks instead of deleting them, so they can be switched back on. Offline, delay and failures are still cleared.
- Mocked requests no longer show a fake connection in Overview (protocol, host IP, SSL/TLS). They say "None, served by a Loupe mock" instead.
- Fixed: the "Allow notifications" banner stayed on the home screen after the permission was granted. It now hides right away (also when allowed later in system settings), and the status notification appears immediately.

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
