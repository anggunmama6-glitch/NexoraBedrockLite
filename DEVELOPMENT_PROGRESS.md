# Development Progress

## Batch 1 (target rilis 1.0.0) - commit kode: 50f54d1

### Selesai
- Scaffold proyek (Gradle Kotlin DSL, satu modul `app` dengan paket per fitur).
- Device Analyzer: RAM, CPU core, SoC (API 31+), OpenGL ES, Vulkan level, resolusi, refresh rate, penyimpanan, status termal. Nilai tak terukur memakai `Measured.Unavailable`.
- DeviceClassifier: skor dari RAM + CPU + API grafis, batas kelas oleh RAM, tingkat keyakinan.
- Compatibility Engine: ketersediaan di versi (dari database) dipisah dari prakiraan performa (heuristik). Versi tidak dikenal = UNKNOWN.
- CompatDatabase + parser JSON (`assets/compat_db.json`, sengaja kosong).
- Minecraft Launch Manager: deteksi paket resmi, versi, petunjuk installer, buka lewat intent.
- UI Compose: Beranda, Perangkat, Kompatibel, Tentang (semua tombol berfungsi: Buka Minecraft, Ukur ulang, Tutup, navigasi).

### File utama
`device/*`, `compat/*`, `launch/MinecraftLaunchManager.kt`, `MainViewModel.kt`, `ui/*`, `assets/compat_db.json`

### Tes yang ditulis
DeviceClassifierTest (7), CompatibilityEngineTest (12), CompatDatabaseParserTest (5).

### Tes yang dijalankan
**Belum ada yang dijalankan.** Lingkungan kerja tidak punya kotlinc/Gradle dan tidak punya akses jaringan. Kode juga belum pernah dikompilasi,
jadi error kompilasi kecil mungkin masih ada. Tes perlu dijalankan pemilik: `./gradlew :app:testDebugUnitTest`.

### Masalah yang diketahui
- Belum dikompilasi (lihat di atas).
- GPU renderer belum terbaca (perlu EGL/GL context).
- Teks UI masih hardcode Bahasa Indonesia (belum di strings.xml).
- Repo GitHub belum dibuat/di-push (tidak ada jaringan/autentikasi di lingkungan ini).

### Berikutnya
Batch 2 (1.1.0): Graphics Profile Manager (model profil, validasi, simpan/muat, impor/ekspor, reset) + tes persistensi.
Tugas pertama: model `GraphicsProfile` dan `ProfileValidator` sebagai logika murni beserta tesnya.
