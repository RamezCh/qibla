plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// This folder is synced by OneDrive, which can lock build files, so they go to the user's home folder.
allprojects { layout.buildDirectory.set(file("${System.getProperty("user.home")}/.qibla-build/$name")) }
