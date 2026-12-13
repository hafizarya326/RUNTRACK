# PROGRESS.md
**Fase aktif:** 8 - Finalization (Persiapan Rilis & Distribusi APK — ATURAN.md Bagian 17 & DISTRIBUSI_APK.md)
**Status fase:** menunggu pendaftaran Android Developer Console & uji install APK release oleh user

## Checklist fase aktif
- [x] Migrasi akses Room ke `RunDatabaseProvider` (`databaseFlow` + `flatMapLatest` + `PRAGMA wal_checkpoint(TRUNCATE)`) agar UI otomatis memuat ulang setelah Restore ZIP tanpa restart
- [x] Implementasi `GpxExporter` (GPX 1.1 standar, 1 `<trkseg>` per `segmentIndex`, angka `Locale.US`, XML escaping, `<ele>` opsional, ISO-8601 UTC, simpan lewat SAF `CreateDocument`)
- [x] Implementasi `BackupManager` (ZIP lokal via SAF tanpa izin storage luas: `manifest.json` + `settings.json` tanpa API key + snapshot `runtrack.db` pasca WAL checkpoint; guard tolak backup/restore saat ada run aktif; validasi Zip Slip, integritas SQLite `PRAGMA integrity_check`, versi skema `<= 1`; salinan pengaman + rollback otomatis jika gagal)
- [x] Hubungkan UI Export GPX di `ActivityDetailScreen` dan picker per aktivitas di `SettingsScreen`, serta UI Buat Backup / Pulihkan Backup + dialog konfirmasi replace-all di `SettingsScreen`
- [x] Bersihkan `DetailRouteMapPlaceholder` beserta string placeholder fase lama; rapikan seluruh 10 layar ≤ 245 baris
- [x] Pindah engine peta terisolasi di `feature/map/` ke OpenStreetMap (`osmdroid-android 6.1.20`) mode gelap gratis tanpa API key atas keputusan user
- [x] **Persiapan Rilis & Distribusi APK (`DISTRIBUSI_APK.md` Bagian 3 & 5):**
  - [x] Verifikasi konsistensi `applicationId = com.runtrack.app` di seluruh proyek
  - [x] Buat release keystore pribadi (`runtrack-release.jks`, RSA 4096-bit, validitas 10.000 hari) + `keystore.properties` (terverifikasi aman di `.gitignore`, tidak pernah masuk Git)
  - [x] Konfigurasi `signingConfigs.release` membaca `keystore.properties` tanpa fallback debug key; `buildType release` dengan `isDebuggable = false`, `isMinifyEnabled = true`, `isShrinkResources = true`, aturan R8/ProGuard
  - [x] Audit & pengerasan `AndroidManifest.xml`: `android:usesCleartextTraffic="false"`, `allowBackup="false"`, izin minimal sesuai `ATURAN.md` 8.1 (0 `ACCESS_BACKGROUND_LOCATION`, 0 `REQUEST_INSTALL_PACKAGES`, 0 `QUERY_ALL_PACKAGES`, 0 `SYSTEM_ALERT_WINDOW`, 0 `EXTERNAL_STORAGE`)
  - [x] Build release (`assembleRelease` + `testDebugUnitTest` 46/46 lulus, 0 warning), salin ke `release/RUNTRACK-v1.0.0.apk` (`2.32 MB`), verifikasi `apksigner verify --verbose --print-certs` (v2/v3 verified, RSA 4096 release key), tulis `release/RELEASE_INFO.md`
  - [x] Perbarui halaman unduhan `landing/index.html` dengan penjelasan jujur tentang peringatan Android Developer Verification & Play Protect, SHA-256 APK, SHA-256 sertifikat rilis, dan tautan kode sumber GitHub (tanpa klaim palsu)
- [ ] **Tugas manual user:** Backup `runtrack-release.jks` + password (`keystore.properties`) di 2 tempat berbeda
- [ ] **Tugas manual user:** Daftar paket `com.runtrack.app` + unggah `release/RUNTRACK-v1.0.0.apk` di **Android Developer Console** (Jalur A: Limited Distribution, gratis) & otorisasi HP
- [ ] **Uji fisik lengkap di HP nyata oleh user:** Hapus APK lama (debug key), install ulang APK release terdaftar, laporkan status peringatan developer/Play Protect, uji layar mati ≥ 10 menit, mode pesawat, GPX, Backup/Restore ZIP, serta merek/model/versi Android

