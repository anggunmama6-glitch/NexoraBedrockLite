package com.nexora.bedrocklite.suitability

import com.nexora.bedrocklite.compat.VibrantCompatState

/** Hasil kelayakan performa. Ini perkiraan heuristik Nexora, BUKAN persyaratan resmi Mojang dan bukan hasil ukur FPS. */
enum class SuitabilityCategory { RECOMMENDED, RECOMMENDED_WITH_ADJUSTMENTS, BORDERLINE, NOT_RECOMMENDED, INSUFFICIENT_DATA }

/** Kondisi pemakaian yang dinilai. Faktor sementara (termal, RAM saat ini, hemat daya) hanya memengaruhi kondisi tertentu. */
enum class UsageCondition {
    /** Keadaan perangkat sekarang, apa adanya. */
    CURRENT,
    /** Perangkat dingin, aplikasi lain ditutup, hemat daya mati: faktor sementara diabaikan. */
    FRESH_SESSION,
    /** Sesi panjang: kondisi saat ini ditambah pengamatan pengguna pada sesi panjang. Tanpa pengamatan itu hasilnya sama dengan CURRENT dan kekurangannya dilaporkan. */
    SUSTAINED,
}

enum class Dimension { GRAPHICS_API, GPU_RENDERER, TOTAL_MEMORY, AVAILABLE_MEMORY, THERMAL, POWER, PLATFORM, OBSERVED_PERFORMANCE, COMPATIBILITY }

enum class FactorLevel { FAVORABLE, NEUTRAL, CONCERN, STRONG_CONCERN, BLOCKER, UNKNOWN }

/** Jenis bukti: dipisahkan agar pengguna tahu mana yang diukur, dideklarasikan perangkat, atau diisi sendiri. */
enum class EvidenceKind { MEASURED_NOW, DECLARED_BY_DEVICE, USER_ENTERED_OBSERVATION, NEXORA_HEURISTIC }

enum class FactorCode {
    SOFTWARE_RENDERER, GLES2_ONLY, VULKAN_DECLARED, GLES3_NO_VULKAN, GRAPHICS_API_UNKNOWN,
    GPU_RENDERER_KNOWN, GPU_RENDERER_UNKNOWN,
    RAM_VERY_LOW, RAM_LOW, RAM_MODERATE, RAM_COMFORTABLE, RAM_UNKNOWN, LOW_RAM_DEVICE_FLAG,
    MEMORY_PRESSURE_CRITICAL, MEMORY_PRESSURE_HIGH, MEMORY_PRESSURE_MODERATE, MEMORY_PRESSURE_LOW, MEMORY_PRESSURE_UNKNOWN,
    THERMAL_NORMAL, THERMAL_LIGHT, THERMAL_MODERATE, THERMAL_SEVERE_OR_WORSE, THERMAL_UNKNOWN,
    POWER_SAVER_ON, POWER_SAVER_OFF, POWER_UNKNOWN,
    PLATFORM_NO_THERMAL_API, PLATFORM_OK,
    OBSERVED_GOOD, OBSERVED_POOR, OBSERVED_MIXED, OBSERVED_NONE,
    OBSERVED_LONG_SESSION_POOR, OBSERVED_LONG_SESSION_GOOD, OBSERVED_LONG_SESSION_NONE,
    COMPAT_NOT_AVAILABLE_IN_VERSION,
}

data class Factor(
    val dimension: Dimension,
    val code: FactorCode,
    val level: FactorLevel,
    val evidence: EvidenceKind,
    /** Nilai mentah yang dipakai (mis. "6 GB"), bila ada. */
    val value: String? = null,
    /** True bila faktor berubah-ubah cepat (termal, RAM tersedia, hemat daya). */
    val transient: Boolean = false,
)

enum class Risk {
    SOFTWARE_RENDERING, NO_MODERN_GRAPHICS_API, LOW_TOTAL_MEMORY, MEMORY_PRESSURE, THERMAL_PRESSURE, POWER_SAVER_LIMITS,
    OBSERVED_SLOW_OR_STUTTERY, SUSTAINED_SESSION_DEGRADATION, LIMITED_DEVICE_DATA, FEATURE_NOT_AVAILABLE_IN_VERSION,
}

