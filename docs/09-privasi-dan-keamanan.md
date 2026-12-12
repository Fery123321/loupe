# 9. Privasi dan keamanan

## Prinsip

1. **Tidak ada data yang keluar dari HP** kecuali pengguna menekan Share/Copy. Loupe tidak punya server, analitik, atau koneksi jaringan sendiri.
2. **Rahasia disamarkan sebelum disimpan**, bukan hanya saat ditampilkan. Data di memori, snapshot crash, HAR, ZIP, cURL, dan clipboard semuanya sudah aman.
3. **Tidak ada di release**: `loupe-noop` tidak berisi kode pencatat, komponen manifest, maupun izin.

## Redaksi

| Bagian | Aturan |
|---|---|
| Header request & response | Nama di `redactHeaders` (tidak peka huruf besar/kecil) → `•••` |
| Body JSON | Key di `redactBodyKeys` **dan** `redactHeaders` → nilai `"•••"` (string, angka, boolean, null) di kedalaman mana pun |
| JSON di dalam string | Mis. `{"data":"{\"password\":\"x\"}"}` (umum pada server yang meng-echo request) → ikut disamarkan |
| Form (`a=1&password=x`) | Field di `redactBodyKeys` → `password=•••` |
| URL / query string | **Tidak** disamarkan. Jangan taruh token di query string. |

Default:
- `redactHeaders` = `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie`
- `redactBodyKeys` = `password`, `access_token`, `refresh_token`, `client_secret`

Tambahkan milik aplikasi Anda:

```kotlin
LoupeConfig(
    redactHeaders = LoupeConfig().redactHeaders + setOf("X-Api-Key", "X-Device-Token"),
    redactBodyKeys = LoupeConfig().redactBodyKeys + setOf("pin", "otp", "cvv", "card_number", "nik"),
)
```

Pencocokan memakai **nama key yang persis** (bukan sebagian), jadi `pin` tidak menyamarkan `pinned` atau `spin`.

Batasan yang perlu diketahui:
- Nilai string JSON *escaped* yang berisi tanda kutip escaped (`\\\"`) bisa tersamarkan sebagian saja.
- Body biner, XML, dan protobuf tidak disamarkan per field. Simpan rahasia di header.
- Log aplikasi (`Timber`, `Loupe.log`) dan **logcat** disimpan apa adanya. Jangan me-log rahasia. Hapus centang *Logcat* di form bug report jika ragu.

Diverifikasi di emulator: response httpbin yang meng-echo `Authorization`, `X-Api-Key`, dan password (di `json` dan di string `data`) tampil sebagai `•••`, dan ZIP bug report berisi 0 kemunculan rahasia tersebut.

## Data di perangkat

Semua file ada di storage privat aplikasi (`/data/data/<package>/…`), tidak bisa dibaca aplikasi lain, dan terhapus saat uninstall atau saat data aplikasi dihapus. File yang dibagikan lewat Share memakai `FileProvider` (`<applicationId>.loupe.files`) dengan izin baca sementara.

## Release build

Pastikan release memakai `loupe-noop`:

```bash
./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep loupe
# harus: io.loupe:loupe-noop
```

Lalu cek APK (lihat [Integrasi](02-integrasi.md#memastikan-loupe-tidak-ikut-ke-release)).

Untuk build QA internal yang didistribusikan lewat Firebase App Distribution atau sejenisnya: tetap aman, karena data hanya bisa diambil lewat UI di HP tersebut.

## Screenshot dan rekaman

- Screenshot hanya menangkap **jendela aplikasi Anda**.
- Rekam layar membutuhkan persetujuan eksplisit pengguna lewat dialog sistem Android **setiap kali**, dan selalu menampilkan indikator rekam di status bar.
- Layar dengan `FLAG_SECURE` akan terlihat hitam di screenshot/rekaman. Ini disengaja oleh Android.
