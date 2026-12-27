plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Versions, signing and build types are shared with the phone app (see the root build file).
android {
    namespace = "tv.receivarr.app"
    defaultConfig {
        applicationId = "com.receivarr.tv"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Helpers the tests of core and of the apps share.
    sourceSets.getByName("test").kotlin.srcDir("../core/src/testSupport/java")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":companion"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.tv.material)
    // The QR code of Tailscale's sign-in page.
    implementation(libs.zxing.core)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

// One type scale for the whole app (ui/theme/Type.kt): fail the build if any
// other source sets its own text size instead of using a Theme.type style.
val checkTypeScale by tasks.registering {
    val sources = fileTree("src/main/java") {
        include("**/*.kt")
        exclude("**/ui/theme/Type.kt")
    }
    inputs.files(sources)
    doLast {
        val rule = Regex("""fontSize\s*=|\b\d+(\.\d+)?\.sp\b""")
        val bad = sources.files.sorted().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                if (rule.containsMatchIn(line)) "${f.name}:${i + 1}: ${line.trim()}" else null
            }
        }
        if (bad.isNotEmpty()) {
            throw GradleException("Text sizes must come from Theme.type (ui/theme/Type.kt):\n" + bad.joinToString("\n"))
        }
    }
}
// One motion for the whole app (core, ui/Motion.kt): no tween / spring of its own, no
// enter/exit transition or animate*AsState without motion(). Endless loops are allowed.
val checkMotion by tasks.registering {
    val sources = fileTree("src/main/java") {
        include("**/*.kt")
    }
    inputs.files(sources)
    doLast {
        val ownSpec = Regex("""\b(tween|spring)\(""")
        val bare = Regex("""\b(fadeIn|fadeOut|expandHorizontally|shrinkHorizontally|expandVertically|shrinkVertically|scaleIn|scaleOut)\(\s*\)|\b(slideInHorizontally|slideOutHorizontally|slideInVertically|slideOutVertically)\s*\{""")
        val state = Regex("""\banimate(Float|Dp|Int|Color|Offset|Size)AsState\(""")
        val bad = sources.files.sorted().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                val wrong = (ownSpec.containsMatchIn(line) && !line.contains("infiniteRepeatable")) ||
                    bare.containsMatchIn(line) ||
                    (state.containsMatchIn(line) && !line.contains("motion()"))
                if (wrong) "${f.name}:${i + 1}: ${line.trim()}" else null
            }
        }
        if (bad.isNotEmpty()) {
            throw GradleException("Animations must use motion() (core, ui/Motion.kt):\n" + bad.joinToString("\n"))
        }
    }
}

tasks.named("preBuild") { dependsOn(checkTypeScale, checkMotion) }
