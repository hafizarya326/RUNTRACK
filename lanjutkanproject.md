# Melanjutkan RUNTRACK

Pengembangan dijeda mulai 20 Desember 2026. Versi terakhir 1.4.2 memakai versionCode 8. Baca ATURAN.md, PROGRESS.md, AUDIT-v1.4.0.md dan DISTRIBUSI_APK.md setelah clone.

## Pulihkan proyek di Windows

1. Simpan salinan terenkripsi runtrack-release.jks dan keystore.properties di tempat terpisah. Jangan unggah keduanya. Kunci asli diperlukan agar APK bisa memperbarui instalasi lama tanpa menghapus data. debug.keystore hanya untuk build debug.
2. Dari PowerShell di folder ini, jalankan perintah berikut. Folder sumber baru harus kosong atau belum ada.

```powershell
git clone https://github.com/hafizarya326/RUNTRACK.git RUNTRACK
Copy-Item -LiteralPath .\runtrack-release.jks, .\keystore.properties -Destination .\RUNTRACK
Set-Location .\RUNTRACK
git status -sb
git check-ignore runtrack-release.jks keystore.properties
```

3. Pasang JDK 21 dan Android SDK melalui Android Studio. Pilih platform Android 37.2, Build Tools 37.0.0 dan Platform Tools. Atur JAVA_HOME dan ANDROID_HOME ke lokasi instalasi. Buat local.properties dengan satu baris sdk.dir=C:/Users/NAMA/AppData/Local/Android/Sdk sesuai lokasi SDK. Periksa storeFile di keystore.properties mengarah ke runtrack-release.jks di root clone. Jangan cetak kredensial.
4. Wrapper Gradle tersedia di Git. Build pertama perlu internet. Dari root clone jalankan langkah berikut satu per satu. Hentikan jika ada kegagalan.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug --max-workers=2
.\gradlew.bat assembleRelease --max-workers=2
$apk = 'app\build\outputs\apk\release\app-release.apk'
$signer = Join-Path $env:ANDROID_HOME 'build-tools\37.0.0\apksigner.bat'
& $signer verify --print-certs $apk
& $signer verify --print-certs landing\downloads\RUNTRACK-v1.4.2.apk
Get-FileHash $apk -Algorithm SHA256
```

5. Cocokkan SHA-256 sertifikat penanda tangan kedua APK. Hash file hasil build ulang bisa berbeda. Uji pemasangan di atas versi lama dengan data cadangan. Periksa profil, GPS di luar ruangan, jeda dan lanjut, pemulihan sesi, ringkasan, peta saat jaringan kembali, kartu berbagi dan ekspor GPX.

## Rilis berikutnya

Naikkan versionCode di atas 8 dan versionName di app/build.gradle.kts sebelum membuat rilis baru. Salin APK bertanda tangan ke landing/downloads dengan nama sesuai versi. Perbarui landing/version.json, tautan, ukuran, SHA-256, catatan versi dan pengumuman jeda di landing/index.html. Tinjau git diff --cached sebelum push. Jangan sertakan folder toolchain, properti lokal atau kunci.

Proyek Vercel runtrack menyajikan folder landing melalui vercel.json. Setelah push ke main, cek https://runtrack-v1.vercel.app/ dan /version.json. Unduh APK publik dan bandingkan hash dengan APK rilis. Jika deployment Git tidak berjalan, periksa koneksi proyek runtrack di Vercel.

SHA-256 APK publik versi 1.4.2 adalah `880d424bae9eb89e3c26ac179f34d01bdb989574344f9885121f2d936ce24a21`. Arsip lokal arsip-lokal.zip memuat mapping R8 untuk membaca laporan crash versi ini, catatan rilis lama dan skrip lingkungan lama. Jangan unggah arsip tersebut.
