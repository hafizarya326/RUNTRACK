# PROGRESS.md
## 18 Desember 2026 — RUNTRACK v1.4.0 (kode 6)
- Home menampilkan target mingguan opsional (Senin–Minggu). Target tersimpan di DataStore dan backup ZIP. Stats menampilkan kalender bulan berjalan dan badge 5 km dalam satu sesi serta total 100 km berdasarkan riwayat tersimpan.
- Gradle Wrapper 9.6.0 offline berhasil menjalankan `testDebugUnitTest assembleRelease`. Semua 83 tes lulus. APK lokal `release/RUNTRACK-v1.4.0.apk` lolos verifikasi v2/v3 dengan sertifikat yang sama seperti v1.3.0. Web unduhan (`landing/` + `version.json` + `RUNTRACK-v1.4.0.apk`, `2.54 MB`, SHA-256 `8a673daa2825df5239314021ad7498658b4e8b256daa75a24c9ea139a82666d7`) dipublikasikan ke GitHub + Vercel (`https://runtrack-v1.vercel.app/`). Belum diuji di HP.
- Temuan di luar fitur ini, `lintDebug` gagal dengan 27 LocalContextGetResourceValueCall, satu StringFormatInvalid pada settings_about_desc, dan 46 peringatan. Tidak ada temuan di baris baru.
- Uji HP dalam mode pesawat dengan mengatur target, membuka ulang aplikasi, menyimpan lari dan memeriksa progres, kalender serta badge.

**Fase aktif:** 7B - Share Card & 8 - Finalization (Rilis APK)
**Status fase:** menunggu uji fisik & pendaftaran Android Developer Console oleh user

## Checklist Fase 7B — Share Card (`ATURAN.md` Bagian 18)
- [x] Langkah 1 — Logika murni + unit test: `core/util/DurationFormatter.kt` (`17m 51d`, `1j 05m 12d`, `≥ 10 jam`), `core/util/RouteProjector.kt` (equirectangular berkoreksi `cos(lat)`, aspek rasio terjaga, tiap `segmentIndex` terpisah, Douglas-Peucker hanya untuk gambar, aman bounding box nol & rute puluhan ribu titik), format koma Indonesia di `PaceFormatter.kt` (`2,08 km`, `10,5 km/jam`), + unit test (`DurationFormatterTest`, `RouteProjectorTest`)
- [x] Langkah 2 — Renderer: `export/ShareCardRenderer.kt` (PNG `ARGB_8888` 1080×1920 & 1080×1080 tetap, latar Transparan/Hitam/Foto, teks Putih/Hitam/Aksen `#FF6B35` dari `Color.kt`, font bundel OFL `Barlow` di `res/font` tanpa unduh runtime, 100% offline tanpa Maps/jaringan/EXIF/watermark, render di `Dispatchers.Default`, tangkap `OutOfMemoryError`, recycle bitmap ekspor) + `ShareCardRendererTest`
- [x] Langkah 3 — Layar UI: `feature/share/ShareCardScreen.kt` (246 baris) + `ShareCardComponents.kt` + `ShareCardViewModel.kt`, preview memakai renderer yang sama di atas checkerboard saat transparan, toggle elemen (Rute nonaktif jika `< 2` titik, Kalori nonaktif jika `calories == null`), terhubung dari tombol **"Bagikan Gambar"** di `SummaryScreen` & `ActivityDetailScreen` (tab bawah tetap 5)
- [x] Langkah 4 — Simpan & Bagikan tanpa izin storage: `MediaStore` (`Pictures/RUNTRACK`) di Android 10+, fallback SAF (`CreateDocument`) di Android 8–9, `ACTION_SEND` + `FileProvider` (`res/xml/file_paths.xml`) dengan pembersihan file cache sementara, nama file `runtrack_<yyyyMMdd>_<runId>.png`
- [x] Langkah 5 — Foto latar galeri: Android Photo Picker (`PickVisualMedia`, tanpa izin storage) + downsample aman + koreksi rotasi EXIF
- [x] Build release bertanda tangan RSA-4096 (`assembleRelease` + `testDebugUnitTest` **57/57 unit test lulus**, 0 warning, `apksigner verify` lulus, 0 izin baru, 0 perubahan skema Room v1)
- [ ] Uji fisik di HP nyata (mode pesawat → simpan PNG transparan → buka galeri → tempel di foto/story → cek transparansi, run dengan pause tanpa garis palsu, run pendek/panjang)

