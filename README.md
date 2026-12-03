# Nexora Bedrock Lite

Aplikasi pendamping Android (Kotlin + Jetpack Compose) yang terpisah dari Minecraft Bedrock resmi.
Fungsinya membaca kemampuan perangkat, menilai kompatibilitas Vibrant Visuals secara jujur, dan membuka Minecraft resmi.

**Minecraft tidak dimodifikasi, dibongkar, atau didistribusikan ulang.** Nexora tidak mengontrol renderer atau memori Minecraft
dan tidak menjanjikan FPS tertentu.

## Status (v0.1.0, batch 1 dari roadmap 1.0.0)

| Modul | Status |
|---|---|
| Device Analyzer (RAM, CPU, GL ES, Vulkan, layar, penyimpanan, termal) | Diimplementasi |
| Klasifikasi perangkat (multi-sinyal, bukan RAM saja) | Diimplementasi + unit test |
| Compatibility Engine + database versi yang bisa diperbarui | Diimplementasi + unit test |
| Minecraft Launch Manager (deteksi + buka lewat intent) | Diimplementasi |
| Dashboard: Beranda, Perangkat, Kompatibel, Tentang | Diimplementasi |
| GPU renderer string | Belum (butuh konteks GL) |
| Graphics Profiles, Resource Manager, Memory/Thermal/Frame/Storage | Belum, lihat `DEVELOPMENT_PROGRESS.md` |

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
