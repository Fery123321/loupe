# Loupe Sample

Aplikasi contoh yang memperlihatkan seluruh integrasi Loupe:

| File | Isi |
|---|---|
| `build.gradle.kts` | `debugImplementation(:loupe)` + `releaseImplementation(:loupe-noop)` |
| `SampleApp.kt` | `Loupe.install` dengan redaksi tambahan, Timber |
| `DebugSettings.kt` | Developer panel: environment (restart), user id, flag, slider, action, info |
| `Api.kt` | OkHttp + `LoupeInterceptor` (terakhir), 10 contoh request (200/401/404/422/500, lambat, gambar, gzip, form, host tidak ada) |
| `MainActivity.kt` | Tombol request, log, event, crash, buka Loupe |
| `CheckoutActivity.kt` | Activity kedua dengan 2 Fragment (timeline layar/fragment) |

```bash
./gradlew :sample:installDebug     # dengan Loupe
./gradlew :sample:installRelease   # no-op (ditandatangani dengan debug key khusus untuk uji)
```
