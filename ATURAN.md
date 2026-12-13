# ATURAN.md — RUNTRACK (Konstitusi Proyek) · v1.1

> **v1.1:** 8 celah spesifikasi sudah **diputuskan user dan dikunci** (Bagian 14). Skema database v1 sudah mencakup `name`, `notes`, `segmentIndex`, dan `calories` nullable.

> File ini adalah **hukum tertinggi** proyek. Kalau ada instruksi lain (termasuk dari user di tengah sesi) yang bertentangan dengan file ini, **berhenti dan konfirmasi dulu**, jangan langsung menuruti.
> Wajib dibaca ulang di **awal setiap sesi**. Jangan mengandalkan ingatan.

---

## 0. Tingkat Kepastian

| Label | Arti |
|---|---|
| 🔒 **TERKUNCI** | Keputusan final. Dilarang diubah tanpa persetujuan eksplisit user. |
| 🟡 **DEFAULT** | Pilihan awal yang masuk akal. Boleh diubah jika ada alasan teknis kuat, **setelah izin user**. |
| ❓ **BELUM DIPUTUSKAN** | Jangan memutuskan sendiri. Tanya user (lihat Bagian 14). |

---

## 1. Identitas & Tujuan 🔒

- **Nama:** RUNTRACK — Personal Running Tracker.
- **Inspirasi:** pengalaman pakai Strava, tapi **untuk pemakaian pribadi**, tanpa langganan, tanpa akun.
- **Target perangkat:** HP Android milik user, dipasang sebagai **APK**.
- **Syarat inti (paling penting):** aplikasi **berjalan sepenuhnya di HP**. Tidak butuh komputer menyala, tidak butuh VPS, tidak butuh server, tidak butuh login. Semua data tersimpan lokal di HP.

---

## 2. Tech Stack

| Aspek | Keputusan | Status |
|---|---|---|
| Platform | Android Native | 🔒 |
| Bahasa | Kotlin | 🔒 |
| UI | Jetpack Compose (Material 3) | 🔒 |
| Arsitektur | MVVM + Repository, feature-based, layer `data` / `domain` / `presentation(feature)` | 🔒 |
| Database | Room (SQLite lokal) | 🔒 |
| Penyimpanan | Offline-first | 🔒 |
| GPS | FusedLocationProviderClient + Foreground Service tipe `location` | 🔒 |
| Peta | Google Maps (Maps SDK for Android + `maps-compose`) | 🔒 *(lihat Bagian 14, poin 1)* |
| Desain | Dark Premium | 🔒 |
| Output | APK Android | 🔒 |
| Async | Kotlin Coroutines + Flow (`StateFlow`) | 🟡 |
| Dependency Injection | **Manual** lewat `AppContainer` di `RunTrackApplication` (tanpa Hilt/Dagger/Koin) | 🟡 |
| Penyimpanan pengaturan (nama, berat badan, interval GPS) | **DataStore Preferences** (disetujui user; bukan tabel Room) | 🟡 |
| Annotation processor | **KSP** untuk Room (bukan kapt) | 🟡 |
| Build | Gradle Kotlin DSL + **Version Catalog** (`gradle/libs.versions.toml`) | 🟡 |
| minSdk | 26 | 🟡 |
| targetSdk / compileSdk | Versi stabil terbaru yang didukung Android Studio user | 🟡 |
| Versi library | **Stabil saja.** Dilarang alpha/beta/RC. Cek versi stabil terbaru, jangan menebak dari ingatan. | 🟡 |

### 2.1 Dilarang Keras (tidak ada di spesifikasi)

- Backend, server, VPS, Firebase, Supabase, REST API, GraphQL, Retrofit untuk data aplikasi.
- Login, akun, cloud sync, analytics pihak ketiga, iklan, crash reporting online.
- Flutter, React Native, Compose Multiplatform, WebView, Capacitor, atau framework lintas platform.
- Hilt/Dagger/Koin, library besar tambahan, atau library baru apa pun **tanpa izin**.
- Fitur sosial (follow, feed, kudos, leaderboard), segmen, coach AI, integrasi wearable.
- Mengganti stack, bahasa, atau arsitektur "karena lebih modern".

---

## 3. Prinsip Inti

1. **Lokal dulu, selalu.** Fitur inti (tracking, hitung statistik, simpan, riwayat, export GPX) **tidak boleh** bergantung pada internet.
2. **Data pengguna tidak boleh hilang.** Titik GPS disimpan bertahap ke Room selama lari, bukan hanya di memori.
3. **Service adalah sumber kebenaran tracking**, bukan Compose/ViewModel. UI hanya *mengamati* state dari service.
4. **Sederhana > pintar.** Pilih solusi paling sederhana yang memenuhi spesifikasi.
5. **Bertahap.** Satu fase per waktu. Tiap fase harus berjalan dan teruji sebelum lanjut.

---

## 4. Aturan Anti-Melenceng (Scope Control)

