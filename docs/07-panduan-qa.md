# 7. Panduan QA

Panduan ini untuk tim QA. Tidak perlu memahami kode.

## Apa itu Loupe?

Alat bantu yang hanya ada di **build untuk testing** (bukan di aplikasi Play Store). Dengan Loupe Anda bisa:
- melaporkan bug lengkap dengan bukti dalam **satu tap**,
- melihat apa yang dikirim aplikasi ke server dan apa jawabannya,
- membuat kondisi sulit (internet mati, server error, jaringan lambat) **tanpa bantuan developer**,
- mengubah pengaturan khusus testing (server, feature flag, akun).

## Cara membuka Loupe

| Cara | Kapan dipakai |
|---|---|
| **Tap bubble bulat** di pinggir layar | Paling sering |
| **Ikon "Loupe"** di daftar aplikasi | Saat aplikasi belum dibuka |
| **Notifikasi "Loupe"** di panel notifikasi | Saat bubble disembunyikan |
| **Goyang HP** | Saat tangan sibuk dengan satu jari |

Bubble bisa **digeser** ke mana saja jika menutupi tombol. Posisinya akan diingat.

**Warna bubble:**
- 🟣 Ungu: normal
- 🟠 Oranye: simulator jaringan sedang aktif (ingat untuk mematikannya)
- 🔴 Merah dengan kotak putih: sedang merekam layar (tap untuk berhenti)
- Angka merah di pojok: jumlah request gagal atau crash yang belum dilihat

## Melaporkan bug (alur utama)

1. Di layar yang bermasalah, **tekan lama bubble** (sekitar 1 detik).
2. Layar dipotret. **Coret/lingkari** bagian yang salah dengan jari.
3. Tap **Save and report a bug**.
4. Isi **Title** (wajib), pilih **Severity**.
5. Cek **Steps to reproduce**. Langkah sudah terisi otomatis dari apa yang Anda tap; rapikan jika perlu.
6. Isi **Expected result** dan **Actual result**.
7. Tap **Share report**, lalu pilih Slack, Gmail, Drive, atau tujuan lain.

File ZIP yang terkirim sudah berisi screenshot, log, data jaringan, info HP, dan konfigurasi testing. Developer tidak perlu bertanya "HP apa? versi berapa? server mana?".

**Tips:** untuk bug yang butuh beberapa langkah atau animasi, gunakan **Record screen** di Loupe sebelum mulai, lalu tap bubble merah saat selesai.

## Setelah aplikasi crash

Buka aplikasi lagi. Akan ada notifikasi dan banner merah **"The app crashed in the last session"**. Tap **Report bug**. Semua detail crash sudah terisi, tinggal tambahkan judul (opsional) dan share.

## Melihat request ke server

**Loupe › Network** (atau kartu *Network*).
- Merah/oranye berarti gagal. Pakai filter **Failed**.
- Tap sebuah baris untuk melihat detailnya. Tab **Response** berisi jawaban server.
- **⋮ › Copy as cURL** lalu tempel ke tiket. Developer bisa menjalankan ulang request yang sama persis.

## Menguji kondisi sulit (Network simulator)

**Loupe › Network simulator**

| Yang ingin diuji | Lakukan |
|---|---|
| Tidak ada internet | Nyalakan **Offline mode** |
| Internet lambat | Preset **Slow network (+3 s)** |
| Internet putus-putus | Preset **Flaky (30% fail)** |
| Server error / maintenance | Buat **mock** dengan status 500/503 |
| Sesi login habis | Mock 401, atau **Developer panel › Expire access token** (jika disediakan) |
| Data kosong | Mock 200 dengan body `{"items":[]}` (minta contoh body ke developer) |

Membuat mock dari request asli:
1. Buka **Network**, lalu tap request yang ingin diubah.
2. **⋮ › Mock this response…**
3. Pilih status code baru (misalnya **500**) atau ubah body.
4. **Save and enable**.
5. Ulangi aksi di aplikasi. Sekarang aplikasi menerima jawaban palsu.

⚠️ Selama simulator aktif, bubble **oranye**. Setelah selesai, buka Loupe lalu **Turn off** di banner oranye. Pengaturan ini **tetap aktif setelah aplikasi ditutup**.

## Developer panel

**Loupe › Developer panel** berisi pengaturan yang disiapkan developer, misalnya ganti server (Production/Staging), feature flag, atau login sebagai user tertentu.

Jika muncul pesan **"applies after a restart"**, tap **Restart now**.

Tombol ⟳ di kanan atas mengembalikan semua pengaturan ke default.

## Tools

| Tool | Gunanya |
|---|---|
| Grid overlay | Mengecek kerapian posisi dan jarak elemen |
| Slow animations (5×) | Melihat animasi dengan jelas |
| Hide the Loupe bubble | Mengambil screenshot "bersih" untuk desain/marketing |
| Dark mode (this app only) | Menguji tampilan gelap tanpa mengubah HP |
| App settings / App language / Developer options | Pintasan ke pengaturan Android |
| Restart the app | Menutup dan membuka ulang dengan bersih |
| Clear Loupe data | Menghapus catatan Loupe (bukan data aplikasi) |
| Clear ALL app data | Seperti install ulang: logout, semua data terhapus |

## App & device info

**Copy all** lalu tempel ke tiket jika diminta versi aplikasi, model HP, atau versi Android.

## Checklist sebelum mengirim bug

- [ ] Judul menjelaskan **apa** yang salah, bukan hanya "error".
- [ ] Ada screenshot yang dilingkari atau rekaman.
- [ ] Langkah reproduksi masuk akal (hapus langkah yang tidak relevan).
- [ ] Expected vs actual terisi.
- [ ] Simulator jaringan **mati**, kecuali bug-nya memang tentang kondisi jaringan (sebutkan di deskripsi).

## Pertanyaan umum QA

**Bubble tidak muncul.** Mungkin disembunyikan lewat Tools. Buka dari ikon Loupe atau notifikasi, atau restart aplikasi. Jika tetap tidak ada, kemungkinan Anda memakai **build release**, yang tidak berisi Loupe.

**Notifikasi Loupe tidak ada.** Buka Loupe, lalu tap **Allow** di banner "Allow notifications".

**Request tidak muncul di Network.** Kemungkinan request itu dibuat lewat jalur yang belum dipasangi Loupe. Laporkan ke developer.

**Apakah Loupe mengirim data ke mana-mana?** Tidak. Semua data tinggal di HP sampai **Anda sendiri** menekan Share.
