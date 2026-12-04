package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VersionAvailability
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInProfilesTest {
    private val allContexts = DeviceTier.entries.flatMap { tier ->
        PerformanceOutlook.entries.flatMap { outlook ->
            VersionAvailability.entries.flatMap { v ->
                GraphicsSupport.entries.map { g -> ctx(tier, g, outlook, v) }
            }
        }
    }

    @Test fun idsAreCanonical() {
        assertEquals("builtin-balanced", BuiltInProfiles.idFor(ProfileKind.BALANCED))
        assertEquals(ProfileKind.PERFORMANCE, BuiltInProfiles.kindForId("builtin-performance"))
        assertEquals(null, BuiltInProfiles.kindForId("c-1"))
    }

    @Test(expected = IllegalArgumentException::class) fun customIsNotBuiltIn() {
        BuiltInProfiles.create(ProfileKind.CUSTOM, ctx())
    }

    @Test fun balancedKeepsVibrantWhenLikelyOrUncertain() {
        assertEquals(VibrantPreference.FAVOR_PERFORMANCE,
            BuiltInProfiles.create(ProfileKind.BALANCED, ctx(DeviceTier.MID, outlook = PerformanceOutlook.LIKELY_SMOOTH)).settings.vibrant)
        assertEquals(VibrantPreference.FAVOR_VISUALS,
            BuiltInProfiles.create(ProfileKind.BALANCED, ctx(DeviceTier.HIGH, outlook = PerformanceOutlook.LIKELY_SMOOTH)).settings.vibrant)
        assertEquals(VibrantPreference.FAVOR_PERFORMANCE,
            BuiltInProfiles.create(ProfileKind.BALANCED, ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN)).settings.vibrant)
    }

    @Test fun balancedTurnsVibrantOffWhenUnlikely() {
        val p = BuiltInProfiles.create(ProfileKind.BALANCED, ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY))
        assertEquals(VibrantPreference.OFF, p.settings.vibrant)
    }

    @Test fun vibrantIsNeverRecommendedWhenVersionLacksIt() {
        ProfileKind.entries.filter { it != ProfileKind.CUSTOM }.forEach { kind ->
            allContexts.filter { it.versionAvailability == VersionAvailability.NOT_AVAILABLE }.forEach { c ->
                assertEquals(VibrantPreference.OFF, BuiltInProfiles.create(kind, c).settings.vibrant)
            }
        }
    }

    @Test fun visualPriorityNeverForcesVibrantOnUnlikelyDevice() {
        val p = BuiltInProfiles.create(ProfileKind.VISUAL_PRIORITY, ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY))
        assertEquals(VibrantPreference.OFF, p.settings.vibrant)
    }

    @Test fun performanceUsesVibrantOnlyOnStrongDevices() {
        assertEquals(VibrantPreference.OFF,
            BuiltInProfiles.create(ProfileKind.PERFORMANCE, ctx(DeviceTier.MID)).settings.vibrant)
        assertEquals(VibrantPreference.FAVOR_PERFORMANCE,
            BuiltInProfiles.create(ProfileKind.PERFORMANCE, ctx(DeviceTier.HIGH)).settings.vibrant)
    }

    @Test fun performanceIsNeverHeavierThanBalancedThanVisual() {
        DeviceTier.entries.forEach { tier ->
            val c = ctx(tier)
            val perf = BuiltInProfiles.create(ProfileKind.PERFORMANCE, c).settings
            val bal = BuiltInProfiles.create(ProfileKind.BALANCED, c).settings
            val vis = BuiltInProfiles.create(ProfileKind.VISUAL_PRIORITY, c).settings
            assertTrue(perf.renderDistanceChunks <= bal.renderDistanceChunks)
            assertTrue(bal.renderDistanceChunks <= vis.renderDistanceChunks)
            assertTrue(perf.maxTextureResolution <= bal.maxTextureResolution)
            assertTrue(bal.maxTextureResolution <= vis.maxTextureResolution)
        }
    }

    @Test fun performanceDisablesOptionalEffects() {
        val s = BuiltInProfiles.create(ProfileKind.PERFORMANCE, ctx(DeviceTier.HIGH)).settings
        assertFalse(s.fancyLeaves)
        assertFalse(s.beautifulSkies)
        assertFalse(s.smoothLighting)
    }

    @Test fun everyBuiltInProfilePassesValidationWithoutErrorsInEveryContext() {
        allContexts.forEach { c ->
            BuiltInProfiles.all(c).forEach { p ->
                assertFalse("$p in $c", ProfileValidator.hasErrors(ProfileValidator.validate(p, c)))
            }
        }
    }

    @Test fun builtInsNeverTriggerDeviceWarningsForVibrantOrSize() {
        // Profil bawaan tidak boleh menyarankan sesuatu yang oleh validator sendiri ditandai tidak cocok.
        allContexts.forEach { c ->
            BuiltInProfiles.all(c).forEach { p ->
                val warnings = ProfileValidator.validate(p, c).map { it.code }
                assertFalse("$p in $c -> $warnings", IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE in warnings)
                assertFalse("$p in $c -> $warnings", IssueCode.TEXTURE_HIGH_FOR_DEVICE in warnings)
                assertFalse("$p in $c -> $warnings", IssueCode.VIBRANT_NOT_IN_VERSION in warnings)
            }
        }
    }
}
