# DISTRIBUSI_APK.md — Rilis RUNTRACK Tanpa Peringatan "Developer Tidak Terverifikasi"

> Pelengkap `ATURAN.md` (jadi Bagian 17) dan `MASTER_PROMPT.md`. Dipakai di **Phase 8 (Finalization)**, atau kapan pun APK mau dibagikan lewat web/Vercel.

---

## 1. Penjelasan Jujur Dulu

Dua layar di screenshot kamu **bukan bug aplikasi** dan **tidak bisa dihilangkan lewat kode atau prompt**. Itu sistem keamanan Android:

| Layar | Penyebab | Bisa dihilangkan? |
|---|---|---|
| **"Tidak dapat memverifikasi developer aplikasi"** (Keamanan & Privasi Android) | **Android Developer Verification.** Sejak **30 September 2026**, di **Indonesia** (bersama Brasil, Singapura, Thailand), paket aplikasi di HP bersertifikasi Google harus terdaftar pada developer yang terverifikasi. Aplikasimu belum terdaftar. | **Ya, lewat pendaftaran resmi (gratis).** Bukan lewat trik kode. |
| **"Kirim aplikasi untuk pemeriksaan keamanan?"** (Play Protect) | APK dari luar Play Store yang belum dikenal Play Protect. | **Tidak sepenuhnya.** Bisa berkurang setelah aplikasi terdaftar/dikenal, tapi tidak dijamin nol untuk APK di luar Play Store. Pilih **"Jangan kirim"** atau **"Kirim kali ini"**, dua-duanya aman. |

**Yang tidak akan saya lakukan:** membuat prompt agar AI menyamarkan APK, memalsukan identitas, atau menembus pemeriksaan keamanan. Itu tidak etis, dan akan gagal juga. Jalur resmi di bawah **gratis** dan cukup untuk pemakaian pribadi.

---

## 2. Jalur Solusi (Urut dari yang Direkomendasikan)

### Jalur A — Akun *Limited Distribution* di Android Developer Console ✅ Rekomendasi
Dibuat khusus untuk **hobbyist/pemakaian pribadi**.
- **Gratis**, tanpa KTP/ID pemerintah, tanpa biaya developer.
- Syarat: akun Google dengan **2-Step Verification aktif** dan **profil pembayaran Google** (untuk nama & alamat).
- Bisa mendaftarkan aplikasi dan membagikannya ke sejumlah kecil perangkat yang kamu otorisasi. Dokumentasi Google menyebut batas perangkatnya berbeda-beda (20 atau 50), jadi **cek angka terbaru di console**. Untuk 1–2 HP milikmu, itu cukup.
- Pendaftaran dilakukan dengan **mengunggah APK yang ditandatangani key privat kamu**, supaya nama paket terhubung ke akunmu.

### Jalur B — Akun Full Distribution (biaya $25 sekali bayar)
Hanya jika nanti mau dibagikan luas ke banyak orang lewat web. Butuh verifikasi identitas. **Tidak perlu** untuk tujuan sekarang.

### Jalur C — Google Play (Internal/Closed Testing)
Butuh akun Play Console ($25) dan proses lebih panjang. Hasilnya paling "bersih" di mata Play Protect, tapi **berlebihan** untuk aplikasi pribadi.

### Jalur D — Cadangan: *Advanced Flow* untuk sideload app belum terdaftar
Opsi untuk pengguna berpengalaman lewat Developer Options, dengan reboot dan masa tunggu 24 jam. Cocok **hanya sebagai cadangan**, bukan pengalaman install yang diinginkan.

> **Saat masih mengembangkan:** install lewat Android Studio / ADB dari komputer biasanya tidak melewati alur peringatan ini. Alur resmi Google untuk developer memang mempertahankan jalur itu, tapi **cek dokumentasi terbaru** karena aturannya masih berkembang.

**Kesimpulan:** pakai **Jalur A**. Siapkan APK release yang benar (tugas agent, Bagian 3), lalu daftarkan sendiri (tugas kamu, Bagian 4).

---

## 3. Tugas Agent (Teknis, Wajib Rapi)

Semua ini adalah praktik rilis yang benar. Tidak ada satu pun yang bersifat "mengelabui".

