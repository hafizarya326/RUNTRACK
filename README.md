# RUNTRACK (v1.0.0)

Aplikasi pelacak lari Android **offline-first** dan **privacy-first**. Seluruh data lari, koordinat GPS, dan pengaturan tersimpan lokal di perangkat — tanpa akun, tanpa iklan, tanpa langganan, dan tanpa server.

## Fitur Utama

- **Pelacakan GPS Tahan Layar Mati:** Foreground Service (`location`) dengan `FusedLocationProviderClient`, filter akurasi (`<= 25 m`), batas kecepatan (`<= 10 m/s`), anti-jitter, dan pemisahan segmen saat jeda (`segmentIndex`).
- **Penyimpanan Lokal Aman:** Room SQLite (skema v1 terkunci, WAL mode) dengan penulisan titik GPS bertahap dan pemulihan sesi otomatis (*Session Recovery*) bila aplikasi tertutup paksa.
- **Analitik & Grafik Pace:** Grafik pace dan split per kilometer (Jetpack Compose Canvas murni), tren jarak mingguan & 6 bulan terakhir, serta Personal Records (1K, 5K, 10K, Lari Terjauh).
- **Peta Pribadi & Fallback Offline:** Integrasi Google Maps SDK terisolasi di `feature/map/` dengan fallback pratinjau rute lokal otomatis saat offline atau tanpa API key.
- **Export GPX 1.1 & Backup ZIP Lokal:** Ekspor satu aktivitas ke `.gpx` (1 `<trkseg>` per segmen jeda) dan Backup/Restore `.zip` penuh lewat Storage Access Framework (SAF) dengan validasi integritas SQLite serta rollback otomatis.
- **Landing Page Unduh Statis:** Halaman unduh mobile-first di folder `landing/` (`HTML + CSS + minimal Vanilla JS`).

## Tech Stack

- **Android Native:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, MVVM + Repository, Manual DI (`AppContainer`)
- **Storage:** Room (KSP, `exportSchema = true`) + DataStore Preferences
- **Location & Maps:** Google Play Services Location & Maps SDK for Android (`maps-compose`)
- **Target:** Android 8.0+ (`minSdk 26`, `targetSdk 37`)

## Konfigurasi Lokal & Build

1. Salin atau buat `local.properties` di root proyek (file ini diabaikan oleh Git):
   ```properties
   sdk.dir=PATH_KE_ANDROID_SDK
   MAPS_API_KEY=API_KEY_GOOGLE_MAPS_OPSIONAL
   ```
   > `MAPS_API_KEY` bersifat opsional. Tanpa API key, aplikasi tetap berjalan penuh dengan pratinjau rute offline.
2. Build APK dan jalankan seluruh unit test:
   ```bash
   ./gradlew assembleDebug assembleRelease testDebugUnitTest
   ```
3. (Opsional) Untuk menandatangani build release dengan keystore pribadi, tambahkan di `local.properties`:
   ```properties
   RELEASE_STORE_FILE=path/ke/release.jks
   RELEASE_STORE_PASSWORD=...
   RELEASE_KEY_ALIAS=...
   RELEASE_KEY_PASSWORD=...
   ```

## Struktur Proyek

- `app/` — Source code aplikasi Android RUNTRACK (`core`, `data`, `domain`, `service`, `feature`, `export`) + 46 unit test.
- `landing/` — Halaman statis unduh APK (`index.html`, `styles.css`, `app.js`).
- `ATURAN.md` & `PROGRESS.md` — Spesifikasi arsitektur dan log progres pengembangan.