1. **Hanya kerjakan fase yang sedang aktif** (lihat `PROGRESS.md`). Dilarang mengerjakan fitur fase berikutnya "sekalian".
2. **Dilarang menambah fitur, layar, tombol, atau opsi** yang tidak tertulis di spesifikasi, meski kelihatannya bagus.
3. **Dilarang refactor di luar tugas.** Jika menemukan masalah di kode lain, catat di `PROGRESS.md` bagian *Temuan*, jangan langsung diperbaiki.
4. **Dilarang mengganti nama file/folder/package** dari struktur di Bagian 6.
5. **Dilarang mengubah skema database** tanpa izin (Bagian 7).
6. **Dilarang mengarang** API, nama library, atau versi. Jika tidak yakin, katakan tidak yakin dan cek dokumentasi resmi atau tanya user.
7. **Dilarang meninggalkan stub/TODO diam-diam** di jalur kritis. Jika ada yang sengaja ditunda, tulis eksplisit di laporan akhir sesi.
8. **Dilarang menyatakan "sudah selesai/berfungsi"** tanpa bukti (build berhasil, test lulus, atau instruksi uji manual yang jelas). Bedakan "sudah dibuild" dengan "sudah diuji di HP".
9. Jika instruksi user ambigu atau bertentangan dengan dokumen ini: **tanya dulu, jangan menebak.**
10. Maksimal **1 pertanyaan klarifikasi per respons** bila memungkinkan. Jika sebagian bisa dikerjakan tanpa jawaban, kerjakan bagian itu dulu.

---

## 5. Fase Pengerjaan & Definition of Done

Urutan **tidak boleh dilompati**. Fase baru dimulai hanya setelah user menyatakan fase sebelumnya "OK".

| Fase | Isi | Selesai jika |
|---|---|---|
| **1. Foundation** | Proyek Gradle, Compose, tema dark, navigasi 5 menu, kerangka layar kosong | App terbuka di HP/emulator, tema dark benar, 5 tab bisa dipindah |
| **2. Dashboard UI** | Home (+ tautan "Lihat semua" ke History), kartu statistik, History, Activity Detail, Edit Activity, Profile & Settings (UI) dengan data dummy | Semua layar sesuai desain, tab tetap 5, tanpa crash, belum ada GPS |
| **3. GPS Engine** | Permission, LocationClient, TrackingService, notifikasi, state running/paused/finished | Lokasi tercatat saat layar mati ≥ 10 menit, diuji di **HP fisik** (lihat Bagian 5.2); tracking jalan dalam mode pesawat/tanpa internet |
| **4. Running Calculation** | Distance, pace, speed, durasi, filter noise GPS | Jarak tidak melonjak saat diam; pace/speed realtime stabil; unit test lulus |
| **5. Database** | Room (skema v1 final), simpan aktivitas & track points, pemulihan sesi, edit nama/catatan, hapus aktivitas | Tutup paksa app saat lari lalu buka lagi → sesi bisa dipulihkan; edit & hapus berfungsi; tidak ada data hilang |
| **6. Google Maps** | Peta realtime, polyline rute (per segmen), rute riwayat, layar **Explore** | Rute tergambar live, di riwayat, dan di Explore; app tidak crash & tracking tidak terganggu jika peta/API key/internet bermasalah |
| **7. Analytics** | Grafik pace, personal record, statistik mingguan/bulanan | Angka cocok dengan data di database |
| **7B. Share Card** | Gambar statistik (jarak, pace, waktu, rute) transparan tanpa watermark, simpan ke galeri & bagikan (Bagian 18) | PNG transparan tersimpan & terbuka benar di aplikasi lain, tanpa internet, diuji di HP fisik |
| **8. Finalization** | Export GPX, **Backup & Restore ZIP**, uji luar ruangan di beberapa HP vendor, build APK release bertanda tangan + persiapan registrasi (Bagian 17) | GPX valid terbuka di aplikasi lain; backup lalu restore di HP/instalasi bersih mengembalikan seluruh riwayat; APK terpasang & jalan |

### 5.1 Kriteria Aplikasi Dianggap Selesai 🔒

- [ ] Bisa dipasang sebagai APK.
- [ ] GPS mengambil lokasi dengan akurat.
- [ ] Tracking tetap berjalan saat layar mati.
- [ ] Distance tidak melonjak akibat GPS noise.
- [ ] Pace & speed diperbarui realtime.
- [ ] Pause & Resume berfungsi.
- [ ] Aktivitas tidak hilang ketika aplikasi terganggu.
- [ ] Rute bisa ditampilkan kembali di Google Maps.
- [ ] Riwayat & statistik tersimpan offline.
- [ ] Bisa export aktivitas ke GPX.
- [ ] Tidak butuh akun atau langganan.
- [ ] Tanpa internet: start lari, hitung jarak, simpan aktivitas, dan lihat statistik tetap berfungsi (peta online boleh tidak tersedia).
- [ ] Backup ZIP bisa dipulihkan di instalasi bersih.

### 5.2 Tiga Pilar Non-Negotiable 🔒

**1. Data harus aman.**
- Dilarang menghapus/mereset database otomatis karena perubahan versi. Tidak boleh ada `fallbackToDestructiveMigration()`.
- Setiap perubahan skema setelah v1 wajib punya `Migration` + test migrasi.
- Titik GPS ditulis bertahap ke Room selama lari (Bagian 7 & 8).

**2. Tracking harus tahan layar mati, dibuktikan di HP sungguhan.**
- Emulator **tidak cukup** sebagai bukti.
- Sebelum Phase 3 dan Phase 8 dinyatakan selesai, uji skenario ini di HP fisik: layar mati ≥ 10 menit sambil bergerak, kunci layar, buka aplikasi lain, notifikasi aktif.
- Prioritas uji pada merek agresif hemat baterai: **Xiaomi (MIUI/HyperOS), Oppo, Vivo, Realme**. Catat merek/model/versi Android yang sudah diuji di `PROGRESS.md`. Agent tidak boleh mengklaim "tahan layar mati" untuk merek yang belum diuji.

