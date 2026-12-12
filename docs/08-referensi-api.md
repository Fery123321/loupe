# 8. Referensi API

Semua API publik ada di package `io.loupe`. Artifact `loupe` dan `loupe-noop` punya signature yang **identik**. Kolom "No-op" menjelaskan perilaku di release.

## `object Loupe`

Semua fungsi `@JvmStatic`, jadi dari Java dipanggil sebagai `Loupe.install(app)`.

### Siklus hidup

| Anggota | Keterangan | No-op |
|---|---|---|
| `val isEnabled: Boolean` | `true` di artifact asli | `false` |
| `val isInstalled: Boolean` | `true` setelah `install` | `false` |
| `fun install(application: Application, config: LoupeConfig = LoupeConfig())` | Panggil sekali di `Application.onCreate()`. Panggilan berikutnya diabaikan. Tidak pernah melempar exception. | kosong |
| `fun show(context: Context)` | Membuka beranda Loupe | kosong |

### Log dan timeline

| Anggota | Keterangan |
|---|---|
| `fun log(level: LoupeLevel, tag: String?, message: String, throwable: Throwable? = null)` | Entri log. `WARN`/`ERROR` juga masuk Timeline. |
| `fun d(message, tag = null)`, `i(...)` | Debug / Info |
| `fun w(message, tag = null, throwable = null)`, `e(...)` | Warn / Error |
| `fun event(text: String)` | Event bisnis di Timeline dan langkah reproduksi |

Semua aman dipanggil dari thread mana pun, sebelum maupun sesudah `install` (sebelum `install`, panggilan diabaikan).

### Developer panel

| Fungsi | Return |
|---|---|
| `toggle(key, title, default = false, section = "General", description = null, requiresRestart = false)` | `LoupeValue<Boolean>` |
| `choice(key, title, options: List<String>, default = options.first(), section, description, requiresRestart)` | `LoupeValue<String>` (melempar `IllegalArgumentException` jika `options` kosong) |
| `text(key, title, default = "", section, description, requiresRestart)` | `LoupeValue<String>` |
| `slider(key, title, range: IntRange, default = range.first, section, description, unit = "", requiresRestart)` | `LoupeValue<Int>` (default di-*clamp* ke `range`) |
| `action(title, section = "General", description = null, action: Runnable)` | `Unit` |
| `info(title, section = "General", value: () -> String)` | `Unit` |

No-op: fungsi bernilai mengembalikan `LoupeValue` yang selalu berisi `default`, sedangkan `action`/`info` diabaikan.

## `class LoupeValue<T>`

| Anggota | Keterangan | No-op |
|---|---|---|
| `val key: String` | Key penyimpanan | sama |
| `val value: T` | Nilai sekarang | selalu `default` |
| `val flow: StateFlow<T>` | Untuk observasi | `StateFlow` konstan |
| `fun set(value: T)` | Mengubah dan menyimpan | diabaikan |

## `data class LoupeConfig`

Lihat [Konfigurasi](03-konfigurasi.md). Konstruktor `@JvmOverloads`.

## `enum class LoupeLevel(val letter: String)`

`VERBOSE("V")`, `DEBUG("D")`, `INFO("I")`, `WARN("W")`, `ERROR("E")`.
`LoupeLevel.fromPriority(priority: Int)` memetakan prioritas `android.util.Log` (2..7).

## `class LoupeInterceptor : okhttp3.Interceptor`

Application interceptor untuk pencatatan, simulator, dan mock. Butuh OkHttp 4.x/5.x di classpath aplikasi.
No-op: `chain.proceed(chain.request())`.

## `class LoupeTimberTree : Timber.DebugTree`

Meneruskan log Timber ke `Loupe.log` dengan tag otomatis. Tidak menulis ke logcat. Butuh Timber di classpath aplikasi.

## Contoh Java

```java
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Loupe.install(this);
        LoupeValue<Boolean> flag = Loupe.toggle("new_home", "New home screen");
        Loupe.action("Clear cache", () -> cache.clear());
    }
}
```

Untuk `info`, dari Java gunakan `Loupe.info("SHA", "Build", () -> BuildConfig.SHA)`. Lambda Kotlin `() -> String` terlihat sebagai `Function0<String>`.
