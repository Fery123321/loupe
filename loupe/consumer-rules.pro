# Loupe is a debug-only tool; keep its public API when the host app minifies a debug build.
-keep class io.loupe.** { *; }
-dontwarn okhttp3.**
-dontwarn timber.log.**