## Checklist Fase 8 — Finalization & Distribusi APK (`ATURAN.md` Bagian 17)
- [x] Export GPX per `<trkseg>`, Backup & Restore ZIP via SAF dengan rollback aman, peta OpenStreetMap mode gelap gratis tanpa API key
- [x] Release keystore pribadi (`runtrack-release.jks` + `keystore.properties` di `.gitignore`), `isDebuggable = false`, `usesCleartextTraffic = false`, `release/RUNTRACK-v1.1.0.apk` (`2.47 MB`, `versionCode 2`, `versionName 1.1.0`), `release/RELEASE_INFO.md`, halaman unduhan Vercel jujur & tersinkron
- [ ] Backup keystore di 2 tempat, daftar `com.runtrack.app` di Android Developer Console, & laporkan hasil uji fisik lengkap + merek/model/versi Android

## Fase selesai (disetujui user)
- **Fase 1 — Foundation** (disetujui user 2026-12-13)
- **Fase 2 — Dashboard UI** (disetujui user 2026-12-13)
- **Fase 3 — GPS Engine** (dilanjutkan user 2026-12-13; bukti uji fisik layar mati ≥ 10 menit dicatat bersama hasil uji akhir)
- **Fase 4 — Running Calculation** (dilanjutkan user 2026-12-13)
- **Fase 5 — Database** (disetujui user 2026-12-13)
- **Fase 6 — Peta** (disetujui user 2026-12-13; dipindah ke OpenStreetMap atas keputusan user)
- **Fase 7 — Analytics** (disetujui user 2026-12-13)

## Perangkat uji fisik
- (menunggu laporan hasil uji fisik Share Card, pendaftaran APK release, layar mati ≥ 10 menit, mode pesawat, GPX, dan Backup/Restore ZIP dari user — agent belum mengklaim "tahan layar mati" maupun "bebas peringatan" sebelum laporan nyata diterima)

## Keputusan yang sudah diambil
- Seluruh 8 celah spesifikasi terkunci (`ATURAN.md` Bagian 14), distribusi APK (`Bagian 17`), dan Share Card tanpa watermark (`Bagian 18`).
- Font Share Card memakai **Barlow ExtraBold & SemiBold** (SIL OFL 1.1) yang dibundel di `app/src/main/res/font/`.
- Atas permintaan user, seluruh 5 langkah Fase 7B diselesaikan sekaligus dalam satu putaran agar hemat token mingguan.

## Pertanyaan terbuka untuk user
- Silakan pasang APK release terbaru (`2.47 MB`), uji fitur **Bagikan Gambar** (mode pesawat, PNG transparan di foto/story) sekaligus uji fisik Fase 8, lalu laporkan hasil beserta merek/model & versi Android HP Anda.

## Temuan di luar tugas (tidak diperbaiki)
- Tidak ada.

