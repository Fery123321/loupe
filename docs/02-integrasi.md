# 2. Integrasi lengkap

## Persyaratan

| | Minimum |
|---|---|
| minSdk | 24 (Android 7.0) |
| compileSdk aplikasi | 34 atau lebih baru (disarankan 36) |
| Kotlin | 1.9+ (Loupe dikompilasi dengan Kotlin 2.3) |
| OkHttp | 4.x atau 5.x (opsional) |
| Timber | 4.7+ (opsional) |
| UI aplikasi | View, Compose, Fragment: semuanya didukung |

Loupe membawa dependency berikut (hanya di debug build): AndroidX Core, Activity Compose, Lifecycle, Compose UI + Material3 (BOM 2025.09), dan kotlinx-coroutines. Artifact `loupe-noop` hanya membawa `kotlinx-coroutines-core` (untuk tipe `StateFlow` di `LoupeValue.flow`).

## Gradle

### Build type standar

```kotlin
dependencies {
    debugImplementation("io.loupe:loupe:1.0.0")
    releaseImplementation("io.loupe:loupe-noop:1.0.0")
}
```

### Build type atau flavor tambahan (`staging`, `qa`, `internal`)

Setiap konfigurasi yang dipakai QA harus memakai `loupe`, sisanya `loupe-noop`.

```kotlin
android {
    buildTypes {
        create("staging") { initWith(getByName("release")); matchingFallbacks += "release" }
    }
}
dependencies {
    debugImplementation("io.loupe:loupe:1.0.0")
    "stagingImplementation"("io.loupe:loupe:1.0.0")     // QA menguji build staging
    releaseImplementation("io.loupe:loupe-noop:1.0.0")
}
```

Untuk flavor, gunakan nama konfigurasi gabungan, misalnya `"qaDebugImplementation"`.

> **Jangan** memakai `implementation(loupe)` biasa: Loupe akan ikut ke Play Store.

### Version catalog

```toml
[versions]
loupe = "1.0.0"
[libraries]
loupe = { module = "io.loupe:loupe", version.ref = "loupe" }
loupe-noop = { module = "io.loupe:loupe-noop", version.ref = "loupe" }
```

```kotlin
debugImplementation(libs.loupe)
releaseImplementation(libs.loupe.noop)
```

### Multi-module

Module mana pun yang memanggil `Loupe.*` (misalnya `:core:network` yang membuat `OkHttpClient`) bisa memakai artifact no-op untuk **compile**. Module `:app` yang menentukan artifact mana yang dipakai saat runtime:

```kotlin
// :core:network/build.gradle.kts
dependencies { compileOnly("io.loupe:loupe-noop:1.0.0") }

// :app/build.gradle.kts
dependencies {
    debugImplementation("io.loupe:loupe:1.0.0")
    releaseImplementation("io.loupe:loupe-noop:1.0.0")
}
```

Cara ini aman karena kedua artifact punya nama class dan signature yang sama persis.

## Jaringan

### OkHttp

```kotlin
OkHttpClient.Builder()
    .addInterceptor(LoupeInterceptor())
    .build()
```

- Pakai `addInterceptor` (application interceptor), **bukan** `addNetworkInterceptor`. Hanya dengan cara ini simulator dan mock bisa memotong request sebelum keluar.
- Taruh **paling akhir** supaya header dari interceptor lain ikut tercatat.
- Jika punya beberapa `OkHttpClient` (API, upload, image), pasang di semua client yang ingin dipantau.

### Retrofit

Retrofit memakai OkHttp, jadi cukup berikan client di atas: `Retrofit.Builder().client(client)`.

### Ktor

Gunakan engine OkHttp:

```kotlin
HttpClient(OkHttp) {
    engine { addInterceptor(LoupeInterceptor()) }
}
```

### Coil / Glide / Picasso

Berikan `OkHttpClient` yang sama ke image loader jika request gambar ingin terlihat. Biasanya ini **tidak** disarankan karena terlalu banyak entri; buat client terpisah tanpa Loupe untuk gambar.

### WebSocket, gRPC, Cronet

Belum didukung. Loupe hanya mencatat panggilan HTTP yang melewati OkHttp.

## Log

| Sumber log | Integrasi |
|---|---|
| Timber | `Timber.plant(LoupeTimberTree())`. Tag diisi otomatis dengan nama class. Tree ini **tidak** menulis ke logcat, jadi tetap pasang `Timber.DebugTree()` jika perlu. |
| Logger sendiri | Panggil `Loupe.log(level, tag, message, throwable)` dari logger Anda. |
| `android.util.Log` | Tidak ditangkap langsung, tetapi **logcat proses aplikasi** ikut masuk ke bug report (`logcat.txt`). |

`WARN` dan `ERROR` juga otomatis muncul di Timeline.

## Event bisnis

```kotlin
Loupe.event("Checkout: 2 item, total Rp120.000")
```

Event muncul di Timeline dan di **langkah reproduksi** bug report. Tambahkan di titik penting (login sukses, item ditambah ke keranjang, pembayaran dimulai) agar laporan QA lebih mudah dipahami.

## Jetpack Compose

Tidak perlu apa-apa. Bubble, screenshot, dan shake bekerja untuk Compose. Catatan: tap di layar Compose tercatat sebagai `AndroidComposeView` karena Compose tidak punya View per tombol. Tambahkan `Loupe.event(...)` di `onClick` penting agar langkah reproduksi tetap jelas.

## Membuka Loupe dari kode

```kotlin
Loupe.show(context)
```

Misalnya dari menu tersembunyi, gestur khusus, atau deep link debug.

## ProGuard / R8

Tidak perlu aturan tambahan. `consumer-rules.pro` sudah disertakan, dan artifact `loupe-noop` aman untuk minify.

## Memastikan Loupe tidak ikut ke release

```bash
./gradlew :app:assembleRelease
unzip -p app/build/outputs/apk/release/*.apk 'classes*.dex' | LC_ALL=C grep -a -c 'Lio/loupe/internal/'
```

Hasilnya harus `0`. Di aplikasi contoh, APK release berukuran 384 KB tanpa satu pun class internal Loupe.