**3. Offline harus benar-benar berfungsi.**
- Tanpa internet user tetap bisa: mulai lari, hitung jarak/pace/speed, pause/resume, selesai, simpan, lihat riwayat & statistik, edit/hapus, export GPX, backup ZIP.
- Yang boleh tidak tersedia tanpa internet: **tile peta Google Maps saja** (tampilkan state "peta tidak tersedia", jangan crash).
- Uji wajib: mode pesawat (GPS tetap aktif) → lari penuh → simpan → statistik muncul.

---

## 6. Struktur Folder 🔒

Package utama: `com.runtrack.app`. **Ikuti struktur ini persis.** Boleh menambah file *di dalam* folder yang ada bila perlu; tidak boleh membuat layer/folder baru tanpa izin.

```
app/src/main/java/com/runtrack/app/
├── MainActivity.kt
├── RunTrackApplication.kt          // juga memegang AppContainer
├── core/
│   ├── navigation/  (AppNavigation.kt, Screen.kt)
│   ├── theme/       (Color.kt, Theme.kt, Typography.kt)
│   ├── location/    (LocationClient.kt, LocationUtils.kt)
│   └── util/        (PaceFormatter.kt, DurationFormatter.kt, DistanceCalculator.kt, RouteProjector.kt)
├── data/
│   ├── local/       (RunDatabase.kt, RunDao.kt, RunConverters.kt, SettingsDataStore.kt)
│   ├── model/       (RunEntity.kt, TrackPointEntity.kt)
│   └── repository/  (RunRepositoryImpl.kt)
├── domain/
│   ├── model/       (RunSession.kt, RunStatistics.kt)
│   ├── repository/  (RunRepository.kt)
│   └── usecase/     (CalculateDistance.kt, CalculatePace.kt, CalculateSpeed.kt, SaveRun.kt)
├── service/         (TrackingService.kt, TrackingNotification.kt, TrackingState.kt)
├── feature/
│   ├── home/        (HomeScreen.kt, HomeViewModel.kt)
│   ├── tracking/    (RunScreen.kt, RunViewModel.kt, RunComponents.kt)
│   ├── summary/     (SummaryScreen.kt, SummaryViewModel.kt)
│   ├── history/     (HistoryScreen.kt, HistoryViewModel.kt, ActivityDetailScreen.kt, EditActivityScreen.kt)
│   ├── statistics/  (StatisticsScreen.kt, StatisticsViewModel.kt)
│   ├── map/         (RunMapScreen.kt)
│   ├── profile/     (ProfileScreen.kt, SettingsScreen.kt)
│   └── share/       (ShareCardScreen.kt, ShareCardViewModel.kt)
└── export/          (GpxExporter.kt, BackupManager.kt, ShareCardRenderer.kt)
```

### 6.1 Aturan Dependensi Antar Layer

- `feature` → boleh pakai `domain`, `core`. **Tidak boleh** akses `data` langsung (lewat `domain/repository` interface).
- `domain` → **murni Kotlin**, tidak boleh import `android.*` kecuali tipe data sederhana yang benar-benar perlu. Tidak boleh tahu Room/Compose.
- `data` → implementasi `domain/repository`. Tidak boleh import dari `feature`.
- `service` → boleh pakai `core/location`, `domain`, dan repository. Tidak boleh import Composable.
- `core` → tidak boleh bergantung pada `feature`, `data`, atau `service`.
- Satu file satu tanggung jawab. Composable layar > ~250 baris → pecah ke `*Components.kt`.

### 6.2 Tanggung Jawab

| Folder | Tanggung jawab |
|---|---|
| `core` | Komponen inti, tema, navigasi, util umum |
| `data` | Database & penyimpanan |
| `domain` | Logika bisnis & perhitungan |
| `service` | GPS berjalan di background |
| `feature` | Tampilan tiap halaman |
| `export` | Export aktivitas ke GPX |

---

## 7. Database 🔒

Room, lokal, tanpa database online. **Versi skema awal = 1** dan langsung memuat semua kolom di bawah. Karena belum ada kode/rilis, **tidak ada migrasi sekarang**; migrasi wajib untuk setiap perubahan setelah v1 terpasang di HP user.

**Tabel `runs`**

| Kolom | Tipe | Catatan |
|---|---|---|
| id | Long | PK, autoGenerate |
| startTime | Long | epoch ms |
| endTime | Long | epoch ms; `0` selama status `RUNNING`/`PAUSED` |
| distanceMeters | Double | |
| durationSeconds | Long | durasi **aktif**, tanpa waktu pause |
| averagePace | Double | detik per km |
| averageSpeed | Double | km/jam |
| calories | **Int?** | **nullable**; `null` = berat badan belum diisi saat run selesai → tampil `--` |
| status | String | `RUNNING`, `PAUSED`, `FINISHED` (enum + converter) |
| name | String | **NOT NULL**; nama aktivitas, bisa diedit |
| notes | String? | catatan pribadi, nullable, bisa diedit |

**Tabel `track_points`**

| Kolom | Tipe | Catatan |
|---|---|---|
| id | Long | PK, autoGenerate |
| runId | Long | FK → runs.id, **ON DELETE CASCADE**, indexed |
| latitude | Double | |
| longitude | Double | |
| altitude | Double | |
| timestamp | Long | epoch ms |
| accuracy | Float | |
| speed | Float | |
| segmentIndex | **Int** | **NOT NULL**, mulai `0`, naik `+1` setiap Resume; index gabungan `(runId, segmentIndex, timestamp)` |

