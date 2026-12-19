# Audit RUNTRACK 1.4.0

18 Desember 2026 · commit `524e464` · Android versionCode 6

## Cara membaca hasil

**JVM** berarti pengujian langsung terhadap kelas debug terkompilasi. **SQLite** memakai database sintetis terpisah di komputer. **Kode** menunjukkan cabang yang bisa ditelusuri di sumber. **Risiko** bergantung pada urutan kejadian atau kondisi perangkat yang belum direproduksi. Nomor baris mengacu ke commit di atas. Tidak ada riwayat pengguna yang ditimpa.

## Prioritas pertama — keselamatan data

### 1. Restore bisa merusak data lama ketika pembuatan salinan pengaman gagal

**Risiko tinggi** · `export/BackupManager.kt` 212–276.

Blok penanganan kesalahan mencakup pemeriksaan awal, penyalinan pengaman, dan penggantian database. Jika penyalinan pengaman berhenti di tengah karena ruang habis, berkas parsial bisa sudah ada. Pemeriksaan `safeDb.exists()` mengizinkan berkas tersebut disalin kembali menimpa database asli. Kegagalan rollback ditelan oleh `runCatching`, lalu direktori pengaman dihapus dalam `finally`. Bahkan penolakan saat ada sesi aktif masuk jalur penutupan database dan penghapusan WAL/SHM.

**Perbaikan dan uji** — pisahkan persiapan, penggantian, dan rollback. Jangan sentuh data aktif ketika persiapan gagal. Verifikasi salinan sebelum mengganti, pertahankan salinan bila rollback gagal, laporkan hasil pemulihan sebenarnya. Dengan database sekali pakai, suntikkan kegagalan di setiap tahap dan cocokkan semua aktivitas, titik serta pengaturan awal.

### 2. Backup yang valid secara struktur bisa kehilangan aktivitas

**SQLite + kode** · `data/local/RunDatabase.kt` 32–39, `export/BackupManager.kt` 86–110, 185–194, 295–327.

Hasil checkpoint dibaca lalu diabaikan. ZIP hanya menyalin file utama. Pengujian SQLite 3.50.4 memakai dua koneksi, menahan transaksi baca, menulis satu aktivitas lalu menjalankan `PRAGMA wal_checkpoint(TRUNCATE)`. Hasilnya `(1,1,0)`. Database aktif berisi satu baris, salinan file utama berisi nol, dan `integrity_check` tetap menghasilkan `ok`. Ini reproduksi mekanisme SQLite, belum pengujian ZIP di Android. Pemeriksaan restore tidak mencocokkan jumlah aktivitas dan titik dengan manifest. UI mengumumkan angka manifest di `SettingsScreen.kt` 240.

**Perbaikan dan uji** — koordinasikan penulis database selama snapshot, tangani checkpoint sibuk, hitung ulang isi salinan dan cocokkan dengan manifest sebelum sukses. Saat restore, tolak perbedaan sebelum mengganti database. Uji pembaca lama dan penulisan bersamaan.

### 3. Titik GPS bisa hilang atau tersimpan dua kali

**Kode dan risiko konkurensi** · `service/TrackingService.kt` 318–349, 592–638, 678–682, 731–742, `data/repository/RunRepositoryImpl.kt` 191–245.

- Insert titik dan update progres adalah dua operasi terpisah. Bila insert berhasil lalu update gagal, seluruh batch masuk lagi ke antrean. Percobaan berikutnya memasukkan titik yang sudah tersimpan. Pembatalan job saat pause/finish juga dapat mengenai jeda setelah commit.
- Jika insert terakhir gagal, fungsi mengembalikan batch ke memori tanpa memberi status gagal ke pemanggil. Finish tetap menghitung jarak dari memori dan menyimpan baris akhir. `TrackingState.kt` 367–370 sudah mengosongkan ID aktif, sehingga jalur penyelamatan di `onDestroy` melewatkan batch. Jarak ringkasan bisa berbeda dari rute, GPX, dan Share Card.

**Perbaikan dan uji** — satu transaksi Room untuk titik dan progres, serialisasi penutupan sesi dengan penulis, serta hasil sukses eksplisit sebelum finalisasi. Uji insert gagal, update gagal sesudah insert, dan pause saat commit. Pastikan setiap titik tersimpan tepat sekali.

### 4. Status sukses palsu ketika finalisasi gagal

**Kode** · `TrackingService.kt` 324–349, `TrackingState.kt` 367–370, `feature/tracking/RunScreen.kt` 124–133, `feature/summary/SummaryScreen.kt` 104–145, `SummaryViewModel.kt` 46–54.

Kesalahan database hanya mengubah kolom error. Status tetap FINISHED dan ID tetap terisi. Run membuka Summary berdasarkan dua nilai tersebut. Selama baris masih ada, Summary bisa menampilkan “TERSIMPAN OFFLINE DI ROOM” meski status database belum FINISHED. Aksi buang mengabaikan hasil Boolean penghapusan yang hanya menerima FINISHED.

