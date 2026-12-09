# Nexora Bedrock Lite

Versi sumber: 0.5.0

Aplikasi pendamping Android (Kotlin + Jetpack Compose) yang terpisah dari Minecraft Bedrock resmi. Nexora membaca kemampuan perangkat,
menilai dukungan Vibrant Visuals berdasarkan bukti, mengelola profil grafis (rekomendasi manual), resource pack dari folder pilihanmu, dan
membuka Minecraft resmi.

**Minecraft tidak dimodifikasi, dibongkar, atau didistribusikan ulang.** Nexora tidak mengontrol renderer atau memori Minecraft,
tidak mengukur FPS Minecraft, dan tidak menjanjikan FPS tertentu.

> Status verifikasi: 465 tes logika murni dijalankan di harness JVM tiruan (lulus), tetapi kode Android/Compose **belum dikompilasi dengan Gradle** dan **belum diuji di perangkat** (lihat TESTING.md). Jangan anggap rilis siap.

## Fitur
| Area | Status |
|---|---|
| Device Analyzer (RAM, CPU, GL ES, Vulkan, **renderer GPU via EGL**, layar, penyimpanan, termal) | Diimplementasi, belum diuji di perangkat |
| Klasifikasi multi-sinyal (bukan RAM saja; renderer perangkat lunak membatasi kelas) | Diimplementasi + unit test |
| Compatibility Engine + bukti Vibrant (UNKNOWN tidak pernah dianggap didukung) | Diimplementasi + unit test |
| Database kompatibilitas v2 (klaim wajib bersumber) | Struktur diimplementasi; **isi kosong** |
| Graphics Profiles (3 bawaan, kustom, validasi, simpan, impor/ekspor, reset) | Diimplementasi + unit test |
| Resource Manager (SAF, manifest, resolusi, duplikat, impor via Minecraft, hapus terkonfirmasi) | Diimplementasi; SAF belum diuji di perangkat |
| Storage Manager (analisis + pembersihan aman) | Diimplementasi + unit test |
| Memory Advisor, Thermal Monitor, notifikasi termal | Diimplementasi; listener/notifikasi belum diuji di perangkat |
| Adaptive engine (daftar saran + ringkasan profil/render distance/Vibrant) | Diimplementasi + unit test |
| **Analisis Vibrant (0.5.0)**: kompatibilitas berbukti (versi-sadar, kesegaran bukti) terpisah dari kelayakan performa (5 kategori, tanpa skor tunggal) | Logika: unit test; layar Compose: belum dikompilasi |
| Mesin rekomendasi modular (10 kelompok; Minecraft hanya manual) dan panduan termal (bukan suhu) | Logika: unit test |
| Benchmark manual skema 2 (versi, Vibrant, render distance, pack, kemulusan) + perbandingan sesi | Logika: unit test |
| Perkiraan dampak resource pack (LOW/MODERATE/HIGH/UNKNOWN, heuristik, terpisah dari dampak terukur) | Logika: unit test |
| Frame Analyzer | **Tidak ada pengukuran FPS Minecraft** (tidak ada sumber resmi); tersedia catatan benchmark manual |
| Diagnostik (log, filter, ekspor) dan Pengaturan | Diimplementasi + unit test logika |

Peta halaman: Beranda, Perangkat, Profil, Performa (memori, termal, rekomendasi, benchmark manual), Lainnya -> Analisis Vibrant Visuals, Kompatibilitas, Sumber Daya &
Penyimpanan, Diagnostik, Pengaturan, Tentang.

## Perintah
```
./gradlew :app:testDebugUnitTest     # tes unit (pemilik)
KOTLINC_HOME=... tools/jvm-harness/run.sh   # tes logika murni tanpa Gradle (runner tiruan)
python3 tools/static_audit.py        # audit statis ringan (bukan kompilasi)
python3 tools/check_version.py       # konsistensi versi
```
Build dan APK ditangani pemilik. Gradle wrapper belum disertakan.

## Versi
Sumber tunggal: `gradle.properties` (`nexora.versionName`, `nexora.versionCode`). Lihat CHANGELOG.md.

## Dokumen
ARCHITECTURE.md, TESTING.md, CHANGELOG.md, DEVELOPMENT_PROGRESS.md, docs/COMPATIBILITY_DATA.md.

## Publikasi ke GitHub
Repo lokal belum punya remote (tidak ada jaringan/autentikasi saat pengembangan). Setelah membuat repo kosong `NexoraBedrockLite` di akunmu:
```
git remote add origin git@github.com:<akun>/NexoraBedrockLite.git
git push -u origin main
```
