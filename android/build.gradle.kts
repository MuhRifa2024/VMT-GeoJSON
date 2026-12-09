// Build tingkat atas.
// AGP 9 memakai Kotlin bawaan (built-in Kotlin), jadi plugin
// org.jetbrains.kotlin.android tidak dipasang. Versi Kotlin dipin lewat
// classpath sesuai https://developer.android.com/build/migrate-to-built-in-kotlin
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}

plugins {
    id("com.android.application") version "9.4.1" apply false
}
