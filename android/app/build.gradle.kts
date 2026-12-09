plugins {
    id("com.android.application")
}

// Versi aplikasi dikirim oleh workflow rilis lewat -PversionName dan -PversionCode.
// Build debug memakai nilai bawaan.
val appVersionName: String = (project.findProperty("versionName") as String?) ?: "0.0.0-dev"
val appVersionCode: Int = (project.findProperty("versionCode") as String?)?.toInt() ?: 1

android {
    namespace = "com.muhrifa.vmt"
    compileSdk = 37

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
