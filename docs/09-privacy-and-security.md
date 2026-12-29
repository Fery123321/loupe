# 9. Privacy and security

## Principles

1. **No data leaves the phone** unless the user taps Share or Copy. Loupe has no server, no analytics and no network connection of its own.
2. **Secrets are redacted before they're stored**, not just when they're displayed. The in-memory data, crash snapshots, HAR, ZIP, cURL and clipboard are all already safe.
3. **Nothing in release**: `loupe-noop` contains no recording code, no manifest components and no permissions.

## Redaction

| Part | Rule |
|---|---|
| Request & response headers | Names in `redactHeaders` (case-insensitive) → `•••` |
| JSON bodies | Keys in `redactBodyKeys` **and** `redactHeaders` → value `"•••"` (string, number, boolean, null) at any depth |
| JSON inside a string | E.g. `{"data":"{\"password\":\"x\"}"}` (common with servers that echo the request) → also redacted |
| Forms (`a=1&password=x`) | Fields in `redactBodyKeys` → `password=•••` |
| Taps in the timeline | Text fields are recorded by their hint, never by what was typed |
| URL / query string | **Not** redacted. Don't put tokens in query strings. |

Defaults:
- `redactHeaders` = `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie`
- `redactBodyKeys` = `password`, `access_token`, `refresh_token`, `client_secret`

Add your app's own:

```kotlin
LoupeConfig(
    redactHeaders = LoupeConfig().redactHeaders + setOf("X-Api-Key", "X-Device-Token"),
    redactBodyKeys = LoupeConfig().redactBodyKeys + setOf("pin", "otp", "cvv", "card_number", "ssn"),
)
```

Matching uses the **exact key name** (not a substring), so `pin` doesn't redact `pinned` or `spin`.

Known limitations:
- Escaped JSON string values that themselves contain escaped quotes (`\\\"`) may only be partly redacted.
- Binary, XML and protobuf bodies aren't redacted per field. Keep secrets in headers.
- App logs (`Timber`, `Loupe.log`) and **logcat** are stored as-is. Don't log secrets. Untick *Logcat* in the bug report form if in doubt.

Verified on the emulator: httpbin responses that echo `Authorization`, `X-Api-Key` and a password (in `json` and inside the `data` string) show `•••`, and the bug report ZIP contains 0 occurrences of those secrets.

## Data on the device

All files live in the app's private storage (`/data/data/<package>/…`), can't be read by other apps, and are deleted on uninstall or when the app's data is cleared. Files shared through Share use a `FileProvider` (`<applicationId>.loupe.files`) with temporary read permission.

## Release builds

Make sure release uses `loupe-noop`:

```bash
./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep loupe
# must show: com.github.Fery123321.loupe:loupe-noop
```

Then check the APK (see [Integration](02-integration.md#making-sure-loupe-doesnt-ship-in-release)).

Internal QA builds distributed through Firebase App Distribution or similar are still safe, because the data can only be read through the UI on that phone.

## Screenshots and recordings

- Screenshots only capture **your app's window**.
- Screen recording needs the user's explicit consent through Android's system dialog **every time**, and always shows a recording indicator in the status bar.
- Screens with `FLAG_SECURE` appear black in screenshots and recordings. That's intended by Android.
