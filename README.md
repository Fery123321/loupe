# Loupe

**Satu alat debug Android untuk QA dan developer**: network inspector, simulator jaringan dan mock, log, timeline, screenshot dengan coretan, rekam layar, crash report, developer panel, dan **bug report sekali tap** dalam satu ZIP. Dibuat untuk menggantikan kombinasi Chucker dan Beagle.

```kotlin
// build.gradle.kts (app)
debugImplementation("io.loupe:loupe:1.0.0")
releaseImplementation("io.loupe:loupe-noop:1.0.0")

// Application.onCreate()
Loupe.install(this)

// OkHttpClient
OkHttpClient.Builder().addInterceptor(LoupeInterceptor()).build()
```

![Loupe: beranda, network, bug report, crash](docs/img/overview.png)

Tiga baris, selesai. Tidak perlu `if (BuildConfig.DEBUG)`, tidak perlu izin overlay, dan tidak perlu mengubah Activity.

---

## Kenapa Loupe?

| Kebutuhan | Chucker | Beagle | **Loupe** |
|---|:-:|:-:|:-:|
| Network inspector (header, body, gambar, gzip) | ✅ | ✅ | ✅ |
| Redaksi header | ✅ | – | ✅ |
| **Redaksi body** (JSON, JSON di dalam string, form) | – | – | ✅ |
| Export cURL / HAR | cURL | – | **cURL + HAR 1.2** |
| **Simulator jaringan** (offline, delay, % gagal) | – | – | ✅ |
| **Mock response tanpa backend** ("Mock this") | – | – | ✅ |
| Log viewer + Timber | – | ✅ | ✅ (tag otomatis) |
| **Timeline → "Langkah reproduksi" otomatis** | – | – | ✅ |
| Screenshot + **coretan/anotasi** | – | ✅ | ✅ |
| Rekam layar yang **aman di Android 14+** | – | ✅ | ✅ |
| Crash report **berisi log dan request terakhir** | – | sebagian | ✅ |
| **Bug report ZIP sekali tap** (md + HAR + log + logcat + lampiran) | – | sebagian | ✅ |
| Developer panel bertipe (toggle/pilihan/teks/slider/aksi/info) | – | ✅ | ✅ (+ prompt restart) |
| Akses QA: bubble, notifikasi, ikon launcher, shake | notifikasi | bubble / shake | **semuanya** |
| Release build kosong (no-op) | ✅ | ✅ | ✅ (384 KB sample, 0 class internal) |

## Fitur untuk QA (tanpa perlu developer)

- **Bubble bulat** di setiap layar (bisa digeser). **Tap** untuk membuka Loupe, **tekan lama** untuk screenshot, coret, lalu laporkan bug.
  - Warna bubble: **ungu** normal, **oranye** saat simulator jaringan aktif, **merah** saat merekam.
  - Badge angka = jumlah request gagal + crash yang belum dilihat.
- **Notifikasi tetap** dengan penghitung live serta tombol *Report bug* dan *Network*.
- **Ikon "Loupe" di launcher**, shortcut aplikasi, dan **goyang HP** untuk membuka Loupe.
- **Report a bug**: judul, severity, langkah reproduksi yang **terisi otomatis** dari timeline, lampiran screenshot/video, lalu *Share* ke Slack, Jira, email, atau tujuan lain.
- **Simulator jaringan**: mode offline, tambahan delay, kegagalan acak, dan mock status/body untuk URL tertentu. Pengaturan bertahan setelah aplikasi di-restart.
- **Tools**: grid overlay 8dp, animasi lambat 5× (khusus aplikasi ini), dark mode khusus aplikasi, restart, hapus data, pintasan ke pengaturan.

## Fitur untuk developer

- API kecil yang terdokumentasi lengkap: [`Loupe`](docs/08-referensi-api.md).
- **Developer panel bertipe**: `val env = Loupe.choice("env", "Environment", listOf("Prod", "Staging"))` lalu baca `env.value`, atau observasi `env.flow`.
- Bekerja dengan **OkHttp 4 dan 5**, Retrofit, Ktor (engine OkHttp), Coil, dan Glide-OkHttp.
- OkHttp, Timber, dan Fragment bersifat **opsional** (`compileOnly`): Loupe tidak menambah versi apa pun ke aplikasi Anda.
- Tidak pernah membuat aplikasi crash: semua hook dibungkus `try/catch`.
- Berjalan di **minSdk 24**, sudah diuji di Android 16 (API 36) dengan edge-to-edge.

## Dokumentasi

| # | Dokumen | Untuk |
|---|---|---|
| 1 | [Mulai cepat (5 menit)](docs/01-mulai-cepat.md) | Developer |
| 2 | [Integrasi lengkap: Gradle, OkHttp, Retrofit, Ktor, Timber, multi-module, flavor](docs/02-integrasi.md) | Developer |
| 3 | [Konfigurasi `LoupeConfig`](docs/03-konfigurasi.md) | Developer |
| 4 | [Developer panel](docs/04-developer-panel.md) | Developer |
| 5 | [Network inspector dan simulator/mock](docs/05-network-dan-simulator.md) | Developer + QA |
| 6 | [Bug report, screenshot, rekaman, crash](docs/06-bug-report-dan-crash.md) | Developer + QA |
| 7 | [**Panduan QA** (tanpa istilah teknis)](docs/07-panduan-qa.md) | QA |
| 8 | [Referensi API](docs/08-referensi-api.md) | Developer |
| 9 | [Privasi dan keamanan](docs/09-privasi-dan-keamanan.md) | Developer, Security |
| 10 | [Troubleshooting dan FAQ](docs/10-troubleshooting-faq.md) | Semua |
| 11 | [Migrasi dari Chucker / Beagle](docs/11-migrasi.md) | Developer |
| 12 | [Arsitektur dan kontribusi](docs/12-arsitektur.md) | Kontributor |

## Struktur repo

```
loupe/          library utama (debug)
loupe-noop/     versi kosong untuk release (API identik)
sample/           aplikasi contoh: semua fitur dalam satu layar
docs/             dokumentasi
```

## Build dan uji

```bash
./gradlew :loupe:testDebugUnitTest      # 24 unit test (Robolectric + MockWebServer)
./gradlew :sample:installDebug            # aplikasi contoh dengan Loupe
./gradlew :sample:installRelease          # aplikasi contoh dengan no-op
./gradlew publishToMavenLocal             # io.loupe:loupe:1.0.0 dan io.loupe:loupe-noop:1.0.0
```

Butuh JDK 17 dan Android SDK 36.
