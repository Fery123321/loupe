# 11. Migrasi dari Chucker / Beagle

## Dari Chucker

| Chucker | Loupe |
|---|---|
| `debugImplementation("com.github.chuckerteam.chucker:library")` + `releaseImplementation(...library-no-op)` | `debugImplementation("io.loupe:loupe")` + `releaseImplementation("io.loupe:loupe-noop")` |
| `ChuckerInterceptor.Builder(context).collector(...).redactHeaders("Auth").build()` | `LoupeInterceptor()` (konfigurasi di `LoupeConfig`) |
| `.redactHeaders(...)` | `LoupeConfig(redactHeaders = ...)`, ditambah redaksi body lewat `redactBodyKeys` |
| `.maxContentLength(...)` | `LoupeConfig(maxBodyBytes = ...)` |
| `ChuckerCollector(retentionPeriod = ...)` | `LoupeConfig(maxTransactions = ...)` (berbasis jumlah, di memori) |
| `.alwaysReadResponseBody(true)` | Selalu (lewat `peekBody`, aman untuk streaming) |
| `Chucker.getLaunchIntent(context)` | `Loupe.show(context)` |
| Notifikasi Chucker | Notifikasi Loupe (penghitung + Report bug + Network) |
| Export `.txt`/HAR | Share HAR dari daftar, teks/cURL dari detail |

Langkah:
1. Ganti dependency.
2. Ganti `ChuckerInterceptor(...)` dengan `LoupeInterceptor()` di posisi **terakhir** `addInterceptor`.
3. Pindahkan daftar `redactHeaders` ke `LoupeConfig`.
4. Tambahkan `Loupe.install(this)` di `Application`.

Yang tidak ada di Loupe: penyimpanan request di database lintas restart (Loupe menyimpan di memori; snapshot crash tetap disimpan ke disk), dan GraphQL operation name.

## Dari Beagle

| Beagle | Loupe |
|---|---|
| `Beagle.initialize(application, behavior = Behavior(...))` | `Loupe.install(application, LoupeConfig(...))` |
| `Beagle.set(HeaderModule(...), SwitchModule(...), ...)` | Deklarasi item satu per satu: `Loupe.toggle/choice/text/slider/action/info` |
| `SwitchModule(text = "X", onValueChanged = { … })` | `val x = Loupe.toggle("x", "X")`, lalu baca `x.value` atau `x.flow` |
| `SingleSelectionListModule` / `MultipleSelectionListModule` | `Loupe.choice(...)` (multiple: beberapa `toggle` dalam satu `section`) |
| `TextInputModule` | `Loupe.text(...)` |
| `SliderModule` | `Loupe.slider(...)` |
| `TextModule(type = BUTTON)` / `ItemListModule` | `Loupe.action(...)` |
| `KeyValueListModule` / `TextModule` | `Loupe.info(...)` |
| `NetworkLogListModule` + `BeagleOkHttpLogger` | `LoupeInterceptor` + layar Network |
| `LogListModule` + `Beagle.log(...)` | `LoupeTimberTree` / `Loupe.log(...)` |
| `ScreenCaptureToolboxModule` | Screenshot (tekan lama bubble) + Record screen |
| `BugReportButtonModule` | **Report a bug** (ZIP lengkap + langkah otomatis) |
| `AnimationDurationSwitchModule` | Tools › Slow animations |
| `KeylineOverlaySwitchModule` | Tools › Grid overlay |
| `DeviceInfoModule` / `AppInfoButtonModule` | App & device info, Tools › App settings |
| `DeveloperOptionsButtonModule` | Tools › Developer options |
| `ForceCrashButtonModule` | Tidak perlu: tambahkan `Loupe.action("Crash") { throw … }` jika diinginkan |
| `LoremIpsumGeneratorModule`, `GalleryModule` | Galeri: Screenshots & recordings |
| Shake / drawer | Bubble, shake, notifikasi, ikon launcher |

Perbedaan desain: Beagle menyimpan state UI di modul (callback). Loupe mengembalikan **nilai bertipe yang tersimpan** sehingga kode aplikasi cukup membaca `.value`, dan versi release otomatis memakai default.

## Hidup berdampingan

Selama migrasi, Loupe bisa dipasang bersama Chucker/Beagle. Setelah tim QA nyaman, hapus yang lama untuk mengurangi ukuran APK debug dan duplikasi notifikasi.
