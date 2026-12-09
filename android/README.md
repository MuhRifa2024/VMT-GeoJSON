# Aplikasi Android VMT Bandung

Aplikasi Android yang menampilkan tile vektor VMT (dunia, Indonesia, Bandung) dengan MapLibre Native. Semua proses build berjalan di GitHub Actions; tidak ada build di laptop.

Dokumen ini akan dilengkapi per fase (daftar secrets, cara memulihkan rilis gagal, hasil ukur rute). Saat ini berisi hasil Fase 0 dan Fase 1.

## Mengunduh dan memasang APK debug

1. Push ke branch selain `main` (misalnya `android-app`). Workflow **Android debug** berjalan otomatis.
2. Buka tab **Actions** di GitHub, pilih run terbaru yang hijau, lalu unduh artifact `vmt-debug-apk` di bagian bawah halaman. Isinya file ZIP berisi `app-debug.apk`.
3. Pindahkan `app-debug.apk` ke HP (kabel, Google Drive, atau Telegram ke diri sendiri), buka file itu, dan izinkan "Instal dari sumber tidak dikenal" bila diminta.

## Nilai bawaan yang dipilih AI

Hal yang tidak ditentukan PRD dan dipilih dengan nilai paling sederhana:

- `targetSdk` 36, `compileSdk` 37 (lihat tabel versi).
- Ikon launcher berupa vektor XML di `res/drawable/` (`drawable-v26` untuk adaptive icon), bukan `mipmap`, agar tetap satu file vektor untuk Android 7.x.
- Tema `Theme.Material3.Light.NoActionBar` dengan warna utama `#2088D4` (warna layer gedung).
- `android:allowBackup="false"`, karena aplikasi tidak menyimpan data pengguna.
- Landing memaksa mode terang (`data-theme="light"` di `<html>`), karena PRD meminta tema terang saja sementara CSS Croot mengikuti mode gelap sistem.
- Landing memakai Content-Security-Policy `default-src 'self'`, dan `LandingActivity` menolak semua permintaan di luar `appassets.androidplatform.net`, jadi halaman tidak pernah memuat apa pun dari internet.

## Landing CrootJS

