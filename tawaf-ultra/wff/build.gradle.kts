// Layout mirrors Google's wear-os-samples/WatchFaceFormat/SimpleAnalog; the Kotlin toolchain
// for :dataapp mirrors ../../watch (AGP 9 with built-in Kotlin).
buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
}
