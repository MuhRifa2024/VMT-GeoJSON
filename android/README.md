# Aplikasi Android VMT Bandung

Aplikasi Android yang menampilkan tile vektor VMT (dunia, Indonesia, Bandung) dengan MapLibre Native. Semua proses build berjalan di GitHub Actions; tidak ada build di laptop.

Yang dikerjakan pemilik di laptop hanya: mengedit file, `git commit`, `git push`, dan mengunduh APK.

## Isi folder

| Lokasi | Isi |
| --- | --- |
| `android/app/src/main/java/com/muhrifa/vmt/` | `LandingActivity` (WebView landing), `MapActivity` (peta) |
| `android/app/src/main/java/com/muhrifa/vmt/routing/` | Kode rute: `RoadSpeeds`, `Graph`, `Router`, `GraphLoader`, `RouteController` |
| `android/app/src/main/java/com/muhrifa/vmt/geo/` | Referensi spasial: `Wgs84`, `WebMercator`, `Utm`, `Geodesic`, `CoordFormat` (Kotlin murni) dan `SpatialController` (UI) |
| `android/app/src/test/` | Tes unit rute (`routing/`) dan referensi spasial (`geo/`) |
| `android/version.txt` | Versi minor rilis (`X.Y`), dibaca workflow rilis |
| `android/app/src/main/assets/` | `style.json` (style peta) dan `landing/` (halaman Croot) |
| `.github/workflows/android-debug.yml` | Build debug untuk branch selain `main` dan pull request |
| `.github/workflows/android-release.yml` | Rilis otomatis dari `main` |

## Memasang APK di HP

### APK rilis (untuk dipakai)

1. Buka halaman **Releases** di repo GitHub, pilih rilis teratas, lalu unduh `vmt-vX.Y.Z.apk`.
2. (Opsional) Cocokkan checksum dengan isi `vmt-vX.Y.Z.apk.sha256`.
3. Buka file APK di HP dan izinkan "Instal dari sumber tidak dikenal" bila diminta.
4. Versi rilis berikutnya bisa langsung dipasang menimpa versi lama, karena ditandatangani keystore yang sama.

### Pemberitahuan versi baru

- Mulai `v0.2.1`, saat aplikasi dibuka dengan internet, aplikasi menanyakan rilis terbaru ke `api.github.com` (sekali per pembukaan aplikasi). Bila ada versi lebih baru, muncul dialog "Versi baru tersedia" dengan tombol **Unduh** yang membuka halaman rilis di browser.
- Pemasangan tetap manual: buka APK yang terunduh lalu pasang menimpa. Memasang sendiri butuh izin tambahan yang tidak diizinkan PRD.
- Tanpa internet, saat GitHub membatasi permintaan (sekitar 60 per jam per alamat internet), atau pada APK debug (`0.0.0-dev`), pemeriksaan dilewati tanpa pesan.
- Hanya halaman `https://github.com/MuhRifa2024/VMT-GeoJSON/releases/...` yang bisa dibuka dari dialog ini. Kode: `UpdateChecker.kt`.

### APK debug (untuk mencoba branch)

1. Push ke branch selain `main` (misalnya `android-app`). Workflow **Android debug** berjalan otomatis.
2. Buka tab **Actions** di GitHub, pilih run terbaru yang hijau, lalu unduh artifact `vmt-debug-apk` di bagian bawah halaman. Isinya file ZIP berisi `app-debug.apk`.
3. Pindahkan `app-debug.apk` ke HP (kabel, Google Drive, atau Telegram ke diri sendiri), buka file itu, dan izinkan "Instal dari sumber tidak dikenal" bila diminta.
4. **Hapus dulu aplikasi lama** sebelum memasang APK debug baru. Setiap build debug di Actions memakai kunci debug yang baru, jadi APK debug tidak bisa dipasang menimpa APK lain ("Aplikasi tidak terpasang"). APK debug dan APK rilis juga tidak bisa saling menimpa.

## Workflow build

