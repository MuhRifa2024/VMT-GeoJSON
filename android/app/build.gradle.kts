plugins {
    id("com.android.application")
}

// Versi aplikasi dikirim oleh workflow rilis lewat -PversionName dan -PversionCode.
// Build debug memakai nilai bawaan.
val appVersionName: String = (project.findProperty("versionName") as String?) ?: "0.0.0-dev"
val appVersionCode: Int = (project.findProperty("versionCode") as String?)?.toInt() ?: 1

// Penandatanganan release dibaca dari variabel lingkungan yang diisi workflow rilis
// dari GitHub Secrets. Tidak ada path atau password di repo.
val keystorePath: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val keystorePassword: String? = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias: String? = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword: String? = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasReleaseSigning: Boolean =
    keystorePath != null && keystorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

android {
    namespace = "com.muhrifa.vmt"
    compileSdk = 37

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.muhrifa.vmt"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            // Minify/R8 nonaktif pada rilis pertama (keputusan PRD).
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
    }
}

// Build release tanpa data penandatanganan harus gagal dengan pesan jelas,
// bukan menghasilkan APK tak bertanda tangan (PRD bagian 10).
val checkReleaseSigning = tasks.register("checkReleaseSigning") {
    val signingReady = hasReleaseSigning
    doLast {
        if (!signingReady) {
            throw GradleException(
                "Build release membutuhkan variabel lingkungan KEYSTORE_PATH, KEYSTORE_PASSWORD, " +
                    "KEY_ALIAS, dan KEY_PASSWORD (diisi workflow rilis dari GitHub Secrets). " +
                    "APK tak bertanda tangan tidak dibuat."
            )
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(checkReleaseSigning)
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("org.maplibre.gl:android-sdk:13.8.0")

    // Hanya untuk tes unit routing (PRD bagian 8).
    testImplementation("junit:junit:4.13.2")
}
