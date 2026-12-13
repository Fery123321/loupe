plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
}

// Published through JitPack: com.github.Fery123321.loupe:<module>:<tag>.
// JitPack sets VERSION to the git tag; local builds use the fallback.
group = "com.github.Fery123321.loupe"
version = System.getenv("VERSION") ?: "1.0.3"
