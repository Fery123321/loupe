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

kotlin { jvmToolchain(17) }

dependencies {
    compileOnly("com.squareup.okhttp3:okhttp:5.4.0")
    compileOnly("com.jakewharton.timber:timber:4.7.1")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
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
