# 10. Troubleshooting dan FAQ

## Bubble tidak muncul

| Penyebab | Solusi |
|---|---|
| `Loupe.install` tidak dipanggil, atau `Application` tidak terdaftar di manifest | Cek `android:name` di `<application>` |
| Build memakai `loupe-noop` | Cek `Loupe.isEnabled`, atau jalankan `./gradlew :app:dependencies --configuration debugRuntimeClasspath \| grep loupe` |
| `showBubble = false` | Ubah config |
| Disembunyikan dari Tools | Restart aplikasi |
| Activity full-screen imersif atau window kecil (dialog activity) | Bubble mungkin tertutup atau berada di luar area. Gunakan notifikasi, ikon launcher, atau shake. |

## Notifikasi tidak muncul

Android 13+ butuh izin notifikasi. Buka Loupe lalu tap **Allow** di banner, atau aktifkan di pengaturan aplikasi. Untuk otomasi/CI: `adb shell pm grant <package> android.permission.POST_NOTIFICATIONS`.

## Request tidak tercatat

- Interceptor dipasang dengan `addNetworkInterceptor`? Ganti ke `addInterceptor`.
- Ada lebih dari satu `OkHttpClient`? Pasang di semuanya, atau buat dari satu builder bersama (`baseClient.newBuilder()`).
- Library pihak ketiga membuat client sendiri (SDK pembayaran, analitik). Lewat jalur itu tidak bisa dicatat.
- WebView, `HttpURLConnection`, Cronet, dan gRPC tidak didukung.

## Header Authorization tidak terlihat

Interceptor Loupe dipasang **sebelum** interceptor auth. Pindahkan Loupe ke paling akhir. (Nilainya memang tampil `•••`, tetapi nama headernya harus terlihat.)

## Mock tidak bekerja

- Pastikan switch mock **aktif** dan bubble **oranye**.
- `URL contains` peka huruf besar/kecil, dan method harus cocok (atau `ANY`).
- Ada mock lain di atasnya yang juga cocok? Yang pertama menang.
- Aplikasi memakai cache HTTP? Response dari cache OkHttp tetap melewati application interceptor, jadi seharusnya tetap kena mock. Jika aplikasi punya cache sendiri di atas OkHttp (Room, memori), bersihkan dulu.

## Screenshot hitam atau kosong

- Layar memakai `FLAG_SECURE`. Ini disengaja Android.
- Konten SurfaceView/video/peta bisa tampil hitam di beberapa perangkat lama (API < 26 memakai fallback `View.draw`).

## Rekam layar gagal

- Dialog izin dibatalkan: ulangi dan pilih **Share screen**.
- Emulator: setelah merekam, grafis emulator kadang macet ("Failed to find ColorBuffer" di log emulator). Ini bug emulator, bukan aplikasi. Restart emulator dengan `adb emu kill`. Di HP fisik tidak terjadi.
- Video tidak bisa diputar di Loupe (decoder emulator): gunakan **Share** untuk membukanya di aplikasi lain.

## Tap tercatat sebagai `AndroidComposeView`

Normal untuk Compose. Tambahkan `Loupe.event("Tap Checkout")` di `onClick` penting.

## Langkah reproduksi berisi langkah yang tidak relevan

Langkah diambil dari 15 event Screen/Tap/Event terakhir. Edit di form, atau tekan ikon hapus di layar Timeline sebelum mulai mereproduksi bug.

## Aplikasi lambat saat Loupe aktif

- Body besar (>1 MB) dipotong di `maxBodyBytes`. Turunkan nilainya jika aplikasi banyak mengunduh JSON besar.
- Kurangi `maxTransactions`/`maxLogs` di perangkat low-end.
- Image loader dipasangi LoupeInterceptor? Pisahkan client-nya.

## Konflik dengan Chucker/Beagle

Loupe bisa berjalan berdampingan dengan keduanya. Interceptor Chucker sebaiknya dipasang **sesudah** Loupe agar request yang di-mock Loupe tidak tercatat dua kali (atau hapus Chucker, lihat [Migrasi](11-migrasi.md)).

## Crash handler lain (Crashlytics, Sentry)

Loupe memanggil handler sebelumnya setelah menulis snapshot, jadi urutan `install` tidak masalah. Jika SDK lain memasang handler **sesudah** Loupe dan tidak meneruskan ke handler sebelumnya, snapshot Loupe tidak dibuat. Panggil `Loupe.install` paling akhir di `onCreate` untuk amannya.

## FAQ

**Apakah Loupe aman untuk build yang dibagikan ke tester eksternal?**
Ya, selama build itu memang untuk testing. Semua data tetap di HP. Jangan memakai `loupe` di build Play Store.

**Berapa besar tambahan ukuran APK debug?**
Hanya debug build yang bertambah. Bagian terbesar adalah Compose dan Material3; jika aplikasi sudah memakai Compose, tambahannya kecil. Release build tidak bertambah (no-op hanya beberapa class kecil).

**Apakah butuh izin "Display over other apps"?**
Tidak. Bubble adalah view di dalam window aplikasi sendiri.

**Apakah gesture navigation bentrok dengan Loupe?**
Tidak. Loupe tidak memakai swipe dari pinggir layar (masalah yang dialami DebugDrawer).

**Bagaimana dengan multi-process?**
Loupe berjalan di proses tempat `install` dipanggil. Panggil hanya di proses utama jika aplikasi punya proses lain.

**Bisa dipakai di Android TV / Wear?**
Belum diuji.
