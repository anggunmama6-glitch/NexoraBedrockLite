package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.benchmark.BenchmarkInsight
import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.profiles.GraphicsSettings
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.profiles.VibrantPreference

enum class Urgency { INFO, ADVICE, WARNING }

enum class RecommendationCode {
    THERMAL_CRITICAL,
    THERMAL_HOT,
    THERMAL_WARM_VISUAL_PRIORITY,
    MEMORY_PRESSURE,
    MEMORY_SMALLER_TEXTURES,
    VIBRANT_TOO_HEAVY,
    VIBRANT_NOT_SUPPORTED,
    VIBRANT_UNVERIFIED,
    VIBRANT_INSUFFICIENT_DATA,
    VIBRANT_CAN_BE_TESTED,
    CAN_RAISE_QUALITY,
    BENCHMARK_POOR_OBSERVED,
    BENCHMARK_GOOD_OBSERVED,
    ALL_GOOD,
}

/**
 * [suggestedProfile] bisa dipilih di Nexora (satu ketukan). Penerapan nilainya tetap manual di Minecraft;
 * Nexora tidak mengubah pengaturan game secara otomatis.
 */
data class Recommendation(
    val code: RecommendationCode,
    val urgency: Urgency,
    val suggestedProfile: ProfileKind? = null,
)

/** Mesin rekomendasi berbasis aturan. Tidak mengurangi kualitas tanpa alasan terukur. */
object AdaptiveRecommender {
    fun recommend(
        ctx: DeviceContext,
        memory: MemoryAssessment,
        thermal: ThermalLevel,
        active: GraphicsProfile,
        benchmark: BenchmarkInsight = BenchmarkInsight.NOT_ENOUGH_DATA,
    ): List<Recommendation> {
        val out = mutableListOf<Recommendation>()
        fun suggest(kind: ProfileKind): ProfileKind? = kind.takeIf { it != active.kind }

        when (thermal) {
            ThermalLevel.CRITICAL -> out += Recommendation(RecommendationCode.THERMAL_CRITICAL, Urgency.WARNING, suggest(ProfileKind.PERFORMANCE))
            ThermalLevel.HOT -> out += Recommendation(RecommendationCode.THERMAL_HOT, Urgency.WARNING, suggest(ProfileKind.PERFORMANCE))
            ThermalLevel.WARM -> if (active.kind == ProfileKind.VISUAL_PRIORITY) {
                out += Recommendation(RecommendationCode.THERMAL_WARM_VISUAL_PRIORITY, Urgency.ADVICE, ProfileKind.BALANCED)
            }
            ThermalLevel.NORMAL, ThermalLevel.UNKNOWN -> Unit
        }

        val memoryHigh = memory.pressure == MemoryPressure.HIGH || memory.pressure == MemoryPressure.CRITICAL
        if (memoryHigh) {
            val urgency = if (memory.pressure == MemoryPressure.CRITICAL) Urgency.WARNING else Urgency.ADVICE
            val tight = memory.pressure == MemoryPressure.CRITICAL || ctx.tier <= DeviceTier.LOW
            out += Recommendation(RecommendationCode.MEMORY_PRESSURE, urgency, if (tight) suggest(ProfileKind.PERFORMANCE) else null)
            if (ctx.tier <= DeviceTier.LOW && active.settings.maxTextureResolution > 32) {
                out += Recommendation(RecommendationCode.MEMORY_SMALLER_TEXTURES, Urgency.ADVICE, suggest(ProfileKind.PERFORMANCE))
            }
        }

        if (active.settings.vibrant != VibrantPreference.OFF && ctx.outlook == PerformanceOutlook.UNLIKELY) {
            out += Recommendation(RecommendationCode.VIBRANT_TOO_HEAVY, Urgency.WARNING, suggest(ProfileKind.BALANCED))
        }

        if (active.settings.vibrant != VibrantPreference.OFF) {
            when (ctx.vibrantEvidence) {
                VibrantEvidence.NOT_SUPPORTED ->
                    out += Recommendation(RecommendationCode.VIBRANT_NOT_SUPPORTED, Urgency.WARNING, suggest(ProfileKind.BALANCED))
                VibrantEvidence.UNVERIFIED, VibrantEvidence.NOT_INSTALLED ->
                    out += Recommendation(RecommendationCode.VIBRANT_UNVERIFIED, Urgency.ADVICE, suggest(ProfileKind.BALANCED))
                VibrantEvidence.INSUFFICIENT_DATA ->
                    out += Recommendation(RecommendationCode.VIBRANT_INSUFFICIENT_DATA, Urgency.ADVICE, suggest(ProfileKind.BALANCED))
                VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED -> Unit
            }
        } else if (ctx.vibrantEvidence == VibrantEvidence.UNVERIFIED && ctx.outlook != PerformanceOutlook.UNLIKELY) {
            // Tidak ada bukti ya/tidak: Nexora tidak menyarankan aktif, tetapi pengguna boleh menguji sendiri.
            out += Recommendation(RecommendationCode.VIBRANT_CAN_BE_TESTED, Urgency.INFO)
        }

        val calm = (thermal == ThermalLevel.NORMAL || thermal == ThermalLevel.UNKNOWN) && !memoryHigh
        if (calm && benchmark != BenchmarkInsight.POOR_OBSERVED && active.kind == ProfileKind.PERFORMANCE &&
            ctx.outlook == PerformanceOutlook.LIKELY_SMOOTH && ctx.tier >= DeviceTier.MID
        ) {
            out += Recommendation(RecommendationCode.CAN_RAISE_QUALITY, Urgency.INFO, ProfileKind.BALANCED)
        }

        // Observasi MANUAL pengguna (bukan ukuran Nexora): satu-satunya alasan terukur untuk menurunkan kualitas
        // tanpa tekanan termal/memori.
        when (benchmark) {
            BenchmarkInsight.POOR_OBSERVED -> {
                val down = when (active.kind) {
                    ProfileKind.VISUAL_PRIORITY -> ProfileKind.BALANCED
                    ProfileKind.BALANCED, ProfileKind.CUSTOM -> ProfileKind.PERFORMANCE
                    ProfileKind.PERFORMANCE -> null
                }
                out += Recommendation(RecommendationCode.BENCHMARK_POOR_OBSERVED, Urgency.ADVICE, down?.let { suggest(it) })
            }
            BenchmarkInsight.GOOD_OBSERVED -> if (calm && active.kind == ProfileKind.BALANCED &&
                ctx.outlook == PerformanceOutlook.LIKELY_SMOOTH && ctx.tier >= DeviceTier.MID
            ) {
                out += Recommendation(RecommendationCode.BENCHMARK_GOOD_OBSERVED, Urgency.INFO, ProfileKind.VISUAL_PRIORITY)
            }
            BenchmarkInsight.NOT_ENOUGH_DATA, BenchmarkInsight.MIXED -> Unit
        }

        if (out.isEmpty()) out += Recommendation(RecommendationCode.ALL_GOOD, Urgency.INFO)
        return out.sortedByDescending { it.urgency }
    }
}