/** Urutan enum = urutan saran: biaya visual paling kecil lebih dulu. Mematikan Vibrant selalu terakhir dan hanya keputusan pengguna. */
enum class Adjustment {
    DISABLE_POWER_SAVER, CLOSE_BACKGROUND_APPS_MANUALLY, LET_DEVICE_COOL_DOWN, TAKE_BREAKS_IN_LONG_SESSIONS,
    LOWER_RENDER_DISTANCE, LOWER_SIMULATION_DISTANCE, USE_SMALLER_TEXTURE_PACKS,
    COMPARE_SETTINGS_WITH_MANUAL_BENCHMARK,
    /** Hanya muncul bila NOT_RECOMMENDED atau pengamatan buruk; selalu keputusan pengguna. */
    CONSIDER_TURNING_VIBRANT_OFF_YOURSELF,
}

enum class MissingInfo {
    GPU_RENDERER, GRAPHICS_API, TOTAL_RAM, AVAILABLE_RAM, CPU_CORES, THERMAL_STATUS, POWER_SAVE_STATE,
    VIBRANT_OBSERVATIONS, LONG_SESSION_OBSERVATIONS, VIBRANT_VERSION_EVIDENCE,
}

enum class EvidenceConfidence { LOW, MEDIUM, HIGH }

enum class VibrantStance {
    /** Pertahankan Vibrant Visuals; tidak perlu penyesuaian khusus. */
    PRESERVE,
    PRESERVE_WITH_ADJUSTMENTS,
    /** Coba penyesuaian lebih dulu; matikan hanya bila tetap tidak lancar (keputusan pengguna). */
    TRY_ADJUSTMENTS_FIRST,
    /** Kondisi sementara (mis. panas): tunda, lalu pertahankan setelah pulih. */
    NOT_ADVISED_RIGHT_NOW,
    NOT_ADVISED_ON_THIS_DEVICE,
    /** Versi game belum membuktikan fitur ini ada; Nexora tidak menyarankan mengaktifkan. */
    NOT_ENABLEABLE_BY_EVIDENCE,
}

/** Ringkasan pengamatan MANUAL pengguna pada sesi dengan Vibrant Visuals aktif (angka yang diisi pengguna, bukan ukuran Nexora). */
data class VibrantObservations(
    val sessions: Int = 0,
    val goodSessions: Int = 0,
    val poorSessions: Int = 0,
    val sessionsWithManyStutter: Int = 0,
    val longSessions: Int = 0,
    val longSessionsGood: Int = 0,
    val longSessionsPoor: Int = 0,
) {
    init {
        require(sessions >= 0 && goodSessions >= 0 && poorSessions >= 0 && sessionsWithManyStutter >= 0)
        require(goodSessions + poorSessions <= sessions) { "good+poor tidak boleh melebihi sessions" }
        require(longSessions >= longSessionsGood + longSessionsPoor && longSessions <= sessions)
    }
    companion object { val NONE = VibrantObservations() }
}

/** Masukan analisis berupa primitif agar mudah diuji dan tidak bergantung pada kelas Android. Null = tidak terukur. */
data class SuitabilityInput(
    val totalRamMb: Long?,
    val availableRamMb: Long?,
    val systemLowMemory: Boolean?,
    val lowRamDeviceFlag: Boolean?,
    val cpuCores: Int?,
    val gpuRendererKnown: Boolean,
    val softwareRenderer: Boolean,
    /** Hardware level fitur Vulkan; null = tidak dilaporkan. */
    val vulkanLevel: Int?,
    val glEsMajor: Int?,
    val androidSdk: Int,
    /** PowerManager.THERMAL_STATUS_*; null = tidak tersedia. */
    val thermalStatus: Int?,
    val powerSaveMode: Boolean?,
    val compat: VibrantCompatState,
    val observations: VibrantObservations = VibrantObservations.NONE,
)

data class SuitabilityResult(
    val condition: UsageCondition,
    val category: SuitabilityCategory,
    val confidence: EvidenceConfidence,
    val factors: List<Factor>,
    val risks: List<Risk>,
    val adjustments: List<Adjustment>,
    val missing: List<MissingInfo>,
)

data class SuitabilityReport(
    val current: SuitabilityResult,
    val freshSession: SuitabilityResult,
    val sustained: SuitabilityResult,
    val stance: VibrantStance,
) {
    /** Jawaban untuk "apakah Vibrant Visuals sebaiknya dipertahankan?" */
    val preserveVibrant: Boolean
        get() = stance == VibrantStance.PRESERVE || stance == VibrantStance.PRESERVE_WITH_ADJUSTMENTS ||
            stance == VibrantStance.TRY_ADJUSTMENTS_FIRST || stance == VibrantStance.NOT_ADVISED_RIGHT_NOW
    fun result(c: UsageCondition) = when (c) {
        UsageCondition.CURRENT -> current
        UsageCondition.FRESH_SESSION -> freshSession
        UsageCondition.SUSTAINED -> sustained
    }
}
