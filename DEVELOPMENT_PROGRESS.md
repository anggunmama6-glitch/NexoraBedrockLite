# Development Progress

Versi: 0.5.0

## Sinkronisasi repositori
- Cabang: `main`. Remote: **tidak ada**. Push: **tidak pernah berhasil dilakukan**.
- Alasan: lingkungan pengembangan tanpa jaringan dan tanpa autentikasi (uji koneksi ke api.github.com: gagal, kode 000). Repo GitHub `NexoraBedrockLite` **belum dibuat**.
- Langkah publikasi: lihat README.md ("Publikasi ke GitHub").
- Commit kode batch 4 (urut): fix `da73389`, diagnostics/settings/storage `bc8e4c6`, resources `34150ea`, benchmark/notifikasi/ringkasan `b843976`, integrasi+UI `5521116`, handler crash `3a8e147`.
  Hanya HEAD yang diharapkan utuh; commit antara tidak dijamin bisa dikompilasi sendiri-sendiri.

## Status verifikasi (baca ini dulu)
- Tes ditulis: **465**. Dieksekusi di harness JVM tiruan (bukan Gradle/JUnit asli): **465**, lulus **465**, gagal **0**.
- Kompilasi: logika murni (subset tanpa android/ui) dikompilasi dengan kotlinc 2.5.0. Kode Android + Compose (ViewModel, UI, EGL, DeviceAnalyzer, ThermalMonitor, notifikasi, SAF): **IMPLEMENTED / NOT_VERIFIED** (belum dikompilasi, belum diuji di perangkat).
- Yang dijalankan: `tools/static_audit.py` (kurung, import internal, nama tes ganda) dan `tools/check_version.py`. Bukan bukti kompilasi.
- Telaah manual dilakukan terhadap: seluruh logika tes, MainViewModel, alur nullability/coroutine pada ViewModel baru, dan keterhubungan UI-ViewModel.

## Cacat audit sebelumnya
| Cacat | Status |
|---|---|
| A. Vibrant UNKNOWN dianggap didukung | Diperbaiki di kode: `VibrantEvidence`; profil, validator, rekomendasi, ringkasan, dan UI tunduk padanya. Tes ditulis, belum dijalankan. |
| B. GPU renderer tidak terbaca | Diimplementasi: `EglGpuInspector` (pbuffer, thread latar, rilis resource, alasan gagal). Parser dan deteksi renderer perangkat lunak punya unit test; kode EGL **belum diuji di perangkat**. |
| C. Database kompatibilitas kosong | Struktur skema 2 dengan klaim wajib bersumber. **Isi tetap kosong** (tidak ada data yang bisa diverifikasi dari sini). Semua versi = belum terverifikasi sampai diisi atau pengguna mengonfirmasi manual. |
| D. Inkonsistensi versi | Sumber tunggal `gradle.properties` (0.4.0 / 400); `tools/check_version.py` memeriksa README, CHANGELOG, PROGRESS, ARCHITECTURE. |
| E. Status GitHub | Diperiksa: tidak ada remote, tidak bisa publikasi. Lihat bagian atas. |

## Fitur batch 4 (kode ada, belum dieksekusi)
- Resource Manager (SAF, manifest, perkiraan resolusi dari sampel PNG, duplikat, kecocokan profil, impor via Minecraft, hapus terkonfirmasi).
- Storage Manager, Diagnostics (+handler crash), Settings, notifikasi termal, benchmark manual, ringkasan adaptif.
- Navigasi 5 tab + "Lainnya"; Memory Monitor dan Thermal Monitor menyatu di halaman **Performa**, Performance Diagnostics = Performa (benchmark) + Diagnostik. Bukan sepuluh halaman terpisah.

## Batasan dan kekurangan yang diketahui
- **Frame Analyzer**: tidak ada pengukuran FPS Minecraft (tidak ada sumber resmi). Hanya catatan benchmark manual; FPS UI Nexora sengaja tidak ditampilkan.
- Impor pack memakai `ACTION_VIEW` ke Minecraft; apakah Minecraft menerima URI `content://` tidak diketahui dan belum diuji. Hanya `.mcpack` yang bisa diimpor; `.mcaddon` diabaikan; folder pack tidak dipindai resolusinya.
- Android 11+ tidak mengizinkan memilih `Android/data` lewat SAF, jadi folder pack bawaan Minecraft tidak terjangkau.
- Resolusi tekstur hanya perkiraan (median sampel `textures/blocks`); arsip besar dipindai dengan batas keamanan sehingga bisa tidak lengkap.
- Notifikasi termal hanya saat proses Nexora hidup (tanpa service latar); suhu derajat tidak tersedia dari Android.
- Kembali ke Nexora dari Minecraft tidak diimplementasikan (tidak ada mekanisme resmi selain tombol back sistem).
- Pembacaan `SharedPreferences` pertama di callback termal berjalan di main thread (kecil, tetapi tidak ideal).
- Tabel profil, ambang tekanan memori, batas per-kelas perangkat adalah heuristik, belum divalidasi dengan pengukuran.
- Teks UI hardcode Bahasa Indonesia; belum ada `strings.xml`.
- Tidak ada tes UI/instrumentasi; semua ViewModel dan Compose belum teruji.
- `ThermalMonitor` memakai tipe API 29 pada properti kelas; lint bisa memberi peringatan NewApi (logika dijaga cek versi).
- Gradle wrapper tidak disertakan.

## Belum dikerjakan
- Mengisi database kompatibilitas dengan entri bersumber (butuh akses sumber resmi).
- Uji di perangkat: EGL, SAF, notifikasi, listener termal, impor ke Minecraft.
- Tes instrumentasi dan tes Compose; i18n; pemisahan halaman Memory/Thermal bila diinginkan.

## Tugas berikutnya (tepat)
1. Pemilik menjalankan `./gradlew :app:testDebugUnitTest` dan melaporkan error kompilasi/tes merah; perbaiki semuanya sebelum fitur baru.
2. Setelah build bisa jalan: uji di perangkat nyata alur GPU (halaman Perangkat), pilih folder pack (Sumber Daya), notifikasi uji (Pengaturan).
3. Isi `compat_db.json` hanya dari catatan rilis resmi (lihat docs/COMPATIBILITY_DATA.md).

## Status 0.5.0 per komponen
| Komponen | Label |
|---|---|
| Kompatibilitas, kelayakan, rekomendasi, termal (logika), benchmark, dampak pack, validator, assembler | IMPLEMENTED + UNIT_TESTED (harness tiruan) + COMPILED (kotlinc, subset murni) |
| DeviceAnalyzer (field baru), AndroidThermalMonitor, MainViewModel, semua Compose UI incl. VibrantAnalysisScreen | IMPLEMENTED, NOT_VERIFIED |
| Semua hal yang butuh perangkat fisik (EGL, SAF, notifikasi, listener termal, nilai MEDIA_PERFORMANCE_CLASS) | NOT_VERIFIED; DEVICE_VERIFIED: tidak ada |
| Pengukuran FPS Minecraft, suhu derajat, perubahan otomatis pengaturan Minecraft | NOT_SUPPORTED (tidak ada API resmi) |

Sisa pekerjaan: kompilasi Gradle + perbaikan error; uji perangkat; isi `compat_db.json` dari sumber resmi; analisis resource pack lebih dalam (duplikat CRC, deteksi zip-bomb, pemindaian folder pack) belum dibuat; tes persistensi migrasi profil tambahan.
Git: tidak ada remote; tidak ada push.
