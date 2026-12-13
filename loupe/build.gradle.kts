plugins {
    `maven-publish`
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    publishing {
        singleVariant("release") { withSourcesJar() }
    }
    namespace = "io.loupe"
    compileSdk = 36
    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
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
    // Optional integrations: only used when the host app already has them.
    compileOnly("com.squareup.okhttp3:okhttp:5.4.0")
    compileOnly("com.jakewharton.timber:timber:4.7.1")
    compileOnly("androidx.fragment:fragment:1.8.9")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("com.squareup.okhttp3:okhttp:5.4.0")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.4.0")
    testImplementation("com.squareup.okhttp3:okhttp-tls:5.4.0")
    testImplementation("com.jakewharton.timber:timber:4.7.1")
}

// ./gradlew publishToMavenLocal  →  com.github.Fery123321.loupe:loupe:<version>
publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = rootProject.group.toString()
            artifactId = "loupe"
            version = rootProject.version.toString()
            afterEvaluate { from(components["release"]) }
        }
    }
}
