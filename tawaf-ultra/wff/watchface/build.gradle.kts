plugins {
    alias(libs.plugins.android.application)
}

android {
    // Watch Face Format bundles are resource-only: no code.
    enableKotlin = false
    namespace = "com.anasivs.walasr.watchface"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.anasivs.walasr.watchface"
        // WFF v2 needs Wear OS 5 (API 34); the manifest declares format version 2.
        minSdk = 34
        targetSdk = 36
        versionCode = 13
        versionName = "0.2.10"
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
        }
        release {
            isMinifyEnabled = true
            // Keep resources: the watch face XML references them by name.
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}