## Fase selesai (disetujui user)
- **Fase 1 — Foundation** (disetujui user 2026-12-13)
- **Fase 2 — Dashboard UI** (disetujui user 2026-12-13)
- **Fase 3 — GPS Engine** (dilanjutkan user 2026-12-13; bukti uji fisik layar mati ≥ 10 menit dicatat bersama hasil uji Fase 8)
- **Fase 4 — Running Calculation** (dilanjutkan user 2026-12-13)
- **Fase 5 — Database** (disetujui user 2026-12-13)
- **Fase 6 — Google Maps** (disetujui user 2026-12-13; kemudian dipindah ke OpenStreetMap atas keputusan user 2026-12-13)
- **Fase 7 — Analytics** (disetujui user 2026-12-13)

## Perangkat uji fisik
- (menunggu laporan hasil uji install APK release + uji fisik dari user — merek, model, versi Android, apakah peringatan "tidak dapat memverifikasi developer" sudah hilang pasca pendaftaran Android Developer Console, serta hasil layar mati ≥ 10 menit, mode pesawat, GPX, dan Backup/Restore ZIP; agent belum mengklaim "bebas peringatan" maupun "tahan layar mati" sebelum laporan nyata diterima)

## Keputusan yang sudah diambil
- Seluruh 8 celah spesifikasi final terkunci di `ATURAN.md` v1.1 Bagian 14, dan aturan distribusi rilis terkunci di `ATURAN.md` Bagian 17 & `DISTRIBUSI_APK.md`.
- **Keputusan User (2026-12-13, sesuai `ATURAN.md` Bagian 14.1):** Engine peta terisolasi di `feature/map/` menggunakan **OpenStreetMap (`org.osmdroid:osmdroid-android:6.1.20`)** mode gelap gratis tanpa API key & tanpa izin storage.
- **Distribusi APK (`DISTRIBUSI_APK.md`):** Menggunakan Jalur A (**Limited Distribution** gratis di Android Developer Console) dengan APK release bertanda tangan release keystore pribadi (`runtrack-release.jks`, RSA 4096-bit). Fallback debug key pada release dihapus mutlak.
- Toolchain lokal terisolasi di `D:\APP-RUNNING\.toolchain` (ruang drive `C:` tetap terjaga).

## Pertanyaan terbuka untuk user
- Setelah Anda mem-backup keystore di 2 tempat, mendaftarkan `com.runtrack.app` + mengunggah [RUNTRACK-v1.0.0.apk](file:///d:/APP-RUNNING/release/RUNTRACK-v1.0.0.apk) di Android Developer Console, lalu menghapus APK lama dan menginstal APK release ini di HP: apakah peringatan *"tidak dapat memverifikasi developer"* sudah hilang, dan apa merek/model HP serta versi Android yang dipakai?

## Temuan di luar tugas (belum diperbaiki)
- Tidak ada. (Peringatan Manifest Merger terkait `WRITE_EXTERNAL_STORAGE` yang sebelumnya muncul juga sudah bersih menjadi 0 warning.)

## Catatan sesi terakhir
- 2026-12-13 (Rilis & Distribusi APK — `ATURAN.md` Bagian 17 & `DISTRIBUSI_APK.md`): Sinkronisasi `ATURAN.md` (Bagian 17) dan `DISTRIBUSI_APK.md`; verifikasi konsistensi `applicationId = com.runtrack.app`; pembuatan release keystore pribadi (`runtrack-release.jks`, RSA 4096-bit) & `keystore.properties` (di `.gitignore`, 0 bocor ke Git); pembaruan `app/build.gradle.kts` (`signingConfigs.release` dari `keystore.properties`, hapus fallback debug key, `isDebuggable = false`, R8 minify + shrinkResources); pengerasan `AndroidManifest.xml` (`usesCleartextTraffic="false"`, 0 izin berisiko, 0 warning merger); `.\gradlew.bat assembleRelease testDebugUnitTest` lulus (**46/46 unit test lulus**); `apksigner verify --verbose --print-certs` lulus (v2/v3, release cert SHA-256 `1E:95:11:7B:...`, SHA-1 `C9:FC:A4:87:...`); artefak disimpan di `release/RUNTRACK-v1.0.0.apk` (`2.32 MB`, SHA-256 `0dce59ccbd452f52c958ff9d5b7c2932020d9ea85c24a23a49f85cfb7c0406b1`) dan `release/RELEASE_INFO.md`; halaman unduhan `landing/index.html` & `landing/downloads/RUNTRACK-v1.0.0.apk` diperbarui dengan penjelasan jujur peringatan Android, SHA-256 APK & sertifikat, serta tautan GitHub. Status: menunggu pendaftaran manual user di Android Developer Console & uji install di HP nyata.
