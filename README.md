# RUNTRACK (v1.4.2)

Patch v1.4.2 memperbaiki Auto-Resume, pace setelah jeda, penyimpanan profil, pemulihan sesi dan pemeriksaan update. Rekor pribadi memakai bagian tercepat pada rute yang terekam.

Patch v1.4.1 memperbaiki penyimpanan progres dan titik GPS, kontrol saat sesi baru dimulai, percobaan ulang saat gagal menyimpan, serta verifikasi backup dan pemulihan ZIP.

Aplikasi pelacak lari Android **offline-first** dan **privacy-first**. Seluruh data lari, koordinat GPS, dan pengaturan tersimpan lokal di perangkat — tanpa akun, tanpa iklan, tanpa langganan, dan tanpa server.

## Fitur Utama

- **Pelacakan GPS Tahan Layar Mati:** Foreground Service (`location`) dengan `FusedLocationProviderClient`, filter akurasi (`<= 25 m`), batas kecepatan (`<= 10 m/s`), anti-jitter, dan pemisahan segmen saat jeda (`segmentIndex`).
- **Target Mingguan, Kalender Aktivitas & Badge Pencapaian (Baru di v1.4.0):** Atur target jarak mingguan opsional di Home (reset tiap Senin, tersimpan di DataStore & backup ZIP), pantau kalender heatmap bulanan di Stats, serta raih badge **5K pertama** dan **Total 100 km** dari riwayat lari lokal.
- **Target Lari & Pacer Suara + Countdown 3-2-1 & Run Lock:** Pilih target jarak, waktu, atau pace sebelum start dengan *progress bar* realtime dan umpan balik pacer TTS tiap 1 km, hitung mundur 3-2-1 bersuara, serta kunci layar (*Run Lock*, tahan 1,2 detik untuk membuka) agar aman dari salah pencet saat lari.
- **Audio Cue Tiap 1 km & Auto-Pause:** Pengumuman suara 100% offline (`TextToSpeech` Bahasa Indonesia dengan *audio ducking* musik) setiap kelipatan 1 km meski layar mati, serta *Auto-Pause* otomatis saat berhenti ≥ 5 detik dan *Auto-Resume* ke segmen GPS baru tanpa lonjakan jarak.
- **Penyimpanan Lokal Aman:** Room SQLite (skema v1 terkunci, WAL mode) dengan penulisan titik GPS bertahap dan pemulihan sesi otomatis (*Session Recovery*) bila aplikasi tertutup paksa.
- **Analitik & Grafik Pace:** Grafik pace dan split per kilometer (Jetpack Compose Canvas murni), tren jarak mingguan & 6 bulan terakhir, serta Personal Records (1K, 5K, 10K, Lari Terjauh).
- **Share Card PNG Transparan Tanpa Watermark:** Simpan & bagikan kartu statistik lari (jarak, pace, waktu, outline rute per segmen) dalam PNG transparan `1080×1920` atau `1080×1080` (atau latar hitam / foto galeri via Photo Picker) tanpa watermark, logo, maupun EXIF.
- **Cek Pembaruan Ringan:** Banner notifikasi update otomatis di Home dan tombol **Cek Pembaruan** di Pengaturan via `landing/version.json` (HTTPS read-only, senyap saat offline, tanpa backend dan tanpa izin install).
- **Peta Pribadi & Fallback Offline:** Peta **OpenStreetMap (`osmdroid`)** mode gelap gratis tanpa API key yang terisolasi di `feature/map/` dengan cache privat aplikasi dan fallback pratinjau rute lokal otomatis saat offline.
- **Export GPX 1.1 & Backup ZIP Lokal:** Ekspor satu aktivitas ke `.gpx` (1 `<trkseg>` per segmen jeda) dan Backup/Restore `.zip` penuh lewat Storage Access Framework (SAF) dengan validasi integritas SQLite serta rollback otomatis.
- **Landing Page Unduh Statis:** Halaman unduh mobile-first di https://runtrack-v1.vercel.app/ (folder `landing/`, `HTML + CSS + minimal Vanilla JS`, deploy Vercel lewat `vercel.json`).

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

- `app/` — Source code aplikasi Android RUNTRACK (`core`, `data`, `domain`, `service`, `feature`, `export`) + 96 unit test.
- `landing/` — Halaman statis unduh APK (`index.html`, `styles.css`, `app.js`).
- `ATURAN.md`, `DISTRIBUSI_APK.md`, `PROMPT_SHARE_CARD.md`, & `PROGRESS.md` — Spesifikasi arsitektur dan log progres pengembangan.

## Pembuat

Dibuat oleh **Hafiz Pratama**:

<a href="https://github.com/hafizarya326">
  <img src="https://img.shields.io/badge/GitHub-hafizarya326-0B0C0E?style=for-the-badge&logo=github&logoColor=F4F4F5&labelColor=24272E" alt="GitHub" />
</a>
<a href="https://instagram.com/hafizpratama326">
  <img src="https://img.shields.io/badge/Instagram-hafizpratama326-0B0C0E?style=for-the-badge&logo=instagram&logoColor=FC4C02&labelColor=24272E" alt="Instagram" />
</a>
<a href="mailto:hafizpratama326@gmail.com">
  <img src="https://img.shields.io/badge/Email-Get_in_touch-0B0C0E?style=for-the-badge&logo=gmail&logoColor=38C98A&labelColor=24272E" alt="Email" />
</a>
