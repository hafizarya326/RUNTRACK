# RUNTRACK (v1.1.0)

Aplikasi pelacak lari Android **offline-first** dan **privacy-first**. Seluruh data lari, koordinat GPS, dan pengaturan tersimpan lokal di perangkat — tanpa akun, tanpa iklan, tanpa langganan, dan tanpa server.

## Fitur Utama

- **Pelacakan GPS Tahan Layar Mati:** Foreground Service (`location`) dengan `FusedLocationProviderClient`, filter akurasi (`<= 25 m`), batas kecepatan (`<= 10 m/s`), anti-jitter, dan pemisahan segmen saat jeda (`segmentIndex`).
- **Penyimpanan Lokal Aman:** Room SQLite (skema v1 terkunci, WAL mode) dengan penulisan titik GPS bertahap dan pemulihan sesi otomatis (*Session Recovery*) bila aplikasi tertutup paksa.
- **Analitik & Grafik Pace:** Grafik pace dan split per kilometer (Jetpack Compose Canvas murni), tren jarak mingguan & 6 bulan terakhir, serta Personal Records (1K, 5K, 10K, Lari Terjauh).
- **Share Card PNG Transparan Tanpa Watermark (Baru di v1.1.0):** Simpan & bagikan kartu statistik lari (jarak, pace, waktu, outline rute per segmen) dalam PNG transparan `1080×1920` atau `1080×1080` (atau latar hitam / foto galeri via Photo Picker) tanpa watermark, logo, maupun EXIF.
- **Peta Pribadi & Fallback Offline:** Peta **OpenStreetMap (`osmdroid`)** mode gelap gratis tanpa API key yang terisolasi di `feature/map/` dengan cache privat aplikasi dan fallback pratinjau rute lokal otomatis saat offline.
- **Export GPX 1.1 & Backup ZIP Lokal:** Ekspor satu aktivitas ke `.gpx` (1 `<trkseg>` per segmen jeda) dan Backup/Restore `.zip` penuh lewat Storage Access Framework (SAF) dengan validasi integritas SQLite serta rollback otomatis.
- **Landing Page Unduh Statis:** Halaman unduh mobile-first di folder `landing/` (`HTML + CSS + minimal Vanilla JS`, siap deploy Vercel lewat `vercel.json`).

## Tech Stack

- **Android Native:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, MVVM + Repository, Manual DI (`AppContainer`)
- **Storage:** Room (KSP, `exportSchema = true`) + DataStore Preferences
- **Location & Maps:** Google Play Services Location + OpenStreetMap (`osmdroid-android`, gratis tanpa API key)
- **Target:** Android 8.0+ (`minSdk 26`, `targetSdk 37`)

## Konfigurasi Lokal & Build

1. Buat `local.properties` di root proyek (file ini diabaikan oleh Git):
   ```properties
   sdk.dir=PATH_KE_ANDROID_SDK
   ```
   > Peta OpenStreetMap aktif otomatis tanpa API key maupun akun Google Cloud.
2. Build APK dan jalankan seluruh unit test:
   ```bash
   ./gradlew assembleDebug assembleRelease testDebugUnitTest
   ```
3. Untuk menandatangani build release dengan release keystore pribadi (`DISTRIBUSI_APK.md` Bagian 3.2), buat `keystore.properties` di root proyek (diabaikan oleh Git):
   ```properties
   storeFile=runtrack-release.jks
   storePassword=...
   keyAlias=runtrack-release
   keyPassword=...
   ```
   > Build release **tidak pernah** jatuh ke debug key; `keystore.properties` dan `*.jks` wajib tetap di `.gitignore`.

## Struktur Proyek

- `app/` — Source code aplikasi Android RUNTRACK (`core`, `data`, `domain`, `service`, `feature`, `export`) + 46 unit test.
- `landing/` — Halaman statis unduh APK (`index.html`, `styles.css`, `app.js`).
- `ATURAN.md` & `PROGRESS.md` — Spesifikasi arsitektur dan log progres pengembangan.
