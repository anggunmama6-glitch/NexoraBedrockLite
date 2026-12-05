# ARCHITECTURE

Versi: 0.4.0

Nexora Bedrock Lite adalah aplikasi Android terpisah (Kotlin, Jetpack Compose, satu modul `app`, paket per fitur). Minecraft resmi tidak
dimodifikasi; Nexora hanya memakai API Android publik dan akses berkas yang diizinkan pengguna.

## Paket
| Paket | Tanggung jawab | Android-bergantung |
|---|---|---|
| `device` | `DeviceAnalyzer`, `DeviceClassifier` (multi-sinyal), `GpuInfo`+`EglGpuInspector`, `Measured` (terukur vs tidak tersedia) | sebagian |
| `compat` | `CompatibilityEngine`, `VibrantEvidence`, `CompatDatabase` v2 (klaim wajib bersumber) | tidak |
| `launch` | deteksi paket dan peluncuran lewat intent | ya |
| `profiles` | profil bawaan/kustom, validator, JSON+migrasi, `ProfileManager` transaksional | tidak |
| `advisor` | memori, termal, `AdaptiveRecommender`, `AdaptiveSummarizer`, kebijakan notifikasi | sebagian |
| `benchmark` | catatan observasi manual dan analisisnya | tidak |
| `resources` | manifest, inspeksi zip/PNG, analisis pack, pemindai SAF | sebagian |
| `storage` | analisis dan pembersihan area milik Nexora | tidak |
| `diagnostics` | log terstruktur, penyamaran, sink berkas | tidak |
| `settings` | pengaturan di key-value store | sebagian |
| `ui` | layar Compose | ya |

Logika keputusan sengaja berada di kelas murni (mudah diuji); kelas Android hanya membaca API sistem lalu menyerahkan data ke logika murni.

## Aliran data
`DeviceAnalyzer` (thread latar) -> `DeviceClassifier` -> `CompatibilityEngine` (+ konfirmasi pengguna dari Settings) -> `VibrantEvidence`
-> `DeviceContext` -> profil bawaan, validator, rekomendasi, ringkasan. `MainViewModel` memegang `UiState`; ViewModel terpisah dibuat
malas untuk Sumber Daya, Diagnostik, dan Pengaturan agar startup ringan.

## Aturan kebenaran data
1. `Measured.Unavailable(reason)` untuk data yang tidak terbaca; tidak ada nilai pengganti.
2. Vibrant Visuals hanya disarankan aktif bila `VibrantEvidence` positif (database bersumber, atau konfirmasi manual pengguna untuk versi persis yang terpasang) dan data perangkat cukup.
3. Nexora tidak mengukur FPS Minecraft. Angka FPS hanya input manual dan disimpan terpisah dari suhu/RAM yang diukur Nexora.
4. Semua nilai profil adalah rekomendasi manual; Nexora tidak menulis ke pengaturan atau berkas internal Minecraft.
5. Klaim kompatibilitas tanpa `source` + `verifiedOn` ditolak parser.

## Keamanan data pengguna
- Resource pack: hanya folder pilihan pengguna (SAF), hanya anak langsung folder; hapus pack butuh konfirmasi eksplisit.
- Storage: hanya `filesDir`/`cacheDir` Nexora; `CONFIG` tidak pernah dihapus; symlink tidak diikuti; pembersihan butuh konfirmasi.
- Log: path, URI, email, dan token disamarkan; ukuran dibatasi; kegagalan log tidak pernah melempar.
- Penulisan konfigurasi: tulis-ke-temp lalu pindah (atomik bila didukung); berkas rusak dicadangkan, bukan ditimpa diam-diam.

## Threading dan siklus hidup
IO/pemindaian/EGL berjalan di `Dispatchers.IO`/`Default`; EGL dibuat dan dilepas dalam satu panggilan. Pengambilan sampel memori dan penyegaran
log hanya berjalan saat halamannya terlihat (`LaunchedEffect`). `ThermalMonitor` dibuat di `MainViewModel` dan dilepas di `onCleared`.
Tidak ada service latar; notifikasi termal hanya muncul saat proses Nexora hidup.

## Batasan yang disengaja
Tidak ada API resmi untuk: mengukur FPS Minecraft, membaca suhu derajat, mengubah pengaturan grafis Minecraft, atau kembali ke Nexora
secara paksa dari Minecraft. Fitur-fitur itu tidak diimplementasikan dan tidak diklaim.
