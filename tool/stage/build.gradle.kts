plugins {
    id("com.android.application")
}

// a page with a video and still icons, only for the emulator check
android {
    namespace = "com.mammadali.stage"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.mammadali.stage"
        minSdk = 31
        targetSdk = 36
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
