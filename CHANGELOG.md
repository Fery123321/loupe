# Changelog

## 1.0.0 — 2026-12-12

Rilis pertama.

- Network inspector: daftar, pencarian, filter, detail (header/body/gambar/gzip), cURL, HAR 1.2.
- Redaksi header dan body (JSON, JSON escaped, form); nama header rahasia juga disamarkan di body.
- Network simulator: offline, delay, kegagalan acak, mock response per method + URL; tersimpan lintas restart.
- Log viewer (Timber dengan tag otomatis, `Loupe.log`), Timeline (layar, tap, network, log, event).
- Screenshot via PixelCopy + anotasi; rekam layar aman di Android 14+.
- Bug report ZIP: report.md, device.txt, timeline, logs, HAR, network.txt, logcat, crash, lampiran; langkah reproduksi otomatis.
- Snapshot crash sinkron dengan log/request/timeline; notifikasi dan banner "crashed in the last session".
- Developer panel bertipe: toggle, choice, text, slider, action, info; prompt restart.
- Akses: bubble (warna status + badge), notifikasi live, ikon launcher, shortcut, shake.
- Tools: grid overlay, animasi lambat, dark mode per aplikasi, restart, clear data, pintasan pengaturan.
- Artifact `loupe-noop` dengan API identik.
