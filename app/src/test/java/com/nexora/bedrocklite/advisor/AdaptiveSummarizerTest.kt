package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.benchmark.BenchmarkInsight
import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.profiles.SAMPLE_SETTINGS
import com.nexora.bedrocklite.profiles.VibrantPreference
import com.nexora.bedrocklite.profiles.ctx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveSummarizerTest {
    private val calm = MemoryAssessment(MemoryPressure.LOW, 60, emptyList())
    private fun mem(p: MemoryPressure) = MemoryAssessment(p, null, emptyList())
    private fun active(kind: ProfileKind, c: DeviceContext) =
        if (kind == ProfileKind.CUSTOM) GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS)
        else BuiltInProfiles.create(kind, c)
    private fun sum(c: DeviceContext, kind: ProfileKind, m: MemoryAssessment = calm, t: ThermalLevel = ThermalLevel.NORMAL, b: BenchmarkInsight = BenchmarkInsight.NOT_ENOUGH_DATA) =
        AdaptiveSummarizer.summarize(c, m, t, active(kind, c), b)

    @Test fun calmBalancedIsKeptWithBuiltInSettings() {
        val c = ctx(DeviceTier.MID)
        val s = sum(c, ProfileKind.BALANCED)
        assertEquals(ProfileKind.BALANCED, s.recommendedKind)
        assertEquals(SummaryBasis.KEEP_CURRENT, s.basis)
        assertFalse(s.changesActiveChoice)
        assertEquals(BuiltInProfiles.create(ProfileKind.BALANCED, c).settings, s.settings)
    }

    @Test fun hotOrCriticalThermalRecommendsPerformance() {
        val c = ctx(DeviceTier.HIGH)
        listOf(ThermalLevel.HOT, ThermalLevel.CRITICAL).forEach {
            val s = sum(c, ProfileKind.VISUAL_PRIORITY, t = it)
            assertEquals(ProfileKind.PERFORMANCE, s.recommendedKind)
            assertEquals(SummaryBasis.THERMAL, s.basis)
            assertTrue(s.changesActiveChoice)
        }
        assertFalse(sum(c, ProfileKind.PERFORMANCE, t = ThermalLevel.HOT).changesActiveChoice)
    }

    @Test fun warmAloneNeverForcesAChange() {
        assertFalse(sum(ctx(DeviceTier.HIGH), ProfileKind.VISUAL_PRIORITY, t = ThermalLevel.WARM).changesActiveChoice)
    }

    @Test fun tightMemoryRecommendsPerformanceOnlyWhenReallyTight() {
        assertEquals(SummaryBasis.MEMORY, sum(ctx(DeviceTier.HIGH), ProfileKind.BALANCED, mem(MemoryPressure.CRITICAL)).basis)
        assertEquals(SummaryBasis.MEMORY, sum(ctx(DeviceTier.LOW), ProfileKind.BALANCED, mem(MemoryPressure.HIGH)).basis)
        assertFalse(sum(ctx(DeviceTier.MID), ProfileKind.BALANCED, mem(MemoryPressure.HIGH)).changesActiveChoice)
    }

    @Test fun poorObservationStepsDownOneLevel() {
        val c = ctx()
        assertEquals(ProfileKind.BALANCED, sum(c, ProfileKind.VISUAL_PRIORITY, b = BenchmarkInsight.POOR_OBSERVED).recommendedKind)
        assertEquals(ProfileKind.PERFORMANCE, sum(c, ProfileKind.BALANCED, b = BenchmarkInsight.POOR_OBSERVED).recommendedKind)
        val perf = sum(c, ProfileKind.PERFORMANCE, b = BenchmarkInsight.POOR_OBSERVED)
        assertEquals(ProfileKind.PERFORMANCE, perf.recommendedKind)
        assertFalse(perf.changesActiveChoice)
        assertEquals(SummaryBasis.OBSERVED_PERFORMANCE, sum(c, ProfileKind.BALANCED, b = BenchmarkInsight.POOR_OBSERVED).basis)
    }

    @Test fun goodObservationRaisesBalancedOnlyWhenCalmAndCapable() {
        val c = ctx(DeviceTier.HIGH)
        assertEquals(ProfileKind.VISUAL_PRIORITY, sum(c, ProfileKind.BALANCED, b = BenchmarkInsight.GOOD_OBSERVED).recommendedKind)
        assertEquals(ProfileKind.PERFORMANCE, sum(c, ProfileKind.BALANCED, t = ThermalLevel.HOT, b = BenchmarkInsight.GOOD_OBSERVED).recommendedKind)
        val weak = ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN)
        assertEquals(ProfileKind.BALANCED, sum(weak, ProfileKind.BALANCED, b = BenchmarkInsight.GOOD_OBSERVED).recommendedKind)
    }

    @Test fun capableCalmDeviceOnPerformanceIsRaisedToBalanced() {
        val s = sum(ctx(DeviceTier.HIGH), ProfileKind.PERFORMANCE)
        assertEquals(ProfileKind.BALANCED, s.recommendedKind)
        assertEquals(SummaryBasis.DEVICE_DEFAULT, s.basis)
        val weak = ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN)
        assertEquals(ProfileKind.PERFORMANCE, sum(weak, ProfileKind.PERFORMANCE).recommendedKind)
    }

    @Test fun customProfileIsKeptWithItsOwnSettingsWhenNothingIsWrong() {
        val c = ctx()
        val s = sum(c, ProfileKind.CUSTOM)
        assertEquals(ProfileKind.CUSTOM, s.recommendedKind)
        assertEquals(SAMPLE_SETTINGS, s.settings)
        assertFalse(s.changesActiveChoice)
    }

    @Test fun vibrantIsNeverRecommendedWithoutPositiveEvidence() {
        VibrantEvidence.entries.filter { !it.allowsEnableRecommendation }.forEach { e ->
            ProfileKind.entries.forEach { k ->
                val c = ctx(DeviceTier.HIGH, evidence = e)
                assertEquals("$e $k", VibrantPreference.OFF, sum(c, k).settings.vibrant)
            }
        }
    }

    @Test fun customVibrantIsSanitizedInSummaryOnlyWhenEvidenceIsMissing() {
        val unverified = sum(ctx(evidence = VibrantEvidence.UNVERIFIED), ProfileKind.CUSTOM)
        assertEquals(VibrantPreference.OFF, unverified.settings.vibrant)
        val verified = sum(ctx(evidence = VibrantEvidence.SUPPORTED_VERIFIED), ProfileKind.CUSTOM)
        assertEquals(SAMPLE_SETTINGS.vibrant, verified.settings.vibrant)
    }

    @Test fun summaryNeverContradictsTheRecommendationList() {
        val contexts = listOf(ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY), ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN), ctx(DeviceTier.MID), ctx(DeviceTier.HIGH))
        contexts.forEach { c ->
            ThermalLevel.entries.forEach { t ->
                MemoryPressure.entries.forEach { m ->
                    ProfileKind.entries.forEach { k ->
                        BenchmarkInsight.entries.forEach { b ->
                            val a = active(k, c)
                            val s = AdaptiveSummarizer.summarize(c, mem(m), t, a, b)
                            if (s.changesActiveChoice && s.recommendedKind != ProfileKind.CUSTOM) {
                                val recs = AdaptiveRecommender.recommend(c, mem(m), t, a, b)
                                assertTrue("$c $t $m $k $b -> ${s.recommendedKind} vs $recs", recs.any { it.suggestedProfile == s.recommendedKind })
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun summarySettingsAlwaysPassValidationWithoutErrors() {
        val c = ctx(DeviceTier.MID)
        ThermalLevel.entries.forEach { t ->
            ProfileKind.entries.forEach { k ->
                val s = sum(c, k, t = t)
                val probe = GraphicsProfile("probe", "Probe", ProfileKind.CUSTOM, "", s.settings)
                assertFalse(com.nexora.bedrocklite.profiles.ProfileValidator.hasErrors(com.nexora.bedrocklite.profiles.ProfileValidator.validate(probe)))
            }
        }
    }
}
