# 5. Network inspector dan simulator

## Network inspector

Buka lewat **Loupe › Network**, kartu *Network* di beranda, atau tombol *Network* di notifikasi.

### Daftar request

Setiap baris berisi:
- **Badge status** berwarna: hijau 2xx, biru 3xx, oranye 4xx, merah 5xx, `ERR` jika tidak ada response (timeout, host tidak ditemukan, offline), dan `…` jika masih berjalan.
- Method, path, host, jam, durasi (oranye jika lebih dari 1 detik), dan ukuran.
- Pesan error untuk request yang gagal total.
- Badge `SIM` jika response dibuat oleh simulator/mock.

**Pencarian** mencakup URL, method, status (`404`), dan isi body (minimal 3 huruf).

**Filter**: All, Failed, 4xx, 5xx, No response, Slow > 1 s, Mocked.

**Aksi di toolbar**: share semua yang tampil sebagai **HAR** (bisa dibuka di Chrome DevTools, Charles, atau Proxyman) dan hapus semua.

### Detail request

Tiga tab:
- **Overview**: URL, status, error, mock, protokol (h2/http1.1), waktu, durasi, ukuran, dan content type.
- **Request**: header dan body (JSON di-*pretty print*).
- **Response**: header dan body. Gambar ditampilkan sebagai gambar, dan gzip di-dekompres otomatis.

Menu ⋮:

| Aksi | Hasil |
|---|---|
| Copy URL | URL lengkap ke clipboard |
| Copy as cURL | Perintah `curl` siap jalan (header sensitif tetap disamarkan) |
| Copy everything | Request dan response sebagai teks |
| Copy response body | Body saja |
| **Mock this response…** | Membuka editor mock yang sudah terisi method, path, status, content type, dan body dari request ini |

Ikon share membagikan request ini sebagai teks.

### Yang tidak diubah Loupe

Aplikasi **selalu** menerima response asli. Loupe hanya membaca salinan body lewat `peekBody`, sampai batas `maxBodyBytes`. Redaksi hanya berlaku pada salinan yang disimpan Loupe.

Body yang tidak dibaca:
- Request body *one-shot* atau *duplex*: tercatat sebagai `(streaming body not captured)`.
- Body biner selain gambar: tercatat sebagai `(binary body, <ukuran>)`.

## Simulator jaringan

Buka lewat **Loupe › Network simulator**. Saat ada pengaturan yang aktif:
- bubble berubah **oranye**,
- banner "Network simulator is ON" muncul di beranda Loupe,
- pengaturan **bertahan setelah restart**, berguna untuk menguji cold start dalam kondisi offline.

Matikan semuanya dengan **Turn all off** (di layar simulator atau di banner).

### Koneksi

| Pengaturan | Efek pada aplikasi |
|---|---|
| **Offline mode** | Setiap request langsung gagal dengan `UnknownHostException`, persis seperti mode pesawat. Tidak ada yang dikirim ke server. |
| **Extra delay** (0–15 dtk) | Setiap request ditunda sebelum dikirim. Cocok untuk menguji loading state, skeleton, timeout, dan double-tap. |
| **Random failures** (0–100%) | Persentase request yang gagal dengan `IOException`. Cocok untuk menguji retry dan pesan error. |

**Preset**: Offline, Slow network (+3 dtk), Flaky (30% gagal + 800 ms), Timeout-ish (+15 dtk).

### Mock response

Mock mengganti response untuk request yang cocok, **tanpa menyentuh backend**.

| Kolom | Keterangan |
|---|---|
| Name | Label bebas (tampil di detail request sebagai "Mocked by") |
| Method | `ANY` atau `GET`/`POST`/`PUT`/`PATCH`/`DELETE` |
| URL contains | Potongan URL, misalnya `/v1/profile`. Kosong berarti **semua** request. |
| Status code | 100–599 (chip cepat: 200, 201, 204, 400, 401, 403, 404, 409, 422, 429, 500, 502, 503) |
| Delay | Jeda sebelum response mock dikirim |
| Content-Type | Default `application/json` |
| Response body | Teks bebas |

Aturan pencocokan: mock yang **aktif** dan **pertama** cocok (urutan daftar) yang dipakai. Setiap mock bisa dinyalakan/dimatikan dengan switch.

Cara tercepat membuat mock: buka request asli di Network, lalu pilih **⋮ › Mock this response…**, ubah status atau body, dan **Save and enable**.

### Skenario yang sering diuji

| Skenario | Cara |
|---|---|
| Sesi habis | Mock `ANY /` dengan 401, atau action "Expire token" di developer panel |
| Server maintenance | Mock 503 dengan body maintenance |
| Daftar kosong | Mock 200 dengan `{"items":[]}` |
| Validasi gagal | Mock 422 dengan body error dari backend |
| Rate limit | Mock 429 |
| Jaringan lambat di halaman tertentu | Mock 200 dengan body asli dan delay 5000 ms |
| Cold start offline | Nyalakan Offline, lalu tutup dan buka ulang aplikasi |

### Untuk developer: bagaimana mock bekerja

`LoupeInterceptor` adalah application interceptor. Untuk request yang cocok, ia **tidak** memanggil `chain.proceed`, tetapi membangun `Response` sendiri (protokol HTTP/1.1, header `X-Loupe-Mock`). Interceptor sebelum Loupe tetap berjalan, dan interceptor sesudahnya (serta network interceptor) dilewati untuk request itu.