Relasi: **1 run → banyak track_points**. Jenis olahraga selalu **Running**; tidak ada kolom/UI jenis olahraga.

### Aturan database

1. **Skema di atas terkunci.** Menambah/mengubah kolom, tabel, atau tipe = wajib izin user.
2. Enum Kotlin untuk `status`, dikonversi ke String lewat `RunConverters`.
3. `exportSchema = true`. Setiap perubahan skema yang disetujui **wajib** disertai `Migration` benar + test migrasi (`MigrationTestHelper`). **Dilarang `fallbackToDestructiveMigration()`**, juga dilarang menghapus file DB sebagai cara "memperbaiki" error.
4. Semua akses DB lewat `suspend`/`Flow`. Dilarang query di main thread.
5. Insert track points **batch** (maks. ±5 titik atau ±5 detik, mana yang lebih dulu).
6. Hapus aktivitas = hapus baris `runs`; `track_points` ikut terhapus lewat CASCADE. Hanya run berstatus `FINISHED` yang boleh dihapus.
7. Data GPS mentah (`track_points`) **tidak boleh diubah** oleh fitur edit apa pun.

---

## 8. GPS & Tracking

### 8.1 Permission & Manifest 🔒

- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`.
- `TrackingService` dideklarasikan dengan `android:foregroundServiceType="location"` dan `android:exported="false"`.
- **Jangan** meminta `ACCESS_BACKGROUND_LOCATION`. Tracking selalu dimulai dari app yang sedang terbuka.
- Izin diminta **saat runtime** di alur Run (bukan di splash). Tangani semua kondisi: diterima, ditolak, "tanya lagi", ditolak permanen (arahkan ke Settings), GPS device mati, lokasi hanya "approximate".
- `POST_NOTIFICATIONS` (Android 13+): jika ditolak, tracking **tetap boleh jalan**, tampilkan peringatan ringan.

### 8.2 Foreground Service 🔒

`TrackingService` bertanggung jawab atas:

- Pengambilan lokasi GPS.
- Status `RUNNING` / `PAUSED` / `FINISHED`.
- Notifikasi aktivitas berjalan (ongoing, berisi jarak & durasi, ada aksi Pause/Resume/Finish).
- Penyimpanan titik GPS berkala ke Room.
- Pemulihan sesi jika proses app terhenti.

Aturan:

1. State dipublikasikan lewat `TrackingState` (`StateFlow`) yang diamati ViewModel. **ViewModel tidak boleh menjadi pemilik logika tracking.**
2. Service dimulai dengan `startForegroundService` dan memanggil `startForeground` segera dengan tipe `location`.
3. Waktu durasi memakai `SystemClock.elapsedRealtime()`, **bukan** jam dinding, agar tidak terpengaruh perubahan jam/zona waktu.
4. Saat **Pause**: hentikan akumulasi jarak & durasi. Saat **Resume**: naikkan `segmentIndex` (+1) sehingga titik pertama setelah resume berada di segmen baru. **Jarak tidak pernah dihitung antar titik dari segmen berbeda.** Titik GPS tidak perlu dicatat selama Pause.
5. Pastikan `WakeLock`/lokasi dilepas dan service berhenti (`stopForeground` + `stopSelf`) saat Finish atau Discard. Tidak boleh ada service zombie.
6. Interval update lokasi: default 1 detik, bisa diatur di Settings (opsi terbatas, mis. 1/2/3/5 detik).
7. **Kompatibilitas HP Indonesia (Xiaomi/Oppo/Vivo/Realme dll.):** vendor sering mematikan service di background. Sediakan panduan di Settings yang mengarahkan user mengecualikan RUNTRACK dari optimasi baterai (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` atau halaman setelan baterai). Ini dilakukan sebagai **instruksi ke user**, bukan trik hack.

### 8.3 Pemulihan Sesi 🔒

- Saat run dimulai, buat baris `runs` dengan status `RUNNING` **langsung**, bukan di akhir.
- Saat app dibuka dan ditemukan run berstatus `RUNNING`/`PAUSED` yang tidak punya service aktif: tampilkan dialog **Lanjutkan / Selesaikan / Buang**.
- "Selesaikan" harus menghitung statistik dari `track_points` yang sudah tersimpan.

### 8.4 Filter Noise GPS 🟡

Jarak **tidak boleh melonjak** saat diam atau sinyal buruk. Nilai awal (boleh disetel saat uji lapangan, dengan konstanta bernama, bukan angka liar di kode):

| Aturan | Nilai awal |
|---|---|
| Buang titik jika `accuracy` lebih buruk dari | 25 m |
| Buang titik jika `timestamp` ≤ titik sebelumnya | selalu |
| Buang titik jika kecepatan implisit antar titik melebihi | 10 m/s (±36 km/jam) |
| Abaikan perpindahan sangat kecil (jitter) jika jarak < | max(2 m, ±½ accuracy) |
| Sebelum Start, tunggu fix dengan accuracy ≤ | 20 m (tampilkan indikator kekuatan GPS) |

Semua threshold ditaruh di satu objek konstanta (mis. `GpsFilterConfig`) agar mudah dituning.

---

## 9. Rumus Perhitungan 🟡

Semua rumus diletakkan di `domain/usecase` atau `core/util`, murni, dan **wajib ada unit test**.

