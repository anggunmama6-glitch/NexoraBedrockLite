package com.nexora.bedrocklite.suitability

import com.nexora.bedrocklite.compat.VibrantCompatState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun input(
    ram: Long? = 7600, avail: Long? = 4000, lowMem: Boolean? = false, lowRamFlag: Boolean? = false, cores: Int? = 8,
    gpuKnown: Boolean = true, software: Boolean = false, vulkan: Int? = 1, gles: Int? = 3, sdk: Int = 34,
    thermal: Int? = 0, powerSave: Boolean? = false, compat: VibrantCompatState = VibrantCompatState.VERIFIED_SUPPORTED,
    obs: VibrantObservations = VibrantObservations.NONE,
) = SuitabilityInput(ram, avail, lowMem, lowRamFlag, cores, gpuKnown, software, vulkan, gles, sdk, thermal, powerSave, compat, obs)

private fun cat(i: SuitabilityInput, c: UsageCondition = UsageCondition.CURRENT) = VibrantSuitabilityAnalyzer.analyze(i).result(c).category
private fun SuitabilityResult.level(d: Dimension) = factors.filter { it.dimension == d }.map { it.level }

class VibrantSuitabilityAnalyzerTest {

    // ---------- kategori dasar ----------
    @Test fun capableCoolDeviceIsRecommended() = assertEquals(SuitabilityCategory.RECOMMENDED, cat(input()))
    @Test fun fourGbVulkanCoolIsStillRecommendedBecauseRamNeutral() = assertEquals(SuitabilityCategory.RECOMMENDED, cat(input(ram = 3900)))
    @Test fun threeGbIsOneConcernSoAdjustments() = assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, cat(input(ram = 3000)))
    @Test fun twoGbIsStrongConcernSoBorderline() = assertEquals(SuitabilityCategory.BORDERLINE, cat(input(ram = 2000)))
    @Test fun twoGbPlusPowerSaverPlusHighMemoryPressureIsNotRecommended() =
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(ram = 2000, powerSave = true, avail = 300)))
    @Test fun lowRamDeviceFlagIsStrongConcern() = assertEquals(SuitabilityCategory.BORDERLINE, cat(input(lowRamFlag = true)))
    @Test fun lowRamFlagPlusTwoGbIsNotRecommended() = assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(ram = 2000, lowRamFlag = true)))
    @Test fun softwareRendererIsBlocker() = assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(software = true)))
    @Test fun softwareRendererBlocksEvenInFreshSession() = assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(software = true), UsageCondition.FRESH_SESSION))
    @Test fun gles2OnlyIsBlocker() = assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(vulkan = -1, gles = 2)))
    @Test fun gles3WithoutVulkanIsNotPenalizedAsConcern() = assertEquals(SuitabilityCategory.RECOMMENDED, cat(input(vulkan = -1, gles = 3)))
    @Test fun vulkanDeclaredOutweighsNothingItIsJustFavorable() {
        val r = VibrantSuitabilityAnalyzer.analyze(input()).current
        assertEquals(listOf(FactorLevel.FAVORABLE), r.level(Dimension.GRAPHICS_API))
    }
    @Test fun glesInfoDoesNotImplyVulkan() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(vulkan = -1, gles = 3)).current
        assertEquals(FactorCode.GLES3_NO_VULKAN, r.factors.first { it.dimension == Dimension.GRAPHICS_API }.code)
    }

    // ---------- batas RAM (DeviceClassifier.ramClassGb) ----------
    @Test fun ramBoundaries() {
        fun lvl(mb: Long) = VibrantSuitabilityAnalyzer.analyze(input(ram = mb)).current.level(Dimension.TOTAL_MEMORY).first()
        assertEquals(FactorLevel.STRONG_CONCERN, lvl(1399)); assertEquals(FactorLevel.STRONG_CONCERN, lvl(1400)); assertEquals(FactorLevel.STRONG_CONCERN, lvl(2400))
        assertEquals(FactorLevel.CONCERN, lvl(2401)); assertEquals(FactorLevel.CONCERN, lvl(3400))
        assertEquals(FactorLevel.NEUTRAL, lvl(3401)); assertEquals(FactorLevel.NEUTRAL, lvl(4700))
        assertEquals(FactorLevel.FAVORABLE, lvl(4701)); assertEquals(FactorLevel.FAVORABLE, lvl(12000))
    }

    // ---------- batas RAM tersedia ----------
    @Test fun availableMemoryBoundaries() {
        fun lvl(avail: Long) = VibrantSuitabilityAnalyzer.analyze(input(ram = 10000, avail = avail)).current.level(Dimension.AVAILABLE_MEMORY).first()
        assertEquals(FactorLevel.BLOCKER, lvl(999)); assertEquals(FactorLevel.CONCERN, lvl(1000)); assertEquals(FactorLevel.CONCERN, lvl(1999))
        assertEquals(FactorLevel.NEUTRAL, lvl(2000)); assertEquals(FactorLevel.NEUTRAL, lvl(3499)); assertEquals(FactorLevel.FAVORABLE, lvl(3500))
    }
    @Test fun systemLowMemoryIsBlockerNow() = assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(lowMem = true)))
    @Test fun availableAboveTotalIsClamped() =
        assertEquals(FactorLevel.FAVORABLE, VibrantSuitabilityAnalyzer.analyze(input(ram = 4000, avail = 9999)).current.level(Dimension.AVAILABLE_MEMORY).first())

    // ---------- transisi termal ----------
    @Test fun thermalTransitions() {
        fun c(t: Int?) = cat(input(thermal = t))
        assertEquals(SuitabilityCategory.RECOMMENDED, c(0))
        assertEquals(SuitabilityCategory.RECOMMENDED, c(1))
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, c(2))
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, c(3))
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, c(4))
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, c(6))
    }
    @Test fun unknownThermalIsUnknownNotNormal() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(thermal = null)).current
        assertEquals(listOf(FactorLevel.UNKNOWN), r.level(Dimension.THERMAL))
        assertTrue(MissingInfo.THERMAL_STATUS in r.missing)
    }
    @Test fun negativeThermalCodeTreatedAsUnknown() =
        assertEquals(listOf(FactorLevel.UNKNOWN), VibrantSuitabilityAnalyzer.analyze(input(thermal = -1)).current.level(Dimension.THERMAL))
    @Test fun hotDeviceIsTransientSoFreshSessionRecovers() {
        val rep = VibrantSuitabilityAnalyzer.analyze(input(thermal = 3))
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, rep.current.category)
        assertEquals(SuitabilityCategory.RECOMMENDED, rep.freshSession.category)
        assertEquals(VibrantStance.NOT_ADVISED_RIGHT_NOW, rep.stance)
        assertTrue(rep.preserveVibrant)
        assertTrue(Adjustment.LET_DEVICE_COOL_DOWN in rep.current.adjustments)
    }
    @Test fun powerSaverIsOneConcernAndAdjustmentFirst() {
        val rep = VibrantSuitabilityAnalyzer.analyze(input(powerSave = true))
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, rep.current.category)
        assertEquals(Adjustment.DISABLE_POWER_SAVER, rep.current.adjustments.first())
        assertEquals(SuitabilityCategory.RECOMMENDED, rep.freshSession.category)
        assertTrue(Risk.POWER_SAVER_LIMITS in rep.current.risks)
    }

    // ---------- data kurang ----------
    @Test fun tooFewSignalsIsInsufficientData() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(ram = null, cores = null, gpuKnown = false, vulkan = null, gles = 3)).current
        assertEquals(SuitabilityCategory.INSUFFICIENT_DATA, r.category)
        assertEquals(EvidenceConfidence.LOW, r.confidence)
        assertTrue(MissingInfo.TOTAL_RAM in r.missing && MissingInfo.GPU_RENDERER in r.missing && MissingInfo.CPU_CORES in r.missing)
    }
    @Test fun exactlyTwoCoreSignalsIsEnoughButNotRecommendedWithoutAllCore() {
        val c = cat(input(ram = 7600, cores = null, gpuKnown = false, vulkan = 1))
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, c)
    }
    @Test fun unknownGpuRendererLowersConfidenceAndCapsAtAdjustments() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(gpuKnown = false)).current
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, r.category)
        assertEquals(EvidenceConfidence.LOW, r.confidence)
        assertTrue(Risk.LIMITED_DEVICE_DATA in r.risks)
    }
    @Test fun estimateOnlyConfidenceNeverExceedsMedium() =
        assertEquals(EvidenceConfidence.MEDIUM, VibrantSuitabilityAnalyzer.analyze(input()).current.confidence)
    @Test fun gpuNameKnowledgeIsNotScoredOnlyKnownness() {
        val a = VibrantSuitabilityAnalyzer.analyze(input()).current.factors.first { it.dimension == Dimension.GPU_RENDERER }
        assertEquals(FactorLevel.NEUTRAL, a.level)
    }

    // ---------- pengamatan manual ----------
    private fun obs(sessions: Int, good: Int = 0, poor: Int = 0, many: Int = 0, long: Int = 0, lGood: Int = 0, lPoor: Int = 0) =
        VibrantObservations(sessions, good, poor, many, long, lGood, lPoor)

    @Test fun observedGoodPromotesOneStep() =
        assertEquals(SuitabilityCategory.RECOMMENDED, cat(input(ram = 3000, obs = obs(3, good = 3))))
    @Test fun observedPoorDemotesOneStep() =
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, cat(input(obs = obs(3, poor = 3))))
    @Test fun observedPoorOnBorderlineBecomesNotRecommended() =
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(ram = 2000, obs = obs(3, poor = 3))))
    @Test fun observedGoodNeverOverridesBlocker() =
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, cat(input(software = true, obs = obs(5, good = 5))))
    @Test fun oneObservedSessionIsNotEnough() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(ram = 3000, obs = obs(1, good = 1))).current
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, r.category)
        assertTrue(MissingInfo.VIBRANT_OBSERVATIONS in r.missing)
    }
    @Test fun goodRequiresNoManyStutter() =
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, cat(input(ram = 3000, obs = obs(3, good = 3, many = 1))))
    @Test fun mixedObservationsDoNotShift() =
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, cat(input(ram = 3000, obs = obs(4, good = 2, poor = 2))))
    @Test fun highConfidenceNeedsThreeAgreeingSessionsAndThermalKnown() {
        val high = VibrantSuitabilityAnalyzer.analyze(input(obs = obs(3, good = 3))).current
        assertEquals(EvidenceConfidence.HIGH, high.confidence)
        val two = VibrantSuitabilityAnalyzer.analyze(input(obs = obs(2, good = 2))).current
        assertEquals(EvidenceConfidence.MEDIUM, two.confidence)
        val noThermal = VibrantSuitabilityAnalyzer.analyze(input(thermal = null, obs = obs(3, good = 3))).current
        assertEquals(EvidenceConfidence.MEDIUM, noThermal.confidence)
    }
    @Test fun observationsAloneCanDecideWithoutDeviceSignals() {
        val c = cat(input(ram = null, cores = null, gpuKnown = false, vulkan = null, gles = null, obs = obs(3, good = 3)))
        assertTrue(c != SuitabilityCategory.INSUFFICIENT_DATA)
    }
    @Test fun observedPoorAddsAdjustmentsAndRisk() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(obs = obs(3, poor = 3))).current
        assertTrue(Risk.OBSERVED_SLOW_OR_STUTTERY in r.risks)
        assertTrue(Adjustment.LOWER_RENDER_DISTANCE in r.adjustments)
        assertTrue(Adjustment.COMPARE_SETTINGS_WITH_MANUAL_BENCHMARK in r.adjustments)
    }
    @Test fun observationFactorIsLabeledAsUserEntered() {
        val f = VibrantSuitabilityAnalyzer.analyze(input(obs = obs(3, good = 3))).current.factors.first { it.code == FactorCode.OBSERVED_GOOD }
        assertEquals(EvidenceKind.USER_ENTERED_OBSERVATION, f.evidence)
    }

    // ---------- sesi panjang ----------
    @Test fun sustainedWithoutLongObservationsEqualsCurrentAndReportsMissing() {
        val rep = VibrantSuitabilityAnalyzer.analyze(input(ram = 3000, powerSave = true))
        assertEquals(rep.current.category, rep.sustained.category)
        assertTrue(MissingInfo.LONG_SESSION_OBSERVATIONS in rep.sustained.missing)
    }
    @Test fun longSessionPoorDemotesOnlySustained() {
        val o = obs(4, good = 3, poor = 1, long = 2, lPoor = 2)
        val rep = VibrantSuitabilityAnalyzer.analyze(input(obs = o))
        assertEquals(SuitabilityCategory.RECOMMENDED, rep.current.category)
        assertEquals(SuitabilityCategory.RECOMMENDED_WITH_ADJUSTMENTS, rep.sustained.category)
        assertTrue(Risk.SUSTAINED_SESSION_DEGRADATION in rep.sustained.risks)
        assertFalse(Risk.SUSTAINED_SESSION_DEGRADATION in rep.current.risks)
    }

    // ---------- kompatibilitas dan stance ----------
    @Test fun unknownCompatNeverPreservesOrAllowsEnable() {
        for (s in listOf(VibrantCompatState.UNKNOWN, VibrantCompatState.INSUFFICIENT_EVIDENCE, VibrantCompatState.VERSION_NOT_VERIFIED,
            VibrantCompatState.GAME_NOT_INSTALLED, VibrantCompatState.NOT_SUPPORTED)) {
            val rep = VibrantSuitabilityAnalyzer.analyze(input(compat = s))
            assertEquals(s.name, VibrantStance.NOT_ENABLEABLE_BY_EVIDENCE, rep.stance)
            assertFalse(s.name, rep.preserveVibrant)
            assertTrue(MissingInfo.VIBRANT_VERSION_EVIDENCE in rep.current.missing)
        }
    }
    @Test fun userConfirmedAllowsPreserve() =
        assertTrue(VibrantSuitabilityAnalyzer.analyze(input(compat = VibrantCompatState.USER_CONFIRMED_SUPPORTED)).preserveVibrant)
    @Test fun notSupportedAddsRiskButDeviceCategoryStillComputed() {
        val rep = VibrantSuitabilityAnalyzer.analyze(input(compat = VibrantCompatState.NOT_SUPPORTED))
        assertEquals(SuitabilityCategory.RECOMMENDED, rep.current.category)
        assertTrue(Risk.FEATURE_NOT_AVAILABLE_IN_VERSION in rep.current.risks)
    }
    @Test fun stanceMapping() {
        assertEquals(VibrantStance.PRESERVE, VibrantSuitabilityAnalyzer.analyze(input()).stance)
        assertEquals(VibrantStance.PRESERVE_WITH_ADJUSTMENTS, VibrantSuitabilityAnalyzer.analyze(input(ram = 3000)).stance)
        assertEquals(VibrantStance.TRY_ADJUSTMENTS_FIRST, VibrantSuitabilityAnalyzer.analyze(input(ram = 2000)).stance)
        assertEquals(VibrantStance.NOT_ADVISED_ON_THIS_DEVICE, VibrantSuitabilityAnalyzer.analyze(input(software = true)).stance)
    }

    // ---------- saran penyesuaian ----------
    @Test fun recommendedHasNoAdjustments() = assertTrue(VibrantSuitabilityAnalyzer.analyze(input()).current.adjustments.isEmpty())
    @Test fun adjustmentsAreOrderedLeastVisualCostFirstAndVibrantOffLast() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(ram = 2000, powerSave = true, avail = 300, obs = obs(3, poor = 3))).current
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, r.category)
        val order = r.adjustments
        assertEquals(order.sortedBy { it.ordinal }, order)
        assertEquals(Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF, order.last())
        assertTrue(order.indexOf(Adjustment.DISABLE_POWER_SAVER) < order.indexOf(Adjustment.LOWER_RENDER_DISTANCE))
    }
    @Test fun turnVibrantOffIsNeverSuggestedForRecommendedOrAdjustmentsOrBorderlineWithoutObservations() {
        for (i in listOf(input(), input(ram = 3000), input(ram = 2000))) {
            assertFalse(Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF in VibrantSuitabilityAnalyzer.analyze(i).current.adjustments)
        }
    }
    @Test fun transientHotDoesNotSuggestTurningVibrantOff() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(thermal = 4)).current
        assertEquals(SuitabilityCategory.NOT_RECOMMENDED, r.category)
        assertFalse(Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF in r.adjustments)
    }
    @Test fun persistentBlockerSuggestsTurningOffAsUserDecision() {
        val r = VibrantSuitabilityAnalyzer.analyze(input(software = true)).current
        assertTrue(Adjustment.CONSIDER_TURNING_VIBRANT_OFF_YOURSELF in r.adjustments)
    }

    // ---------- invarian ----------
    @Test fun everyResultListsConditionAndFactors() {
        val rep = VibrantSuitabilityAnalyzer.analyze(input())
        for (c in UsageCondition.entries) { assertEquals(c, rep.result(c).condition); assertTrue(rep.result(c).factors.isNotEmpty()) }
    }
    @Test fun freshSessionExcludesTransientFactors() {
        val r = VibrantSuitabilityAnalyzer.analyze(input()).freshSession
        assertTrue(r.factors.none { it.transient })
    }
    @Test fun observationsValidation() {
        assertFalse(runCatching { VibrantObservations(sessions = 2, goodSessions = 2, poorSessions = 1) }.isSuccess)
        assertFalse(runCatching { VibrantObservations(sessions = -1) }.isSuccess)
        assertFalse(runCatching { VibrantObservations(sessions = 2, longSessions = 3) }.isSuccess)
        assertTrue(runCatching { VibrantObservations(sessions = 2, goodSessions = 1, poorSessions = 1, longSessions = 2, longSessionsGood = 1, longSessionsPoor = 1) }.isSuccess)
    }
    @Test fun analysisIsDeterministic() = assertEquals(VibrantSuitabilityAnalyzer.analyze(input(ram = 3000, powerSave = true)), VibrantSuitabilityAnalyzer.analyze(input(ram = 3000, powerSave = true)))
    @Test fun extremeInputsDoNotCrash() {
        VibrantSuitabilityAnalyzer.analyze(input(ram = 0, avail = -5, cores = 0, sdk = 0, thermal = 99))
        VibrantSuitabilityAnalyzer.analyze(input(ram = Long.MAX_VALUE, avail = Long.MAX_VALUE))
        VibrantSuitabilityAnalyzer.analyze(input(ram = -1, avail = null))
    }
}