## Catatan sesi terakhir
- 2026-12-15 (Rilis v1.1.1 — Opsi A Cek Pembaruan Ringan): Atas persetujuan user, ditambahkan `core/util/AppUpdateChecker.kt` (read-only HTTPS ke `landing/version.json` di GitHub, tanpa backend/library/izin baru, validasi HTTPS-only, senyap saat offline), banner pembaruan otomatis di `HomeScreen` (muncul hanya jika `latestVersionCode > VERSION_CODE`), tombol **Cek Pembaruan** di `SettingsScreen`, + 3 unit test baru (`AppUpdateCheckerTest`). Versi naik ke **`v1.1.1` (`versionCode = 3`)**. `.\gradlew.bat assembleRelease testDebugUnitTest` lulus (**60/60 unit test lulus**, 0 warning, `apksigner verify` RSA-4096 v2/v3 lulus, 0 izin berisiko). Artefak: `release/RUNTRACK-v1.1.1.apk` & `landing/downloads/RUNTRACK-v1.1.1.apk` (`2.49 MB`, SHA-256 `e4c8f6878bd12fcf87ba5830dc31650f0ccc7163fe14586fdd333a04d4ab9eb5`), di-push ke GitHub + tag `v1.1.1`. Status: menunggu uji fisik & pendaftaran Android Developer Console oleh user.
- 2026-12-16 (Rilis v1.2.0 — Audio Cue 1 km Offline TTS + Auto-Pause): Atas pilihan user, ditambahkan fitur **Audio Cue tiap 1 km** (`core/util/KilometerCueFormatter.kt` + `service/AudioCueAnnouncer.kt` memakai Android `TextToSpeech` offline id-ID dengan `AudioManager` transient ducking + `<queries>` `TTS_SERVICE` di `AndroidManifest.xml`) dan **Auto-Pause saat berhenti** (`domain/usecase/AutoPauseDetector.kt` dengan histeresis berhenti ≥ 5 detik & resume 2 sampel bergerak / perpindahan ≥ 12 m, mempertahankan `locationJob` + `WakeLock` saat auto-paused, otomatis lanjut di `segmentIndex + 1`, dan selalu bisa di-override jeda/lanjut manual). Pengaturan `audioCueEnabled` (default aktif) & `autoPauseEnabled` (default nonaktif) disimpan di `SettingsDataStore` + `BackupManager` (backward-compatible dengan backup v1.0/v1.1) — **0 perubahan skema DB Room v1**, **0 izin baru**, **0 library baru**. UI ditambah kartu *Asisten Lari Offline* di `SettingsScreen` (`248` baris), status `JEDA OTOMATIS` + chip fitur aktif di `RunScreen` (`247` baris), dan judul notifikasi `RUNTRACK · Jeda Otomatis`. Versi naik ke **`v1.2.0` (`versionCode = 4`)**. `.\gradlew.bat assembleRelease testDebugUnitTest` lulus (**72/72 unit test lulus**, 0 warning Kotlin, `apksigner verify` RSA-4096 v2/v3 lulus, `RISKY_PERMS=0`, `app/schemas/` tidak berubah). Artefak: `release/RUNTRACK-v1.2.0.apk` & `landing/downloads/RUNTRACK-v1.2.0.apk` (`2.49 MB`, `2.613.321` byte, SHA-256 `7af94d1e975f3ba5f5a639b1dc1b6c2b79b1d5fcb522105aace95b76f4865fbe`), `landing/version.json` & `landing/index.html` diperbarui, di-push ke GitHub + tag `v1.2.0`. Status: menunggu uji fisik di HP Android nyata oleh user.
- 2026-12-16 (Rilis v1.3.0 — Target Lari & Pacer Suara + Countdown 3-2-1 + Run Lock): Atas pilihan user, ditambahkan fitur **Target Lari opsional** (`domain/model/RunTarget.kt` + `domain/usecase/RunTargetEvaluator.kt`: target jarak, target waktu, dan target pacer dengan progress bar realtime, umpan balik TTS lebih cepat/lambat tiap 1 km, dan pengumuman otomatis saat target jarak/waktu tercapai tanpa bentrok ucapan 1 km), **Countdown 3-2-1 bersuara** (disimpan di `SettingsDataStore` & `BackupManager` backward-compatible, default aktif, dapat dibatalkan tanpa membuat baris DB), serta **Run Lock** (`feature/tracking/RunAssistComponents.kt`: kunci kontrol selama lari dengan *hold-to-unlock* 1,2 detik agar anti salah pencet) — **0 perubahan skema DB Room v1**, **0 izin baru**, **0 library baru**. Versi naik ke **`v1.3.0` (`versionCode = 5`)**, `downloadPageUrl` di `landing/version.json` permanen ke `https://runtrack-v1.vercel.app/`. `.\gradlew.bat assembleRelease testDebugUnitTest` lulus (**80/80 unit test lulus**, 0 warning Kotlin, `apksigner verify` RSA-4096 v2/v3 lulus, `RISKY_PERMS=0`, `SettingsScreen.kt` = 249 baris, `RunScreen.kt` = 249 baris, `app/schemas/` tidak berubah). Artefak: `release/RUNTRACK-v1.3.0.apk` & `landing/downloads/RUNTRACK-v1.3.0.apk` (`2.52 MB`, `2.641.682` byte, SHA-256 `d39041b088f7975fe8a32f2db18211efa733aa4b21368e2c7e599b6e84b82ae3`), di-push ke GitHub + tag `v1.3.0`. Status: menunggu uji fisik di HP Android nyata oleh user.
