import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The key for Google Play is kept outside the project. Without it everything else still builds.
val signing = file("${System.getProperty("user.home")}/.qibla-signing/upload.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) } }

// The newest folder in release/notes is the version: 0.9.4 gets the version code 904, and 1.2.3 gets 10203.
val appVersion = rootDir.resolve("release/notes").list().orEmpty().filter { Regex("""\d+\.\d+\.\d+""").matches(it) }
    .maxBy { it.split(".").fold(0) { code, part -> code * 100 + part.toInt() } }

android {
    namespace = "app.qibla"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "io.github.ramezch.qibla"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersion.split(".").fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion
    }
    buildFeatures { compose = true }
    if (signing != null) signingConfigs.create("upload") {
        storeFile = file("${System.getProperty("user.home")}/.qibla-signing/upload.jks")
        storePassword = signing.getProperty("password")
        keyAlias = "upload"
        keyPassword = signing.getProperty("password")
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // Google Play would otherwise leave out Arabic on phones set to English, and the app's own language button would do nothing.
    bundle { language { enableSplit = false } }
    dependenciesInfo { includeInApk = false } // an encrypted block only Google can read
    androidResources {
        generateLocaleConfig = true
        // Libraries bring their texts in about 80 languages; only the app's own are kept.
        localeFilters += listOf("en", "ar", "id", "in", "ur", "hi", "bn", "tr", "fr", "de")
    }
    packaging { jniLibs { useLegacyPackaging = true } } // compressed, so the file is small enough to share
    // One small file per phone type; current phones use arm64-v8a. A bundle does this by itself and can't be built with splits on.
    val bundling = gradle.startParameter.taskNames.any { "bundle" in it.lowercase() }
    splits { abi { isEnable = !bundling; reset(); include("arm64-v8a", "armeabi-v7a", "x86_64"); isUniversalApk = false } }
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

// Google Play compresses downloads itself, and uncompressed libraries start faster.
androidComponents { onVariants(selector().withBuildType("release")) { it.packaging.jniLibs.useLegacyPackaging.set(false) } }
