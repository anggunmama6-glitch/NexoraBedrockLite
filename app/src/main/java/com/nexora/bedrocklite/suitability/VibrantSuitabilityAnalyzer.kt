package com.nexora.bedrocklite.suitability

import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.device.DeviceClassifier

/**
 * Analisis kelayakan performa Vibrant Visuals. TIDAK ada skor tunggal: tiap dimensi dinilai terpisah menjadi [Factor]
 * dengan jenis buktinya, lalu kategori diturunkan dengan tabel aturan eksplisit di bawah.
 *
 * Aturan kategori (heuristik Nexora, tidak resmi; belum divalidasi dengan pengukuran perangkat):
 *  1. Ada BLOCKER                                           -> NOT_RECOMMENDED
 *  2. >=2 STRONG_CONCERN, atau STRONG_CONCERN + >=2 CONCERN -> NOT_RECOMMENDED
 *  3. 1 STRONG_CONCERN, atau >=2 CONCERN                    -> BORDERLINE
 *  4. 1 CONCERN                                             -> RECOMMENDED_WITH_ADJUSTMENTS
 *  5. 0 concern: RECOMMENDED hanya bila RAM, GPU renderer, dan API grafis semua terbaca; selain itu RECOMMENDED_WITH_ADJUSTMENTS
 *  6. Sinyal inti perangkat (RAM, API grafis, GPU renderer, CPU) terbaca < 2 dan tanpa pengamatan pengguna -> INSUFFICIENT_DATA
 *  7. Pengamatan manual pengguna (min. 2 sesi Vibrant aktif) menggeser hasil paling banyak SATU tingkat, tidak pernah melewati BLOCKER.
 *
 * Pembenaran ambang: RAM memakai kelas dari [DeviceClassifier.ramClassGb] (<=2 GB sangat rendah, 3 GB rendah, 4 GB sedang, >=6 GB lega).
 * Mojang tidak mempublikasikan syarat RAM untuk Vibrant Visuals, jadi pita ini hanya titik awal heuristik. Nama GPU TIDAK dipakai untuk
 * menilai kekuatan: hanya "renderer terbaca/tidak" dan "renderer perangkat lunak" yang dipakai.
 */
object VibrantSuitabilityAnalyzer {
    const val MIN_OBSERVED_SESSIONS = 2
    const val POOR_FPS_HINT = 30

    fun analyze(input: SuitabilityInput): SuitabilityReport {
        val current = evaluate(input, UsageCondition.CURRENT)
        val fresh = evaluate(input, UsageCondition.FRESH_SESSION)
        val sustained = evaluate(input, UsageCondition.SUSTAINED)
        return SuitabilityReport(current, fresh, sustained, stance(input, current, fresh))
    }

    private fun stance(input: SuitabilityInput, current: SuitabilityResult, fresh: SuitabilityResult): VibrantStance {
        if (!input.compat.allowsEnableRecommendation) return VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE
        return when (current.category) {
            SuitabilityCategory.RECOMMENDED -> VibrantStance.PRESERVE
            SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS -> VibrantStance.PRESERVE_WITH_ADJUSTMENTS
            SuitabilityCategory.BORDERLINE -> VibrantStance.TRY_ADJUSTMENTS_FIRST
            SuitabilityCategory.INSUFFICIENT_DATA -> VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE
            SuitabilityCategory.NOT_RECOMMENDED ->
                if (fresh.category == SuitabilityCategory.RECOMMENDED || fresh.category == SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS)
                    VibrantStance.NOT_ADVISED_RIGHT_NOW else VibrantStance.NOT_ADVISED_ON_THIS_DEVICE
        }
    }

