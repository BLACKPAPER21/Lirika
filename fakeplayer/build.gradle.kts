plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Alat tes untuk EMULATOR. Memakai package id pemutar asli supaya APK rilis Lirika bisa dites apa adanya,
// lintas proses, lewat MediaSession sungguhan. Jangan dipasang di HP yang ada pemutar aslinya.
android {
    namespace = "id.lirika.fake"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = (findProperty("fakeId") as String?) ?: "com.spotify.music"
        minSdk = 26
        targetSdk = 36
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
