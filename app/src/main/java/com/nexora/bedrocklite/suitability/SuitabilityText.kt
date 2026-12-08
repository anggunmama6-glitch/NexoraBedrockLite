package com.nexora.bedrocklite.suitability

/** Teks Indonesia untuk hasil analisis. Dipisah dari logika agar logika tetap murni dan teks bisa dites kelengkapannya. */
object SuitabilityText {
    fun category(c: SuitabilityCategory) = when (c) {
        SuitabilityCategory.RECOMMENDED -> "Direkomendasikan"
        SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS -> "Direkomendasikan dengan penyesuaian"
        SuitabilityCategory.BORDERLINE -> "Batas (belum pasti lancar)"
        SuitabilityCategory.NOT_RECOMMENDED -> "Tidak direkomendasikan"
        SuitabilityCategory.INSUFFICIENT_DATA -> "Data belum cukup"
    }

    fun categoryMeaning(c: SuitabilityCategory) = when (c) {
        SuitabilityCategory.RECOMMENDED -> "Dari bukti yang terbaca, perangkat ini kemungkinan mampu menjalankan Vibrant Visuals. Ini perkiraan, bukan jaminan FPS."
        SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS -> "Kemungkinan mampu, tetapi ada faktor yang sebaiknya disesuaikan lebih dulu (lihat daftar penyesuaian)."
        SuitabilityCategory.BORDERLINE -> "Bisa jalan atau tidak, tergantung penyesuaian. Coba penyesuaian dulu dan catat hasilnya di benchmark manual."
        SuitabilityCategory.NOT_RECOMMENDED -> "Dengan kondisi yang terbaca, Vibrant Visuals kecil kemungkinan lancar. Keputusan akhir tetap di tanganmu."
        SuitabilityCategory.INSUFFICIENT_DATA -> "Informasi perangkat yang terbaca terlalu sedikit untuk menilai. Nexora tidak menebak."
    }

    fun condition(c: UsageCondition) = when (c) {
        UsageCondition.CURRENT -> "Kondisi sekarang"
        UsageCondition.FRESH_SESSION -> "Awal sesi (perangkat dingin, aplikasi lain ditutup)"
        UsageCondition.SUSTAINED -> "Sesi panjang"
    }

    fun confidence(c: EvidenceConfidence) = when (c) {
        EvidenceConfidence.LOW -> "Rendah"
        EvidenceConfidence.MEDIUM -> "Sedang"
        EvidenceConfidence.HIGH -> "Tinggi"
    }

    fun evidenceKind(k: EvidenceKind) = when (k) {
        EvidenceKind.MEASURED_NOW -> "Dibaca Nexora sekarang"
        EvidenceKind.DECLARED_BY_DEVICE -> "Dideklarasikan perangkat/driver"
        EvidenceKind.USER_ENTERED_OBSERVATION -> "Pengamatan yang kamu isi sendiri"
        EvidenceKind.NEXORA_HEURISTIC -> "Aturan heuristik Nexora"
    }

    fun level(l: FactorLevel) = when (l) {
        FactorLevel.FAVORABLE -> "Menguntungkan"
        FactorLevel.NEUTRAL -> "Netral"
        FactorLevel.CONCERN -> "Perlu perhatian"
        FactorLevel.STRONG_CONCERN -> "Kendala besar"
        FactorLevel.BLOCKER -> "Penghalang"
        FactorLevel.UNKNOWN -> "Tidak diketahui"
    }

    fun dimension(d: Dimension) = when (d) {
        Dimension.GRAPHICS_API -> "API grafis"
        Dimension.GPU_RENDERER -> "GPU"
        Dimension.TOTAL_MEMORY -> "RAM total"
        Dimension.AVAILABLE_MEMORY -> "RAM tersedia"
        Dimension.THERMAL -> "Status termal"
        Dimension.POWER -> "Mode hemat daya"
        Dimension.PLATFORM -> "Versi Android"
        Dimension.OBSERVED_PERFORMANCE -> "Pengamatan manualmu"
        Dimension.COMPATIBILITY -> "Versi game"
    }