1. **`applicationId` final dan konsisten.** Sekarang `com.runtrack.app`. Pendaftaran terikat ke nama paket + key penandatangan, jadi **tidak boleh berubah** setelah terdaftar. Jika nama paket ternyata sudah dipakai developer lain saat didaftarkan, **berhenti dan tanya user**, karena mengubahnya menyentuh seluruh struktur package di `ATURAN.md` Bagian 6.
2. **Release keystore sendiri, bukan debug key.**
   - Buat satu keystore release (`runtrack-release.jks`) dengan password kuat.
   - Konfigurasi `signingConfigs.release` membaca dari `keystore.properties` di root proyek.
   - `keystore.properties`, `*.jks`, `*.keystore` **wajib ada di `.gitignore`**. Dilarang commit.
   - Ingatkan user: **kehilangan keystore = tidak bisa update aplikasi** (key harus sama) dan registrasi ikut bermasalah. Minta user menyimpan **2 salinan** di tempat berbeda (mis. flashdisk dan penyimpanan terenkripsi), plus mencatat password.
3. **Build release bersih.**
   - `buildType release`: `isDebuggable = false`, `isMinifyEnabled = true` (R8 standar), `isShrinkResources = true`, dengan aturan ProGuard/R8 yang benar untuk Room, Compose, dan Maps. **Uji APK release di HP**, karena bug sering muncul hanya setelah minify.
   - `versionCode` naik tiap rilis, `versionName` semantik (mis. `1.0.0`).
   - `targetSdk` mengikuti versi stabil terbaru (ATURAN Bagian 2).
4. **Manifest bersih dan minimal.**
   - Hanya izin di `ATURAN.md` Bagian 8.1. **Dilarang** `REQUEST_INSTALL_PACKAGES`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, atau izin berisiko lain.
   - `android:usesCleartextTraffic="false"`. Tidak ada pemuatan kode dinamis. Tidak ada library iklan/analytics (sudah dilarang).
   - Ikon, nama aplikasi, dan label jelas serta jujur.
5. **Hasilkan artefak rilis + bukti.** Via `./gradlew assembleRelease`:
   - Salin APK ke `release/RUNTRACK-v<versi>.apk`.
   - Jalankan `apksigner verify --print-certs` dan tulis di `release/RELEASE_INFO.md`: **SHA-256 sertifikat penandatangan**, **SHA-1 sertifikat** (dipakai untuk membatasi Google Maps API key, ATURAN 14.1), **SHA-256 file APK**, versi, tanggal.
   - Jika `apksigner`/Gradle tidak bisa dijalankan agent, **katakan terus terang** dan beri perintah untuk dijalankan user.
6. **Google Maps API key** dibatasi ke `com.runtrack.app` + **SHA-1 key release** (dan SHA-1 debug terpisah untuk development).
7. **Halaman unduhan (Vercel) jujur.** Tambahkan penjelasan singkat tentang kenapa muncul peringatan, langkah install, SHA-256 APK, dan tautan sumber. Tidak boleh ada klaim palsu ("aman 100% disertifikasi Google") atau tombol yang menyesatkan. Untuk file besar, hosting APK di **GitHub Releases** lebih stabil daripada Vercel.
8. **Jangan** mengubah fitur aplikasi, skema DB, atau struktur folder dalam pekerjaan rilis ini.

---

## 4. Tugas Kamu (Manual, Agent Tidak Bisa Mengerjakan)

Checklist. Detail langkah terbaru ada di dokumentasi resmi Android Developer Console, karena tampilannya bisa berubah.

- [ ] Aktifkan **2-Step Verification** di akun Google yang akan dipakai.
- [ ] Siapkan **profil pembayaran Google** (nama & alamat).
- [ ] Buka **Android Developer Console** → pilih **Limited Distribution** (hobbyist/personal).
- [ ] **Daftarkan nama paket** `com.runtrack.app` dengan mengunggah **APK release yang ditandatangani keystore kamu**.
- [ ] Ikuti alur otorisasi perangkat (QR code/tautan + persetujuan di HP) untuk HP yang akan dipakai.
- [ ] Backup keystore + password di **2 tempat**.
- [ ] Hapus APK lama (yang bertanda debug/tidak terdaftar), lalu **install ulang APK release** yang terdaftar.
- [ ] Uji: install dari unduhan Vercel/GitHub → catat apakah peringatan "tidak dapat memverifikasi developer" masih muncul. Laporkan hasilnya ke agent untuk dicatat di `PROGRESS.md`.

> **Yang realistis:** setelah terdaftar, peringatan *developer tidak terverifikasi* seharusnya hilang untuk perangkat yang diotorisasi. Layar **Play Protect** mungkin tetap muncul sesekali untuk aplikasi di luar Play Store. Itu normal, dan **bukan** tanda aplikasi berbahaya.

---

## 5. Larangan Mutlak untuk Agent (Bagian Distribusi)