| Besaran | Rumus |
|---|---|
| Jarak antar titik | **Haversine**, radius bumi 6.371.000 m |
| Total jarak | Jumlah jarak antar titik *valid* berurutan **dengan `segmentIndex` yang sama** (tidak pernah melintasi pause) |
| Average pace (detik/km) | `durasiAktifDetik / (jarakMeter / 1000)`; jika jarak = 0 → tampilkan `--:--` |
| Average speed (km/jam) | `(jarakMeter / 1000) / (durasiAktifDetik / 3600)` |
| Current pace | Rata-rata bergulir (rolling) dalam ±10–15 detik terakhir atau ±30 m terakhir, supaya tidak meloncat-loncat |
| Best pace | Pace terbaik dari segmen per-kilometer (atau jendela bergulir yang didefinisikan jelas) |
| Estimasi kalori | Jika berat badan terisi: `bobotKg × jarakKm × 1,036` (kcal), dibulatkan ke Int. **Jika berat badan belum diisi: `null` dan tampil `--`.** **Tidak ada nilai default berat badan.** Selalu dilabeli **"estimasi"** |
| Format pace | `m:ss /km`, contoh `5:45 /km` (lewat `PaceFormatter`) |
| Elevation | Tampilkan hanya jika altitude tersedia & valid; jika tidak, sembunyikan atau tampilkan `--` |

Edge case yang wajib ditangani: jarak 0, durasi 0, hanya 1 titik, semua titik terbuang filter, pace tak terhingga, nilai NaN.

---

## 10. UI / UX 🔒

### 10.1 Design System

| Token | Hex |
|---|---|
| Background | `#101114` |
| Surface | `#1C1E23` |
| Accent | `#FF6B35` |
| Primary text | `#F5F5F5` |
| Secondary | `#8A8D98` |
| Success | `#38C98A` |

- Semua warna didefinisikan **hanya** di `core/theme/Color.kt`. **Dilarang hardcode hex/warna di layar/komponen.**
- Gaya: background gelap, **angka statistik besar**, aksen oranye untuk tombol & aktivitas, kartu statistik minimalis.
- Navigasi bawah **tepat 5 menu**: **Home, Explore, Run, Stats, Profile**.
- Semua teks yang tampil ke user ditaruh di `strings.xml` (bahasa Indonesia sebagai default).
- Layar harus tetap rapi di berbagai ukuran layar dan **tidak rusak saat rotasi/perubahan konfigurasi**.
- Layar Run: selama lari, `keepScreenOn` hanya aktif saat layar Run tampil, tidak mengubah fakta bahwa tracking tetap jalan saat layar mati.

### 10.2 Layar (isi minimum sesuai spesifikasi)

1. **Home Dashboard** — greeting & tanggal, total jarak minggu ini, jumlah aktivitas, average pace, tombol Start Run, aktivitas terakhir.
2. **Live Running** — map (posisi & rute), distance, duration (aktif), average pace, current pace, speed km/jam, elevation (jika ada); kontrol **Pause / Resume / Finish**.
3. **Run Summary** — total distance, duration, average pace, best pace, average speed, estimasi kalori, route map, pace chart, tombol Save.
4. **Statistics** — weekly, monthly, total distance; total runs; average pace; longest run; personal records.
5. **Activity History** — semua sesi tersimpan, bisa dibuka kembali.
6. **Profile & Settings** — nama pengguna, **berat badan (opsional)**, satuan km, pengaturan GPS, interval lokasi, pengaturan Google Maps, Export GPX, **Backup & Restore (ZIP)**, panduan pengecualian optimasi baterai, Tentang RUNTRACK.

Halaman tambahan: Run Preparation, Live Tracking, Pause Session, Run Summary, Activity Detail, Edit Activity, Export GPX.

### 10.3 Alur Lari 🔒

1. Buka RUNTRACK → 2. Masuk halaman Run → 3. Periksa izin & GPS → 4. Tekan Start → 5. Tracking Service mulai → 6. User boleh mematikan layar → 7. GPS tetap mengambil & menyimpan data → 8. Tekan Finish → 9. Statistik dihitung → 10. Hasil disimpan ke database.

### 10.4 Keputusan Layar (detail di Bagian 14)

- **Tab bawah tetap 5**: Home, Explore, Run, Stats, Profile. **Dilarang menambah tab ke-6.**
- **History** dibuka dari Home ("Lihat semua") dan dari Stats.
- **Explore** = peta aktivitas pribadi (bukan media sosial).
- **Edit Activity** = nama, catatan, hapus (dengan konfirmasi).

---

## 11. Google Maps

1. Peta **hanya** dipakai di Phase 6 ke atas. Sebelum itu, area peta cukup placeholder.
2. API key disimpan di `local.properties` dan diinjeksi lewat `secrets-gradle-plugin` atau `manifestPlaceholders`. **Dilarang hardcode API key di source code atau commit ke Git.** `local.properties` wajib ada di `.gitignore`.
3. Bungkus penggunaan peta di `feature/map` agar mudah diganti jika perlu.
4. Aplikasi **harus tetap berfungsi penuh** (tracking, hitung, simpan) walau peta gagal dimuat (tanpa internet / key salah). Tampilkan state error yang jelas, jangan crash.
5. Polyline digambar dari `track_points`. Untuk rute panjang, boleh disederhanakan (simplify) hanya saat *menggambar*, **tidak** saat menyimpan.

---

## 12. Kualitas Kode

