# Camera GPS Pro

Aplikasi kamera Android native yang menyimpan koordinat GPS, akurasi lokasi, dan waktu pada foto serta metadata EXIF.

## Fitur

- Preview dan pengambilan foto dengan CameraX
- Kamera belakang dan depan
- Pembaruan lokasi akurat dari Google Location Services
- Overlay koordinat dan waktu pada foto
- Bunyi klik setelah pengambilan gambar berhasil
- Watermark koordinat dan waktu di kanan bawah yang mengikuti orientasi foto
- Metadata GPS dan tanggal pada EXIF
- Penyimpanan otomatis ke `Pictures/CameraGpsPro`
- Permintaan izin kamera dan lokasi

## Persyaratan

- Android 8.0 atau lebih baru (API 26+)
- JDK 17
- Android SDK 35

## Build

```bash
./gradlew assembleRelease
```

APK rilis tersedia di `app/build/outputs/apk/release/app-release-unsigned.apk`.

## Rilis dan pembaruan otomatis

1. Tambahkan `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, dan `ANDROID_KEY_PASSWORD` ke GitHub Actions secrets.
2. Buat dan push tag rilis, misalnya `v1.1.0`.
3. Workflow akan membuat APK `CameraGpsPro-v1.1.0.apk`, menerbitkan GitHub Release, dan menaikkan `versionCode` dari nomor run workflow.
4. Instal versi awal APK sekali secara manual. Aplikasi akan memeriksa GitHub Release terbaru saat dibuka dan membuka installer Android ketika versi baru tersedia.

Keystore yang sama harus digunakan untuk semua rilis agar Android mengizinkan pembaruan aplikasi. Pada Android modern, aktifkan izin instal aplikasi tidak dikenal untuk aplikasi ini jika diminta oleh sistem.
