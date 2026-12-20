buildscript {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.1.20")
        classpath("org.jetbrains.kotlin:kotlin-serialization:2.1.20")
        if (findProperty("skipAndroid") != "true") {
            classpath("com.android.tools.build:gradle:8.9.1")
        }
    }
}
