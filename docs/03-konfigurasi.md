# 3. Konfigurasi

Semua pengaturan dilewatkan sekali saat install. Semua punya nilai default yang masuk akal, jadi `Loupe.install(this)` sudah cukup.

```kotlin
Loupe.install(
    this,
    LoupeConfig(
        showBubble = true,
        showNotification = true,
        shakeToOpen = true,
        recordTaps = true,
        catchCrashes = true,
        redactHeaders = LoupeConfig().redactHeaders + "X-Api-Key",
        redactBodyKeys = LoupeConfig().redactBodyKeys + setOf("pin", "otp", "card_number"),
        maxBodyBytes = 256L * 1024,
        maxTransactions = 500,
        maxLogs = 3000,
        maxTimelineEvents = 300,
    ),
)
```

Dari Java, `new LoupeConfig()` tersedia berkat `@JvmOverloads`.

## Tabel opsi

| Opsi | Default | Fungsi |
|---|---|---|
| `showBubble` | `true` | Tombol bulat yang bisa digeser di setiap Activity. Tap untuk membuka, tekan lama untuk screenshot. Tidak butuh izin overlay. |
| `showNotification` | `true` | Notifikasi tetap (prioritas rendah) dengan penghitung request/error dan tombol *Report bug* dan *Network*. Di Android 13+ butuh izin notifikasi; Loupe menampilkan banner untuk memintanya. |
| `shakeToOpen` | `true` | Goyang HP untuk membuka Loupe. Sensor hanya aktif saat aplikasi di foreground. |
| `recordTaps` | `true` | Mencatat tap (teks tombol, id view, class) ke Timeline untuk langkah reproduksi. Isi `EditText` **tidak** pernah dicatat. |
| `catchCrashes` | `true` | Menyimpan snapshot crash (stack trace + log + request + timeline) **sebelum** proses mati, lalu meneruskan crash ke handler sebelumnya (Crashlytics dan sejenisnya tetap jalan). |
| `redactHeaders` | `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie` | Nilai header ini diganti `•••` sebelum disimpan. Nama header ini **juga** disamarkan jika muncul sebagai key JSON di body. |
| `redactBodyKeys` | `password`, `access_token`, `refresh_token`, `client_secret` | Key JSON dan field form yang nilainya diganti `•••`. Tidak peka huruf besar/kecil, dan juga berlaku untuk JSON di dalam string. |
| `maxBodyBytes` | 256 KB | Body yang lebih besar dipotong di inspector. Request asli **tidak** diubah. |
| `maxTransactions` | 500 | Jumlah request yang disimpan di memori (yang terbaru). |
| `maxLogs` | 3000 | Jumlah entri log di memori. |
| `maxTimelineEvents` | 300 | Jumlah event Timeline di memori. |

## Ikon launcher Loupe

Loupe menambahkan ikon "Loupe" kedua di launcher (khusus debug build) agar QA bisa langsung membuka Loupe. Untuk mematikannya, tambahkan di `app/src/debug/res/values/loupe.xml`:

```xml
<resources>
    <bool name="loupe_add_launcher_icon">false</bool>
</resources>
```

Nama ikon bisa diganti dengan meng-override string `loupe_launcher_label`.

## Izin yang ditambahkan (hanya di debug build)

| Izin | Untuk |
|---|---|
| `POST_NOTIFICATIONS` | Notifikasi status (Android 13+, diminta lewat banner, tidak otomatis) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Rekam layar |
| `REORDER_TASKS` | Membawa aplikasi kembali ke depan sebelum screenshot |

`loupe-noop` **tidak** menambahkan izin atau komponen apa pun ke manifest.

## Penyimpanan

Semua data ada di storage privat aplikasi dan ikut terhapus saat data aplikasi dihapus.

| Data | Lokasi | Bertahan setelah restart? |
|---|---|---|
| Request, log, timeline | Memori | Tidak (kecuali snapshot crash) |
| Snapshot crash (maks. 20) | `files/loupe/crashes/` | Ya |
| Screenshot dan rekaman | `files/loupe/captures/` | Ya |
| ZIP bug report | `cache/loupe/reports/` | Sampai cache dibersihkan |
| Simulator jaringan dan mock | SharedPreferences `loupe_simulator` | Ya |
| Nilai developer panel | SharedPreferences `loupe_values` | Ya |
| Posisi bubble, status crash | SharedPreferences `loupe` | Ya |
