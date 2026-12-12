# 1. Mulai cepat (5 menit)

Target: Loupe berjalan di debug build aplikasi Anda, dengan network inspector dan log aktif.

## Langkah 1: Tambahkan dependency

Pilih **salah satu** sumber.

**A. Dari Maven (internal repo atau `mavenLocal()`)**

```kotlin
// app/build.gradle.kts
dependencies {
    debugImplementation("io.loupe:loupe:1.0.0")
    releaseImplementation("io.loupe:loupe-noop:1.0.0")
}
```

Untuk mencoba secara lokal, jalankan `./gradlew publishToMavenLocal` di repo Loupe, lalu tambahkan `mavenLocal()` ke `repositories` di `settings.gradle.kts`.

**B. Sebagai module di repo Anda**

Salin folder `loupe/` dan `loupe-noop/` ke root project, lalu:

```kotlin
// settings.gradle.kts
include(":loupe", ":loupe-noop")

// app/build.gradle.kts
dependencies {
    debugImplementation(project(":loupe"))
    releaseImplementation(project(":loupe-noop"))
}
```

> Kedua artifact punya **API yang identik**. Kode Anda memanggil `Loupe.*` tanpa `if (BuildConfig.DEBUG)`. Di release build, semua panggilan itu kosong.

## Langkah 2: Install di `Application`

```kotlin
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Loupe.install(this)
    }
}
```

Belum punya class `Application`? Buat seperti di atas dan daftarkan di `AndroidManifest.xml` dengan `android:name=".App"`.

## Langkah 3: Pasang interceptor OkHttp

```kotlin
val client = OkHttpClient.Builder()
    .addInterceptor(AuthInterceptor())     // interceptor Anda sendiri dulu
    .addInterceptor(LoupeInterceptor())  // Loupe paling akhir
    .build()
```

Interceptor Loupe dipasang **terakhir** agar ia melihat request final, termasuk header auth (yang otomatis disamarkan).

## Langkah 4 (opsional): Timber

```kotlin
Timber.plant(Timber.DebugTree(), LoupeTimberTree())
```

Tanpa Timber, gunakan `Loupe.d/i/w/e("pesan")`.

## Langkah 5: Jalankan

Jalankan debug build. Anda akan melihat:

1. **Bubble ungu** di kanan layar. Tap untuk membuka Loupe.
2. Di Android 13+, ketuk "Allow" pada banner di Loupe agar **notifikasi** muncul.
3. Ikon **Loupe** baru di launcher.

Selesai. Lanjutkan ke:
- [Developer panel](04-developer-panel.md) untuk menambah toggle/flag yang bisa diubah QA.
- [Panduan QA](07-panduan-qa.md) untuk dibagikan ke tim QA.