**Perbaikan dan uji** — bedakan menyelesaikan, gagal, dan tersimpan. Saat finalisasi gagal, pertahankan sesi untuk dicoba ulang. Gagalkan update akhir dan pastikan UI tidak mengumumkan sukses, menutup sesi, atau mengabaikan hasil hapus.

### 5. Pause segera setelah Start bisa membuat sesi tanpa ID

**Risiko konkurensi** · `TrackingService.kt` 106–142, 239–253, 287–309, 321–348, 598.

Kontrol dan notifikasi aktif sebelum ID database dipasang. Pause saat pembacaan pengaturan membuat coroutine keluar pada baris 126. Pause ketika insert berjalan membuatnya keluar pada baris 140 sesudah baris database tercipta. Resume menyalakan timer dan lokasi tanpa menuntaskan pemasangan ID. Flush tanpa ID langsung keluar.

**Perbaikan dan uji** — gunakan status persiapan sampai ID terpasang, atau antrekan perintah. Tahan pembacaan pengaturan dan insert secara terpisah, kirim Pause, Resume, Finish dan Buang melalui UI serta notifikasi. Pastikan tidak ada sesi yatim.

## Akurasi dan pengalaman pengguna

| No. | Bukti dan dampak | Akar masalah | Perbaikan dan uji regresi |
|---|---|---|---|
| 6 | JVM · target 5 km berubah dari DISTANCE_KM menjadi NONE setelah pemulihan. | `TrackingState.kt` 157–203 membangun state baru tanpa target. `TrackingService.kt` 179–210 hanya membaca sesi, titik dan pengaturan umum. | Simpan target serta status pencapaian berdasarkan ID sesi. Pulihkan target jarak, waktu dan pacer setelah proses dihentikan. |
| 7 | JVM + kode · jika sesi dipulihkan pada 1,8 km di detik 540 dan mencapai 2 km di detik 600, suara mengumumkan 60 detik/km. Dengan kilometer pertama di detik 300, hasil seharusnya 300 detik/km. | `TrackingService.kt` 208–209 dan 533–541 memakai durasi saat pemulihan sebagai waktu kilometer terakhir. | Simpan waktu lintasan kilometer terakhir atau hitung dari split. Uji pemulihan tepat dan di antara penanda kilometer. |
| 8 | JVM + kode · sesi 10 km selama 60 menit menghasilkan PR 5K 30 menit, termasuk bila 5 km pertama 20 menit dan sisanya 40 menit. | `RunRepositoryImpl.kt` 388–410 memakai pace rata-rata seluruh sesi dikali 5 atau 10. Urutan split tidak ikut perhitungan. | Hitung jendela jarak dari titik valid dengan interpolasi batas, kecualikan jeda. Jika data kurang, tandai sebagai estimasi. Uji pace tidak rata, jeda, dan beberapa kandidat rekor. |
| 9 | Kode · indikator GPS dapat membeku setelah pindah aplikasi lalu kembali. | `RunScreen.kt` 98–120 menghentikan preview saat pause. Resume hanya memperbarui izin dan GPS. Jika nilainya sama, efek tidak berjalan ulang. `RunViewModel.kt` 130–133 menyisakan sampel lama. | Ikat preview ke lifecycle, kosongkan sampel kedaluwarsa. Uji kembali dari latar saat izin tidak berubah. |
| 10 | Kode · Start tetap bisa ditekan tanpa fix ≤20 m. | `RunComponents.kt` 323–324 dan 393–412 hanya memakai kesiapan untuk teks. `RunScreen.kt` 202–222 memeriksa izin dan GPS tanpa akurasi. Bertentangan dengan ATURAN §8.4, sementara teks aplikasi hanya menyarankan menunggu. | Selaraskan aturan dan UI. Uji tanpa sampel, 21 m, 20 m, sampel lama dan penurunan kualitas saat countdown. |
| 11 | Kode · status peta offline dapat menetap setelah internet kembali. | `feature/map/RouteMapComponents.kt` 86 dan 161 menyimpan hasil cek koneksi dengan kunci context. Koneksi berubah tanpa perubahan context. | Amati perubahan jaringan saat layar aktif. Uji offline → online → offline tanpa membuka ulang layar detail dan live. |
| 12 | JVM · 53% tampil 52% dan 59% tampil 58% pada target 100 km. | `WeeklyGoal.kt` 9–11 mengubah rasio menjadi Float, `WeeklyGoalCard.kt` 40 memotong hasil perkalian. Home juga membulatkan jarak ke satu desimal di `PaceFormatter.kt` 55–59 meski target menerima dua desimal. | Hitung persen dengan presisi memadai dan aturan pembulatan eksplisit. Uji 0–100%, 99,99%, target 0,01 km dan perbandingan status tercapai. |
| 13 | Risiko · hari, minggu, dan filter Explore bisa tertinggal setelah ganti zona atau tanggal. | `RunRepositoryImpl.kt` 46, 133–140 menyimpan zona saat dibuat dan menunggu tengah malam lama. `ExploreViewModel.kt` 47–60 hanya mengevaluasi waktu saat data, pilihan atau filter berubah. | Gunakan sumber waktu lokal bersama yang diperbarui saat resume, pergantian tanggal dan zona. Uji Minggu 23.59 WIB ke Senin WITA tanpa lari baru. |
| 14 | Kode · titik pada elevasi tepat 0 m kehilangan elemen GPX dan dapat mengubah akumulasi elevasi. | `RunRepositoryImpl.kt` 198, 299 memakai 0 untuk data kosong maupun elevasi nol. `GpxExporter.kt` 72–75 melewati titik tersebut. | Bedakan nol dan kosong dalam penyimpanan baru. Data lama ambigu. Uji elevasi negatif, nol, positif dan tanpa sensor. |
| 15 | Risiko · mengubah pengaturan Profil dengan cepat dapat membatalkan pengaturan sebelumnya, termasuk target. | `ProfileViewModel.kt` 86–125 mengambil snapshot UI dan menulis seluruh pengaturan. `SettingsDataStore.kt` 66–90 menimpa semua kunci dari snapshot itu. | Ubah hanya kunci terkait di dalam edit atomik. Uji dua perubahan sebelum Flow pertama dikirim. |
| 16 | Risiko · kembali dari Summary dengan tombol sistem bisa membuka Summary lagi. | `AppNavigation.kt` 130–135, 182–192 menempatkan Summary di atas Run. `RunScreen.kt` 124–133 menavigasi ulang saat masuk dengan FINISHED. Status dibersihkan ketika Simpan atau Buang di `SummaryViewModel.kt` 33–55. | Konsumsi peristiwa navigasi sekali. Uji Back, rotasi, dan kembali dari Share Card. |
| 17 | Risiko · gambar yang dibagikan bisa hilang sebelum aplikasi penerima selesai membacanya. | `ShareCardScreen.kt` 71, 101–105 menghapus cache saat layar dilepas atau pemilih kembali. `ShareCardRenderer.kt` 237–245, 258–262 menghapus semua file termasuk kiriman sebelumnya. | Simpan setiap kiriman dengan nama unik, bersihkan berdasarkan umur. Uji pembaca tertunda, rotasi, dan dua kali berbagi. |
| 18 | Risiko · riwayat besar memperlambat Home, Stats, Profile dan Explore. | `RunRepositoryImpl.kt` 59–79 dan 145–164 mengambil semua titik untuk rute Explore atau seluruh lari ≥1 km sebelum menghitung statistik. Setiap konsumen dapat mengulangi query dan kalkulasi. | Ukur waktu dan memori pada riwayat besar, pisahkan ringkasan dari detail, batasi ukuran query, dan bagikan hasil. Belum ada bukti crash pada HP. |
| 19 | Kode · pengaturan dapat kembali ke default meski restore dilaporkan sukses. | `BackupManager.kt` 187–192 memakai UserSettings kosong jika settings.json hilang atau gagal diparse, lalu menulisnya pada baris 249. | Bedakan backup lama tanpa field opsional dari file rusak. Tolak atau beri peringatan sebelum mengganti pengaturan. |