    internal fun evaluate(input: SuitabilityInput, condition: UsageCondition): SuitabilityResult {
        val all = factors(input)
        val factors = if (condition == UsageCondition.FRESH_SESSION) all.filter { !it.transient } else all
        val missing = missingInfo(input, condition)

        val coreKnown = listOf(
            input.totalRamMb != null,
            input.vulkanLevel != null || input.glEsMajor != null,
            input.gpuRendererKnown,
            input.cpuCores != null,
        ).count { it }
        val obs = input.observations
        val hasObs = obs.sessions >= MIN_OBSERVED_SESSIONS

        if (coreKnown < 2 && !hasObs) {
            return SuitabilityResult(condition, SuitabilityCategory.INSUFFICIENT_DATA, EvidenceConfidence.LOW, factors,
                listOf(Risk.LIMITED_DEVICE_DATA), emptyList(), missing)
        }

        // Pengamatan pengguna TIDAK ikut dihitung di sini; ia menggeser hasil satu tingkat di bawah (aturan 7), agar tidak dihitung dua kali.
        val tally = factors.filter { it.evidence != EvidenceKind.USER_ENTERED_OBSERVATION }
        val blockers = tally.count { it.level == FactorLevel.BLOCKER }
        val strong = tally.count { it.level == FactorLevel.STRONG_CONCERN }
        val concern = tally.count { it.level == FactorLevel.CONCERN }
        val allCoreKnown = input.totalRamMb != null && (input.vulkanLevel != null || input.glEsMajor != null) && input.gpuRendererKnown

        var category = when {
            blockers > 0 -> SuitabilityCategory.NOT_RECOMMENDED
            strong >= 2 || (strong >= 1 && concern >= 2) -> SuitabilityCategory.NOT_RECOMMENDED
            strong == 1 || concern >= 2 -> SuitabilityCategory.BORDERLINE
            concern == 1 -> SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS
            allCoreKnown -> SuitabilityCategory.RECOMMENDED
            else -> SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS
        }

        // Pengamatan manual menggeser paling banyak satu tingkat dan tidak pernah melewati BLOCKER.
        val observedGood = hasObs && obs.goodSessions == obs.sessions && obs.sessionsWithManyStutter == 0
        val observedPoor = hasObs && obs.poorSessions * 2 > obs.sessions
        if (blockers == 0) {
            if (observedGood) category = promote(category)
            if (observedPoor) category = demote(category)
        }
        // Sesi panjang: hanya pengamatan pengguna yang boleh menurunkan hasil SUSTAINED dari FRESH_SESSION.
        if (condition == UsageCondition.SUSTAINED && obs.longSessionsPoor > 0 && obs.longSessionsPoor * 2 > obs.longSessions) {
            category = demote(category)
        }

        val risks = risks(input, factors, condition, missing)
        val adjustments = adjustments(factors, category, observedPoor, condition)
        val confidence = confidence(allCoreKnown, input, category, obs, hasObs, observedGood, observedPoor)
        return SuitabilityResult(condition, category, confidence, factors, risks, adjustments, missing)
    }

    private fun promote(c: SuitabilityCategory) = when (c) {
        SuitabilityCategory.BORDERLINE -> SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS
        SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS -> SuitabilityCategory.RECOMMENDED
        else -> c
    }

    private fun demote(c: SuitabilityCategory) = when (c) {
        SuitabilityCategory.RECOMMENDED -> SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS
        SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS -> SuitabilityCategory.BORDERLINE
        SuitabilityCategory.BORDERLINE -> SuitabilityCategory.NOT_RECOMMENDED
        else -> c
    }

    private fun confidence(
        allCoreKnown: Boolean, input: SuitabilityInput, category: SuitabilityCategory,
        obs: VibrantObservations, hasObs: Boolean, observedGood: Boolean, observedPoor: Boolean,
    ): EvidenceConfidence {
        if (!allCoreKnown) return EvidenceConfidence.LOW
        // Tanpa pengamatan, taksiran dari spesifikasi yang dideklarasikan paling tinggi MEDIUM.
        val agrees = (observedGood && category in listOf(SuitabilityCategory.RECOMMENDED, SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS)) ||
            (observedPoor && category in listOf(SuitabilityCategory.BORDERLINE, SuitabilityCategory.NOT_RECOMMENDED))
        return if (hasObs && obs.sessions >= 3 && agrees && input.thermalStatus != null) EvidenceConfidence.HIGH else EvidenceConfidence.MEDIUM
    }

