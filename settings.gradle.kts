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

rootProject.name = "firestick-auto-skip"

include(":core")
// Pass -PskipAndroid=true to build and test only the pure-Kotlin core (no Android SDK needed).
if (providers.gradleProperty("skipAndroid").orNull != "true") {
    include(":app")
}