- **Android debug** (`android-debug.yml`): berjalan untuk push ke branch selain `main` dan untuk pull request. Langkahnya: salin `data/jalan-radius-5km-lines.geojson` ke assets, `gradle testDebugUnitTest assembleDebug`, lalu unggah `vmt-debug-apk`. Tanpa secrets. Bila gagal, baris error tampil sebagai anotasi di halaman run; jumlah tes unit yang lolos juga tampil sebagai anotasi.
- **Android release** (`android-release.yml`): hanya untuk push ke `main`, kecuali perubahan yang hanya menyentuh `docs/**`, `data/**`, `build-tiles.js`, `package*.json`, atau file `*.md`. Tanpa pemicu manual.
  1. Job `build`: hitung versi berikutnya dari tag, pasang keystore sementara di `$RUNNER_TEMP`, `gradle testDebugUnitTest assembleRelease -PversionName=… -PversionCode=…`, verifikasi dengan `apksigner verify`, ganti nama menjadi `vmt-vX.Y.Z.apk`, buat `vmt-vX.Y.Z.apk.sha256`, unggah sebagai artifact, lalu hapus keystore (selalu, walau gagal).
  2. Job `release` (hanya bila `build` sukses): `gh release create vX.Y.Z --target <commit> --generate-notes` dengan APK dan checksum. Tag baru dibuat di langkah ini, jadi build gagal tidak meninggalkan tag atau Release.
  - Semua run rilis memakai satu grup `concurrency` tanpa pembatalan, jadi dua push beruntun dikerjakan bergantian dan mendapat dua tag berbeda.
  - Workflow tidak membuat commit balik ke `main`, dan Release yang dibuat `GITHUB_TOKEN` tidak memicu workflow lain.

### Aturan versi

- Tag terakhir berbentuk `vX.Y.Z` dicari dengan `git tag -l 'v[0-9]*.[0-9]*.[0-9]*' | sort -V | tail -n1`.
- `android/version.txt` berisi versi minor yang dituju (`X.Y`, sekarang `0.2`). Bila `X.Y.0` lebih tinggi dari tag terakhir (atau belum ada tag), rilis berikutnya `X.Y.0`; selain itu patch naik satu. Untuk fitur besar berikutnya, ubah isinya (misalnya `0.3`) di commit yang sama.
- `versionName` = `X.Y.Z`; `versionCode` = `X×10000 + Y×100 + Z` (`v0.1.0` = 100, `v0.1.1` = 101). Selalu naik selama patch di bawah 100.
- Build debug memakai `versionName` `0.0.0-dev` dan `versionCode` 1.

## Penandatanganan (keystore dan secrets)

Keystore **dibuat oleh pemilik**, bukan oleh AI, dan tidak pernah di-commit.

### Membuat keystore tanpa alat berat di laptop

Pakai GitHub Codespaces (dari halaman repo: **Code → Codespaces → Create codespace**) atau Google Cloud Shell. Keduanya sudah punya `keytool` dan berjalan di cloud.

1. Di terminal Codespaces, buat keystore. Isi password dan data yang diminta; catat password-nya:

   ```bash
   keytool -genkeypair -v -keystore vmt-release.jks -alias vmt -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Ubah menjadi teks base64:

   ```bash
   base64 -w0 vmt-release.jks > vmt-release.b64
   ```

3. **Cadangkan `vmt-release.jks` dan password-nya di luar repo** (misalnya pengelola password atau penyimpanan pribadi). Unduh file itu dari Codespaces (klik kanan file → Download).
4. Hapus `vmt-release.jks` dan `vmt-release.b64` dari Codespaces setelah secrets terisi, dan jangan pernah `git add` keduanya (`.gitignore` sudah mengabaikan `*.jks` dan `*.keystore`).

### Mengisi 4 GitHub Secrets

Di repo: **Settings → Secrets and variables → Actions → New repository secret**.

| Secret | Isi |
| --- | --- |
| `KEYSTORE_BASE64` | Seluruh isi `vmt-release.b64` (satu baris panjang) |
| `KEYSTORE_PASSWORD` | Password keystore |
| `KEY_ALIAS` | Alias kunci (contoh di atas: `vmt`) |
| `KEY_PASSWORD` | Password kunci (biasanya sama dengan password keystore) |

Alternatif dari terminal Codespaces: `gh secret set KEYSTORE_BASE64 < vmt-release.b64`, lalu `gh secret set KEYSTORE_PASSWORD`, `gh secret set KEY_ALIAS`, dan `gh secret set KEY_PASSWORD` (masing-masing menanyakan nilainya).

Bila salah satu secret kosong, workflow rilis berhenti dengan pesan jelas dan tidak membuat APK tak bertanda tangan, tag, atau Release. `app/build.gradle.kts` membaca path dan password dari variabel lingkungan `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; tanpa itu, `assembleRelease` gagal di task `checkReleaseSigning`.

