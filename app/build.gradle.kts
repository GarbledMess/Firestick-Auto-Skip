plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersionName: String by project
val appVersionCode: String by project

android {
    namespace = "io.github.garbledmess.autoskip"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.garbledmess.autoskip"
        // Fire OS 5 (Android 5.1). Self-enable over local ADB needs Fire OS 7+ (API 26+); older devices use Settings.
        minSdk = 22
        // Fire OS 8 is based on Android 11; sideloaded apps aren't held to Play's target SDK rules.
        targetSdk = 30
        versionCode = appVersionCode.toInt()
        versionName = appVersionName
    }

    signingConfigs {
        // Release signing comes from CI secrets when present (see README "Releasing").
        val storeFile = System.getenv("SIGNING_STORE_FILE")
        if (storeFile != null) {
            create("release") {
                this.storeFile = file(storeFile)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    sourceSets["main"].assets.srcDirs("../rules")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // WRITE_SECURE_SETTINGS is granted over ADB on purpose; see SelfEnabler.
        disable += setOf("ProtectedPermissions", "ExpiredTargetSdkVersion", "OldTargetApi")
        abortOnError = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    // Small pure-Kotlin ADB client, used to grant this app WRITE_SECURE_SETTINGS from the Fire TV itself.
    implementation("dev.mobile:dadb:1.2.10")
}
