pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "receivarr-android"
include(":core", ":tv", ":mobile")
// Parts with a module of their own.
include(":companion", ":tailscale:tailnet")
