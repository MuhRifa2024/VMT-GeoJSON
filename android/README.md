# Aplikasi Android VMT Bandung

Aplikasi Android yang menampilkan tile vektor VMT (dunia, Indonesia, Bandung) dengan MapLibre Native. Semua proses build berjalan di GitHub Actions; tidak ada build di laptop.

Dokumen ini akan dilengkapi per fase (daftar secrets, cara memulihkan rilis gagal, hasil ukur rute). Saat ini berisi hasil Fase 0 sampai 3B.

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

## Peta (Fase 3)

- Style ada di `app/src/main/assets/style.json` dengan URL tile absolut, dimuat lewat `asset://style.json`. Urutan layer: `bg`, `osm`, `sat`, `negara-garis`, `provinsi-garis`, `jalan`, `gedung`.
- Peta dasar dan saklar layer mengubah `visibility` layer saat aplikasi berjalan; style tidak dimuat ulang.
- **Atribusi:** tombol atribusi bawaan MapLibre dimatikan, karena tombol itu menampilkan atribusi semua sumber, termasuk peta dasar yang sedang tidak aktif. Sebagai gantinya, teks kecil di sudut kanan bawah menampilkan atribusi peta dasar yang aktif saja ("© OpenStreetMap contributors" atau "Esri World Imagery"; kosong untuk "Kosong").
- **Batas dunia:** zoom minimum = `log2(tinggi MapView dalam dp / 512)`. Titik tengah kamera dibatasi ulang setiap kali kamera bergerak, sehingga tepi layar tidak melewati bujur ±180 atau batas lintang Mercator. Dalam posisi layar mendatar (landscape), dunia yang setinggi layar lebih sempit dari layar, jadi salinan dunia bisa terlihat di kiri dan kanan pada zoom minimum. Ini akibat rumus di PRD; periksa di HP.
- **Error:** `style.json` ada di dalam aplikasi, jadi style hampir tidak mungkin gagal dimuat. Karena itu aplikasi juga memeriksa jaringan sebelum memuat peta: tanpa internet, overlay "Peta gagal dimuat" muncul dengan tombol "Coba lagi" dan "Kembali". Listener `MapView.OnDidFailLoadingMapListener` tetap dipasang. Tile 404 tidak memicu listener itu, jadi diabaikan. Bila koneksi putus setelah peta terbuka, muncul snackbar.
- Server tile OpenStreetMap punya kebijakan penggunaan yang membatasi pemakaian berat (https://operations.osmfoundation.org/policies/tiles/). Untuk pemakaian pribadi ini cukup; bila aplikasi dipakai banyak orang, peta dasar perlu server lain (butuh persetujuan pemilik).

## Rute (Fase 3B)

- Data: `data/jalan-radius-5km-lines.geojson`, disalin workflow ke `app/src/main/assets/jalan.geojson` sebelum Gradle berjalan. File itu tidak ada di Git (`.gitignore`).
- Kode: `app/src/main/java/com/muhrifa/vmt/routing/`. `RoadSpeeds`, `Graph`, dan `Router` adalah Kotlin murni dan dites di `app/src/test/`. `GraphLoader` membaca GeoJSON secara streaming dengan `android.util.JsonReader` ke array primitif. `RouteController` menghubungkan peta, panel, dan kartu hasil.
- Ukuran graf (dihitung dari data, setelah ruas `construction`, `access=no`, dan `highway` tak dikenal dibuang): 89.989 node, 95.836 ruas, 52 komponen terhubung, yang terbesar 89.150 node (99,1%).
- Graf dibangun sekali di thread latar saat peta dibuka, lalu disimpan selama aplikasi hidup, jadi memutar layar tidak membangunnya ulang.
- Waktu membangun graf tampil di panel ("Data jalan siap (X detik)"), dan waktu menghitung rute tampil di kartu hasil ("Dihitung dalam N ms"). Catat kedua angka itu di bagian hasil ukur di bawah.
- **Jarak garis lurus** diukur antara node jalan awal dan node jalan tujuan (bukan antara titik ketukan), sehingga jarak rute tidak pernah lebih kecil dari jarak garis lurus.

### Keterbatasan rute

- **Titik meleset:** titik ketukan dipetakan ke node jalan terdekat (paling jauh 150 m), bukan ke titik terdekat di ruas. Jarak dari ketukan ke node tidak ikut dihitung, jadi ujung rute bisa meleset beberapa meter sampai puluhan meter. Penanda hijau/merah tetap di titik ketukan.
- **Area data:** hanya radius 5 km di Bandung. Di luar itu muncul pesan "di luar area data jalan".
- **Bundaran dan aturan lalu lintas:** data tidak punya tag `junction=roundabout`, jadi bundaran tanpa tag `oneway` dihitung dua arah. Belokan terlarang dan lampu lalu lintas tidak dimodelkan.
- **Estimasi waktu kasar:** memakai kecepatan rata-rata asumsi (tabel PRD bagian 8), tanpa kemacetan. Kartu hasil selalu menampilkan "Estimasi tanpa data lalu lintas".
- **Jalan privat:** 3.749 ruas bertanda `private` diberi pengali biaya 3 untuk motor dan mobil.
- **Mode pesawat:** overlay "Peta gagal dimuat" (PRD M4) muncul bila peta dibuka tanpa internet, sehingga rute tidak bisa dipakai bila peta dibuka dalam mode pesawat. Rute tetap dihitung bila mode pesawat diaktifkan **setelah** peta terbuka. Kedua kriteria PRD (B: overlay saat offline, E: rute dengan mode pesawat) dipenuhi dengan urutan uji itu; bila pemilik ingin peta tetap bisa dibuka offline, perlu tombol tambahan di overlay (butuh persetujuan).

### Hasil ukur (diisi pemilik setelah uji di HP)

| Item | Nilai |
| --- | --- |
| HP yang dipakai | |
| Waktu graf siap (target < 5 detik) | |
| Waktu hitung rute terpanjang yang dicoba (target < 2 detik) | |
| Ukuran APK debug | ±17,5 MB (artifact `vmt-debug-apk`, 10 Des 2026). Fase 2 masih 5,6 MB; kenaikan terutama dari library native MapLibre untuk dua ABI, ditambah `jalan.geojson` yang dikompres. Angka persis ada di langkah "Ukuran APK debug" di log Actions |
| Rute jalan kaki: aplikasi vs aplikasi peta lain (jarak, waktu) | |
| Rute mobil: aplikasi vs aplikasi peta lain (jarak, waktu) | |

## Daftar uji akhir di HP

Centang satu per satu setelah semua fase selesai. Butir bertanda (C) baru bisa diuji setelah Fase 4.

**Landing**
- [ ] APK terpasang di HP Android 7.0 atau lebih baru dan terbuka tanpa crash.
- [ ] Dengan mode pesawat aktif, landing tetap tampil dengan gaya Croot (kartu, judul serif, tombol biru tua).
- [ ] "Buka Peta" membuka peta; tombol kembali dari peta menuju landing; tombol kembali dari landing menutup aplikasi.

**Peta**
- [ ] Zoom dunia: garis negara merah terlihat. Zoom Indonesia: garis provinsi ungu putus-putus terlihat. Zoom 15 di Bandung: jalan oranye dan gedung biru terlihat.
- [ ] Tombol Dunia, Indonesia, Bandung menggerakkan kamera (sekitar 2,5 detik); tombol yang aktif berubah sesuai zoom; lencana zoom berubah saat peta digeser.
- [ ] Peta dasar Jalan, Satelit, Kosong bekerja; teks atribusi di kanan bawah ikut berubah.
- [ ] Empat saklar layer menyalakan dan mematikan layer yang tepat.
- [ ] Dunia tampil satu kali; peta tidak bisa digeser keluar dunia atau di-zoom-out melewati batas.
- [ ] Menggeser peta ke area tanpa data tidak memunculkan pesan error.
- [ ] Mode pesawat aktif sebelum membuka peta: muncul "Peta gagal dimuat" dengan "Coba lagi" dan "Kembali".
- [ ] Memutar layar mempertahankan posisi kamera, peta dasar, saklar layer, dan status panel.

**Rute**
- [ ] Panel menampilkan "Menyiapkan data jalan…" lalu "Data jalan siap"; tombol rute baru aktif setelah itu.
- [ ] Titik awal dan tujuan di Bandung menghasilkan garis ungu di atas jalan, jarak rute, jarak garis lurus, estimasi waktu, dan moda.
- [ ] Jarak rute selalu lebih besar atau sama dengan jarak garis lurus.
- [ ] Mengganti moda mengubah hasil; jalan kaki boleh lewat jalan setapak dan tangga, mobil tidak.
- [ ] Untuk pasangan titik di sekitar jalan satu arah, rute A ke B dan B ke A (tombol "Tukar") bisa berbeda pada moda Mobil.
- [ ] Titik di luar Bandung atau lebih dari 150 m dari jalan memunculkan pesan jelas, bukan crash.
- [ ] Buka peta dengan internet, aktifkan mode pesawat, lalu hitung rute: rute tetap dihitung.
- [ ] "Tukar" dan "Hapus rute" bekerja; memutar layar mempertahankan titik dan moda.

**Rilis (C)**
- [ ] APK dari halaman Releases terpasang di HP dan bisa memperbarui versi rilis sebelumnya tanpa menghapus aplikasi.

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
| JUnit (hanya tes unit) | `junit:junit` | 4.13.2 | `testImplementation` saja; rilis terakhir JUnit 4 | https://github.com/junit-team/junit4/releases |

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
