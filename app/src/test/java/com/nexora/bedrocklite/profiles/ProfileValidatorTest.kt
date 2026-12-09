package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VersionAvailability
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidatorTest {
    private fun codes(p: GraphicsProfile, c: DeviceContext? = null) = ProfileValidator.validate(p, c).map { it.code }

    @Test fun validCustomProfileHasNoIssues() {
        assertTrue(ProfileValidator.validate(customProfile()).isEmpty())
    }

    @Test fun nameRules() {
        assertTrue(IssueCode.NAME_INVALID in codes(customProfile(name = "   ")))
        assertTrue(IssueCode.NAME_INVALID in codes(customProfile(name = "x".repeat(41))))
        assertTrue(IssueCode.NAME_INVALID in codes(customProfile(name = "a\u0000b")))
        assertFalse(IssueCode.NAME_INVALID in codes(customProfile(name = "x".repeat(40))))
        assertFalse(IssueCode.NAME_INVALID in codes(customProfile(name = "  Rapi  ")))
    }

    @Test fun idRules() {
        assertTrue(IssueCode.ID_INVALID in codes(customProfile(id = "")))
        assertTrue(IssueCode.ID_INVALID in codes(customProfile(id = "a b")))
        assertTrue(IssueCode.ID_INVALID in codes(customProfile(id = "../x")))
        assertTrue(IssueCode.ID_RESERVED in codes(customProfile(id = "builtin-evil")))
    }

    @Test fun builtInKindMustUseCanonicalId() {
        val bad = GraphicsProfile("x1", "Balanced", ProfileKind.BALANCED, "", SAMPLE_SETTINGS)
        assertTrue(IssueCode.ID_INVALID in codes(bad))
    }

    @Test fun renderDistanceBoundaries() {
        fun withRd(v: Int) = customProfile(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = v))
        assertTrue(IssueCode.RENDER_DISTANCE_OUT_OF_RANGE in codes(withRd(1)))
        assertTrue(IssueCode.RENDER_DISTANCE_OUT_OF_RANGE in codes(withRd(97)))
        assertTrue(ProfileValidator.validate(withRd(2)).isEmpty())
        assertTrue(ProfileValidator.validate(withRd(96)).isEmpty())
    }

    @Test fun textureResolutionMustBeAllowedValue() {
        assertTrue(IssueCode.TEXTURE_RESOLUTION_INVALID in codes(customProfile(settings = SAMPLE_SETTINGS.copy(maxTextureResolution = 48))))
        GraphicsSettings.TEXTURE_RESOLUTIONS.forEach {
            assertTrue(ProfileValidator.validate(customProfile(settings = SAMPLE_SETTINGS.copy(maxTextureResolution = it))).isEmpty())
        }
    }

    @Test fun errorsAndWarningsAreDistinguished() {
        val issues = ProfileValidator.validate(customProfile(name = ""), ctx())
        assertTrue(ProfileValidator.hasErrors(issues))
        val warnOnly = ProfileValidator.validate(
            customProfile(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 90)), ctx(DeviceTier.ENTRY))
        assertFalse(ProfileValidator.hasErrors(warnOnly))
        assertTrue(warnOnly.all { it.severity == Severity.WARNING })
    }

    @Test fun noDeviceWarningsWithoutContext() {
        val heavy = customProfile(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 90, maxTextureResolution = 512))
        assertTrue(ProfileValidator.validate(heavy).isEmpty())
    }

    @Test fun vibrantOnUnlikelyDeviceWarns() {
        val c = ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY)
        assertTrue(IssueCode.VIBRANT_UNSUPPORTED_ON_DEVICE in codes(customProfile(), c))
    }

    @Test fun vibrantOnGles2Warns() {
        val c = ctx(DeviceTier.HIGH, GraphicsSupport.GLES2_OR_LOWER)
        assertTrue(IssueCode.VIBRANT_UNSUPPORTED_ON_DEVICE in codes(customProfile(), c))
    }

    @Test fun vibrantOffNeverWarnsAboutVibrant() {
        val off = customProfile(settings = SAMPLE_SETTINGS.copy(vibrant = VibrantPreference.OFF))
        val c = ctx(DeviceTier.ENTRY, GraphicsSupport.GLES2_OR_LOWER, PerformanceOutlook.UNLIKELY, VersionAvailability.NOT_AVAILABLE)
        val found = codes(off, c)
        assertFalse(IssueCode.VIBRANT_UNSUPPORTED_ON_DEVICE in found)
        assertFalse(IssueCode.VIBRANT_NOT_IN_VERSION in found)
    }

    @Test fun vibrantNotInVersionWarns() {
        val c = ctx(version = VersionAvailability.NOT_AVAILABLE)
        assertTrue(IssueCode.VIBRANT_NOT_IN_VERSION in codes(customProfile(), c))
    }

    @Test fun enablingVibrantWithoutPositiveEvidenceWarnsDistinctly() {
        assertTrue(IssueCode.VIBRANT_UNVERIFIED in codes(customProfile(), ctx(evidence = VibrantEvidence.UNVERIFIED)))
        assertTrue(IssueCode.VIBRANT_UNVERIFIED in codes(customProfile(), ctx(evidence = VibrantEvidence.NOT_INSTALLED)))
        assertTrue(IssueCode.VIBRANT_INSUFFICIENT_DATA in codes(customProfile(), ctx(evidence = VibrantEvidence.INSUFFICIENT_DATA)))
        assertTrue(IssueCode.VIBRANT_NOT_IN_VERSION in codes(customProfile(), ctx(evidence = VibrantEvidence.NOT_SUPPORTED)))
    }

    @Test fun positiveEvidenceDoesNotWarnAboutVibrantSupport() {
        listOf(VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED).forEach { e ->
            val found = codes(customProfile(), ctx(evidence = e))
            assertFalse(IssueCode.VIBRANT_UNVERIFIED in found)
            assertFalse(IssueCode.VIBRANT_INSUFFICIENT_DATA in found)
            assertFalse(IssueCode.VIBRANT_NOT_IN_VERSION in found)
        }
    }

    @Test fun highRenderDistanceAndTextureWarnPerTier() {
        val heavy = customProfile(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 20, maxTextureResolution = 256))
        val low = codes(heavy, ctx(DeviceTier.LOW))
        assertTrue(IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE in low)
        assertTrue(IssueCode.TEXTURE_HIGH_FOR_DEVICE in low)
        val high = codes(heavy, ctx(DeviceTier.HIGH))
        assertFalse(IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE in high)
        assertFalse(IssueCode.TEXTURE_HIGH_FOR_DEVICE in high)
    }

    @Test fun rangeWarningsAreSkippedWhenValueAlreadyInvalid() {
        val p = customProfile(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 500))
        val found = codes(p, ctx(DeviceTier.ENTRY))
        assertEquals(1, found.count { it == IssueCode.RENDER_DISTANCE_OUT_OF_RANGE })
        assertFalse(IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE in found)
    }

    @Test fun suitabilityNotRecommendedWarnsOnlyWhenVibrantRequested() {
        val base = ctx(evidence = VibrantEvidence.SUPPORTED_VERIFIED)
        val bad = base.copy(suitability = com.nexora.bedrocklite.suitability.SuitabilityCategory.NOT_RECOMMENDED)
        val ok = base.copy(suitability = com.nexora.bedrocklite.suitability.SuitabilityCategory.RECOMMENDED)
        val on = customProfile().copy(settings = customProfile().settings.copy(vibrant = VibrantPreference.FAVOR_VISUALS))
        assertTrue(IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY in codes(on, bad))
        assertFalse(IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY in codes(on, ok))
        assertFalse(IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY in codes(on, base))
        val off = customProfile().copy(settings = customProfile().settings.copy(vibrant = VibrantPreference.OFF))
        assertFalse(IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY in codes(off, bad))
    }
}
