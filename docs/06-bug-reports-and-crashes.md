# 6. Bug reports, screenshots, recordings and crashes

## Screenshots

Three ways:
1. **Long-press the bubble** (fastest, from any screen).
2. The **Screenshot** button on the Loupe home screen or in the bug report form (**+ Screenshot**).
3. **Screenshots & recordings › Take screenshot**.

Loupe hides the bubble, captures the app's window with `PixelCopy` (no extra permission, no dialog), then opens the **Mark the problem** screen:
- draw with your finger (5 colours), **Undo**,
- **Save** to keep it, or **Save and report a bug** to go straight to the form.

> A screenshot contains the **app's window**, not the whole phone screen. The status bar, system dialogs and other apps are not captured. Use screen recording for those.

## Screen recording

Tap **Record screen** on the Loupe home screen and Android shows a permission dialog. Choose **Share entire screen** (or one app), then **Share screen**. Loupe returns to the app and the bubble turns into a **red stop button**.

Stop by tapping the red bubble, the **Stop** button in the notification, or **Stop recording** in Loupe. The file is saved as a 720 px wide H.264 MP4 (light enough to send) and a "Screen recording saved" notification appears.

For developers: recording runs in a foreground service of type `mediaProjection`. The `MediaProjection.Callback` is registered **before** `createVirtualDisplay`, as Android 14+ requires, so it doesn't crash the way Finch 2.3.9 does on Android 14+.

## Gallery

**Screenshots & recordings** shows every capture (newest first). Tap one to view it. Images can be annotated again and videos play inline. From here you can **Share**, **Delete**, or **Report a bug with this**.

## Bug reports

Open from the big **Report a bug** button (home), the notification button, a long-press on the bubble, or from a crash.

### The form

| Field | Notes |
|---|---|
| Title * | Required, one sentence |
| Severity | Blocker, Critical, Major (default), Minor, Trivial |
| What happened? | Free text |
| Steps to reproduce | **Filled in automatically** from the Timeline (screens opened, buttons tapped, business events), up to the last 15 steps, and editable |
| Expected / Actual result | Free text |
| Screenshots & recordings | Pick from the gallery (checkboxes), or **+ Screenshot** |
| Attach automatically | Tick what to include: app & device info, timeline, app logs, network (HAR + text), logcat |

The draft is **kept** when you leave to take a screenshot. The **New** button clears the form.

### Output

- **Share report** builds a ZIP and opens the Android share sheet (Slack, Gmail, Drive, Jira, Teams and so on). The markdown summary is included as the message text.
- **Copy as text** copies the markdown summary to the clipboard, ready to paste into a ticket.

### ZIP contents

```
bugreport-20261212-174426-not-found-shows-raw-error.zip
├── report.md        summary: title, severity, app, device, steps, expected/actual, failed requests
├── device.txt       app version, device, OS, screen, memory, permissions, developer panel values
├── timeline.txt     every event in time order
├── logs.txt         app logs (Timber / Loupe.log)
├── network.har      HAR 1.2: open in Chrome DevTools › Network › Import
├── network.txt      requests as text
├── logcat.txt       the app process's logcat (last 3000 lines)
├── crash.txt        when the report was created from a crash
└── attachments/     the selected screenshots and recordings
```

Every secret header and key is **already redacted** inside the ZIP (see [Privacy](09-privacy-and-security.md)).

Example `report.md`:

```markdown
# Not found shows raw error

**Severity:** Major
**App:** Loupe Sample 1.0.0 (1)
**Device:** Google sdk_gphone64_arm64, Android 16 (API 36)

## Steps to reproduce
1. Open MainActivity
2. Tap "Not found (404)" Button on MainActivity
3. Requested: Not found (404)

## Failed requests
- `GET https://httpbin.org/status/404` → 404
```

## Crashes

When the app crashes, Loupe writes a snapshot **synchronously, before the process dies**:
- exception, message, thread, full stack trace,
- the screen that was open,
- the most recent logs, requests and timeline,
- device info.

The crash is then passed to the previous handler, so Crashlytics, Sentry or Bugsnag still receive it.

When the app is opened again:
- a **"The app crashed in the last session"** notification appears,
- the bubble shows a **badge**,
- the Loupe home screen shows a red banner with **View crash** and **Report bug**.

**Create bug report from this crash** fills in the form automatically: a `Crash: …` title, Critical severity, the actual result, steps from the timeline before the crash, and `crash.txt` in the ZIP.

The last 20 crashes are kept. Delete them one by one or all at once from the Crashes screen.

## Timeline

**Loupe › Timeline** shows the newest events first:

| Type | Source |
|---|---|
| Screen | Activity opened/resumed, Fragment shown |
| Tap | A tap on a view (button text, id, class) |
| Network | Every finished request (method, path, status, duration) |
| Log | `WARN` and `ERROR` logs |
| Event | `Loupe.event("…")` from app code |
| App | App started, screenshot, screen recording started/stopped, bug report created, crash |

Screen, Tap and Event entries become the **steps to reproduce**.