### Uji coba di repo percobaan (sebelum `main` repo utama)

PRD meminta workflow rilis diuji dulu di salinan repo supaya tag dan Release percobaan tidak mengotori repo utama:

1. Buat repo baru di GitHub (misalnya `VMT-GeoJSON-uji`), lalu push isi branch `android-app` ke branch `main` repo itu.
2. Isi 4 secrets yang sama di repo percobaan.
3. Periksa: tab Actions menjalankan **Android release**, lalu muncul tag `v0.1.0` dan Release berisi `vmt-v0.1.0.apk` dan `.sha256`.
4. Push satu perubahan kecil lagi (bukan file `.md`): harus muncul `v0.1.1`.
5. Hapus repo percobaan setelah selesai.

## Memulihkan rilis yang gagal

- **Build gagal:** tidak ada tag dan tidak ada Release. Baca error di halaman run, perbaiki, lalu push lagi ke `main`.
- **Release terbuat tetapi APK tidak terlampir:** buka halaman **Releases**, hapus Release itu, lalu buka halaman **Tags** dan hapus tag-nya. Setelah itu buka run yang gagal di tab Actions dan klik **Re-run all jobs**.
- **Dua tag ganda atau tag salah:** hapus tag dan Release yang salah lewat halaman GitHub, lalu jalankan ulang run yang terakhir.
- **Secret salah (misalnya password keliru):** perbaiki di Settings → Secrets, lalu **Re-run all jobs**.
- **Keystore hilang atau rusak:** rilis baru tidak bisa dipasang menimpa versi lama. Buat keystore baru, ganti keempat secrets, dan catat tanggal penggantiannya di sini. Pengguna harus menghapus aplikasi lama lalu memasang rilis baru.

| Tanggal | Kejadian keystore |
| --- | --- |
| | |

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
- **Batas dunia:** zoom minimum = `log2(tinggi MapView dalam dp / 512)`. Titik tengah kamera dibatasi ulang setiap kali kamera berhenti bergerak, sehingga tepi layar tidak melewati bujur ±180 atau batas lintang Mercator. Batas tidak diubah selama kamera bergerak, karena mengubahnya di tengah animasi memutus animasi tombol Dunia/Indonesia/Bandung; sebelum animasi tombol, batas dilonggarkan sesuai zoom tujuan. Dalam posisi layar mendatar (landscape), dunia yang setinggi layar lebih sempit dari layar, jadi salinan dunia bisa terlihat di kiri dan kanan pada zoom minimum. Ini akibat rumus di PRD; periksa di HP.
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
| HP yang dipakai | HP pemilik (model belum dicatat) |
| Waktu graf siap (target < 5 detik) | 0,5 detik (uji pertama, 11 Des 2026) |
| Waktu hitung rute (target < 2 detik) | 8 ms untuk rute motor 426 m (uji pertama); rute terpanjang belum dicoba |
| Ukuran APK debug | ±17,5 MB (artifact `vmt-debug-apk`, 10 Des 2026). Fase 2 masih 5,6 MB; kenaikan terutama dari library native MapLibre untuk dua ABI, ditambah `jalan.geojson` yang dikompres. Angka persis ada di langkah "Ukuran APK debug" di log Actions |
| Rute jalan kaki: aplikasi vs aplikasi peta lain (jarak, waktu) | |
| Rute mobil: aplikasi vs aplikasi peta lain (jarak, waktu) | |

## Referensi spasial (Fase 3C)

| Lapisan | Datum | Koordinat atau proyeksi |
| --- | --- | --- |
| Data sumber (GeoJSON) | WGS84 | Derajat, urutan [lon, lat] (EPSG:4326) |
| Tile VMT dan layar peta | WGS84 | Web Mercator (EPSG:3857), bola berjari-jari 6.378.137 m |
| Jarak rute | WGS84 | Haversine dari derajat (R = 6.371.000 m), bukan dari Mercator |
| Tampilan meter tambahan | WGS84 | UTM; Bandung zona 48 selatan (EPSG:32748) |

