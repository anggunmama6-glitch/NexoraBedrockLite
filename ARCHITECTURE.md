# ARCHITECTURE

Versi: 0.5.0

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

## Tambahan 0.5.0
| Paket | Tanggung jawab |
|---|---|
| `compat` (diperluas) | `CompatibilityIntelligence` -> `CompatibilityVerdict` (7 status, asal bukti, kesegaran, perlu-periksa-ulang), `CompatSources` (penggabungan sumber; konflik -> UNKNOWN), DB skema 3 (bukti wajib; skema 1-2 tetap terbaca) |
| `suitability` | `VibrantSuitabilityAnalyzer`: kategori dari tabel aturan eksplisit (bukan skor), 3 kondisi (CURRENT/FRESH_SESSION/SUSTAINED), observasi menggeser maksimal satu langkah dan tidak melewati BLOCKER |
| `advisor` (diperluas) | `ThermalGuidanceEngine` (status 0..6 -> Normal/Sedang/Serius/Kritis; API<29 = tidak tersedia; tidak pernah menyebut derajat), `ThermalMonitor` Android (listener API 29, idempoten) |
| `recommend` | `RecommendationEngine` + 10 modul; invarian: tindakan menarget Minecraft selalu MANUAL |
| `benchmark` (diperluas) | skema 2, migrasi dari 1, `SessionAnalysis` (perbandingan, faktor pengganggu, `VibrantObservations`, `ObservedTradeoff`) |
| `resources` (diperluas) | `PackImpactAnalyzer`: empat lapis dipisah (ukuran, tekstur, perkiraan, dampak terukur = selalu kosong) |
| `analysis` | `VibrantAnalysisAssembler` (dua tahap: core -> rekomendasi), `SuitabilityInputFactory`, `AnalysisText` |

Ambang heuristik pack: sisi tekstur >256px = HIGH; 129..256 = MODERATE; <=128 = LOW; berkas >=150MB menaikkan LOW ke MODERATE; ukuran
saja paling tinggi MODERATE. Ambang kelayakan: RAM <=2GB sangat bermasalah, 3GB bermasalah, 4GB netral, >=5GB baik; RAM tersedia <10% penghalang;
status termal 2 = masalah, >=3 = penghalang; renderer perangkat lunak atau hanya GLES2 = penghalang. Semua ambang adalah heuristik Nexora, belum divalidasi pengukuran.
Alur: `MainViewModel.withVibrantCore()` menghitung ulang analisis saat perangkat, termal, atau benchmark berubah; sumber tunggal `VibrantEvidence` lama diturunkan dari verdict.
