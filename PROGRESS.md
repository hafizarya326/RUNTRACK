# PROGRESS.md
**Fase aktif:** 8 - Finalization
**Status fase:** menunggu uji user

## Checklist fase aktif
- [x] Migrasi akses Room ke `RunDatabaseProvider` (`databaseFlow` + `flatMapLatest` + `PRAGMA wal_checkpoint(TRUNCATE)`) agar UI otomatis memuat ulang setelah Restore ZIP tanpa restart
- [x] Implementasi `GpxExporter` (GPX 1.1 standar, 1 `<trkseg>` per `segmentIndex`, angka `Locale.US`, XML escaping, `<ele>` opsional, ISO-8601 UTC, simpan lewat SAF `CreateDocument`)
- [x] Implementasi `BackupManager` (ZIP lokal via SAF tanpa izin storage luas: `manifest.json` + `settings.json` tanpa API key + snapshot `runtrack.db` pasca WAL checkpoint; guard tolak backup/restore saat ada run aktif; validasi Zip Slip, integritas SQLite `PRAGMA integrity_check`, versi skema `<= 1`; salinan pengaman + rollback otomatis jika gagal)
- [x] Hubungkan UI Export GPX di `ActivityDetailScreen` dan picker per aktivitas di `SettingsScreen`, serta UI Buat Backup / Pulihkan Backup + dialog konfirmasi replace-all di `SettingsScreen`
- [x] Bersihkan `DetailRouteMapPlaceholder` beserta string placeholder fase lama yang tidak terpakai; rapikan `RunScreen.kt` (245 baris), `SettingsScreen.kt` (243 baris), dan `ActivityDetailScreen.kt` (226 baris) sehingga seluruh 10 layar ≤ 245 baris
- [x] Konfigurasi Release build (`isMinifyEnabled = true`, `isShrinkResources = true`, aturan R8/ProGuard di `app/proguard-rules.pro`, dukungan keystore release opsional via `local.properties` dengan fallback debug signing agar langsung bisa diinstal di HP)
- [x] Tambah unit test `GpxExporterTest` (4 test) dan `BackupManagerTest` (5 test)
- [x] Build `assembleDebug` (22,67 MB) + `assembleRelease` (2,02 MB, V2 signed & verified via `apksigner`, `lintVitalRelease` lulus) + **46/46 unit test lulus** + 0 warning Kotlin + audit `ATURAN.md` lulus (0 pelanggaran)
- [ ] Uji fisik lengkap oleh user di HP nyata (tracking layar mati ≥ 10 menit, mode pesawat full run, export GPX ke viewer eksternal, backup ZIP → clean install → restore ZIP, catat merek/model/versi Android di bagian **Perangkat uji fisik**)

## Fase selesai (disetujui user)
- **Fase 1 — Foundation** (disetujui user 2026-12-13)
- **Fase 2 — Dashboard UI** (disetujui user 2026-12-13)
- **Fase 3 — GPS Engine** (dilanjutkan user 2026-12-13; bukti uji fisik layar mati ≥ 10 menit akan dicatat bersama hasil uji Fase 8)
- **Fase 4 — Running Calculation** (dilanjutkan user 2026-12-13)
- **Fase 5 — Database** (disetujui user 2026-12-13)
- **Fase 6 — Google Maps** (disetujui user 2026-12-13)
- **Fase 7 — Analytics** (disetujui user 2026-12-13)

## Perangkat uji fisik
- (menunggu laporan hasil uji fisik lengkap dari user — merek, model, versi Android, hasil layar mati ≥ 10 menit, mode pesawat, GPX, dan Backup/Restore ZIP; agent belum mengklaim "tahan layar mati" sampai laporan fisik diterima)

## Keputusan yang sudah diambil
- Seluruh 8 celah spesifikasi final terkunci di `ATURAN.md` v1.1 Bagian 14.
- Toolchain lokal terisolasi di `D:\APP-RUNNING\.toolchain` (sisa ruang drive `C:` tetap terjaga di ~13,48 GB).
- Export GPX dan Backup/Restore ZIP memakai Storage Access Framework (`CreateDocument` / `OpenDocument`) sehingga APK tidak meminta izin storage luas (`READ/WRITE_EXTERNAL_STORAGE` = 0) dan tidak meminta `ACCESS_BACKGROUND_LOCATION` (= 0).
- `app-release.apk` menggunakan R8 full minification + resource shrinking (2,02 MB) dengan signing otomatis memakai keystore release dari `local.properties` jika tersedia, atau fallback debug keystore agar langsung siap diinstal ke HP user untuk pengujian fisik.

## Pertanyaan terbuka untuk user
- Silakan instal [app-release.apk](file:///d:/APP-RUNNING/app/build/outputs/apk/release/app-release.apk) (atau [app-debug.apk](file:///d:/APP-RUNNING/app/build/outputs/apk/debug/app-debug.apk)), jalankan uji fisik lengkap sesuai checklist, lalu laporkan **merek/model HP, versi Android, dan hasil tiap skenario** agar `PROGRESS.md` bisa difinalisasi!

## Temuan di luar tugas (belum diperbaiki)
- Tidak ada. (`DetailRouteMapPlaceholder` sudah dibersihkan dan seluruh 10 layar sudah ≤ 245 baris.)
- Catatan konfigurasi pribadi: `app-release.apk` saat ini ditandatangani dengan debug keystore bawaan karena properti `RELEASE_STORE_FILE` di `local.properties` belum diisi. Jika nanti ingin menandatangani permanen dengan keystore pribadi untuk update jangka panjang, cukup tambahkan `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, dan `RELEASE_KEY_PASSWORD` di `local.properties` (tidak masuk Git).

## Catatan sesi terakhir
- 2026-12-13: Fase 7 ditandai selesai (disetujui user). Fase 8 (Finalization) selesai dibangun: `RunDatabaseProvider` (WAL checkpoint + reactive reload), `GpxExporter` (GPX 1.1 per `<trkseg>` via SAF), `BackupManager` (Backup/Restore ZIP via SAF dengan validasi Zip Slip, `PRAGMA integrity_check`, cek versi skema, dialog konfirmasi, salinan pengaman & rollback otomatis), pembersihan `DetailRouteMapPlaceholder` & perapian layar (`RunScreen` 245 baris, `SettingsScreen` 243 baris, `ActivityDetailScreen` 226 baris), konfigurasi R8 release & ProGuard, serta 9 unit test baru (`GpxExporterTest`, `BackupManagerTest`). `.\gradlew.bat assembleDebug assembleRelease testDebugUnitTest` lulus (**46/46 unit test lulus**, 0 warning Kotlin, `apksigner verify` lulus, 0 pelanggaran `ATURAN.md`, `ACCESS_BACKGROUND_LOCATION` = 0, broad storage permission = 0). Output APK: `app\build\outputs\apk\release\app-release.apk` (2,02 MB) & `app\build\outputs\apk\debug\app-debug.apk` (22,67 MB). Status: menunggu hasil uji fisik lengkap dari user.
