package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.profiles.GraphicsProfile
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
    CAN_RAISE_QUALITY,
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
            out += Recommendation(RecommendationCode.MEMORY_PRESSURE, urgency)
            if (ctx.tier <= DeviceTier.LOW && active.settings.maxTextureResolution > 32) {
                out += Recommendation(RecommendationCode.MEMORY_SMALLER_TEXTURES, Urgency.ADVICE, suggest(ProfileKind.PERFORMANCE))
            }
        }

        if (active.settings.vibrant != VibrantPreference.OFF && ctx.outlook == PerformanceOutlook.UNLIKELY) {
            out += Recommendation(RecommendationCode.VIBRANT_TOO_HEAVY, Urgency.WARNING, suggest(ProfileKind.BALANCED))
        }

        val calm = (thermal == ThermalLevel.NORMAL || thermal == ThermalLevel.UNKNOWN) && !memoryHigh
        if (calm && active.kind == ProfileKind.PERFORMANCE &&
            ctx.outlook == PerformanceOutlook.LIKELY_SMOOTH && ctx.tier >= DeviceTier.MID
        ) {
            out += Recommendation(RecommendationCode.CAN_RAISE_QUALITY, Urgency.INFO, ProfileKind.BALANCED)
        }

        if (out.isEmpty()) out += Recommendation(RecommendationCode.ALL_GOOD, Urgency.INFO)
        return out.sortedByDescending { it.urgency }
    }
}
