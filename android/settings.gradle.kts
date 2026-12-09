// Pengaturan proyek Android VMT Bandung.
// Gradle dijalankan hanya di GitHub Actions (lihat .github/workflows/).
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

rootProject.name = "vmt-android"
include(":app")
