# JVM harness (pengganti sementara Gradle)

Dibuat karena lingkungan pengembangan tidak punya Android SDK/Gradle. Harness ini:
- mengompilasi hanya berkas yang **tidak** mengimpor `android.*`/`androidx.*` dan bukan `ui/` (logika murni);
- menjalankan seluruh tes dengan **runner tiruan JUnit4** dan **tiruan org.json** (`shim/`), bukan pustaka aslinya.

Artinya hasilnya bukti bahwa logika murni kompilasi dan lulus tes pada JVM biasa, **bukan** bukti bahwa proyek Gradle/Android
terkompilasi. `org.json` asli Android sedikit berbeda (mis. `getString` melakukan koersi). Tetap jalankan `./gradlew :app:testDebugUnitTest`.

Pemakaian: `KOTLINC_HOME=/path/kotlinc ./run.sh [filter-kelas]`
