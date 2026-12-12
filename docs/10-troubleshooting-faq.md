# 10. Troubleshooting and FAQ

## The bubble doesn't appear

| Cause | Fix |
|---|---|
| `Loupe.install` isn't called, or the `Application` isn't registered in the manifest | Check `android:name` on `<application>` |
| The build uses `loupe-noop` | Check `Loupe.isEnabled`, or run `./gradlew :app:dependencies --configuration debugRuntimeClasspath \| grep loupe` |
| `showBubble = false` | Change the config |
| Hidden from Tools | Restart the app |
| Immersive full-screen Activity or a small window (dialog activity) | The bubble may be covered or out of bounds. Use the notification, launcher icon or shake. |

## The notification doesn't appear

Android 13+ needs the notification permission. Open Loupe and tap **Allow** on the banner, or turn it on in the app's settings. For automation/CI: `adb shell pm grant <package> android.permission.POST_NOTIFICATIONS`.

## Requests aren't recorded

- Was the interceptor added with `addNetworkInterceptor`? Switch to `addInterceptor`.
- More than one `OkHttpClient`? Add it to all of them, or build them from one shared builder (`baseClient.newBuilder()`).
- A third-party library builds its own client (payment or analytics SDKs). Requests through that path can't be recorded.
- WebView, `HttpURLConnection`, Cronet and gRPC aren't supported.

## The Authorization header isn't visible

Loupe's interceptor was added **before** the auth interceptor. Move Loupe to the end. (The value is shown as `•••`, but the header name should be visible.)

## A mock doesn't work

- Make sure the mock's switch is **on** and the bubble is **orange**.
- `URL contains` is case-sensitive, and the method must match (or be `ANY`).
- Is there another matching mock above it? The first one wins.
- Does the app use an HTTP cache? Responses from OkHttp's cache still pass through application interceptors, so they should still be mocked. If the app has its own cache on top of OkHttp (Room, memory), clear it first.

## Black or empty screenshot

- The screen uses `FLAG_SECURE`. That's intended by Android.
- SurfaceView/video/map content can appear black on some older devices (API < 26 falls back to `View.draw`).

## Screen recording fails

- The permission dialog was cancelled: try again and choose **Share screen**.
- Emulator: after recording, the emulator's graphics sometimes freeze ("Failed to find ColorBuffer" in the emulator log). This is an emulator bug, not an app bug. Restart the emulator with `adb emu kill`. It doesn't happen on physical phones.
- The video won't play inside Loupe (emulator decoder): use **Share** to open it in another app.

## Taps recorded as `AndroidComposeView`

Normal for Compose. Add `Loupe.event("Tap Checkout")` in important `onClick`s.

## Steps to reproduce contain irrelevant steps

Steps come from the last 15 Screen/Tap/Event entries. Edit them in the form, or tap the delete icon on the Timeline screen before you start reproducing the bug.

## The app is slow while Loupe is on

- Large bodies (>1 MB) are truncated at `maxBodyBytes`. Lower it if the app downloads a lot of large JSON.
- Lower `maxTransactions`/`maxLogs` on low-end devices.
- Is LoupeInterceptor on the image loader? Give it a separate client.

## Conflicts with Chucker/Beagle

Loupe can run alongside both. Add Chucker's interceptor **after** Loupe so requests mocked by Loupe aren't recorded twice (or remove Chucker, see [Migration](11-migration.md)).

## Other crash handlers (Crashlytics, Sentry)

Loupe calls the previous handler after writing its snapshot, so `install` order doesn't matter. If another SDK installs its handler **after** Loupe and doesn't forward to the previous handler, Loupe's snapshot isn't written. To be safe, call `Loupe.install` last in `onCreate`.

## FAQ

**Is Loupe safe for builds shared with external testers?**
Yes, as long as the build is meant for testing. All data stays on the phone. Never use `loupe` in a Play Store build.

**How much does it add to the debug APK?**
Only debug builds grow. The largest part is Compose and Material3; if the app already uses Compose, the increase is small. Release builds don't grow (the no-op is just a few small classes).

**Does it need the "Display over other apps" permission?**
No. The bubble is a view inside the app's own window.

**Does gesture navigation conflict with Loupe?**
No. Loupe doesn't use edge swipes (the problem DebugDrawer has).

**What about multiple processes?**
Loupe runs in the process where `install` is called. Only call it in the main process if the app has other processes.

**Does it work on Android TV / Wear?**
Not tested yet.
