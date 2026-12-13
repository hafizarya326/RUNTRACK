# PROGRESS.md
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
- [x] Release keystore pribadi (`runtrack-release.jks` + `keystore.properties` di `.gitignore`), `isDebuggable = false`, `usesCleartextTraffic = false`, `release/RUNTRACK-v1.0.0.apk` (`2.47 MB`), `release/RELEASE_INFO.md`, halaman unduhan Vercel jujur & tersinkron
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
- 2026-12-13 (Fase 7B Share Card — Langkah 1 s.d. 5 selesai): Sinkronisasi `ATURAN.md` (`ATURAN V.3.md`, Bagian 18) & `PROMPT_SHARE_CARD.md`; bundel font OFL Barlow di `res/font/`; implementasi `DurationFormatter`, `RouteProjector`, helper koma Indonesia di `PaceFormatter`, `ShareCardRenderer` (1080×1920 & 1080×1080 PNG `ARGB_8888`, transparan/hitam/foto galeri, tanpa watermark/EXIF/Maps/jaringan), `MediaStore` API 29+ & fallback SAF API 26–28, `FileProvider` share sheet + pembersihan cache, Photo Picker + downsample, `ShareCardScreen`/`ShareCardViewModel`, dan tombol **Bagikan Gambar** di `SummaryScreen` & `ActivityDetailScreen`. `.\gradlew.bat assembleRelease testDebugUnitTest` lulus (**57/57 unit test lulus**, 0 warning Kotlin, `apksigner verify` lulus dengan release key RSA-4096, 0 izin baru, 0 pelanggaran `ATURAN.md`, skema Room v1 tetap utuh). Artefak rilis: `release/RUNTRACK-v1.0.0.apk` & `landing/downloads/RUNTRACK-v1.0.0.apk` (`2.47 MB`, SHA-256 `c8152abd44e8dc8c06dba54157015a860f94eb94231291736b990b4085ea8a7e`). Status: menunggu uji fisik di HP nyata.
