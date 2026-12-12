plugins {
    `maven-publish`
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    publishing {
        singleVariant("release") { withSourcesJar() }
    }
    namespace = "io.loupe"
    compileSdk = 36
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
    // Built with Kotlin 2.3, but consumable by apps on Kotlin 2.0+: emit 2.0 metadata,
    // only call stdlib APIs that exist in 2.0, and depend on kotlin-stdlib 2.0.21.
    coreLibrariesVersion = "2.0.21"
    compilerOptions {
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_0)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_0)
        freeCompilerArgs.add("-Xsuppress-version-warnings")
    }
}

dependencies {
    compileOnly("com.squareup.okhttp3:okhttp:5.4.0")
    compileOnly("com.jakewharton.timber:timber:4.7.1")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
}

// ./gradlew publishToMavenLocal  →  com.github.Fery123321.loupe:loupe-noop:<version>
publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = rootProject.group.toString()
            artifactId = "loupe-noop"
            version = rootProject.version.toString()
            afterEvaluate { from(components["release"]) }
        }
    }
}