- **Datum resmi Indonesia (SRGI 2013)** berselisih dengan WGS84 jauh di bawah ketelitian data OSM, jadi aplikasi memperlakukannya sama dan **tidak melakukan transformasi datum**. Datum lain (DGN95, ED50, dan seterusnya) tidak ditawarkan.
- Semua rumus dihitung di perangkat dengan kode sendiri (`geo/`), tanpa library proyeksi dan tanpa layanan online:
  - Web Mercator: x = R·λ, y = R·ln(tan(π/4 + φ/2)), R = 6.378.137 m, lintang dijepit ±85,05112878°.
  - UTM: deret Krüger orde n⁶ (Karney 2011), k0 = 0,9996, false easting 500.000 m, false northing 10.000.000 m di belahan selatan. Di luar lintang -80° sampai 84° tampil "UTM tidak tersedia". Zona khusus Norwegia dan Svalbard diabaikan.
  - Jarak ellipsoid: Vincenty inversi pada WGS84, maksimal 200 iterasi, toleransi 1e-12; bila tidak konvergen tampil "tidak tersedia".
  - DMS: detik satu desimal; pembulatan ke 60,0" dinaikkan ke menit berikutnya.
- Konversi urutan GeoJSON [lon, lat] ke `LatLng(lat, lon)` MapLibre hanya lewat `CoordFormat.toLatLng`, dan dites.
- Nilai uji di `app/src/test/java/com/muhrifa/vmt/geo/GeoTest.kt` berasal dari PRD bagian 8 (dihitung dengan PROJ/pyproj). **Jangan mengubah angkanya agar tes lolos**; bila gagal, perbaiki rumusnya.
- Fitur di layar:
  - **Cek koordinat** (panel, bagian Koordinat): ketukan di peta menaruh penanda hijau toska dan membuka kartu "Datum: WGS84" berisi WGS84 desimal, DMS, Web Mercator, dan UTM. Mode ini dan pemilihan titik rute saling mematikan.
  - **Pusat peta** (di bawah lencana zoom): koordinat pusat kamera dalam format pilihan, diperbarui saat kamera berhenti.
  - **Metode jarak** (kartu rute, bisa dilipat): jarak garis lurus A ke B dengan ellipsoid (acuan), haversine, dan Mercator mentah, beserta selisih persennya. Jarak rute di baris utama tetap haversine per ruas.
  - Tombol **(i)** di bagian Koordinat membuka dialog "Tentang referensi spasial".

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

**Datum dan proyeksi (F)**
- [ ] Aktifkan "Cek koordinat" lalu ketuk peta di Bandung: muncul penanda hijau toska dan kartu "Datum: WGS84" dengan empat baris (desimal, DMS, Web Mercator, UTM 48S).
- [ ] Ketuk sedekat mungkin ke titik (-6.8735, 107.5762), yaitu pusat awal peta: UTM sekitar E 784713, N 9239468 dan DMS sekitar 6°52'24.6" LS, 107°34'34.3" BT. Titik selalu di Indonesia, tidak tertukar lintang dan bujur.
- [ ] Menekan "Titik awal" atau "Tujuan" mematikan "Cek koordinat", dan sebaliknya.
- [ ] Baris "Pusat peta" berubah sesuai format pilihan (desimal, DMS, Web Mercator, UTM) dan diperbarui setelah peta berhenti digeser.
- [ ] Setelah titik awal dan tujuan ditetapkan, "Metode jarak" di kartu rute bisa dibuka dan menampilkan ellipsoid, haversine (sekitar +0,28%), dan Mercator (sekitar +1,1%).
- [ ] Tombol (i) membuka dialog yang menyebut WGS84, Web Mercator, UTM zona 48 selatan, dan bahwa jarak rute memakai haversine.
- [ ] Memutar layar mempertahankan mode, penanda, kartu koordinat, pilihan format, dan status lipat "Metode jarak".

**Rilis (C)**
- [ ] APK dari halaman Releases terpasang di HP dan bisa memperbarui versi rilis sebelumnya tanpa menghapus aplikasi.
- [ ] Dengan `v0.2.1` terpasang dan rilis yang lebih baru sudah terbit, membuka aplikasi memunculkan "Versi baru tersedia"; "Unduh" membuka halaman rilis.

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
