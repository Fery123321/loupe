# 12. Arsitektur dan kontribusi

## Modul

```
loupe/
  io.loupe                 API publik: Loupe, LoupeConfig, LoupeValue, LoupeLevel,
                             LoupeInterceptor, LoupeTimberTree
  io.loupe.internal        inti (tidak stabil, jangan dipakai langsung)
    LoupeCore              singleton: memegang semua store, flow UI, start()
    Stores                   RingStore (thread-safe, StateFlow, newest-first),
                             LogStore, TimelineStore (+ steps()), NetworkStore, HttpTransaction
    NetworkRecorder          logika interceptor: simulator → mock → proceed → catat (peekBody, gzip, gambar, redaksi)
    Simulator                SimulatorState + MockRule, disimpan sebagai JSON di SharedPreferences
    Format / Redactor        format waktu/ukuran/JSON/cURL; redaksi header, JSON, JSON escaped, form
    Panel                    PanelItem + PanelRegistry (dedupe per key, persist "value.<key>")
    ActivityTracker          lifecycle callbacks: timeline layar, bubble, TapRecorder (Window.Callback), FragmentTracker
    Overlays                 BubbleView (drag/snap/long-press/badge/warna), GridView, ShakeDetector
    Crashes                  CrashHandler (tulis sinkron, chain ke handler lama), CrashStore, CrashReport
    Captures                 Screenshotter (PixelCopy), ScreenRecordService (MediaProjection), CaptureStore, FileProvider
    Notifier                 channel status/alerts, notifikasi live (combine + conflate), shortcut
    BugReport                markdown, ZIP, HAR 1.2
    DeviceInfo, Tools        info perangkat, animasi lambat, night mode, restart, clear data, logcat
  io.loupe.ui              Compose: LoupeActivity (back stack sederhana) + layar-layar
loupe-noop/                API identik, semua kosong
sample/                      aplikasi contoh (View + Fragment, OkHttp, Timber, panel)
```

## Keputusan desain

| Keputusan | Alasan |
|---|---|
| Satu Activity Compose dengan back stack sendiri, tanpa Navigation | Tidak menambah dependency ke aplikasi host |
| Task affinity terpisah (`<applicationId>.loupe`) | Loupe tidak mengacaukan back stack aplikasi; screenshot bisa membawa aplikasi kembali ke depan |
| `configChanges` di LoupeActivity | Ganti dark mode/rotasi tidak mereset layar Loupe |
| Bubble sebagai view di `decorView` | Tidak butuh izin overlay; ikut lifecycle Activity |
| Tap dicatat lewat `Window.Callback` | Tanpa accessibility service, tanpa mengubah kode aplikasi |
| OkHttp/Timber/Fragment `compileOnly` | Tidak memaksakan versi; fitur nonaktif jika class tidak ada |
| Redaksi saat menyimpan | Rahasia tidak pernah ada di memori Loupe, HAR, atau ZIP |
| Snapshot crash ditulis dengan `commit()` dan IO sinkron | Proses akan mati; async tidak sempat jalan |
| Screenshot dengan `PixelCopy` | Tanpa dialog izin; MediaProjection hanya untuk video |
| Callback MediaProjection sebelum `createVirtualDisplay` | Wajib di Android 14+ (penyebab crash Finch) |
| Semua hook dibungkus `runCatching` | Loupe tidak boleh membuat aplikasi host crash |

## Alur request

```
App → [interceptor lain] → LoupeInterceptor
        ├─ catat transaksi "pending" (StateFlow → UI live)
        ├─ offline?          → lempar UnknownHostException
        ├─ delay?            → Thread.sleep
        ├─ gagal acak?       → lempar IOException
        ├─ mock cocok?       → Response buatan (X-Loupe-Mock)
        └─ chain.proceed()   → peekBody(maxBodyBytes) → gunzip → redaksi → update transaksi → timeline
```

## Uji

```bash
./gradlew :loupe:testDebugUnitTest
```

| Suite | Isi |
|---|---|
| `RedactorTest` (6) | header, JSON, JSON escaped, header di body, form, key mirip tidak ikut |
| `SimulatorTest` (5) | pencocokan rule, urutan, persist lintas instance, upsert |
| `NetworkRecorderTest` (7) | MockWebServer: sukses + redaksi, POST + 4xx, gzip, offline, mock, 100% gagal, HAR |
| `StoresTest` (3) | ring buffer, langkah timeline, warn → timeline |
| `LoupeApiTest` (3) | persist panel + dedupe + reset, action/info, install end-to-end |

Uji manual di emulator API 36 (lihat sample): semua layar, mock, simulator, screenshot + anotasi, ZIP, crash, rekam layar, dark mode, release no-op.

## Menambah fitur

1. Logika di `internal/` dengan unit test.
2. Layar di `ui/`, gunakan `LoupeScreen`, `SectionTitle`, `KeyValue`, `CodeBlock`, dan `EmptyState` dari `Components.kt`.
3. Daftarkan `Route` di `LoupeActivity.kt`.
4. API publik baru: tambahkan juga di `loupe-noop` dengan signature identik, lalu dokumentasikan di [Referensi API](08-referensi-api.md).
5. Jalankan unit test, `:sample:assembleDebug`, dan `:sample:assembleRelease`.

## Rilis

1. Naikkan `version` di `build.gradle.kts` root.
2. `./gradlew :loupe:testDebugUnitTest publishToMavenLocal` (atau `publish` ke repo internal setelah menambahkan `repositories {}` di blok `publishing`).
3. Catat perubahan di `CHANGELOG.md`.
