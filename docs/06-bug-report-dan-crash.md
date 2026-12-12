# 6. Bug report, screenshot, rekaman, dan crash

## Screenshot

Tiga cara:
1. **Tekan lama bubble** (tercepat, dari layar mana pun).
2. Tombol **Screenshot** di beranda Loupe atau di form bug report (**+ Screenshot**).
3. Galeri **Screenshots & recordings › Take screenshot**.

Loupe menyembunyikan bubble, mengambil gambar layar aplikasi dengan `PixelCopy` (tanpa izin tambahan, tanpa dialog), lalu langsung membuka layar **Mark the problem**:
- coret dengan jari (5 warna), **Undo**,
- **Save** untuk menyimpan, atau **Save and report a bug** untuk langsung lanjut ke form.

> Screenshot berisi **jendela aplikasi**, bukan seluruh layar HP. Status bar, dialog sistem, dan aplikasi lain tidak ikut terekam. Untuk itu, gunakan rekam layar.

## Rekam layar

**Record screen** di beranda Loupe, lalu Android menampilkan dialog izin. Pilih **Share entire screen** (atau satu aplikasi), lalu **Share screen**. Loupe kembali ke aplikasi dan bubble berubah menjadi **tombol stop merah**.

Hentikan dengan tap bubble merah, tombol **Stop** di notifikasi, atau **Stop recording** di Loupe. File tersimpan sebagai MP4 H.264 selebar 720 px (ringan untuk dikirim) dan muncul notifikasi "Screen recording saved".

Untuk developer: perekaman berjalan di foreground service bertipe `mediaProjection`. `MediaProjection.Callback` didaftarkan **sebelum** `createVirtualDisplay`, sesuai aturan Android 14+, sehingga tidak crash seperti Finch 2.3.9 di Android 14+.

## Galeri

**Screenshots & recordings** menampilkan semua tangkapan (terbaru di atas). Tap untuk melihat. Gambar bisa dicoret ulang, video diputar langsung. Dari sini Anda bisa **Share**, **Delete**, atau **Report a bug with this**.

## Bug report

Buka dari tombol besar **Report a bug** (beranda), tombol notifikasi, tekan lama bubble, atau dari crash.

### Form

| Kolom | Catatan |
|---|---|
| Title * | Wajib, satu kalimat |
| Severity | Blocker, Critical, Major (default), Minor, Trivial |
| What happened? | Bebas |
| Steps to reproduce | **Terisi otomatis** dari Timeline (layar yang dibuka, tombol yang di-tap, event bisnis), maksimal 15 langkah terakhir, dan bisa diedit |
| Expected / Actual result | Bebas |
| Screenshots & recordings | Pilih dari galeri (centang), atau **+ Screenshot** |
| Attach automatically | Centang yang ingin disertakan: info aplikasi & perangkat, timeline, log aplikasi, network (HAR + teks), logcat |

Draft **tidak hilang** saat Anda keluar untuk mengambil screenshot. Tombol **New** mengosongkan form.

### Hasil

- **Share report** membuat ZIP dan membuka share sheet Android (Slack, Gmail, Drive, Jira, Teams, dan sebagainya). Ringkasan markdown ikut sebagai teks pesan.
- **Copy as text** menyalin ringkasan markdown ke clipboard, cocok untuk ditempel di tiket.

### Isi ZIP

```
bugreport-20261212-174426-not-found-shows-raw-error.zip
├── report.md        ringkasan: judul, severity, aplikasi, perangkat, langkah, expected/actual, request gagal
├── device.txt       versi aplikasi, perangkat, OS, layar, memori, izin, nilai developer panel
├── timeline.txt     semua event berurutan waktu
├── logs.txt         log aplikasi (Timber / Loupe.log)
├── network.har      HAR 1.2: buka di Chrome DevTools › Network › Import
├── network.txt      request dalam bentuk teks
├── logcat.txt       logcat proses aplikasi (3000 baris terakhir)
├── crash.txt        jika bug report dibuat dari crash
└── attachments/     screenshot dan rekaman yang dipilih
```

Semua header dan key rahasia **sudah disamarkan** di dalam ZIP (lihat [Privasi](09-privasi-dan-keamanan.md)).

Contoh `report.md`:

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

## Crash

Saat aplikasi crash, Loupe menulis snapshot **secara sinkron sebelum proses mati**:
- exception, pesan, thread, stack trace lengkap,
- layar yang sedang terbuka,
- log, request, dan timeline terakhir,
- info perangkat.

Setelah itu crash diteruskan ke handler sebelumnya, jadi Crashlytics, Sentry, atau Bugsnag tetap menerima crash-nya.

Saat aplikasi dibuka lagi:
- notifikasi **"The app crashed in the last session"** muncul,
- bubble menampilkan **badge**,
- beranda Loupe menampilkan banner merah dengan **View crash** dan **Report bug**.

**Create bug report from this crash** mengisi form otomatis: judul `Crash: …`, severity Critical, actual result, langkah dari timeline sebelum crash, dan `crash.txt` di ZIP.

Maksimal 20 crash terakhir disimpan. Hapus satu per satu atau semuanya dari layar Crashes.

## Timeline

**Loupe › Timeline** menampilkan event terbaru di atas:

| Jenis | Sumber |
|---|---|
| Screen | Activity dibuka/kembali, Fragment ditampilkan |
| Tap | Tap pada view (teks tombol, id, class) |
| Network | Setiap request selesai (method, path, status, durasi) |
| Log | Log `WARN` dan `ERROR` |
| Event | `Loupe.event("…")` dari kode aplikasi |
| App | Aplikasi dimulai, screenshot, rekam layar mulai/selesai, bug report dibuat, crash |

Event Screen, Tap, dan Event menjadi **langkah reproduksi**.