- Sumber: dokumentasi https://croot.js.org/docs/en/ , pustaka https://github.com/crootjs/lib .
- Versi dipin: **0.0.43** (diperiksa dari https://croot.js.org/lib/version.json pada 9 Desember 2026).
- Berkas yang disalin ke `app/src/main/assets/landing/croot/` dari `https://cdn.jsdelivr.net/gh/crootjs/lib@0.0.43/`: `croot.min.css`, `ui.min.css`, `themes.min.css`. Dokumentasi Croot menyebut berkas `.min.css` sebagai berkas rilis sejak 0.0.43; isinya setara dengan `croot.css`, `ui.css`, `themes.css` yang disebut PRD. Ketiganya tidak memuat `@import` atau `url()` ke luar, jadi aman tanpa internet.
- Tema: `kampus` lewat atribut `data-croot-theme="kampus"` di `<html>`.
- Modul JS Croot tidak dipakai; `landing.js` hanya mencegah ketukan ganda pada tombol "Buka Peta".
- Aturan Croot `404.html` di samping `index.html` tidak diterapkan karena halaman ini aset aplikasi, bukan situs web.
- Memperbarui versi Croot: unduh ulang tiga berkas di atas dengan tag versi baru, lalu perbarui nomor versi di bagian ini.

## Versi yang dipilih

Diverifikasi pada 9 Desember 2026 dari sumber resmi di kolom terakhir. Kombinasi ini dipilih karena **semuanya masuk tabel kompatibilitas resmi** (bukan sekadar versi terbaru).

### Toolchain build

| Komponen | Versi | Alasan | Sumber |
| --- | --- | --- | --- |
| JDK (CI) | 17 (Temurin) | Ditetapkan PRD; AGP 9.x minimum JDK 17 | https://developer.android.com/build/releases/gradle-plugin |
| Android Gradle Plugin (AGP) | 9.4.1 | Versi AGP tertinggi yang masih didukung penuh oleh Kotlin 2.5.0 (rentang AGP 8.8.2–9.4.1). AGP 9.5.x sudah ada, tetapi belum masuk tabel kompatibilitas Kotlin | https://developer.android.com/build/releases/about-agp , https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml |
| Gradle | 9.8.1 | AGP 9.4 butuh minimal Gradle 9.6.0; Kotlin 2.5.0 didukung penuh sampai Gradle 9.8.1 | https://developer.android.com/build/releases/about-agp , https://kotlinlang.org/docs/gradle-configure-project.html , https://gradle.org/releases/ |
| Kotlin (Kotlin Gradle Plugin) | 2.5.0 (rilis 2 Des 2026) | Versi stabil terbaru; didukung untuk Gradle 8.14–9.8.1 dan AGP 8.8.2–9.4.1 | https://kotlinlang.org/docs/releases.html , https://kotlinlang.org/docs/gradle-configure-project.html |
| compileSdk | 37 | AGP 9.4.0 adalah AGP minimum untuk API 37.x | https://developer.android.com/build/releases/about-agp |
| targetSdk | 36 | Nilai bawaan paling aman; dinaikkan bila diperlukan | — |
| minSdk | 24 | Ditetapkan PRD (Android 7.0). Semua library di bawah butuh minSdk ≤ 24 | — |

Catatan Kotlin di AGP 9: AGP 9.x memakai **Kotlin bawaan (built-in Kotlin)** dan mengaktifkannya otomatis. Plugin `org.jetbrains.kotlin.android` **tidak dipasang** (AGP 9 justru menolak plugin itu). Versi Kotlin dipin ke 2.5.0 lewat `classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")` di blok `buildscript`, sesuai panduan resmi https://developer.android.com/build/migrate-to-built-in-kotlin. Tanpa pin itu, AGP 9.0–9.5 memakai Kotlin 2.2.10.

### Library aplikasi

| Library | Koordinat Maven | Versi | Catatan | Sumber |
| --- | --- | --- | --- | --- |
| MapLibre Native Android | `org.maplibre.gl:android-sdk` | 13.8.0 | Versi stabil tertinggi. Package `org.maplibre.android`; inisialisasi `MapLibre.getInstance(context)` sebelum `setContentView`. Listener gagal muat: `MapView.OnDidFailLoadingMapListener` lewat `addOnDidFailLoadingMapListener`. minSdk library 23. Tidak butuh API key | https://github.com/maplibre/maplibre-native/releases/tag/android-v13.8.0 , https://maplibre.org/maplibre-native/android/examples/getting-started/ , https://maplibre.org/maplibre-native/android/api/ |
| androidx.webkit | `androidx.webkit:webkit` | 1.18.0 | Berisi `WebViewAssetLoader`, `WebViewAssetLoader.Builder`, `AssetsPathHandler`. minSdk library 24 | https://developer.android.com/jetpack/androidx/releases/webkit , https://developer.android.com/reference/androidx/webkit/WebViewAssetLoader |
| AndroidX Core KTX | `androidx.core:core-ktx` | 1.19.1 | — | https://developer.android.com/jetpack/androidx/releases/core |
| AndroidX AppCompat | `androidx.appcompat:appcompat` | 1.8.0 | minSdk library 23 | https://developer.android.com/jetpack/androidx/releases/appcompat |
| AndroidX ConstraintLayout | `androidx.constraintlayout:constraintlayout` | 2.2.2 | Mode pemeliharaan, tetap stabil | https://developer.android.com/jetpack/androidx/releases/constraintlayout |
| Material Components | `com.google.android.material:material` | 1.14.0 | minSdk library 23 | https://github.com/material-components/material-components-android/releases/tag/1.14.0 |
| JUnit (hanya tes unit) | `junit:junit` | ditentukan di Fase 3B | `testImplementation` saja | — |

Catatan dependensi transitif: MapLibre 13.8.0 membawa sendiri `kotlinx-coroutines-core`, OkHttp, dan Timber (lihat POM https://repo1.maven.org/maven2/org/maplibre/gl/android-sdk/13.8.0/android-sdk-13.8.0.pom). Itu bawaan MapLibre, bukan dependensi yang kita tambahkan; kode aplikasi tidak memakai coroutines (pekerjaan latar memakai thread biasa).

### Aksi GitHub

Dipin ke tag mayor yang terverifikasi.

| Aksi | Tag | Rilis terbaru saat diperiksa | Sumber |
| --- | --- | --- | --- |
| `actions/checkout` | `v7` | v7.0.1 | https://github.com/actions/checkout/releases |
| `actions/setup-java` | `v6` | v6.3.0 | https://github.com/actions/setup-java/releases |
| `gradle/actions/setup-gradle` | `v6` | v6.4.1; input `gradle-version: '9.8.1'` (wajib pakai tanda kutip) | https://github.com/gradle/actions/releases , https://github.com/gradle/actions/blob/main/docs/setup-gradle.md |
| `actions/upload-artifact` | `v7` | v7.0.2 | https://github.com/actions/upload-artifact/releases |
| `actions/download-artifact` | `v8` | v8.0.2 | https://github.com/actions/download-artifact/releases |

Runner: `ubuntu-latest`. `gh` CLI (untuk `gh release create`) sudah tersedia di runner GitHub.

### Risiko yang perlu diperhatikan

- **Rendering MapLibre.** Selain `android-sdk`, Maven juga punya `android-sdk-opengl` dan `android-sdk-vulkan`. Dokumentasi yang terbaca tidak menyebut backend bawaan `android-sdk`. Kita pakai `android-sdk` sesuai panduan resmi; bila peta tidak tampil di HP lama, beralih ke `android-sdk-opengl` (butuh persetujuan pemilik).
- **compileSdk 37.** Bila runner belum punya platform API 37, AGP mengunduhnya otomatis. Bila gagal, log build akan menyebutnya, dan compileSdk bisa diturunkan ke 36.
- Versi di atas belum diuji build; verifikasi pertama terjadi di Fase 1 lewat GitHub Actions.
