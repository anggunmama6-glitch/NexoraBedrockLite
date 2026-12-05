# TESTING

## Status eksekusi (jujur)
| Kategori | Jumlah |
|---|---|
| A. Tes ditulis (`@Test`) | **274** |
| B. Tes dieksekusi | **0** |
| C. Tes lulus | **0** (tidak ada yang dijalankan) |
| D. Tes gagal | **0** (tidak ada yang dijalankan) |
| E. Tes tidak dieksekusi | **274** |

Alasan: lingkungan pengembangan hanya memiliki git dan JDK; tidak ada kotlinc/Gradle dan tidak ada jaringan, sehingga kode
**belum pernah dikompilasi**. Semua kode `android.*`, Compose, EGL, SAF, notifikasi, dan listener termal juga belum pernah
dijalankan di perangkat.

## Yang benar-benar dijalankan
- `python3 tools/static_audit.py`: kurung seimbang, import internal ter-resolve, tidak ada nama tes ganda. **Bukan bukti kompilasi.**
- `python3 tools/check_version.py`: konsistensi versi.
- Telaah manual: tiap tes ditelusuri terhadap kode (nilai ambang, urutan, nama unik). Ini bukan eksekusi.

## Menjalankan (di sisi pemilik)
```
./gradlew :app:testDebugUnitTest
```
Semua tes adalah unit test JVM (JUnit4 + `org.json:json` untuk JSON). `TemporaryFolder` dipakai untuk tes berkas;
tes symlink memakai `assumeTrue` bila sistem berkas tidak mendukungnya.

## Inventaris tes
| Berkas | Jumlah |
|---|---|
| `advisor/AdaptiveRecommenderTest.kt` | 26 |
| `advisor/AdaptiveSummarizerTest.kt` | 12 |
| `advisor/MemoryAdvisorTest.kt` | 9 |
| `advisor/ThermalAndHistoryTest.kt` | 8 |
| `advisor/ThermalNotificationPolicyTest.kt` | 8 |
| `benchmark/BenchmarkTest.kt` | 23 |
| `compat/CompatDatabaseParserTest.kt` | 8 |
| `compat/CompatibilityEngineTest.kt` | 22 |
| `device/DeviceClassifierTest.kt` | 10 |
| `device/GpuInfoParserTest.kt` | 6 |
| `diagnostics/DiagnosticsTest.kt` | 15 |
| `profiles/BuiltInProfilesTest.kt` | 14 |
| `profiles/FileProfileStoreTest.kt` | 10 |
| `profiles/ProfileJsonTest.kt` | 15 |
| `profiles/ProfileManagerTest.kt` | 33 |
| `profiles/ProfileValidatorTest.kt` | 16 |
| `resources/PackInspectionTest.kt` | 22 |
| `settings/SettingsRepositoryTest.kt` | 6 |
| `storage/StorageManagerTest.kt` | 11 |

## Cakupan
Tercakup oleh unit test (logika murni): klasifikasi perangkat, parser GPU, mesin kompatibilitas dan bukti Vibrant, parser database,
validasi/persistensi/migrasi/impor-ekspor profil, rekomendasi dan ringkasan adaptif, memory advisor, riwayat dan kebijakan notifikasi termal,
analisis penyimpanan dan pembersihan, parser manifest/zip/PNG, analisis pack, diagnostik, pengaturan, benchmark manual.

**Tidak** tercakup (butuh perangkat/instrumentasi): `EglGpuInspector`, `DeviceAnalyzer`, `MinecraftLaunchManager`, `SafPackScanner`,
`ThermalMonitor`, `ThermalNotifier`, semua ViewModel dan Compose UI, pembacaan SharedPreferences nyata.