- Kotlin idiomatik, `val` > `var`, null-safety, tidak ada `!!` di kode produksi.
- Tidak ada `GlobalScope`. Coroutine di service memakai scope yang di-cancel saat service berhenti.
- Tidak ada logika bisnis di Composable. Composable bersifat *stateless* sedapat mungkin (state hoisting).
- Gunakan `collectAsStateWithLifecycle` untuk mengamati Flow di UI.
- Nama jelas, fungsi pendek, komentar hanya untuk *kenapa*, bukan *apa*.
- Tidak ada *magic number*, gunakan konstanta bernama.
- Tangani error secara eksplisit (permission ditolak, GPS mati, disk penuh, DB gagal). Jangan telan exception diam-diam.
- Tidak ada warning kompilasi baru yang dibiarkan tanpa alasan.
- `.gitignore` Android standar + `local.properties` + `*.keystore`/`*.jks`.

---

## 13. Pengujian & Verifikasi

1. **Unit test wajib** untuk: Haversine/DistanceCalculator, pace, speed, kalori, PaceFormatter, filter GPS (data sintetis: diam, lonjakan, titik akurasi buruk, pause-resume).
2. Fitur yang butuh perangkat nyata **tidak boleh dinyatakan lulus tanpa uji di HP**, terutama: tracking layar mati, notifikasi, pemulihan sesi, akurasi GPS.
3. Setiap akhir tugas, berikan **checklist uji manual** singkat yang bisa dijalankan user (langkah → hasil yang diharapkan).
4. Jika agent tidak bisa menjalankan build/emulator sendiri, **katakan terus terang** dan minta user menjalankan lalu menempelkan error/log. Jangan berpura-pura sudah dijalankan.
5. Perbaiki bug dengan mencari **akar masalah**. Dilarang menambal gejala atau menghapus fitur agar error hilang.

---

## 14. Keputusan 8 Celah Spesifikasi 🔒 (final, diputuskan user)

Semua poin di bagian ini **sudah diputuskan**. Agent tidak boleh membuka ulang atau menafsirkan ulang. Hal baru yang tidak tercakup di sini tetap **wajib ditanyakan** (maks. 1 pertanyaan utama, beri 2–3 opsi + rekomendasi).

### 14.1 Google Maps — tetap Google Maps
- Hanya **Maps SDK for Android** (`maps-compose`). **Dilarang** memakai layanan Google lain yang punya aturan biaya berbeda (Directions, Places, Geocoding, Roads, dll.).
- Butuh akun Google Cloud + API key. Key hanya di `local.properties` (tidak di Git, tidak di source).
- Peta hanya dimuat di layar yang memerlukannya (Live Run, Summary, Activity Detail, Explore), tidak di layar lain.
- **Kegagalan peta tidak boleh menggagalkan tracking**: Maps tidak boleh dipakai di `service`, dan semua layar peta punya state error/kosong yang jelas.
- Tugas **user** (agent cukup mengingatkan sekali di Phase 6): buat API key, batasi key ke package + SHA-1, pasang budget alert / quota di Google Cloud, dan pantau ketentuan billing.
- Komponen peta terisolasi di `feature/map` sehingga bisa diganti (mis. OpenStreetMap) di masa depan **hanya atas keputusan user**.

### 14.2 Berat badan & kalori — opsional, tanpa default
- Field berat badan di Profile/Settings, **opsional**, disimpan di DataStore (bukan Room). Validasi wajar (mis. 20–300 kg).
- Belum diisi → `calories = null` → UI tampil `--`. Terisi → hitung saat run Finish dengan berat saat itu.
- Berat diisi belakangan **tidak** menghitung ulang run lama (tetap `--`). 🟡
- Selalu ada label **"estimasi"**.

### 14.3 Pause/Resume — `segmentIndex`
- Kolom `segmentIndex: Int` di `track_points` (Bagian 7). Naik +1 tiap Resume.
- Jarak, polyline, dan GPX **memperlakukan tiap segmen terpisah**:
  - jarak tidak dihitung antar segmen;
  - polyline digambar per segmen (tidak ada garis lurus menyeberangi jeda);
  - GPX memakai satu `<trkseg>` per segmen.
- Karena skema v1 langsung memuat kolom ini, tidak ada migrasi sekarang.

### 14.4 Explore — peta aktivitas pribadi
Isi: rute-rute yang pernah dilakukan (polyline), penanda lokasi **awal & akhir** tiap aktivitas, dan **filter berdasarkan riwayat** (rentang waktu: minggu ini / bulan ini / semua; atau memilih aktivitas tertentu). Tap rute atau penanda → Activity Detail.
- **Dilarang:** fitur sosial, rute publik/komunitas, rekomendasi rute, segmen, pencarian tempat.
- Performa 🟡: batasi jumlah rute yang digambar serentak (default 50 terbaru), sederhanakan polyline hanya saat menggambar, ambil titik awal/akhir lewat query efisien (bukan memuat semua titik).
- Tanpa internet: tampilkan state "peta tidak tersedia" + daftar aktivitas sebagai cadangan.

### 14.5 Activity History — tanpa tab baru
- Tetap **5 tab**. History dibuka dari **Home ("Lihat semua")** dan **Stats**.
- Daftar urut terbaru; tap item → Activity Detail.

### 14.6 Edit Activity — terbatas
Boleh: **nama** (wajib terisi, maks. 60 karakter; kosong → kembali ke nama default), **catatan pribadi** (opsional, maks. 500 karakter), **hapus aktivitas dengan dialog konfirmasi**.
Tidak boleh: waktu, jarak, durasi, pace, speed, kalori, `track_points`, atau status.
Nama default saat run dibuat 🟡: berdasarkan waktu mulai, mis. `Lari Pagi`, `Lari Sore`.

