package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.benchmark.BenchmarkInsight
import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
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

class AdaptiveRecommenderTest {
    private val calmMemory = MemoryAssessment(MemoryPressure.LOW, 60, emptyList())
    private fun mem(p: MemoryPressure) = MemoryAssessment(p, null, emptyList())
    private fun active(kind: ProfileKind, c: DeviceContext = ctx()) =
        if (kind == ProfileKind.CUSTOM) GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS)
        else BuiltInProfiles.create(kind, c)

    private fun codes(r: List<Recommendation>) = r.map { it.code }

    @Test fun calmDeviceOnBalancedGetsAllGood() {
        val r = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.NORMAL, active(ProfileKind.BALANCED))
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
    }

    @Test fun unknownSensorsDoNotTriggerWarnings() {
        val r = AdaptiveRecommender.recommend(ctx(), mem(MemoryPressure.UNKNOWN), ThermalLevel.UNKNOWN, active(ProfileKind.BALANCED))
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
    }

    @Test fun hotDeviceSuggestsPerformanceProfile() {
        val r = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.HOT, active(ProfileKind.BALANCED))
        val rec = r.single()
        assertEquals(RecommendationCode.THERMAL_HOT, rec.code)
        assertEquals(Urgency.WARNING, rec.urgency)
        assertEquals(ProfileKind.PERFORMANCE, rec.suggestedProfile)
    }

    @Test fun hotDeviceAlreadyOnPerformanceHasNoProfileSuggestion() {
        val r = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.HOT, active(ProfileKind.PERFORMANCE))
        assertEquals(null, r.single().suggestedProfile)
    }

    @Test fun criticalThermalIsWarning() {
        val r = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.CRITICAL, active(ProfileKind.VISUAL_PRIORITY))
        assertEquals(RecommendationCode.THERMAL_CRITICAL, r.first().code)
        assertEquals(Urgency.WARNING, r.first().urgency)
    }

    @Test fun warmOnlyMattersForVisualPriority() {
        val onVisual = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.WARM, active(ProfileKind.VISUAL_PRIORITY))
        assertEquals(RecommendationCode.THERMAL_WARM_VISUAL_PRIORITY, onVisual.single().code)
        assertEquals(ProfileKind.BALANCED, onVisual.single().suggestedProfile)
        val onBalanced = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.WARM, active(ProfileKind.BALANCED))
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(onBalanced))
    }

    @Test fun memoryPressureUrgencyFollowsSeverity() {
        val high = AdaptiveRecommender.recommend(ctx(), mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, active(ProfileKind.BALANCED))
        assertEquals(Urgency.ADVICE, high.single { it.code == RecommendationCode.MEMORY_PRESSURE }.urgency)
        val critical = AdaptiveRecommender.recommend(ctx(), mem(MemoryPressure.CRITICAL), ThermalLevel.NORMAL, active(ProfileKind.BALANCED))
        assertEquals(Urgency.WARNING, critical.single { it.code == RecommendationCode.MEMORY_PRESSURE }.urgency)
    }

    @Test fun moderateMemoryDoesNotTriggerAdvice() {
        val r = AdaptiveRecommender.recommend(ctx(), mem(MemoryPressure.MODERATE), ThermalLevel.NORMAL, active(ProfileKind.BALANCED))
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
    }

    @Test fun smallerTexturesOnlyForLowTiersWithLargeTextures() {
        val lowCtx = ctx(DeviceTier.LOW)
        val bigTex = GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS.copy(maxTextureResolution = 128))
        val onLow = AdaptiveRecommender.recommend(lowCtx, mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, bigTex)
        assertTrue(RecommendationCode.MEMORY_SMALLER_TEXTURES in codes(onLow))

        val smallTex = bigTex.copy(settings = bigTex.settings.copy(maxTextureResolution = 32))
        assertFalse(RecommendationCode.MEMORY_SMALLER_TEXTURES in
            codes(AdaptiveRecommender.recommend(lowCtx, mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, smallTex)))

        assertFalse(RecommendationCode.MEMORY_SMALLER_TEXTURES in
            codes(AdaptiveRecommender.recommend(ctx(DeviceTier.HIGH), mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, bigTex)))
    }

    @Test fun vibrantOnUnlikelyDeviceIsFlagged() {
        val c = ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY)
        val vibrantCustom = GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS.copy(vibrant = VibrantPreference.FAVOR_VISUALS))
        val r = AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, vibrantCustom)
        assertEquals(RecommendationCode.VIBRANT_TOO_HEAVY, r.single().code)
        assertEquals(ProfileKind.BALANCED, r.single().suggestedProfile)
    }

    @Test fun vibrantOffOnUnlikelyDeviceIsNotFlagged() {
        val c = ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY)
        val r = AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, active(ProfileKind.BALANCED, c))
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
    }

    private val vibrantCustom = GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS.copy(vibrant = VibrantPreference.FAVOR_PERFORMANCE))

    @Test fun vibrantActiveWithUnverifiedEvidenceIsAdvisedAgainst() {
        val r = AdaptiveRecommender.recommend(ctx(evidence = VibrantEvidence.UNVERIFIED), calmMemory, ThermalLevel.NORMAL, vibrantCustom)
        assertEquals(RecommendationCode.VIBRANT_UNVERIFIED, r.single().code)
        assertEquals(ProfileKind.BALANCED, r.single().suggestedProfile)
    }

    @Test fun vibrantActiveWhenNotSupportedIsWarning() {
        val r = AdaptiveRecommender.recommend(ctx(evidence = VibrantEvidence.NOT_SUPPORTED), calmMemory, ThermalLevel.NORMAL, vibrantCustom)
        assertEquals(RecommendationCode.VIBRANT_NOT_SUPPORTED, r.single().code)
        assertEquals(Urgency.WARNING, r.single().urgency)
    }

    @Test fun vibrantActiveWithInsufficientDataExplainsMissingInfo() {
        val r = AdaptiveRecommender.recommend(ctx(evidence = VibrantEvidence.INSUFFICIENT_DATA), calmMemory, ThermalLevel.NORMAL, vibrantCustom)
        assertEquals(RecommendationCode.VIBRANT_INSUFFICIENT_DATA, r.single().code)
    }

    @Test fun vibrantActiveWithPositiveEvidenceHasNoVibrantComplaint() {
        listOf(VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED).forEach { e ->
            val r = AdaptiveRecommender.recommend(ctx(evidence = e), calmMemory, ThermalLevel.NORMAL, vibrantCustom)
            assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
        }
    }

    @Test fun unverifiedWithVibrantOffOffersSelfTestNotEnablement() {
        val off = vibrantCustom.copy(settings = vibrantCustom.settings.copy(vibrant = VibrantPreference.OFF))
        val r = AdaptiveRecommender.recommend(ctx(evidence = VibrantEvidence.UNVERIFIED), calmMemory, ThermalLevel.NORMAL, off)
        assertEquals(RecommendationCode.VIBRANT_CAN_BE_TESTED, r.single().code)
        assertEquals(Urgency.INFO, r.single().urgency)
        assertEquals(null, r.single().suggestedProfile)
    }

    @Test fun selfTestOfferIsSuppressedOnUnlikelyDevices() {
        val off = vibrantCustom.copy(settings = vibrantCustom.settings.copy(vibrant = VibrantPreference.OFF))
        val c = ctx(DeviceTier.ENTRY, outlook = PerformanceOutlook.UNLIKELY, evidence = VibrantEvidence.UNVERIFIED)
        assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, off)))
    }

    @Test fun poorObservedPerformanceStepsDownOneProfile() {
        val c = ctx()
        fun rec(kind: ProfileKind) = AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, active(kind, c), BenchmarkInsight.POOR_OBSERVED)
            .single { it.code == RecommendationCode.BENCHMARK_POOR_OBSERVED }
        assertEquals(ProfileKind.BALANCED, rec(ProfileKind.VISUAL_PRIORITY).suggestedProfile)
        assertEquals(ProfileKind.PERFORMANCE, rec(ProfileKind.BALANCED).suggestedProfile)
        assertEquals(ProfileKind.PERFORMANCE, rec(ProfileKind.CUSTOM).suggestedProfile)
        assertEquals(null, rec(ProfileKind.PERFORMANCE).suggestedProfile)
    }

    @Test fun poorObservationSuppressesRaiseQualityOffer() {
        val c = ctx(DeviceTier.HIGH)
        val r = AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, active(ProfileKind.PERFORMANCE, c), BenchmarkInsight.POOR_OBSERVED)
        assertFalse(RecommendationCode.CAN_RAISE_QUALITY in codes(r))
    }

    @Test fun goodObservationOffersVisualPriorityOnlyWhenCalmAndCapable() {
        val c = ctx(DeviceTier.HIGH)
        val good = BenchmarkInsight.GOOD_OBSERVED
        val ok = AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.NORMAL, active(ProfileKind.BALANCED, c), good)
        assertEquals(RecommendationCode.BENCHMARK_GOOD_OBSERVED, ok.single().code)
        assertEquals(ProfileKind.VISUAL_PRIORITY, ok.single().suggestedProfile)
        assertFalse(RecommendationCode.BENCHMARK_GOOD_OBSERVED in codes(
            AdaptiveRecommender.recommend(c, calmMemory, ThermalLevel.HOT, active(ProfileKind.BALANCED, c), good)))
        assertFalse(RecommendationCode.BENCHMARK_GOOD_OBSERVED in codes(
            AdaptiveRecommender.recommend(c, mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, active(ProfileKind.BALANCED, c), good)))
        val weak = ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN)
        assertFalse(RecommendationCode.BENCHMARK_GOOD_OBSERVED in codes(
            AdaptiveRecommender.recommend(weak, calmMemory, ThermalLevel.NORMAL, active(ProfileKind.BALANCED, weak), good)))
    }

    @Test fun neutralInsightsChangeNothing() {
        listOf(BenchmarkInsight.NOT_ENOUGH_DATA, BenchmarkInsight.MIXED).forEach {
            val r = AdaptiveRecommender.recommend(ctx(), calmMemory, ThermalLevel.NORMAL, active(ProfileKind.BALANCED), it)
            assertEquals(listOf(RecommendationCode.ALL_GOOD), codes(r))
        }
    }

    @Test fun capableCalmDeviceOnPerformanceIsOfferedMoreQuality() {
        val r = AdaptiveRecommender.recommend(ctx(DeviceTier.HIGH), calmMemory, ThermalLevel.NORMAL, active(ProfileKind.PERFORMANCE, ctx(DeviceTier.HIGH)))
        assertEquals(RecommendationCode.CAN_RAISE_QUALITY, r.single().code)
        assertEquals(Urgency.INFO, r.single().urgency)
        assertEquals(ProfileKind.BALANCED, r.single().suggestedProfile)
    }

    @Test fun neverOffersMoreQualityWhenHotOrMemoryTightOrDeviceWeak() {
        val perfHigh = active(ProfileKind.PERFORMANCE, ctx(DeviceTier.HIGH))
        assertFalse(RecommendationCode.CAN_RAISE_QUALITY in
            codes(AdaptiveRecommender.recommend(ctx(DeviceTier.HIGH), calmMemory, ThermalLevel.HOT, perfHigh)))
        assertFalse(RecommendationCode.CAN_RAISE_QUALITY in
            codes(AdaptiveRecommender.recommend(ctx(DeviceTier.HIGH), mem(MemoryPressure.HIGH), ThermalLevel.NORMAL, perfHigh)))
        val low = ctx(DeviceTier.LOW, outlook = PerformanceOutlook.UNCERTAIN)
        assertFalse(RecommendationCode.CAN_RAISE_QUALITY in
            codes(AdaptiveRecommender.recommend(low, calmMemory, ThermalLevel.NORMAL, active(ProfileKind.PERFORMANCE, low))))
    }

    @Test fun resultsAreSortedMostUrgentFirst() {
        val c = ctx(DeviceTier.LOW)
        val profile = GraphicsProfile("c-1", "x", ProfileKind.CUSTOM, "", SAMPLE_SETTINGS.copy(maxTextureResolution = 128))
        val r = AdaptiveRecommender.recommend(c, mem(MemoryPressure.HIGH), ThermalLevel.HOT, profile)
        assertTrue(r.size >= 3)
        assertEquals(r.sortedByDescending { it.urgency }, r)
        assertEquals(Urgency.WARNING, r.first().urgency)
    }

    @Test fun allGoodNeverAppearsAlongsideOtherRecommendations() {
        ThermalLevel.entries.forEach { t ->
            MemoryPressure.entries.forEach { m ->
                ProfileKind.entries.forEach { k ->
                    val r = AdaptiveRecommender.recommend(ctx(), mem(m), t, active(k))
                    assertTrue(r.isNotEmpty())
                    if (RecommendationCode.ALL_GOOD in codes(r)) assertEquals(1, r.size)
                }
            }
        }
    }

    @Test fun suggestedProfileIsNeverTheActiveOne() {
        ThermalLevel.entries.forEach { t ->
            MemoryPressure.entries.forEach { m ->
                ProfileKind.entries.forEach { k ->
                    AdaptiveRecommender.recommend(ctx(), mem(m), t, active(k)).forEach { rec ->
                        assertFalse("$t $m $k $rec", rec.suggestedProfile == k)
                    }
                }
            }
        }
    }
}
