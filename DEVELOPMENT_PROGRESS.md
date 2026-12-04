# Development Progress

Commit kode terakhir yang tercatat di sini: Batch 1 `50f54d1`, Batch 2 `da504ef`, Batch 3 `df214ad`.

## Status verifikasi (baca ini dulu)
- **Tidak ada kode yang pernah dikompilasi dan tidak ada tes yang pernah dijalankan.** Lingkungan kerja hanya punya git + JDK;
  tidak ada kotlinc/Gradle dan tidak ada jaringan (uji koneksi ke api.github.com: gagal, kode 000).
- Yang benar-benar dijalankan: `python3 tools/static_audit.py` (kurung seimbang, import internal ter-resolve, tidak ada nama tes ganda).
  Hasil terakhir: 38 berkas, 0 masalah. Ini bukan pengganti kompiler.
- Tiap tes ditelusuri manual terhadap kode (nilai ambang, urutan id, nama unik, dsb.), tetapi itu juga bukan eksekusi.
- Jalankan di sisi pemilik: `./gradlew :app:testDebugUnitTest`. Kalau ada error kompilasi atau tes merah, kirim lognya.

## Batch 1 (1.0.0)
Device Analyzer, DeviceClassifier, Compatibility Engine + database (kosong sengaja), Launch Manager, dashboard dasar.

## Batch 2 (1.1.0) - Graphics Profile Manager
Selesai (kode + tes, belum dieksekusi):
- Model: `GraphicsSettings`, `GraphicsProfile`, `DeviceContext`. Semua nilai adalah **rekomendasi manual**, tidak ada kunci konfigurasi internal Minecraft.
- 3 profil bawaan (Balanced, Performance, Visual Priority) dibuat dari konteks perangkat; Vibrant tidak pernah disarankan bila versi game tidak punya atau perangkat tidak mampu.
- Profil kustom: buat, edit, salin, reset (ke nilai Balanced perangkat), hapus (dengan dialog konfirmasi), maksimal 20.
- Validasi: ERROR memblokir (nama, id, rentang render distance 2-96, resolusi tekstur), WARNING hanya saat ada konteks perangkat.
- Penyimpanan: berkas JSON di filesDir, tulis atomik; transaksional (gagal simpan = state memori tidak berubah); berkas rusak dicadangkan ke `profiles.json.corrupt` lalu kembali ke bawaan; profil tidak valid di berkas dibuang dan dilaporkan jumlahnya.
- Impor/ekspor: format `nexora-profile` per profil lewat Storage Access Framework; impor selalu jadi profil kustom baru dengan id baru dan nama unik, tidak pernah menimpa; batas ukuran 64 KB.
- Migrasi: kerangka versi skema sudah ada dan diuji dengan langkah buatan, tetapi **belum ada langkah migrasi nyata** karena baru ada skema 1. Skema lebih baru ditolak.
- Reset: per profil kustom dan "Reset semua" (konfirmasi).
- UI: halaman Profil dengan editor, panduan terapkan manual, dan kartu profil aktif di Beranda.

## Batch 3 (1.2.0 sebagian) - Memory Advisor, Thermal Monitor, Adaptive Engine
Selesai (kode + tes, belum dieksekusi):
- MemoryAdvisor: tekanan memori dari persentase RAM tersedia + flag low-memory sistem; data hilang = UNKNOWN (tidak dikarang). Sampel hanya diambil tiap 3 detik saat halaman Performa terlihat. Riwayat 60 sampel, termasuk heap Nexora sendiri.
- ThermalMonitor: pendengar resmi `PowerManager` (API 29+); riwayat hanya mencatat perubahan status. Suhu derajat ditandai "Tidak tersedia".
- AdaptiveRecommender: aturan berbasis termal, memori, perangkat, dan profil aktif; tidak menyarankan penurunan kualitas tanpa alasan terukur, dan menawarkan naik ke Balanced bila perangkat kuat dan tenang. Saran profil bisa dipilih satu ketukan, penerapannya tetap manual.
- Nexora tidak menghentikan aplikasi lain, tidak mengubah frekuensi CPU/GPU, tidak mengatur heap Minecraft.

## Tes yang ditulis (jumlah `@Test`)
Total 142: AdaptiveRecommender 16, MemoryAdvisor 9, ThermalAndHistory 8, CompatDatabaseParser 5, CompatibilityEngine 14 (termasuk DeviceOutlook),
DeviceClassifier 7, BuiltInProfiles 11, FileProfileStore 10 (termasuk ProfileIo), ProfileJson 15, ProfileManager 33, ProfileValidator 14.

## Masalah dan risiko yang diketahui
- Belum dikompilasi: kemungkinan ada error kompilasi kecil (inferensi tipe, API Compose), terutama di UI.
- `ThermalMonitor` memakai tipe API 29 di properti kelas; lint mungkin memberi peringatan NewApi untuk minSdk 26 (logika sudah dijaga cek versi).
- Tidak ada tes UI/instrumentasi; perilaku SAF (impor/ekspor), listener termal, dan pembacaan perangkat nyata belum pernah diuji di perangkat.
- GPU renderer belum terbaca (butuh konteks GL).
- Teks UI masih hardcode Bahasa Indonesia (belum strings.xml).
- Nilai tabel profil (render distance, resolusi per kelas) dan ambang tekanan memori adalah heuristik awal, belum divalidasi dengan pengukuran.
- Database kompatibilitas kosong: dukungan Vibrant per versi akan selalu "Belum terverifikasi" sampai diisi dari catatan rilis resmi.
- Repo GitHub belum dibuat/di-push (tidak ada jaringan dan autentikasi di lingkungan ini). Perintah: lihat README.

## Belum dikerjakan (roadmap)
- 1.2.0 sisa: notifikasi peringatan termal.
- 1.3.0: Frame Analyzer (hanya bila ada sumber ukur resmi; FPS UI Nexora tidak boleh dipakai sebagai FPS Minecraft), Performance Diagnostics, Storage Manager.
- 1.1.0 sisa: Resource Manager (butuh akses penyimpanan yang diizinkan pengguna).
- Diagnostics & Logging, Settings, GPU renderer, i18n.

## Tugas berikutnya (tepat)
Setelah pemilik memastikan build dan tes: perbaiki error yang muncul. Lalu mulai Storage Manager sebagai logika murni
(analisis ukuran cache Nexora, pembersihan berkas sementara dengan konfirmasi, tes dengan TemporaryFolder).
