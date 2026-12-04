# Nexora Bedrock Lite

Aplikasi pendamping Android (Kotlin + Jetpack Compose) yang terpisah dari Minecraft Bedrock resmi.
Fungsinya membaca kemampuan perangkat, menilai kompatibilitas Vibrant Visuals secara jujur, dan membuka Minecraft resmi.

**Minecraft tidak dimodifikasi, dibongkar, atau didistribusikan ulang.** Nexora tidak mengontrol renderer atau memori Minecraft
dan tidak menjanjikan FPS tertentu.

## Status (v0.3.0 sumber; belum pernah dikompilasi, lihat DEVELOPMENT_PROGRESS.md)

| Modul | Status |
|---|---|
| Device Analyzer | Diimplementasi |
| Klasifikasi perangkat (multi-sinyal) | Diimplementasi + unit test |
| Compatibility Engine + database versi | Diimplementasi + unit test |
| Minecraft Launch Manager | Diimplementasi |
| Graphics Profile Manager (3 profil bawaan, profil kustom, validasi, simpan, impor/ekspor, reset) | Diimplementasi + unit test |
| Memory Advisor (sampel berkala, tekanan memori, tips) | Diimplementasi + unit test |
| Thermal Monitor (status resmi Android, riwayat perubahan) | Diimplementasi + unit test logika; listener Android belum diuji |
| Adaptive Performance Engine (rekomendasi berbasis aturan) | Diimplementasi + unit test |
| Dashboard: Beranda, Perangkat, Kompatibel, Profil, Performa, Tentang | Diimplementasi |
| GPU renderer string | Belum |
| Frame Analyzer, Storage Manager, Resource Manager | Belum |
| Diagnostics/Logging, halaman Settings, notifikasi termal | Belum |

Nexora **tidak bisa menerapkan** pengaturan ke Minecraft (tidak ada API resmi). Profil dan rekomendasi adalah saran
yang diatur manual oleh pengguna; halaman Profil menampilkan panduan langkahnya.

## Catatan kejujuran data
- Nilai yang tidak bisa diukur ditampilkan sebagai "Tidak tersedia" beserta alasannya.
- `assets/compat_db.json` sengaja kosong. Isi hanya dari catatan rilis resmi Mojang. Versi yang tidak ada di database
  ditampilkan sebagai "Belum terverifikasi".
- "Prakiraan performa" adalah heuristik Nexora, bukan persyaratan resmi Mojang.

## Build
Konfigurasi Gradle di repo ini hanya titik awal; build dan pembuatan APK ditangani pemilik proyek.
Gradle wrapper belum disertakan (`gradle wrapper` dari mesin pemilik).

## Publikasi ke GitHub
```
git remote add origin git@github.com:<akun>/NexoraBedrockLite.git
git push -u origin main
```
