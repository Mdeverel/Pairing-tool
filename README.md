# Pairing Tool

Aplikasi Android (Kotlin + Jetpack Compose) untuk pairing perangkat terdekat tanpa kode dan tanpa server,
memakai Google Nearby Connections (`P2P_CLUSTER`).

- Temukan perangkat di sekitar, lalu pilih Lanjutkan atau Tidak
- Konfirmasi kode verifikasi yang sama di kedua layar
- Hingga 6 perangkat terhubung, dengan chat grup
- Foreground service agar tetap aktif di latar belakang

## Menjalankan
1. Buka folder ini di Android Studio dan tunggu Gradle sync.
2. Jalankan di minimal dua ponsel Android sungguhan (butuh Google Play Services).

Persyaratan: minSdk 26, JDK 17.

## Build APK otomatis
Setiap push ke `main` menjalankan GitHub Actions. Unduh `app-debug.apk` dari tab **Actions**, bagian **Artifacts**.
