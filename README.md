# Camera GPS Pro

Aplikasi kamera Android native yang menyimpan koordinat GPS, akurasi lokasi, dan waktu pada foto serta metadata EXIF.

## Fitur

- Preview dan pengambilan foto dengan CameraX
- Kamera belakang dan depan
- Pembaruan lokasi akurat dari Google Location Services
- Overlay koordinat dan waktu pada foto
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
