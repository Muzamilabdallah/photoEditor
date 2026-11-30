// Generates the Baseline Profile that ships inside photoforge-core and
// photoforge-ui: a list of library code to compile ahead of time, so apps
// using PhotoForge start the editor and run its first gestures without JIT
// jank. Drives the demo app on a real device (Android 9+, API 33+ needs no
// root):
//   ./gradlew :photoeditor-core:generateBaselineProfile :photoeditor-ui-default:generateBaselineProfile
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "io.github.photoforge.baselineprofile"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }

    targetProjectPath = ":app"
}

baselineProfile {
    // Use whatever device is connected (no emulator image to download).
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
