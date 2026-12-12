# 4. Developer panel

Developer panel adalah tempat QA mengubah perilaku aplikasi **tanpa build ulang**: ganti environment backend, nyalakan feature flag, login sebagai user tertentu, atau memicu kondisi langka.

## Konsep

Setiap item dideklarasikan sekali dan mengembalikan `LoupeValue<T>`:

```kotlin
object DebugSettings {
    val environment = Loupe.choice(
        key = "env",
        title = "Backend environment",
        options = listOf("Production", "Staging", "Local"),
        default = "Staging",
        section = "Backend",
        requiresRestart = true,
    )
    val newCheckout = Loupe.toggle("new_checkout", "New checkout flow", default = false, section = "Feature flags")
}

// di mana saja:
if (DebugSettings.newCheckout.value) showNewCheckout() else showOldCheckout()
```

- Nilai **tersimpan** dan bertahan setelah restart.
- Di **release build** (no-op), `.value` selalu mengembalikan `default`. Jadi `default` harus berupa nilai production yang benar.
- `key` harus unik dan stabil. Mengganti `key` sama dengan membuat item baru.
- Deklarasi bisa dilakukan sebelum atau sesudah `Loupe.install`.
- Memanggil fungsi dengan `key` yang sama dua kali mengembalikan objek yang sama.

## Jenis item

| Fungsi | Tipe | UI | Contoh |
|---|---|---|---|
| `toggle(key, title, default=false, section, description, requiresRestart)` | `Boolean` | Switch | Feature flag, "Premium user" |
| `choice(key, title, options, default=options.first(), …)` | `String` | Radio button | Environment, bahasa, varian A/B |
| `text(key, title, default="", …)` | `String` | Kolom teks + tombol Save | User id, base URL kustom, promo code |
| `slider(key, title, range, default=range.first, …, unit="")` | `Int` | Slider | Ukuran halaman, timeout, jumlah item |
| `action(title, section, description) { … }` | – | Tombol | "Expire token", "Clear cache", "Trigger sync" |
| `info(title, section) { "nilai" }` | – | Baris baca saja | Git SHA, user yang login, FCM token |

`section` mengelompokkan item (default `"General"`). Urutan tampil mengikuti urutan deklarasi.

## Membaca dan mengamati nilai

```kotlin
val v = DebugSettings.environment.value          // baca langsung, aman dari thread mana pun

lifecycleScope.launch {                          // reaktif
    DebugSettings.newCheckout.flow.collect { enabled -> render(enabled) }
}

DebugSettings.environment.set("Production")      // ubah dari kode (ikut tersimpan)
```

Di Compose: `val enabled by DebugSettings.newCheckout.flow.collectAsState()`.

## `requiresRestart`

Untuk nilai yang hanya dibaca saat start (base URL, DI graph), set `requiresRestart = true`. Saat QA mengubahnya, Loupe menampilkan snackbar **"applies after a restart · Restart now"**. Tombol itu me-restart aplikasi dengan bersih.

Contoh pola base URL:

```kotlin
val baseUrl = when (DebugSettings.environment.value) {
    "Production" -> "https://api.example.com"
    "Staging" -> "https://staging.api.example.com"
    else -> "http://10.0.2.2:8080"
}
```

## Action

```kotlin
Loupe.action("Expire access token", section = "Account", description = "Request berikutnya mendapat 401") {
    tokenStore.accessToken = "expired"
    Loupe.event("Token di-expire dari Loupe")
}
```

Action berjalan di main thread. Jika melempar exception, Loupe menampilkan toast `"<title> failed: …"` dan aplikasi **tidak** crash. Untuk pekerjaan berat, jalankan coroutine di dalamnya.

## Info

```kotlin
Loupe.info("Git SHA", section = "Build") { BuildConfig.GIT_SHA }
Loupe.info("User", section = "Account") { session.user?.email ?: "(belum login)" }
```

Lambda dievaluasi setiap kali panel ditampilkan.

## Yang ikut ke bug report

Semua nilai toggle/choice/text/slider ikut tercantum di `device.txt` pada bug report, sehingga developer tahu konfigurasi apa yang dipakai QA saat menemukan bug.

## Reset

Tombol ⟳ di pojok kanan atas panel mengembalikan semua nilai ke default (dengan konfirmasi).

## Tips

- Kumpulkan semua deklarasi dalam satu `object DebugSettings` agar mudah ditemukan.
- Panggil `DebugSettings.register()` (atau sentuh object-nya) di `Application.onCreate()` agar item muncul di panel meskipun layar yang memakainya belum dibuka.
- Jangan simpan rahasia di `text()`: nilainya tercantum di bug report.
