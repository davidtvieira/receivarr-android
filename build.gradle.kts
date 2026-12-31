import com.android.build.api.dsl.ApplicationExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// What the two apps (tv, mobile) build the same way: versions, signing, build types.
subprojects {
    plugins.withId("com.android.application") {
        // From git, read on every build (a time taken here would stay stale while Gradle
        // reuses its configuration cache): the commit count is the build number.
        fun git(vararg args: String) = providers.exec {
            commandLine("git", "-c", "safe.directory=*", *args)
            isIgnoreExitValue = true
        }.standardOutput.asText.map { it.trim() }
        // The release key stays outside the repository: the build reads it from the environment.
        val keystore = providers.environmentVariable("RECEIVARR_KEYSTORE").orNull
        // The Local app: every release build made without the key. The Dev app: those of dev.yml, signed with it.
        val local = keystore == null
        val dev = !local && providers.environmentVariable("RECEIVARR_DEV").orNull == "true"

        val commits = git("rev-list", "--count", "HEAD").getOrElse("").toIntOrNull() ?: 0

        extensions.configure<ApplicationExtension> {
            // No lint pass inside release builds: this lint version crashes on valid Kotlin (its own
            // analysis bug), failing builds that compile fine. Lint can still be run on its own.
            lint { checkReleaseBuilds = false }
            compileSdk { version = release(37) { minorApiLevel = 2 } }
            buildFeatures.buildConfig = true
            defaultConfig {
                minSdk = 26
                targetSdk = 36
                // Counted from 2100: above every build made before the history was shortened, or Android refuses to update.
                versionCode = 2100 + commits
                // A release build takes its version from the tag (see .github/workflows/release.yml).
                versionName = providers.environmentVariable("RECEIVARR_VERSION").getOrElse("0.1.0-beta")
                // About shows the commit and its time, so any two builds can be told apart.
                buildConfigField("String", "GIT_COMMIT", "\"${git("rev-parse", "--short", "HEAD").getOrElse("")}\"")
                buildConfigField("long", "BUILD_TIME", "${(git("log", "-1", "--format=%ct").getOrElse("").toLongOrNull() ?: 0L) * 1000L}L")
            }
            testOptions {
                unitTests {
                    // Robolectric: the tests run the real app (resources, DataStore, Compose) on the JVM.
                    isIncludeAndroidResources = true
                    all {
                        // One JVM per test class: DataStore keeps one instance per process.
                        it.forkEvery = 1
                        it.maxParallelForks = 2
                        it.maxHeapSize = "1g"
                    }
                }
            }
            if (keystore != null) signingConfigs.create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("RECEIVARR_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("RECEIVARR_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("RECEIVARR_KEY_PASSWORD").get()
            }
            buildTypes {
                getByName("debug") {
                    // Its own package (and name, and a blue logo with a bug badge), so it installs beside the release build.
                    applicationIdSuffix = ".debug"
                    versionNameSuffix = "-debug"
                }
                getByName("release") {
                    // Shrunk and optimised by R8, with the libraries' baseline profiles compiled in at
                    // install (Compose is several times slower in a debug build).
                    isMinifyEnabled = true
                    // Phones and TV boxes are ARM, so the normal APK has both of its kinds. With
                    // -Preceivarr.abi=x86_64 (or another) it is for that processor only: see .github/build-apks.sh.
                    ndk.abiFilters += providers.gradleProperty("receivarr.abi").orNull?.let { listOf(it) }
                        ?: listOf("arm64-v8a", "armeabi-v7a")
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
                    // Without the release key (a build at home) it is signed with the debug key.
                    signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
                    // Local and Dev have a package and a name of their own: they install beside the
                    // published app and beside each other (signed with different keys, they couldn't share one).
                    if (local) {
                        applicationIdSuffix = ".local"
                        versionNameSuffix = "-local.$commits"
                    } else if (dev) {
                        applicationIdSuffix = ".dev"
                        versionNameSuffix = "-dev.$commits" // 0.1.1-dev.4, as on its GitHub page
                    }
                }
            }
            // The logo and the TV banner in blue, on what is built at home: Local and debug.
            val blueLogo = listOf("../core/src/blue/res", "src/blue/res")
            if (local || dev) sourceSets.getByName("release").res.directories.apply {
                clear()
                add(if (local) "src/local/res" else "src/dev/res")
                if (local) addAll(blueLogo)
            }
            sourceSets.getByName("debug").res.directories.addAll(blueLogo)
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }

        // One button family for both apps (core, ui/Buttons.kt): Material's own are refused.
        val checkButtons = tasks.register("checkButtons") {
            val sources = fileTree("src/main/java") { include("**/*.kt") }
            inputs.files(sources)
            doLast {
                val rule = Regex("""\bmaterial3\.(\*|\w*(?<!Radio)Button|\w*Chip)$""")
                val bad = sources.files.sorted().flatMap { f ->
                    f.readLines().mapIndexedNotNull { i, line -> if (rule.containsMatchIn(line.trim())) "${f.name}:${i + 1}: ${line.trim()}" else null }
                }
                if (bad.isNotEmpty()) throw GradleException("Buttons must come from core (ui/Buttons.kt):\n" + bad.joinToString("\n"))
            }
        }
        tasks.named("preBuild") { dependsOn(checkButtons) }
    }
}
