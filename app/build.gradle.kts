plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.qibla"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "io.github.ramezch.qibla"
        minSdk = 26
        targetSdk = 37
        versionCode = 10
        versionName = "0.9.1"
    }
    buildFeatures { compose = true }
    // An encrypted block only Google can read; F-Droid refuses it.
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    androidResources { generateLocaleConfig = true }
    packaging { jniLibs { useLegacyPackaging = true } } // compressed, so the file is small enough to share
    // One small file per phone type; current phones use arm64-v8a.
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "armeabi-v7a", "x86_64"); isUniversalApk = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("org.maplibre.gl:android-sdk:13.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0") // the version MapLibre uses
    testImplementation("junit:junit:4.13.2")
}