### 14.7 Backup & Restore — ZIP
- **Backup** menghasilkan satu file `.zip` yang berisi:
  - snapshot database Room (konsisten; checkpoint WAL sebelum menyalin; tidak boleh ada run aktif saat backup);
  - `manifest.json` (versi app, versi skema DB, tanggal backup, jumlah aktivitas);
  - `settings.json` (nama, berat badan, interval GPS). **Tidak** menyertakan API key atau data sensitif lain.
- Lewat **Storage Access Framework** (pemilih file sistem). **Tanpa** izin storage luas.
- **Restore** (untuk pindah HP / instalasi bersih), mode **ganti seluruh data** 🟡:
  1. Hanya saat tidak ada run aktif.
  2. Validasi ZIP: `manifest.json` ada, database lolos pemeriksaan integritas, versi skema ≤ versi skema app. Versi lebih baru dari app → tolak dengan pesan jelas. Versi lebih lama → lewat migrasi.
  3. Dialog konfirmasi yang menjelaskan data saat ini akan diganti.
  4. **Salin pengaman** data saat ini dulu sebelum menimpa; jika gagal di tengah jalan, rollback otomatis.
  5. Setelah sukses, muat ulang database dan UI.
- **Export GPX** terpisah, per aktivitas, dan tidak menggantikan backup.

### 14.8 Nama aktivitas & jenis olahraga
- Nama aktivitas bisa diedit (Bagian 14.6). Jenis olahraga **selalu Running**: tidak ada kolom, tidak ada UI pilihan.

### 14.9 Satuan
- Hanya **kilometer** (sesuai spesifikasi awal). Tidak ada opsi mil.

---

## 15. Larangan Mutlak (Ringkasan)

1. ❌ Menambah backend/server/akun/cloud.
2. ❌ Mengganti stack atau arsitektur.
3. ❌ Mengubah skema DB tanpa izin & migrasi.
4. ❌ Mengerjakan fase di luar fase aktif.
5. ❌ Menambah fitur/layar/library di luar spesifikasi.
6. ❌ Menaruh logika tracking di ViewModel/Composable.
7. ❌ Hardcode warna, string UI, atau API key.
8. ❌ Meminta `ACCESS_BACKGROUND_LOCATION`.
9. ❌ `fallbackToDestructiveMigration()`.
10. ❌ Mengklaim "sudah jalan" tanpa bukti.
11. ❌ Mengarang API/versi library.
12. ❌ Menghapus/menonaktifkan fitur untuk menyembunyikan bug.
13. ❌ Menetapkan berat badan default (mis. 60 kg) atau menampilkan kalori tanpa berat badan.
14. ❌ Menghitung jarak melintasi segmen pause (`segmentIndex` berbeda).
15. ❌ Mengedit data GPS mentah lewat fitur edit apa pun.
16. ❌ Menambah tab ke-6, fitur sosial di Explore, atau jenis olahraga selain Running.
17. ❌ Restore backup yang menimpa data tanpa konfirmasi + salinan pengaman.
18. ❌ Membuat fitur inti bergantung pada internet.
19. ❌ Menaruh watermark/logo/nama app pada Share Card, atau meniru logo/merek Strava.
20. ❌ Share Card memakai jaringan, Google Maps API, atau izin storage.

---

## 16. Format Laporan Akhir Setiap Sesi (Wajib)

```
## Laporan Sesi
**Fase aktif:** <nomor & nama>
**Yang dikerjakan:** <ringkas>
**File dibuat/diubah:** <daftar path>
**Status build:** <berhasil / gagal / belum dijalankan (alasan)>
**Status uji:** <unit test / uji manual: lulus / belum diuji>
**Yang SENGAJA belum dikerjakan:** <daftar>
**Temuan di luar tugas (tidak diperbaiki):** <daftar>
**Butuh keputusan user:** <pertanyaan, maks. 1 yang utama>
**Checklist uji manual untuk user:**
1. Langkah → hasil yang diharapkan
**Langkah berikutnya (usulan):** <1 kalimat>
```

Perbarui `PROGRESS.md` di akhir setiap sesi (format ada di MASTER_PROMPT.md).

---

## 17. Rilis & Distribusi APK 🔒

Detail lengkap: **`DISTRIBUSI_APK.md`**. Ringkasan aturan:

1. Peringatan "developer tidak terverifikasi" dan Play Protect berasal dari sistem Android, **bukan bug aplikasi**. Solusinya **pendaftaran resmi** nama paket + key di Android Developer Console (akun Limited Distribution, gratis), **bukan trik kode**.
2. APK yang dibagikan wajib: ditandatangani **release keystore** milik user, non-debuggable, R8 minify, izin minimal sesuai Bagian 8.1.
3. `applicationId` (`com.runtrack.app`) dikunci setelah terdaftar. Keystore, password, dan API key **dilarang masuk Git**.
4. Dilarang menyamarkan APK, memalsukan identitas, atau menghindari deteksi keamanan dalam bentuk apa pun.
5. Agent tidak boleh menyatakan "bebas peringatan" sebelum user menguji APK release di HP nyata dan melaporkan hasilnya.

---

## 18. Share Card (Gambar Statistik) 🔒

Fitur baru, disetujui user. Terinspirasi kartu statistik Strava, tetapi **tanpa watermark** dan dibuat sendiri.

