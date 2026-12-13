# PROMPT_SHARE_CARD.md — Fitur Gambar Statistik (Fase 7B)

> **Prasyarat:** `ATURAN.md` sudah berisi **Bagian 18** (Share Card) dan **Fase 7B**.
> **Kapan dipakai:** setelah Fase 5 (database) selesai dan kamu sudah menyetujui. Urutan default di tabel fase: setelah Fase 7. Kalau mau mengerjakannya lebih awal, bilang eksplisit ke agent: *"Fase 7B boleh dikerjakan setelah Fase 5."*
> Fitur ini hanya butuh data aktivitas dan `track_points`, jadi tidak bergantung pada Google Maps.

---

## PROMPT (tempel mulai dari sini)

```
TUGAS: Kerjakan FASE 7B - SHARE CARD (gambar statistik lari).

TUJUAN
Setelah lari, saya bisa menyimpan gambar statistik (jarak, pace, waktu, bentuk rute) sebagai
PNG TRANSPARAN TANPA WATERMARK, lalu menaruhnya di foto pemandangan/story. Terinspirasi kartu
statistik Strava (teks putih besar, label kecil di atas angka, outline rute oranye di bawah),
tetapi dibuat sendiri dan tanpa logo/merek apa pun.

WAJIB SEBELUM MULAI
1. Baca ulang ATURAN.md sampai habis. Fokus: Bagian 18 (spesifikasi fitur ini), Bagian 4
   (anti-melenceng), Bagian 6 (struktur folder), Bagian 12-13 (kualitas & uji), Bagian 15 (larangan).
2. Baca PROGRESS.md. Pastikan fase prasyarat sudah saya setujui. Jika belum, BERHENTI dan
   beri tahu saya.
3. Kerjakan HANYA Fase 7B. Jangan sentuh fitur/fase lain, skema DB, atau tab navigasi.

KEPUTUSAN YANG SUDAH FINAL (jangan dibuka ulang)
- Akses: tombol "Bagikan Gambar" di Run Summary dan Activity Detail -> ShareCardScreen.
  Tab bawah tetap 5.
- Isi default: Jarak, Pace, Waktu, Rute. Opsional (default OFF): Tanggal, Nama aktivitas,
  Kecepatan, Kalori (hanya jika calories != null).
- Latar: Transparan (default), Hitam solid, Foto dari galeri (Photo Picker; kerjakan TERAKHIR).
- Teks: Putih (default), Hitam, Aksen #FF6B35 (lewat Color.kt).
- Ukuran: 1080x1920 (default) dan 1080x1080. Format PNG ARGB_8888.
- TANPA watermark, logo, atau nama app, dan tanpa opsi untuk menambahkannya. Tanpa
  peta/koordinat/EXIF di gambar. Jangan meniru logo atau merek Strava.
- 100% offline: tanpa jaringan, tanpa Google Maps. Rute digambar sendiri dari track_points.
- Tanpa izin storage. Simpan lewat MediaStore (Pictures/RUNTRACK) di Android 10+, fallback
  Storage Access Framework di Android 8-9. Bagikan lewat share sheet sistem + FileProvider.

RENCANA IMPLEMENTASI (urut, satu langkah per putaran, berhenti dan lapor tiap selesai)
Langkah 1 - Logika murni + test (belum ada UI):
  - core/util/RouteProjector.kt: proyeksi equirectangular (koreksi cos(lat)), fit ke kotak dengan
    padding dan rasio aspek terjaga, tiap segmentIndex terpisah, simplifikasi Douglas-Peucker
    HANYA untuk menggambar, tangani bounding box nol.
  - core/util/DurationFormatter.kt: "17m 51d" dan "1j 05m 12d".
  - Pastikan format jarak "2,08 km" dan pace "8:34 /km" memakai formatter yang sudah ada/locale
    Indonesia. Unit test: kasus normal, 0 titik, 1 titik, rute lurus, multi-segmen, durasi >= 1 jam.
Langkah 2 - Renderer:
  - export/ShareCardRenderer.kt: gambar ke Bitmap offscreen via Canvas, ukuran piksel tetap,
    background transparan/hitam, toggle elemen, warna dari Color.kt, font bundel (OFL/Apache)
    di res/font (tanpa unduh runtime). Render di Dispatchers.Default, tangkap OutOfMemoryError,
    recycle bitmap setelah dipakai.
Langkah 3 - Layar:
  - feature/share/ShareCardScreen.kt + ShareCardViewModel.kt: preview memakai renderer yang
    SAMA (checkerboard saat transparan), toggle elemen, pilihan latar/warna/ukuran,
    tombol Simpan dan Bagikan. Sambungkan dari Run Summary dan Activity Detail.
Langkah 4 - Simpan & bagikan:
  - MediaStore (API 29+) dan fallback SAF (API 26-28), FileProvider untuk ACTION_SEND,
    nama file runtrack_<yyyyMMdd>_<runId>.png, hapus file cache setelah dibagikan.
Langkah 5 - Foto latar (opsional): Photo Picker, downsample saat dimuat.

KASUS TEPI WAJIB DITANGANI
< 2 titik valid (toggle Rute nonaktif), jarak 0, durasi >= 10 jam, nama aktivitas panjang,
rute puluhan ribu titik, disk penuh/gagal simpan (pesan jelas), foto latar sangat besar.

DILARANG
- Menambah izin (terutama WRITE_EXTERNAL_STORAGE), library baru tanpa izin, atau akses internet.
- Mengubah skema database, menambah tab, atau mengubah fitur lain.
- Watermark/logo/nama app di gambar. Meniru merek Strava.
- Menyatakan "sudah jalan" tanpa bukti. Bedakan: kode ditulis, build berhasil, unit test lulus,
  sudah saya uji di HP.

CARA KERJA
Ikuti loop PLAN -> IMPLEMENT -> VERIFY -> REPORT -> UPDATE (PROGRESS.md) -> STOP.
Kerjakan SATU langkah per putaran. Akhiri dengan Laporan Sesi (ATURAN.md Bagian 16) dan
checklist uji manual: simpan PNG di mode pesawat; buka di galeri; tempel di foto/story dan
pastikan transparan; coba run dengan pause (tidak ada garis penghubung palsu); run sangat
pendek dan sangat panjang.

Mulai dengan: konfirmasi prasyarat, ringkas Bagian 18 dalam maksimal 6 poin, lalu ajukan
rencana Langkah 1. Setelah itu BERHENTI dan tunggu persetujuan saya.
```

---

## Cara Memakai Hasilnya

1. Selesai lari → buka **Run Summary** (atau riwayat → **Activity Detail**) → **Bagikan Gambar**.
2. Pilih elemen yang dimau, latar **Transparan**, warna teks sesuai foto (putih untuk foto gelap, hitam untuk foto terang) → **Simpan**.
3. Buka foto pemandangan di editor/Instagram Story → tambahkan PNG dari galeri sebagai stiker/layer. Latar transparan akan menyatu dengan foto.
4. Kalau nanti mau foto langsung di dalam RUNTRACK, itu Langkah 5 (opsional).