## Cakupan dan batas pengujian

- `gradlew.bat --offline testDebugUnitTest --rerun assembleRelease` berhasil. 83 tes dari 21 suite lulus. Mencakup GPS sintetis, jarak, pace, kecepatan, kalori, jeda, auto-pause, target, format suara, sesi, statistik, proyeksi, GPX, Share Card, backup, update dan filter Explore. Probe JVM tambahan di atas terpisah dari 83 tes.
- `lintDebug` gagal dengan 28 error dan 46 peringatan. Ada 27 LocalContextGetResourceValueCall di detail aktivitas, Settings dan Share Card, serta satu StringFormatInvalid di `strings.xml` 351. Ini hasil analisis statis, bukan 28 crash yang diamati.
- Layar History, edit/hapus, GPX dan Profil juga memanggil operasi repository tanpa penanganan kegagalan konsisten di `HistoryViewModel.kt` 68–107 dan `ProfileViewModel.kt` 86–166. Uji storage penuh dan kegagalan query sebelum menyatakan aman.
- Periksa di HP uji dengan data sintetis. Jalankan Start → countdown → lock → pause/resume dari notifikasi → auto-pause → layar mati minimal 10 menit → finish. Ulangi dalam mode pesawat. Cocokkan waktu, split, rute, dan GPX. Uji izin lokasi ditolak, TTS tanpa paket bahasa, Share Card transparan/foto, simpan ke galeri, restore ke instalasi uji, dan pembaruan dari v1.3.0.
- Tidak ada perangkat terhubung melalui ADB. Pengujian UI, OEM, konsumsi baterai dan performa belum dilakukan. Audit tidak mengubah aplikasi atau deployment.