### 18.1 Tujuan
Setelah lari, user bisa menyimpan **gambar statistik** (jarak, pace, waktu, bentuk rute) sebagai **PNG transparan** untuk ditempel di foto pemandangan atau story, tanpa watermark.

### 18.2 Akses
- Tombol **"Bagikan Gambar"** di **Run Summary** dan **Activity Detail** → layar `ShareCardScreen` (preview, opsi, Simpan, Bagikan).
- **Bukan tab baru.** Tab bawah tetap 5.

### 18.3 Isi kartu
| Elemen | Default | Catatan |
|---|---|---|
| Jarak | ON | contoh `2,08 km` |
| Pace (rata-rata) | ON | contoh `8:34 /km` |
| Waktu (durasi aktif) | ON | contoh `17m 51d`; ≥ 1 jam: `1j 05m 12d` |
| Rute (outline) | ON | digambar dari `track_points` |
| Tanggal | OFF | opsional |
| Nama aktivitas | OFF | opsional |
| Kecepatan (km/jam) | OFF | opsional |
| Kalori | OFF | hanya bisa dipilih jika `calories != null` |

Tata letak: label kecil di atas angka besar, rata tengah, rute di bagian bawah. Format angka **lokal Indonesia** (koma desimal).

### 18.4 Latar & warna
- Latar: **Transparan (default)**, **Hitam solid**, atau **Foto dari galeri** (via Photo Picker, tanpa izin storage; 🟡 dikerjakan setelah mode transparan & hitam selesai).
- Warna teks: **Putih (default)**, **Hitam**, atau **Aksen** (`#FF6B35`). Warna garis rute mengikuti pilihan (default: aksen).
- Semua warna dari `Color.kt`, bukan hardcode.
- Preview di layar memakai pola kotak-kotak (checkerboard) agar transparansi terlihat.

### 18.5 Ukuran & format
- **1080×1920 (9:16)** default. **1080×1080 (1:1)** sebagai opsi.
- Format **PNG ARGB_8888** (mendukung alpha). Ukuran piksel **tetap**, tidak bergantung density layar.

### 18.6 Tanpa watermark & privasi 🔒
- **Tidak ada** watermark, logo, atau nama aplikasi di gambar, dan **tidak ada opsi** untuk menambahkannya.
- Tidak meniru logo atau merek Strava.
- Gambar **tidak berisi peta, koordinat, maupun metadata lokasi/EXIF**. Hanya bentuk rute.

### 18.7 Rendering (offline penuh)
- **Tanpa jaringan, tanpa Google Maps.** Rute digambar sendiri dari `track_points`.
- `ShareCardRenderer` (di `export/`) menggambar ke `Bitmap` offscreen lewat `Canvas`. Preview memakai renderer yang sama (apa yang terlihat = apa yang disimpan).
- `RouteProjector` (di `core/util`, **fungsi murni**, ada unit test):
  - proyeksi equirectangular dengan koreksi `cos(lat)`;
  - muat ke kotak dengan padding, **rasio aspek terjaga**;
  - **tiap `segmentIndex` digambar terpisah** (tidak ada garis menyeberangi pause);
  - sederhanakan titik (Douglas-Peucker) **hanya saat menggambar**, tidak mengubah data tersimpan;
  - tangani bounding box nol (rute lurus / satu titik) dengan ukuran minimum.
- Garis: round cap & round join, tebal proporsional lebar kanvas.
- Render di `Dispatchers.Default`. Bitmap dilepas setelah disimpan/dibagikan. Tangkap `OutOfMemoryError`.
- Font: **bundel di `res/font`**, berlisensi terbuka (OFL/Apache), tebal & lebar, **tidak diunduh saat runtime**. Gunakan angka tabular bila tersedia.
- Formatter: `DurationFormatter` baru (`17m 51d`, `1j 05m 12d`), unit test wajib.

### 18.8 Simpan & Bagikan
- **Simpan ke galeri:** `MediaStore` ke `Pictures/RUNTRACK` pada Android 10+ (tanpa izin). Android 8–9 (minSdk 26): fallback **Storage Access Framework** (`CreateDocument`). **Dilarang** menambah `WRITE_EXTERNAL_STORAGE`.
- **Bagikan:** `ACTION_SEND` + `FileProvider` (file sementara di cache, `image/png`), pakai share sheet sistem. Hapus file cache setelahnya.
- Nama file: `runtrack_<yyyyMMdd>_<runId>.png`.
- Tidak ada upload langsung ke layanan mana pun.

### 18.9 Kasus tepi
Kurang dari 2 titik valid → toggle Rute dinonaktifkan. Jarak 0. Durasi ≥ 10 jam. Nama aktivitas panjang (ellipsize). Rute sangat panjang (puluhan ribu titik). Disk penuh / gagal simpan → pesan jelas, tanpa crash. Foto latar sangat besar → downsample saat dimuat.

### 18.10 Batasan
Fitur ini **tidak boleh**: mengubah database/skema, menambah izin, memakai internet atau Maps API, menambah tab, atau menambah library baru tanpa izin.

### 18.11 Definition of Done (Fase 7B)
- [ ] PNG transparan tersimpan ke galeri, tanpa internet (uji mode pesawat).
- [ ] Transparansi benar saat ditempel di foto/story (uji di aplikasi lain).
- [ ] Angka & format identik dengan Run Summary.
- [ ] Rute dengan pause tidak punya garis penghubung palsu.
- [ ] Unit test `RouteProjector` & `DurationFormatter` lulus.
- [ ] Diuji di HP fisik, termasuk run kosong/sangat pendek dan sangat panjang.
