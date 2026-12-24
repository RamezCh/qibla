plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// OneDrive can lock build files, so in a synced folder they go to the user's home folder instead.
if ("OneDrive" in rootDir.path) allprojects { layout.buildDirectory.set(file("${System.getProperty("user.home")}/.qibla-build/$name")) }
