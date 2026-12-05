package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport

enum class ProfileKind { BALANCED, PERFORMANCE, VISUAL_PRIORITY, CUSTOM }

data class GraphicsProfile(
    val id: String,
    val name: String,
    val kind: ProfileKind,
    val description: String,
    val settings: GraphicsSettings,
) {
    val isBuiltIn: Boolean get() = kind != ProfileKind.CUSTOM
}

object ProfileLimits {
    const val MAX_CUSTOM_PROFILES = 20
    const val MAX_DESCRIPTION_LENGTH = 200
}

/** Ringkasan kemampuan perangkat yang dipakai untuk membuat dan memvalidasi profil. */
data class DeviceContext(
    val tier: DeviceTier,
    val graphics: GraphicsSupport,
    /** Prakiraan berbasis perangkat saja (CompatibilityEngine.deviceOutlook). */
    val outlook: PerformanceOutlook,
    /** Bukti dukungan Vibrant; hanya bukti "didukung" yang mengizinkan rekomendasi aktif. */
    val vibrantEvidence: VibrantEvidence,
)

object BuiltInProfiles {
    const val ID_PREFIX = "builtin-"
    const val BALANCED_ID = "builtin-balanced"
    const val PERFORMANCE_ID = "builtin-performance"
    const val VISUAL_PRIORITY_ID = "builtin-visual-priority"

    val NAMES: Map<ProfileKind, String> = mapOf(
        ProfileKind.BALANCED to "Balanced",
        ProfileKind.PERFORMANCE to "Performance",
        ProfileKind.VISUAL_PRIORITY to "Visual Priority",
    )

    private val DESCRIPTIONS: Map<ProfileKind, String> = mapOf(
        ProfileKind.BALANCED to "Frame pacing stabil dengan kualitas visual yang baik. Vibrant Visuals dipertahankan bila perangkat dan versi game mendukung.",
        ProfileKind.PERFORMANCE to "Mengurangi beban grafis untuk stabilitas. Vibrant Visuals hanya disarankan pada perangkat yang sangat kuat.",
        ProfileKind.VISUAL_PRIORITY to "Mengutamakan kualitas visual untuk perangkat yang mampu. Tidak pernah menyarankan mode grafis yang tidak didukung perangkat.",
    )

    // Indeks mengikuti DeviceTier.ordinal: ENTRY, LOW, MID, HIGH. Titik awal heuristik, bukan janji performa.
    private val RENDER_DISTANCE = mapOf(
        ProfileKind.PERFORMANCE to listOf(6, 8, 10, 14),
        ProfileKind.BALANCED to listOf(8, 10, 14, 20),
        ProfileKind.VISUAL_PRIORITY to listOf(10, 12, 18, 28),
    )
    private val TEXTURE = mapOf(
        ProfileKind.PERFORMANCE to listOf(16, 16, 32, 64),
        ProfileKind.BALANCED to listOf(16, 32, 64, 128),
        ProfileKind.VISUAL_PRIORITY to listOf(32, 64, 128, 256),
    )

    /** Batas "masuk akal" per kelas perangkat; dipakai validator untuk peringatan profil kustom. */
    fun maxRecommendedRenderDistance(tier: DeviceTier): Int = listOf(12, 16, 28, 48)[tier.ordinal]
    fun maxRecommendedTexture(tier: DeviceTier): Int = listOf(32, 64, 128, 256)[tier.ordinal]

    fun idFor(kind: ProfileKind): String = when (kind) {
        ProfileKind.BALANCED -> BALANCED_ID
        ProfileKind.PERFORMANCE -> PERFORMANCE_ID
        ProfileKind.VISUAL_PRIORITY -> VISUAL_PRIORITY_ID
        ProfileKind.CUSTOM -> throw IllegalArgumentException("CUSTOM bukan profil bawaan")
    }

    fun kindForId(id: String): ProfileKind? = when (id) {
        BALANCED_ID -> ProfileKind.BALANCED
        PERFORMANCE_ID -> ProfileKind.PERFORMANCE
        VISUAL_PRIORITY_ID -> ProfileKind.VISUAL_PRIORITY
        else -> null
    }

    fun create(kind: ProfileKind, ctx: DeviceContext): GraphicsProfile {
        require(kind != ProfileKind.CUSTOM) { "CUSTOM bukan profil bawaan" }
        val t = ctx.tier.ordinal
        val atLeastLow = ctx.tier >= DeviceTier.LOW
        val atLeastMid = ctx.tier >= DeviceTier.MID
        val settings = GraphicsSettings(
            vibrant = vibrantFor(kind, ctx),
            renderDistanceChunks = RENDER_DISTANCE.getValue(kind)[t],
            fancyLeaves = when (kind) {
                ProfileKind.PERFORMANCE -> false
                ProfileKind.BALANCED -> atLeastMid
                else -> true
            },
            beautifulSkies = when (kind) {
                ProfileKind.PERFORMANCE -> false
                ProfileKind.BALANCED -> atLeastLow
                else -> true
            },
            smoothLighting = kind != ProfileKind.PERFORMANCE,
            maxTextureResolution = TEXTURE.getValue(kind)[t],
        )
        return GraphicsProfile(idFor(kind), NAMES.getValue(kind), kind, DESCRIPTIONS.getValue(kind), settings)
    }

    fun all(ctx: DeviceContext): List<GraphicsProfile> = listOf(
        create(ProfileKind.BALANCED, ctx),
        create(ProfileKind.PERFORMANCE, ctx),
        create(ProfileKind.VISUAL_PRIORITY, ctx),
    )

    private fun vibrantFor(kind: ProfileKind, ctx: DeviceContext): VibrantPreference {
        // UNKNOWN/belum terverifikasi/data kurang tidak pernah diperlakukan sebagai dukungan.
        // OFF di sini berarti "tidak disarankan mengaktifkan", bukan klaim bahwa fitur tidak ada.
        if (!ctx.vibrantEvidence.allowsEnableRecommendation) return VibrantPreference.OFF
        return when (kind) {
            ProfileKind.BALANCED -> when (ctx.outlook) {
                PerformanceOutlook.LIKELY_SMOOTH ->
                    if (ctx.tier == DeviceTier.HIGH) VibrantPreference.FAVOR_VISUALS else VibrantPreference.FAVOR_PERFORMANCE
                PerformanceOutlook.UNCERTAIN -> VibrantPreference.FAVOR_PERFORMANCE
                else -> VibrantPreference.OFF
            }
            ProfileKind.PERFORMANCE ->
                if (ctx.outlook == PerformanceOutlook.LIKELY_SMOOTH && ctx.tier == DeviceTier.HIGH)
                    VibrantPreference.FAVOR_PERFORMANCE else VibrantPreference.OFF
            ProfileKind.VISUAL_PRIORITY -> when (ctx.outlook) {
                PerformanceOutlook.LIKELY_SMOOTH -> VibrantPreference.FAVOR_VISUALS
                PerformanceOutlook.UNCERTAIN -> VibrantPreference.FAVOR_PERFORMANCE
                else -> VibrantPreference.OFF
            }
            ProfileKind.CUSTOM -> throw IllegalArgumentException("CUSTOM bukan profil bawaan")
        }
    }
}
