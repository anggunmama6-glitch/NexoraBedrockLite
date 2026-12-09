package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.device.GraphicsSupport

enum class Severity { ERROR, WARNING }

enum class IssueCode {
    ID_INVALID,
    ID_RESERVED,
    NAME_INVALID,
    RENDER_DISTANCE_OUT_OF_RANGE,
    TEXTURE_RESOLUTION_INVALID,
    VIBRANT_UNSUPPORTED_ON_DEVICE,
    VIBRANT_NOT_IN_VERSION,
    VIBRANT_UNVERIFIED,
    VIBRANT_INSUFFICIENT_DATA,
    VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY,
    RENDER_DISTANCE_HIGH_FOR_DEVICE,
    TEXTURE_HIGH_FOR_DEVICE,
}

data class ValidationIssue(val code: IssueCode, val severity: Severity)

object ProfileValidator {
    const val MAX_NAME_LENGTH = 40
    private val ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")

    /** ERROR memblokir penyimpanan. WARNING hanya muncul bila [ctx] diberikan (cek kecocokan perangkat). */
    fun validate(profile: GraphicsProfile, ctx: DeviceContext? = null): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        fun error(c: IssueCode) { issues += ValidationIssue(c, Severity.ERROR) }
        fun warn(c: IssueCode) { issues += ValidationIssue(c, Severity.WARNING) }

        if (!ID_REGEX.matches(profile.id)) error(IssueCode.ID_INVALID)
        else if (profile.kind == ProfileKind.CUSTOM && profile.id.startsWith(BuiltInProfiles.ID_PREFIX)) error(IssueCode.ID_RESERVED)
        else if (profile.kind != ProfileKind.CUSTOM && profile.id != BuiltInProfiles.idFor(profile.kind)) error(IssueCode.ID_INVALID)

        val name = profile.name.trim()
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH || name.any { it.isISOControl() }) error(IssueCode.NAME_INVALID)

        val s = profile.settings
        val rdValid = s.renderDistanceChunks in GraphicsSettings.RENDER_DISTANCE_RANGE
        if (!rdValid) error(IssueCode.RENDER_DISTANCE_OUT_OF_RANGE)
        val texValid = s.maxTextureResolution in GraphicsSettings.TEXTURE_RESOLUTIONS
        if (!texValid) error(IssueCode.TEXTURE_RESOLUTION_INVALID)

        if (ctx != null) {
            if (s.vibrant != VibrantPreference.OFF) {
                if (ctx.outlook == PerformanceOutlook.UNLIKELY || ctx.graphics == GraphicsSupport.GLES2_OR_LOWER) {
                    warn(IssueCode.VIBRANT_UNSUPPORTED_ON_DEVICE)
                }
                when (ctx.vibrantEvidence) {
                    VibrantEvidence.NOT_SUPPORTED -> warn(IssueCode.VIBRANT_NOT_IN_VERSION)
                    VibrantEvidence.UNVERIFIED, VibrantEvidence.NOT_INSTALLED -> warn(IssueCode.VIBRANT_UNVERIFIED)
                    VibrantEvidence.INSUFFICIENT_DATA -> warn(IssueCode.VIBRANT_INSUFFICIENT_DATA)
                    VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED -> Unit
                }
            }
            // Analisis kelayakan (kondisi awal sesi) menilai perangkat tidak cocok untuk Vibrant, tetapi profil memintanya.
            if (s.vibrant != VibrantPreference.OFF &&
                (ctx.suitability == com.nexora.bedrocklite.suitability.SuitabilityCategory.NOT_RECOMMENDED)) {
                warn(IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY)
            }
            if (rdValid && s.renderDistanceChunks > BuiltInProfiles.maxRecommendedRenderDistance(ctx.tier)) {
                warn(IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE)
            }
            if (texValid && s.maxTextureResolution > BuiltInProfiles.maxRecommendedTexture(ctx.tier)) {
                warn(IssueCode.TEXTURE_HIGH_FOR_DEVICE)
            }
        }
        return issues
    }

    fun hasErrors(issues: List<ValidationIssue>): Boolean = issues.any { it.severity == Severity.ERROR }
}