/** Dasar keputusan ringkasan; selalu bisa dijelaskan kepada pengguna. */
enum class SummaryBasis { THERMAL, MEMORY, OBSERVED_PERFORMANCE, KEEP_CURRENT, DEVICE_DEFAULT }

/**
 * Ringkasan satu keputusan: profil yang disarankan beserta nilainya. Nilai diambil dari profil bawaan perangkat ini
 * (atau dari profil kustom aktif) sehingga tidak pernah bertentangan dengan Vibrant evidence: tanpa bukti dukungan
 * positif, Vibrant selalu OFF di ringkasan.
 */
data class AdaptiveSummary(
    val recommendedKind: ProfileKind,
    val settings: GraphicsSettings,
    val vibrantEvidence: VibrantEvidence,
    val basis: SummaryBasis,
    val changesActiveChoice: Boolean,
)

object AdaptiveSummarizer {
    fun summarize(
        ctx: DeviceContext,
        memory: MemoryAssessment,
        thermal: ThermalLevel,
        active: GraphicsProfile,
        benchmark: BenchmarkInsight = BenchmarkInsight.NOT_ENOUGH_DATA,
    ): AdaptiveSummary {
        val memoryHigh = memory.pressure == MemoryPressure.HIGH || memory.pressure == MemoryPressure.CRITICAL
        val memoryTight = memory.pressure == MemoryPressure.CRITICAL || (memoryHigh && ctx.tier <= DeviceTier.LOW)
        val calm = (thermal == ThermalLevel.NORMAL || thermal == ThermalLevel.UNKNOWN) && !memoryHigh
        val capable = ctx.outlook == PerformanceOutlook.LIKELY_SMOOTH && ctx.tier >= DeviceTier.MID

        val (kind, basis) = when {
            thermal == ThermalLevel.HOT || thermal == ThermalLevel.CRITICAL -> ProfileKind.PERFORMANCE to SummaryBasis.THERMAL
            memoryTight -> ProfileKind.PERFORMANCE to SummaryBasis.MEMORY
            benchmark == BenchmarkInsight.POOR_OBSERVED -> stepDown(active.kind) to SummaryBasis.OBSERVED_PERFORMANCE
            benchmark == BenchmarkInsight.GOOD_OBSERVED && calm && active.kind == ProfileKind.BALANCED && capable ->
                ProfileKind.VISUAL_PRIORITY to SummaryBasis.OBSERVED_PERFORMANCE
            active.kind == ProfileKind.PERFORMANCE && calm && capable -> ProfileKind.BALANCED to SummaryBasis.DEVICE_DEFAULT
            else -> active.kind to SummaryBasis.KEEP_CURRENT
        }
        val base = if (kind == ProfileKind.CUSTOM) active.settings else BuiltInProfiles.create(kind, ctx).settings
        val safe = if (!ctx.vibrantEvidence.allowsEnableRecommendation && base.vibrant != VibrantPreference.OFF) {
            base.copy(vibrant = VibrantPreference.OFF)
        } else base
        return AdaptiveSummary(kind, safe, ctx.vibrantEvidence, basis, kind != active.kind)
    }

    internal fun stepDown(kind: ProfileKind): ProfileKind = when (kind) {
        ProfileKind.VISUAL_PRIORITY -> ProfileKind.BALANCED
        ProfileKind.BALANCED, ProfileKind.CUSTOM, ProfileKind.PERFORMANCE -> ProfileKind.PERFORMANCE
    }
}