1. ❌ Menyamarkan APK, memalsukan metadata/identitas developer, menyalin nama/ikon aplikasi lain, atau teknik apa pun untuk menghindari deteksi keamanan.
2. ❌ Mematikan/menurunkan fitur keamanan (mis. `debuggable=true` di release, `usesCleartextTraffic=true`).
3. ❌ Memakai debug key untuk APK yang dibagikan.
4. ❌ Commit keystore, password, atau API key ke Git.
5. ❌ Mengganti `applicationId` setelah terdaftar tanpa izin user.
6. ❌ Mengklaim "bebas peringatan" atau "sudah terverifikasi" sebelum user menguji dan melaporkan hasil di HP nyata.
7. ❌ Menambah izin/library "supaya lolos" pemeriksaan. Solusinya adalah pendaftaran, bukan kode.

---

## 6. MASTER PROMPT — Tempel ke Agent (Phase 8 / Rilis)

```
TUGAS: Persiapan rilis RUNTRACK agar bisa dipasang tanpa peringatan
"tidak dapat memverifikasi developer", lewat jalur resmi Android Developer Verification.

KONTEKS
- Peringatan yang saya lihat berasal dari Android Developer Verification (berlaku di Indonesia
  sejak 30 September 2026) dan Google Play Protect. Itu BUKAN bug aplikasi dan TIDAK bisa
  dihilangkan lewat trik kode.
- Solusi yang dipakai: APK release ditandatangani keystore saya sendiri, lalu nama paket
  didaftarkan SAYA di Android Developer Console (akun Limited Distribution, gratis).
- Kamu mengerjakan sisi teknis. Saya mengerjakan pendaftaran manual.

WAJIB
1. Baca ulang ATURAN.md (terutama Bagian 8.1 izin, Bagian 15 larangan) dan DISTRIBUSI_APK.md
   Bagian 3 dan 5, lalu baca PROGRESS.md.
2. Kerjakan HANYA pekerjaan rilis. Jangan ubah fitur, skema DB, atau struktur folder.
3. Ikuti loop PLAN -> IMPLEMENT -> VERIFY -> REPORT -> UPDATE -> STOP.

YANG HARUS DIKERJAKAN
a. Cek applicationId final = com.runtrack.app dan konsisten di seluruh proyek.
b. Siapkan signingConfig release membaca keystore.properties (di .gitignore). Pandu saya
   membuat keystore release dan memberi tahu cara membackup-nya di 2 tempat.
c. Konfigurasi buildType release: non-debuggable, R8 minify + shrinkResources, aturan
   ProGuard/R8 untuk Room, Compose, Maps. usesCleartextTraffic=false.
d. Audit AndroidManifest: izin hanya yang diperbolehkan ATURAN.md; tidak ada izin berisiko.
e. Build release, salin ke release/RUNTRACK-v<versi>.apk, jalankan apksigner verify
   --print-certs, dan tulis release/RELEASE_INFO.md berisi SHA-256 & SHA-1 sertifikat,
   SHA-256 APK, versionName/versionCode, tanggal.
f. Berikan instruksi singkat untuk membatasi Google Maps API key ke package + SHA-1 release.
g. Rapikan halaman unduhan (jika ada): penjelasan jujur tentang peringatan, langkah install,
   SHA-256 APK. Tanpa klaim palsu.
h. Berikan checklist uji install di HP saya (APK release, bukan debug) dan catat hasilnya
   di PROGRESS.md.

DILARANG
- Menyamarkan APK/memalsukan identitas/menghindari deteksi keamanan.
- Memakai debug key untuk APK yang dibagikan.
- Commit keystore/password/API key.
- Mengubah applicationId tanpa izin saya.
- Menyatakan "bebas peringatan" sebelum saya uji di HP dan laporkan hasilnya.
- Menambah izin/library demi "lolos" pemeriksaan.

Jika apksigner/Gradle tidak bisa kamu jalankan, katakan terus terang dan beri saya perintahnya.
Akhiri dengan Laporan Sesi (ATURAN.md Bagian 16) dan daftar langkah manual yang harus saya
kerjakan di Android Developer Console. Lalu BERHENTI.
```

---

## 7. Sumber Resmi (Cek Terbaru Sebelum Mendaftar)

- Android developer verification: `developer.android.com/developer-verification/guides`
- Limited distribution account: `developer.android.com/developer-verification/guides/limited-distribution`
- FAQ: `developer.android.com/developer-verification/guides/faq`

Aturan ini masih berkembang (angka batas perangkat saja berbeda antar halaman dokumentasi). **Selalu ikuti petunjuk di Android Developer Console** bila ada perbedaan dengan file ini.
