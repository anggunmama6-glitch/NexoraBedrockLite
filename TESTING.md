# TESTING

## Status eksekusi (jujur)
| Kategori | Jumlah |
|---|---|
| A. Tes ditulis (`@Test`) | **465** |
| B. Dieksekusi (harness JVM tiruan, BUKAN Gradle/JUnit asli) | **465** |
| C. Lulus | **465** |
| D. Gagal | **0** |
| E. Tidak dieksekusi | **0** (di harness); kode Android/Compose tidak punya tes |

Alasan: tidak ada Android SDK/Gradle. Tes dijalankan lewat `tools/jvm-harness` (subset murni, runner dan org.json tiruan). Kode `android.*`, Compose, ViewModel, EGL, SAF, notifikasi, dan listener termal tidak dikompilasi di sini dan belum pernah
dijalankan di perangkat.

## Yang benar-benar dijalankan
- `tools/jvm-harness/run.sh`: 465/465 lulus (tiruan; uji mutasi menunjukkan tes sensitif terhadap perubahan logika).
- `python3 tools/static_audit.py`: kurung seimbang, import internal ter-resolve, tidak ada nama tes ganda. **Bukan bukti kompilasi.**
- `python3 tools/check_version.py`: konsistensi versi.
- Telaah manual: tiap tes ditelusuri terhadap kode (nilai ambang, urutan, nama unik). Ini bukan eksekusi.

## Menjalankan (di sisi pemilik)
```
./gradlew :app:testDebugUnitTest
```
Semua tes adalah unit test JVM (JUnit4 + `org.json:json` untuk JSON). `TemporaryFolder` dipakai untuk tes berkas;
tes symlink memakai `assumeTrue` bila sistem berkas tidak mendukungnya.

## Inventaris tes (per kelas, hasil eksekusi harness)
| Kelas | Jumlah |
|---|---|
| `advisor.AdaptiveRecommenderTest` | 26 |
| `advisor.AdaptiveSummarizerTest` | 12 |
| `advisor.MemoryAdvisorTest` | 9 |
| `advisor.ThermalAndHistoryTest` | 8 |
| `advisor.ThermalGuidanceTest` | 15 |
| `advisor.ThermalNotificationPolicyTest` | 8 |
| `analysis.AnalysisTextTest` | 4 |
| `analysis.VibrantAnalysisTest` | 7 |
| `benchmark.BenchmarkAnalysisTest` | 6 |
| `benchmark.BenchmarkRepositoryTest` | 9 |
| `benchmark.BenchmarkSchema2Test` | 5 |
| `benchmark.BenchmarkValidatorTest` | 8 |
| `benchmark.SessionAnalysisTest` | 8 |
| `compat.CompatDatabaseParserTest` | 8 |
| `compat.CompatSourcesTest` | 13 |
| `compat.CompatibilityEngineTest` | 12 |
| `compat.CompatibilityIntelligenceTest` | 26 |
| `compat.DeviceOutlookTest` | 2 |
| `compat.VibrantEvidenceTest` | 8 |
| `device.DeviceClassifierTest` | 10 |
| `device.DeviceEvidenceTest` | 11 |
| `device.GpuInfoParserTest` | 6 |
| `diagnostics.DiagnosticsTest` | 15 |
| `profiles.BuiltInProfilesTest` | 14 |
| `profiles.FileProfileStoreTest` | 10 |
| `profiles.ProfileJsonTest` | 15 |
| `profiles.ProfileManagerTest` | 33 |
| `profiles.ProfileValidatorTest` | 17 |
| `recommend.RecommendationEngineTest` | 41 |
| `resources.PackAnalysisTest` | 3 |
| `resources.PackImpactTest` | 6 |
| `resources.PackManifestParserTest` | 7 |
| `resources.PngAndResolutionTest` | 3 |
| `resources.ZipPackInspectorTest` | 9 |
| `settings.SettingsRepositoryTest` | 6 |
| `storage.StorageManagerTest` | 11 |
| `suitability.VibrantSuitabilityAnalyzerTest` | 54 |
| `TOTAL` | 465 |

## Cakupan
Tercakup oleh unit test (logika murni): klasifikasi perangkat, parser GPU, mesin kompatibilitas dan bukti Vibrant, parser database,
validasi/persistensi/migrasi/impor-ekspor profil, rekomendasi dan ringkasan adaptif, memory advisor, riwayat dan kebijakan notifikasi termal,
analisis penyimpanan dan pembersihan, parser manifest/zip/PNG, analisis pack, diagnostik, pengaturan, benchmark manual.

**Tidak** tercakup (butuh perangkat/instrumentasi): `EglGpuInspector`, `DeviceAnalyzer`, `MinecraftLaunchManager`, `SafPackScanner`,
`ThermalMonitor` (Android), `ThermalNotifier`, semua ViewModel dan Compose UI, pembacaan SharedPreferences nyata.
