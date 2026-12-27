// Everything behind the screens, shared by the TV and the phone app.
plugins {
    alias(libs.plugins.android.library)
    // So the screens can tell these classes are stable, and skip redrawing what didn't change.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "tv.receivarr.core"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("proguard-rules.pro")
        // Where released builds look for updates, "owner/name" on GitHub (set by the release build); empty: nowhere.
        buildConfigField("String", "UPDATE_REPO", "\"${providers.environmentVariable("GITHUB_REPOSITORY").getOrElse("")}\"")
        // The single Dispatcharr version this build is tested against.
        buildConfigField("String", "SUPPORTED_DISPATCHARR", "\"0.35.x\"")
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("test").kotlin.srcDir("src/testSupport/java")
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // One JVM per test class: DataStore keeps one instance per process.
                it.forkEvery = 1
                it.maxParallelForks = 2
                it.maxHeapSize = "1g"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.media3.ui)
    // Tailscale inside the apps, built from Go: run tailscale/go/build.sh first.
    api(project(":tailscale:tailnet"))
    api(libs.androidx.core.ktx)
    api(libs.androidx.lifecycle.viewmodel.compose)
    api(libs.androidx.datastore.preferences)
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.animation)
    api(libs.compose.foundation)
    implementation(libs.compose.material.icons)
    api(libs.kotlinx.coroutines.android)
    api(libs.kotlinx.serialization.json)
    api(libs.okhttp)
    api(libs.coil.compose)
    api(libs.coil.network.okhttp)
    api(libs.media3.exoplayer)
    api(libs.media3.exoplayer.hls)
    api(libs.media3.datasource.okhttp)

    testImplementation(project(":companion"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
}