    fun factor(f: Factor): String {
        val v = f.value?.let { " ($it)" } ?: ""
        return when (f.code) {
            FactorCode.SOFTWARE_RENDERER -> "Renderer berbasis perangkat lunak terdeteksi: tidak ada akselerasi GPU"
            FactorCode.GLES2_ONLY -> "Hanya melaporkan OpenGL ES 2.x tanpa Vulkan$v"
            FactorCode.VULKAN_DECLARED -> "Perangkat mendeklarasikan Vulkan$v (deklarasi, bukan bukti performa)"
            FactorCode.GLES3_NO_VULKAN -> "OpenGL ES 3.x tanpa deklarasi Vulkan$v"
            FactorCode.GRAPHICS_API_UNKNOWN -> "Versi OpenGL ES/Vulkan tidak terbaca"
            FactorCode.GPU_RENDERER_KNOWN -> "Renderer GPU terbaca dari driver (nama GPU tidak dipakai untuk menilai kekuatan)"
            FactorCode.GPU_RENDERER_UNKNOWN -> "Renderer GPU tidak terbaca"
            FactorCode.RAM_VERY_LOW -> "RAM total sangat kecil$v"
            FactorCode.RAM_LOW -> "RAM total kecil$v"
            FactorCode.RAM_MODERATE -> "RAM total sedang$v"
            FactorCode.RAM_COMFORTABLE -> "RAM total lega$v"
            FactorCode.RAM_UNKNOWN -> "RAM total tidak terbaca"
            FactorCode.LOW_RAM_DEVICE_FLAG -> "Perangkat dilabeli produsen sebagai RAM rendah"
            FactorCode.MEMORY_PRESSURE_CRITICAL -> "Memori tersedia sangat sedikit atau sistem melaporkan low-memory$v"
            FactorCode.MEMORY_PRESSURE_HIGH -> "Memori tersedia menipis$v"
            FactorCode.MEMORY_PRESSURE_MODERATE -> "Memori tersedia cukup$v"
            FactorCode.MEMORY_PRESSURE_LOW -> "Memori tersedia lega$v"
            FactorCode.MEMORY_PRESSURE_UNKNOWN -> "Memori tersedia tidak terbaca"
            FactorCode.THERMAL_NORMAL -> "Status termal normal"
            FactorCode.THERMAL_LIGHT -> "Status termal ringan (belum memengaruhi pengalaman menurut Android)"
            FactorCode.THERMAL_MODERATE -> "Status termal sedang: sistem mulai membatasi performa"
            FactorCode.THERMAL_SEVERE_OR_WORSE -> "Status termal berat atau lebih buruk: performa sangat dibatasi$v"
            FactorCode.THERMAL_UNKNOWN -> "Status termal tidak tersedia"
            FactorCode.POWER_SAVER_ON -> "Mode hemat daya aktif; Android dapat membatasi performa"
            FactorCode.POWER_SAVER_OFF -> "Mode hemat daya tidak aktif"
            FactorCode.POWER_UNKNOWN -> "Status mode hemat daya tidak terbaca"
            FactorCode.PLATFORM_NO_THERMAL_API -> "Android di bawah versi 10: API status termal tidak ada$v"
            FactorCode.PLATFORM_OK -> "Versi Android mendukung API status termal$v"
            FactorCode.OBSERVED_GOOD -> "Pengamatanmu pada sesi dengan Vibrant aktif lancar$v"
            FactorCode.OBSERVED_POOR -> "Pengamatanmu pada sesi dengan Vibrant aktif sering buruk$v"
            FactorCode.OBSERVED_MIXED -> "Pengamatanmu pada sesi dengan Vibrant aktif campuran$v"
            FactorCode.OBSERVED_NONE -> "Belum cukup sesi benchmark manual dengan Vibrant aktif$v"
            FactorCode.OBSERVED_LONG_SESSION_POOR -> "Pada sesi panjang pengamatanmu cenderung buruk$v"
            FactorCode.OBSERVED_LONG_SESSION_GOOD -> "Pada sesi panjang pengamatanmu lancar$v"
            FactorCode.OBSERVED_LONG_SESSION_NONE -> "Belum ada catatan sesi panjang"
            FactorCode.COMPAT_NOT_AVAILABLE_IN_VERSION -> "Database menyatakan fitur tidak tersedia di versi game ini"
        }
    }

