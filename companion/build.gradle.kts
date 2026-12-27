// Everything that talks to the companion server (the phone and the TV app).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "tv.receivarr.companion"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
}
