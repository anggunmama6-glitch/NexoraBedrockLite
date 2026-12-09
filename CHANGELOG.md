# Changelog

Format: SemVer. Sumber tunggal versi: `gradle.properties` (`nexora.versionName`, `nexora.versionCode`).
Semua entri berarti "versi **sumber**": belum ada build, tes, atau rilis terverifikasi (lihat TESTING.md).

## [0.5.0]
### Ditambahkan
- Intelijen kompatibilitas Vibrant (7 status, versi-sadar, kesegaran bukti, penggabungan sumber, DB skema 3) dan analisis kelayakan performa terpisah (5 kategori, bukti, keyakinan, risiko, penyesuaian, informasi hilang).
- Laporan bukti perangkat (sumber + keandalan), field baru: mode hemat daya, flag RAM rendah, media performance class, versi Vulkan.
- Mesin rekomendasi modular 10 kelompok; panduan termal (status Android, bukan suhu); perkiraan dampak resource pack.
- Benchmark manual skema 2 + migrasi, perbandingan sesi, ringkasan observasi; layar Compose "Analisis Vibrant Visuals" (Indonesia).
- Peringatan validator profil `VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY`; profil Performance mempertahankan Vibrant bila perangkat dinilai mampu.
- `tools/jvm-harness` (runner tiruan tanpa Gradle).
### Diubah
- Callback termal tidak lagi membaca SharedPreferences di main thread.
- Versi 0.5.0 / kode 500.
### Batasan
- Kode Android/Compose belum dikompilasi dengan Gradle dan belum diuji di perangkat. Database kompatibilitas tetap kosong.

## [0.4.0] - batch 4
### Diperbaiki (temuan audit sebelumnya)
- Vibrant Visuals berstatus UNKNOWN tidak lagi diperlakukan sebagai didukung. Rekomendasi aktif hanya diberikan pada bukti positif (`VibrantEvidence`).
- Renderer GPU dibaca dari driver lewat konteks OpenGL ES off-screen (EGL), dengan alasan jelas saat gagal. Renderer perangkat lunak membatasi kelas perangkat ke Entry.
- Database kompatibilitas menjadi skema 2: klaim true/false wajib punya `source` (https) dan `verifiedOn`. Skema 1 dimigrasikan dengan membuang klaim tanpa sumber. Isi tetap kosong (tidak ada data yang bisa diverifikasi).
- Versi disatukan di `gradle.properties`; `tools/check_version.py` memeriksa konsistensi README/CHANGELOG/PROGRESS/ARCHITECTURE.
### Ditambahkan
- Resource Manager (SAF): pindai folder pilihan pengguna, metadata manifest, ukuran, perkiraan resolusi tekstur, deteksi duplikat, kecocokan dengan profil, impor lewat Minecraft, hapus dengan konfirmasi.
- Storage Manager: analisis area milik Nexora, peringatan ruang, pembersihan aman (symlink tidak diikuti, konfigurasi tidak pernah dihapus).
- Diagnostics: log terstruktur dengan penyamaran data sensitif, batas ukuran, filter, ekspor, tidak pernah melempar.
- Pengaturan: notifikasi termal (izin Android 13+, throttling, notifikasi pemulihan), tingkat log.
- Catatan benchmark manual (FPS Minecraft tidak bisa diukur; angka FPS hanya input pengguna, dipisah dari nilai terukur).
- Ringkasan adaptif (profil, render distance, tekstur, Vibrant) yang konsisten dengan daftar saran; saran berdasarkan observasi manual.
- Navigasi: 5 tab + halaman "Lainnya".

## [0.3.0] - batch 3
- Memory Advisor, Thermal Monitor (status resmi Android), rekomendasi adaptif berbasis aturan, halaman Performa.

## [0.2.0] - batch 2
- Graphics Profile Manager: profil bawaan, profil kustom, validasi, penyimpanan atomik, impor/ekspor, reset.

## [0.1.0] - batch 1
- Scaffold, Device Analyzer, Compatibility Engine, Launch Manager, dashboard awal.

Catatan: sebelum batch 4, `build.gradle.kts` masih berisi 0.1.0 sementara README menyebut 0.3.0 (inkonsistensi yang kini diperbaiki).