    fun risk(r: Risk) = when (r) {
        Risk.SOFTWARE_RENDERING -> "Rendering tanpa GPU: frame sangat rendah"
        Risk.NO_MODERN_GRAPHICS_API -> "Tidak ada API grafis modern yang dilaporkan"
        Risk.LOW_TOTAL_MEMORY -> "RAM total kecil: texture/chunk besar bisa membuat game ditutup sistem atau tersendat"
        Risk.MEMORY_PRESSURE -> "Memori tersedia menipis: Android bisa menutup aplikasi atau game tersendat"
        Risk.THERMAL_PRESSURE -> "Pembatasan termal: sistem menurunkan performa saat perangkat panas"
        Risk.POWER_SAVER_LIMITS -> "Mode hemat daya dapat membatasi performa"
        Risk.OBSERVED_SLOW_OR_STUTTERY -> "Pengamatan manualmu menunjukkan lambat atau tersendat"
        Risk.SUSTAINED_SESSION_DEGRADATION -> "Performa cenderung turun pada sesi panjang (menurut catatanmu)"
        Risk.LIMITED_DEVICE_DATA -> "Sebagian data perangkat tidak terbaca sehingga penilaian kurang pasti"
        Risk.FEATURE_NOT_AVAILABLE_IN_VERSION -> "Database menyatakan Vibrant Visuals tidak tersedia di versi game ini"
    }

    fun adjustment(a: Adjustment) = when (a) {
        Adjustment.DISABLE_POWER_SAVER -> "Matikan mode hemat daya saat bermain"
        Adjustment.CLOSE_BACKGROUND_APPS_MANUALLY -> "Tutup aplikasi lain secara manual (Nexora tidak menutup aplikasi apa pun)"
        Adjustment.LET_DEVICE_COOL_DOWN -> "Berhenti sebentar dan biarkan perangkat dingin"
        Adjustment.TAKE_BREAKS_IN_LONG_SESSIONS -> "Beri jeda pada sesi panjang"
        Adjustment.LOWER_RENDER_DISTANCE -> "Turunkan render distance"
        Adjustment.LOWER_SIMULATION_DISTANCE -> "Turunkan simulation distance"
        Adjustment.USE_SMALLER_TEXTURE_PACKS -> "Pakai resource pack beresolusi lebih kecil"
        Adjustment.COMPARE_SETTINGS_WITH_MANUAL_BENCHMARK -> "Bandingkan pengaturan lewat benchmark manual"
        Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF -> "Jika tetap tidak lancar, kamu boleh mematikan Vibrant Visuals sendiri (keputusan di tanganmu)"
    }

    fun missing(m: MissingInfo) = when (m) {
        MissingInfo.GPU_RENDERER -> "Renderer GPU"
        MissingInfo.GRAPHICS_API -> "Versi OpenGL ES / Vulkan"
        MissingInfo.TOTAL_RAM -> "RAM total"
        MissingInfo.AVAILABLE_RAM -> "RAM tersedia"
        MissingInfo.CPU_CORES -> "Jumlah core CPU"
        MissingInfo.THERMAL_STATUS -> "Status termal (butuh Android 10+)"
        MissingInfo.POWER_SAVE_STATE -> "Status mode hemat daya"
        MissingInfo.VIBRANT_OBSERVATIONS -> "Minimal 2 sesi benchmark manual dengan Vibrant aktif"
        MissingInfo.LONG_SESSION_OBSERVATIONS -> "Catatan sesi panjang (30 menit atau lebih)"
        MissingInfo.VIBRANT_VERSION_EVIDENCE -> "Bukti bahwa versi game ini memiliki Vibrant Visuals"
    }

    fun stance(s: VibrantStance) = when (s) {
        VibrantStance.PRESERVE -> "Pertahankan Vibrant Visuals"
        VibrantStance.PRESERVE_WITH_ADJUSTMENTS -> "Pertahankan Vibrant Visuals dengan penyesuaian"
        VibrantStance.TRY_ADJUSTMENTS_FIRST -> "Coba penyesuaian dulu sebelum menyerah pada Vibrant Visuals"
        VibrantStance.NOT_ADVISED_RIGHT_NOW -> "Tunda untuk sekarang; pertahankan setelah kondisi pulih"
        VibrantStance.NOT_ADVISED_ON_THIS_DEVICE -> "Tidak disarankan di perangkat ini"
        VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE -> "Nexora belum bisa menyarankan mengaktifkannya (bukti versi game belum ada)"
    }
}