    internal fun factors(i: SuitabilityInput): List<Factor> {
        val out = mutableListOf<Factor>()
        fun add(d: Dimension, c: FactorCode, l: FactorLevel, e: EvidenceKind, v: String? = null, transient: Boolean = false) {
            out += Factor(d, c, l, e, v, transient)
        }

        // --- API grafis (GL ES dan Vulkan dinilai terpisah; GL ES tidak menyiratkan Vulkan) ---
        val vulkanDeclared = i.vulkanLevel != null && i.vulkanLevel >= 0
        when {
            i.softwareRenderer -> add(Dimension.GPU_RENDERER, FactorCode.SOFTWARE_RENDERER, FactorLevel.BLOCKER, EvidenceKind.MEASURED_NOW)
            !i.gpuRendererKnown -> add(Dimension.GPU_RENDERER, FactorCode.GPU_RENDERER_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.MEASURED_NOW)
            else -> add(Dimension.GPU_RENDERER, FactorCode.GPU_RENDERER_KNOWN, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW)
        }
        when {
            vulkanDeclared -> add(Dimension.GRAPHICS_API, FactorCode.VULKAN_DECLARED, FactorLevel.FAVORABLE, EvidenceKind.DECLARED_BY_DEVICE, "level ${i.vulkanLevel}")
            i.glEsMajor != null && i.glEsMajor >= 3 -> add(Dimension.GRAPHICS_API, FactorCode.GLES3_NO_VULKAN, FactorLevel.NEUTRAL, EvidenceKind.DECLARED_BY_DEVICE, "GL ES ${i.glEsMajor}")
            i.glEsMajor != null -> add(Dimension.GRAPHICS_API, FactorCode.GLES2_ONLY, FactorLevel.BLOCKER, EvidenceKind.DECLARED_BY_DEVICE, "GL ES ${i.glEsMajor}")
            else -> add(Dimension.GRAPHICS_API, FactorCode.GRAPHICS_API_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.DECLARED_BY_DEVICE)
        }

        // --- RAM total (persisten) ---
        val ramClass = i.totalRamMb?.takeIf { it > 0 }?.let(DeviceClassifier::ramClassGb)
        when {
            ramClass == null -> add(Dimension.TOTAL_MEMORY, FactorCode.RAM_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.MEASURED_NOW)
            ramClass <= 2 -> add(Dimension.TOTAL_MEMORY, FactorCode.RAM_VERY_LOW, FactorLevel.STRONG_CONCERN, EvidenceKind.NEXORA_HEURISTIC, "~$ramClass GB")
            ramClass == 3 -> add(Dimension.TOTAL_MEMORY, FactorCode.RAM_LOW, FactorLevel.CONCERN, EvidenceKind.NEXORA_HEURISTIC, "~3 GB")
            ramClass == 4 -> add(Dimension.TOTAL_MEMORY, FactorCode.RAM_MODERATE, FactorLevel.NEUTRAL, EvidenceKind.NEXORA_HEURISTIC, "~4 GB")
            else -> add(Dimension.TOTAL_MEMORY, FactorCode.RAM_COMFORTABLE, FactorLevel.FAVORABLE, EvidenceKind.NEXORA_HEURISTIC, "~$ramClass GB")
        }
        if (i.lowRamDeviceFlag == true) add(Dimension.TOTAL_MEMORY, FactorCode.LOW_RAM_DEVICE_FLAG, FactorLevel.STRONG_CONCERN, EvidenceKind.DECLARED_BY_DEVICE)

        // --- RAM tersedia (sementara) ---
        val pct = if (i.totalRamMb != null && i.availableRamMb != null && i.totalRamMb > 0 && i.availableRamMb >= 0)
            (i.availableRamMb.coerceAtMost(i.totalRamMb) * 100 / i.totalRamMb).toInt() else null
        when {
            i.systemLowMemory == true -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_CRITICAL, FactorLevel.BLOCKER, EvidenceKind.MEASURED_NOW, transient = true)
            pct == null -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.MEASURED_NOW, transient = true)
            pct < 10 -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_CRITICAL, FactorLevel.BLOCKER, EvidenceKind.MEASURED_NOW, "$pct%", true)
            pct < 20 -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_HIGH, FactorLevel.CONCERN, EvidenceKind.MEASURED_NOW, "$pct%", true)
            pct < 35 -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_MODERATE, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW, "$pct%", true)
            else -> add(Dimension.AVAILABLE_MEMORY, FactorCode.MEMORY_PRESSURE_LOW, FactorLevel.FAVORABLE, EvidenceKind.MEASURED_NOW, "$pct%", true)
        }

        // --- termal (sementara) ---
        val t = i.thermalStatus
        when {
            t == null || t < 0 -> add(Dimension.THERMAL, FactorCode.THERMAL_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.MEASURED_NOW, transient = true)
            t == 0 -> add(Dimension.THERMAL, FactorCode.THERMAL_NORMAL, FactorLevel.FAVORABLE, EvidenceKind.MEASURED_NOW, "status 0", true)
            t == 1 -> add(Dimension.THERMAL, FactorCode.THERMAL_LIGHT, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW, "status 1", true)
            t == 2 -> add(Dimension.THERMAL, FactorCode.THERMAL_MODERATE, FactorLevel.CONCERN, EvidenceKind.MEASURED_NOW, "status 2", true)
            else -> add(Dimension.THERMAL, FactorCode.THERMAL_SEVERE_OR_WORSE, FactorLevel.BLOCKER, EvidenceKind.MEASURED_NOW, "status $t", true)
        }

        // --- hemat daya (sementara) ---
        when (i.powerSaveMode) {
            true -> add(Dimension.POWER, FactorCode.POWER_SAVER_ON, FactorLevel.CONCERN, EvidenceKind.MEASURED_NOW, transient = true)
            false -> add(Dimension.POWER, FactorCode.POWER_SAVER_OFF, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW, transient = true)
            null -> add(Dimension.POWER, FactorCode.POWER_UNKNOWN, FactorLevel.UNKNOWN, EvidenceKind.MEASURED_NOW, transient = true)
        }

        // --- platform ---
        if (i.androidSdk < 29) add(Dimension.PLATFORM, FactorCode.PLATFORM_NO_THERMAL_API, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW, "SDK ${i.androidSdk}")
        else add(Dimension.PLATFORM, FactorCode.PLATFORM_OK, FactorLevel.NEUTRAL, EvidenceKind.MEASURED_NOW, "SDK ${i.androidSdk}")

        // --- pengamatan manual ---
        val o = i.observations
        when {
            o.sessions < MIN_OBSERVED_SESSIONS -> add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_NONE, FactorLevel.UNKNOWN, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.sessions} sesi")
            o.goodSessions == o.sessions && o.sessionsWithManyStutter == 0 -> add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_GOOD, FactorLevel.FAVORABLE, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.sessions} sesi")
            o.poorSessions * 2 > o.sessions -> add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_POOR, FactorLevel.CONCERN, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.poorSessions}/${o.sessions} sesi buruk")
            else -> add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_MIXED, FactorLevel.NEUTRAL, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.sessions} sesi")
        }
        if (o.longSessions == 0) add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_LONG_SESSION_NONE, FactorLevel.UNKNOWN, EvidenceKind.USER_ENTERED_OBSERVATION)
        else if (o.longSessionsPoor * 2 > o.longSessions) add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_LONG_SESSION_POOR, FactorLevel.CONCERN, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.longSessionsPoor}/${o.longSessions}")
        else if (o.longSessionsGood == o.longSessions) add(Dimension.OBSERVED_PERFORMANCE, FactorCode.OBSERVED_LONG_SESSION_GOOD, FactorLevel.FAVORABLE, EvidenceKind.USER_ENTERED_OBSERVATION, "${o.longSessions} sesi")

        if (i.compat == VibrantCompatState.NOT_SUPPORTED) {
            add(Dimension.COMPATIBILITY, FactorCode.COMPAT_NOT_AVAILABLE_IN_VERSION, FactorLevel.NEUTRAL, EvidenceKind.DECLARED_BY_DEVICE)
        }
        return out
    }

    /** Faktor sesi panjang hanya dihitung pada SUSTAINED; pada kondisi lain tidak menambah concern. */
    private fun List<Factor>.forCondition(c: UsageCondition): List<Factor> =
        if (c == UsageCondition.SUSTAINED) this else filter { it.code != FactorCode.OBSERVED_LONG_SESSION_POOR }

    private fun missingInfo(i: SuitabilityInput, c: UsageCondition): List<MissingInfo> {
        val m = mutableListOf<MissingInfo>()
        if (i.totalRamMb == null) m += MissingInfo.TOTAL_RAM
        if (c != UsageCondition.FRESH_SESSION && (i.availableRamMb == null)) m += MissingInfo.AVAILABLE_RAM
        if (!i.gpuRendererKnown) m += MissingInfo.GPU_RENDERER
        if (i.vulkanLevel == null && i.glEsMajor == null) m += MissingInfo.GRAPHICS_API
        if (i.cpuCores == null) m += MissingInfo.CPU_CORES
        if (c != UsageCondition.FRESH_SESSION && (i.thermalStatus == null || i.thermalStatus < 0)) m += MissingInfo.THERMAL_STATUS
        if (c != UsageCondition.FRESH_SESSION && i.powerSaveMode == null) m += MissingInfo.POWER_SAVE_STATE
        if (i.observations.sessions < MIN_OBSERVED_SESSIONS) m += MissingInfo.VIBRANT_OBSERVATIONS
        if (c == UsageCondition.SUSTAINED && i.observations.longSessions == 0) m += MissingInfo.LONG_SESSION_OBSERVATIONS
        if (!i.compat.allowsEnableRecommendation) m += MissingInfo.VIBRANT_VERSION_EVIDENCE
        return m
    }

    private fun risks(i: SuitabilityInput, factors: List<Factor>, c: UsageCondition, missing: List<MissingInfo>): List<Risk> {
        val out = linkedSetOf<Risk>()
        val relevant = factors.forCondition(c)
        for (f in relevant) {
            val bad = f.level == FactorLevel.CONCERN || f.level == FactorLevel.STRONG_CONCERN || f.level == FactorLevel.BLOCKER
            if (!bad) continue
            when (f.code) {
                FactorCode.SOFTWARE_RENDERER -> out += Risk.SOFTWARE_RENDERING
                FactorCode.GLES2_ONLY -> out += Risk.NO_MODERN_GRAPHICS_API
                FactorCode.RAM_VERY_LOW, FactorCode.RAM_LOW, FactorCode.LOW_RAM_DEVICE_FLAG -> out += Risk.LOW_TOTAL_MEMORY
                FactorCode.MEMORY_PRESSURE_CRITICAL, FactorCode.MEMORY_PRESSURE_HIGH -> out += Risk.MEMORY_PRESSURE
                FactorCode.THERMAL_MODERATE, FactorCode.THERMAL_SEVERE_OR_WORSE -> out += Risk.THERMAL_PRESSURE
                FactorCode.POWER_SAVER_ON -> out += Risk.POWER_SAVER_LIMITS
                FactorCode.OBSERVED_POOR -> out += Risk.OBSERVED_SLOW_OR_STUTTERY
                FactorCode.OBSERVED_LONG_SESSION_POOR -> out += Risk.SUSTAINED_SESSION_DEGRADATION
                else -> Unit
            }
        }
        val core = listOf(MissingInfo.TOTAL_RAM, MissingInfo.GPU_RENDERER, MissingInfo.GRAPHICS_API)
        if (missing.any { it in core }) out += Risk.LIMITED_DEVICE_DATA
        if (i.compat == VibrantCompatState.NOT_SUPPORTED) out += Risk.FEATURE_NOT_AVAILABLE_IN_VERSION
        return out.toList()
    }

    /** Urutan saran: dampak visual terkecil lebih dulu; mematikan Vibrant hanya bila NOT_RECOMMENDED atau pengamatan buruk. */
    private fun adjustments(factors: List<Factor>, category: SuitabilityCategory, observedPoor: Boolean, c: UsageCondition): List<Adjustment> {
        if (category == SuitabilityCategory.RECOMMENDED || category == SuitabilityCategory.INSUFFICIENT_DATA) return emptyList()
        val out = sortedSetOf<Adjustment>()
        for (f in factors.forCondition(c)) {
            val bad = f.level == FactorLevel.CONCERN || f.level == FactorLevel.STRONG_CONCERN || f.level == FactorLevel.BLOCKER
            if (!bad) continue
            when (f.code) {
                FactorCode.POWER_SAVER_ON -> out += Adjustment.DISABLE_POWER_SAVER
                FactorCode.MEMORY_PRESSURE_CRITICAL, FactorCode.MEMORY_PRESSURE_HIGH -> { out += Adjustment.CLOSE_BACKGROUND_APPS_MANUALLY; out += Adjustment.LOWER_RENDER_DISTANCE }
                FactorCode.THERMAL_MODERATE -> { out += Adjustment.TAKE_BREAKS_IN_LONG_SESSIONS; out += Adjustment.LOWER_RENDER_DISTANCE }
                FactorCode.THERMAL_SEVERE_OR_WORSE -> { out += Adjustment.LET_DEVICE_COOL_DOWN; out += Adjustment.LOWER_RENDER_DISTANCE }
                FactorCode.RAM_VERY_LOW, FactorCode.RAM_LOW, FactorCode.LOW_RAM_DEVICE_FLAG -> {
                    out += Adjustment.CLOSE_BACKGROUND_APPS_MANUALLY; out += Adjustment.LOWER_RENDER_DISTANCE
                    out += Adjustment.LOWER_SIMULATION_DISTANCE; out += Adjustment.USE_SMALLER_TEXTURE_PACKS
                }
                FactorCode.OBSERVED_POOR, FactorCode.OBSERVED_LONG_SESSION_POOR -> {
                    out += Adjustment.LOWER_RENDER_DISTANCE; out += Adjustment.COMPARE_SETTINGS_WITH_MANUAL_BENCHMARK
                    if (f.code == FactorCode.OBSERVED_LONG_SESSION_POOR) out += Adjustment.TAKE_BREAKS_IN_LONG_SESSIONS
                }
                FactorCode.SOFTWARE_RENDERER, FactorCode.GLES2_ONLY -> out += Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF
                else -> Unit
            }
        }
        if (category == SuitabilityCategory.NOT_RECOMMENDED && c != UsageCondition.FRESH_SESSION &&
            factors.none { it.transient && it.level == FactorLevel.BLOCKER }
        ) out += Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF
        if (observedPoor && category == SuitabilityCategory.NOT_RECOMMENDED) out += Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF
        return out.toList()
    }
}
