package com.nexora.bedrocklite.recommend

import com.nexora.bedrocklite.advisor.MemoryAssessment
import com.nexora.bedrocklite.advisor.MemoryPressure
import com.nexora.bedrocklite.advisor.ThermalAction
import com.nexora.bedrocklite.advisor.ThermalEvent
import com.nexora.bedrocklite.advisor.ThermalGuidanceEngine
import com.nexora.bedrocklite.advisor.Urgency
import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.CompatibilityIntelligence
import com.nexora.bedrocklite.compat.InstallerHint
import com.nexora.bedrocklite.compat.MINECRAFT_PACKAGE
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.compat.VersionEntry
import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.suitability.EvidenceConfidence
import com.nexora.bedrocklite.suitability.SuitabilityInput
import com.nexora.bedrocklite.suitability.VibrantObservations
import com.nexora.bedrocklite.suitability.VibrantSuitabilityAnalyzer
import java.time.LocalDate
import com.nexora.bedrocklite.profiles.VibrantPreference as P
import com.nexora.bedrocklite.suitability.SuitabilityCategory as C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val ok = VersionEntry("1.21", true, null, "https://example.invalid/n", "2026-10-01", "bukti")
    private fun verdict(supported: Boolean = true, installed: Boolean = true): com.nexora.bedrocklite.compat.CompatibilityVerdict {
        val db = CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, null, if (supported) listOf(ok) else emptyList())
        val inst = if (installed) MinecraftInstall(MINECRAFT_PACKAGE, "1.21.80.3", 1, InstallerHint.GOOGLE_PLAY) else null
        return CompatibilityIntelligence(db, { LocalDate.of(2026, 12, 8) }).assess(inst)
    }
    private fun suit(
        ram: Long? = 7600, avail: Long? = 4000, thermal: Int? = 0, power: Boolean? = false, lowRam: Boolean? = false, software: Boolean = false,
        compat: VibrantCompatState = VibrantCompatState.VERIFIED_SUPPORTED, obs: VibrantObservations = VibrantObservations.NONE,
        vulkan: Int? = 1, gpuKnown: Boolean = true, cores: Int? = 8, lowMem: Boolean? = false,
    ) = VibrantSuitabilityAnalyzer.analyze(SuitabilityInput(ram, avail, lowMem, lowRam, cores, gpuKnown, software, vulkan, 3, 34, thermal, power, compat, obs))

    private fun ctx(tier: DeviceTier) = DeviceContext(tier, GraphicsSupport.VULKAN, PerformanceOutlook.LIKELY_SMOOTH, VibrantEvidence.SUPPORTED_VERIFIED)

    private fun input(
        kind: ProfileKind = ProfileKind.BALANCED, tier: DeviceTier = DeviceTier.HIGH, thermalStatus: Int? = 0,
        history: List<ThermalEvent> = emptyList(), mem: MemoryPressure = MemoryPressure.LOW, memPct: Int? = 60,
        report: com.nexora.bedrocklite.suitability.SuitabilityReport = suit(), compat: com.nexora.bedrocklite.compat.CompatibilityVerdict = verdict(),
        power: Boolean? = false, lowRam: Boolean? = false, packs: ResourcePackFacts? = null, tradeoff: ObservedTradeoff? = null, now: Long = 100 * 60_000L, sdk: Int = 34,
    ) = AdvisorInput(report, compat, BuiltInProfiles.create(kind, ctx(tier)), tier, MemoryAssessment(mem, memPct, emptyList()),
        ThermalGuidanceEngine.assess(thermalStatus, sdk, history, now), power, lowRam, packs, tradeoff)

    private val engine = RecommendationEngine()
    private fun ids(i: AdvisorInput) = engine.recommend(i).items.map { it.id }
    private fun find(i: AdvisorInput, id: String) = engine.recommend(i).items.first { it.id == id }

    // ---------- invarian wajib ----------
    @Test fun everyRecommendationHasAllRequiredFields() {
        val scenarios = listOf(
            input(), input(thermalStatus = 3), input(thermalStatus = 5, mem = MemoryPressure.CRITICAL, memPct = 5),
            input(report = suit(ram = 2000, power = true), power = true, lowRam = true, tier = DeviceTier.LOW),
            input(report = suit(software = true)), input(report = suit(compat = VibrantCompatState.UNKNOWN), compat = verdict(false)),
            input(thermalStatus = null, sdk = 28), input(packs = ResourcePackFacts(3, 2, 1, 0, 512)),
        )
        for (s in scenarios) for (r in engine.recommend(s).items) {
            assertTrue(r.id, r.title.isNotBlank() && r.explanation.isNotBlank() && r.reason.isNotBlank())
            assertTrue(r.id, r.evidence.isNotEmpty() && r.expectedBenefit.isNotBlank() && r.potentialDownside.isNotBlank() && r.userAction.isNotBlank())
        }
    }
    @Test fun noRecommendationCanAutomaticallyChangeMinecraft() {
        val scenarios = listOf(input(), input(thermalStatus = 3), input(report = suit(ram = 2000), tier = DeviceTier.ENTRY), input(report = suit(software = true)))
        for (s in scenarios) for (r in engine.recommend(s).items) {
            assertFalse(r.id, r.mode == ExecutionMode.AUTOMATIC_IN_NEXORA && r.target != ActionTarget.NEXORA_APP)
            assertFalse(r.id, r.target == ActionTarget.MINECRAFT_SETTINGS && r.mode != ExecutionMode.MANUAL)
        }
    }
    @Test fun invariantRejectsAutomaticMinecraftChange() {
        val bad = runCatching {
            DetailedRecommendation("x", RecommendationCategory.STABILITY, "t", "e", "r", listOf("ev"), "b", "d", EvidenceConfidence.LOW, "a",
                ExecutionMode.AUTOMATIC_IN_NEXORA, ActionTarget.MINECRAFT_SETTINGS, Urgency.INFO)
        }
        assertTrue(bad.isFailure)
        val noEvidence = runCatching {
            DetailedRecommendation("x", RecommendationCategory.STABILITY, "t", "e", "r", emptyList(), "b", "d", EvidenceConfidence.LOW, "a",
                ExecutionMode.MANUAL, ActionTarget.USER_BEHAVIOR, Urgency.INFO)
        }
        assertTrue(noEvidence.isFailure)
    }
    @Test fun idsAreUniqueAndOrderedByUrgencyThenCategory() {
        val items = engine.recommend(input(thermalStatus = 5, mem = MemoryPressure.CRITICAL, memPct = 4, power = true, report = suit(power = true, avail = 100, thermal = 5))).items
        assertEquals(items.map { it.id }.distinct(), items.map { it.id })
        assertEquals(items.sortedWith(compareByDescending<DetailedRecommendation> { it.urgency }.thenBy { it.category.ordinal }.thenBy { it.id }), items)
    }

    // ---------- modul independen ----------
    @Test fun calmCapableDeviceGetsOnlyPreserveInfo() {
        val set = engine.recommend(input())
        assertEquals(listOf("vibrant.preserve"), set.items.map { it.id })
        assertTrue(RecommendationCategory.THERMAL in set.categoriesWithoutFindings)
    }
    @Test fun modulesAreIndependent() {
        val only = RecommendationEngine(listOf(PowerSavingModule))
        val set = only.recommend(input(power = true))
        assertEquals(listOf("power.saver_on"), set.items.map { it.id })
        assertEquals(9, set.categoriesWithoutFindings.size)
    }
    @Test fun powerSaverRecommendationIsManualAndroidSetting() {
        val r = find(input(power = true, report = suit(power = true)), "power.saver_on")
        assertEquals(ExecutionMode.MANUAL, r.mode); assertEquals(ActionTarget.ANDROID_SETTINGS, r.target); assertTrue(r.manualSteps.isNotEmpty())
    }
    @Test fun powerSaverUnknownOrOffGivesNothing() {
        assertFalse("power.saver_on" in ids(input(power = null)))
        assertFalse("power.saver_on" in ids(input(power = false)))
    }

    // ---------- termal ----------
    @Test fun thermalRecommendationsFollowTransitions() {
        assertTrue(ids(input(thermalStatus = 0)).none { it.startsWith("thermal.") })
        assertTrue(ids(input(thermalStatus = 1)).none { it.startsWith("thermal.") })
        assertEquals(Urgency.INFO, find(input(thermalStatus = 2), "thermal.moderate").urgency)
        assertEquals(Urgency.WARNING, find(input(thermalStatus = 3), "thermal.serious").urgency)
        assertEquals(Urgency.WARNING, find(input(thermalStatus = 4), "thermal.critical").urgency)
    }
    @Test fun sustainedThermalEscalates() {
        val h = listOf(ThermalEvent(0, 0), ThermalEvent(50 * 60_000L, 2))
        assertTrue("thermal.moderate_sustained" in ids(input(thermalStatus = 2, history = h)))
        val h2 = listOf(ThermalEvent(0, 0), ThermalEvent(50 * 60_000L, 3))
        assertTrue("thermal.serious_sustained" in ids(input(thermalStatus = 3, history = h2)))
    }
    @Test fun thermalTextExplainsItIsNotATemperature() {
        val r = find(input(thermalStatus = 3), "thermal.serious")
        assertTrue(r.evidence.any { it.contains("bukan suhu") })
        assertTrue(r.evidence.none { Regex("""\d+\s*°""").containsMatchIn(it) })
    }
    @Test fun thermalUnavailableOnOldAndroidIsExplained() {
        val r = find(input(thermalStatus = null, sdk = 28), "thermal.unavailable")
        assertTrue(r.reason.contains("Android 10"))
    }
    @Test fun criticalThermalAlsoFlagsStability() {
        assertTrue("stability.crash_risk" in ids(input(thermalStatus = 5)))
        assertEquals(ThermalAction.STOP_AND_COOL_DOWN, input(thermalStatus = 5).thermal.action)
    }

    // ---------- memori / latar belakang ----------
    @Test fun memoryPressureRecommendationsAndSeverity() {
        assertEquals(Urgency.ADVICE, find(input(mem = MemoryPressure.HIGH, memPct = 15), "mem.high").urgency)
        assertEquals(Urgency.WARNING, find(input(mem = MemoryPressure.CRITICAL, memPct = 5), "mem.critical").urgency)
        assertTrue(ids(input(mem = MemoryPressure.MODERATE)).none { it.startsWith("mem.") })
        assertTrue(ids(input(mem = MemoryPressure.UNKNOWN, memPct = null)).none { it.startsWith("mem.") })
    }
    @Test fun nexoraNeverClaimsToCloseApps() {
        val r = find(input(mem = MemoryPressure.HIGH, memPct = 15), "mem.high")
        assertEquals(ActionTarget.ANDROID_SETTINGS, r.target)
        assertTrue(r.userAction.contains("Tutup aplikasi"))
    }
    @Test fun smallRamGetsBackgroundHabitUnlessPressureAlreadyCovered() {
        assertTrue("bg.small_ram_habit" in ids(input(report = suit(ram = 2000), lowRam = true, tier = DeviceTier.LOW)))
        assertFalse("bg.small_ram_habit" in ids(input(report = suit(ram = 2000), lowRam = true, tier = DeviceTier.LOW, mem = MemoryPressure.HIGH, memPct = 12)))
        assertFalse("bg.small_ram_habit" in ids(input()))
    }

    // ---------- render distance ----------
    @Test fun renderDistanceAboveDeviceLimitIsFlagged() {
        val base = input(tier = DeviceTier.ENTRY, report = suit(ram = 2000))
        val custom = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(renderDistanceChunks = 20)))
        val r = find(custom, "rd.above_device_limit")
        assertEquals(12, r.suggestedValue); assertEquals(EvidenceConfidence.LOW, r.confidence)
        assertTrue(r.evidence.any { it.contains("bukan angka resmi") })
    }
    @Test fun renderDistanceWithinLimitAndNoRiskGivesNothing() = assertTrue(ids(input()).none { it.startsWith("rd.") })
    @Test fun lowerForConditionsNeverGoesBelowPerformanceFloor() {
        val base = input(tier = DeviceTier.MID, report = suit(power = true, avail = 1500, ram = 6000), power = true)
        val tight = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(renderDistanceChunks = 11)))
        val rec = engine.recommend(tight).items.firstOrNull { it.id == "rd.lower_for_conditions" }
        // lantai Performance MID = 10; 11*3/4 = 8 -> ditahan di 10
        if (rec != null) assertTrue(rec.suggestedValue!! >= 10)
    }
    @Test fun observedTradeoffProducesEvidenceBasedRecommendationLabeledUserEntered() {
        val tr = ObservedTradeoff(12, 8, 3, 3, true, 10)
        val base = input(tier = DeviceTier.HIGH)
        val withRd12 = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(renderDistanceChunks = 12)), tradeoff = tr)
        val r = find(withRd12, "rd.observed_lower_is_smoother")
        assertEquals(8, r.suggestedValue); assertEquals(EvidenceConfidence.HIGH, r.confidence)
        assertTrue(r.reason.contains("kamu isi sendiri"))
    }
    @Test fun observedTradeoffWithFewSessionsIsMediumConfidence() {
        val tr = ObservedTradeoff(12, 8, 2, 3, true, null)
        val base = input()
        val i = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(renderDistanceChunks = 12)), tradeoff = tr)
        assertEquals(EvidenceConfidence.MEDIUM, find(i, "rd.observed_lower_is_smoother").confidence)
    }
    @Test fun observedNoImprovementDoesNotPushLoweringRenderDistance() {
        val tr = ObservedTradeoff(12, 8, 3, 3, false, null)
        val base = input(report = suit(power = true), power = true)
        val i = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(renderDistanceChunks = 12)), tradeoff = tr)
        val list = ids(i)
        assertTrue("rd.observed_not_the_bottleneck" in list)
        assertFalse("rd.lower_for_conditions" in list)
    }

    // ---------- graphics quality / profil ----------
    @Test fun performanceProfileOnCapableCalmDeviceSuggestsBalanced() {
        val r = find(input(kind = ProfileKind.PERFORMANCE), "gfx.can_raise_quality")
        assertEquals(ProfileKind.BALANCED, r.suggestedProfile); assertEquals(ExecutionMode.MANUAL, r.mode)
        assertTrue(r.potentialDownside.contains("Tidak ada angka FPS"))
    }
    @Test fun noRaiseSuggestionWhenHotOrUnverified() {
        assertFalse("gfx.can_raise_quality" in ids(input(kind = ProfileKind.PERFORMANCE, thermalStatus = 3, report = suit(thermal = 3))))
        assertFalse("gfx.can_raise_quality" in ids(input(kind = ProfileKind.PERFORMANCE, report = suit(compat = VibrantCompatState.UNKNOWN), compat = verdict(false))))
    }
    @Test fun visualPriorityOnBorderlineDeviceSuggestsBalancedWithoutDisablingAnything() {
        val r = find(input(kind = ProfileKind.VISUAL_PRIORITY, tier = DeviceTier.LOW, report = suit(ram = 2000)), "gfx.visual_priority_too_heavy")
        assertEquals(ProfileKind.BALANCED, r.suggestedProfile)
        assertTrue(r.potentialDownside.contains("Tidak ada yang dimatikan otomatis"))
    }

    // ---------- Vibrant ----------
    @Test fun unknownCompatibilityNeverRecommendsEnabling() {
        val i = input(report = suit(compat = VibrantCompatState.UNKNOWN), compat = verdict(false))
        val r = find(i, "vibrant.unverified")
        assertTrue(r.explanation.contains("tidak menganggapnya didukung"))
        assertTrue(ids(i).none { it == "vibrant.preserve" || it == "vibrant.preserve_adjust" })
    }
    @Test fun notInstalledGameSaysSo() = assertTrue("vibrant.no_game" in ids(input(report = suit(compat = VibrantCompatState.GAME_NOT_INSTALLED), compat = verdict(false, installed = false))))
    @Test fun hotDeviceDefersInsteadOfAbandoning() {
        val i = input(thermalStatus = 3, report = suit(thermal = 3))
        val r = find(i, "vibrant.defer")
        assertTrue(r.explanation.contains("Direkomendasikan"))
    }
    @Test fun softwareRendererIsNotAdvisedButNotForced() {
        val r = find(input(report = suit(software = true)), "vibrant.not_advised")
        assertTrue(r.userAction.contains("matikan sendiri")); assertTrue(r.potentialDownside.contains("tidak mematikan apa pun otomatis"))
    }
    @Test fun adjustmentsListedForRecommendedWithAdjustments() {
        val r = find(input(report = suit(power = true), power = true), "vibrant.preserve_adjust")
        assertTrue(r.explanation.contains("hemat daya"))
    }
    @Test fun staleEvidenceRecommendationAppearsWhenOutdated() {
        val old = VersionEntry("1.21", true, null, "https://example.invalid/n", "2024-01-01", "bukti")
        val v = CompatibilityIntelligence(CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, null, listOf(old)), { LocalDate.of(2026, 12, 8) })
            .assess(MinecraftInstall(MINECRAFT_PACKAGE, "1.21.80.3", 1, InstallerHint.GOOGLE_PLAY))
        assertTrue("vibrant.evidence_stale" in ids(input(compat = v)))
    }

    // ---------- resource pack ----------
    @Test fun highImpactPacksAreFlaggedAsEstimateNotMeasured() {
        val r = find(input(packs = ResourcePackFacts(3, 2, 1, 0, 1024)), "pack.high_estimated_impact")
        assertTrue(r.explanation.contains("perkiraan")); assertTrue(r.potentialDownside.contains("tidak menghapus"))
        assertEquals(EvidenceConfidence.LOW, r.confidence)
    }
    @Test fun noPackFactsMeansNoPackRecommendation() = assertTrue(ids(input(packs = null)).none { it.startsWith("pack.") })
    @Test fun unknownImpactOnlyInformational() {
        val r = find(input(packs = ResourcePackFacts(2, 0, 0, 2, null)), "pack.unknown_impact")
        assertEquals(Urgency.INFO, r.urgency)
    }
    @Test fun profileTextureAboveDeviceLimit() {
        val base = input(tier = DeviceTier.ENTRY, report = suit(ram = 2000))
        val c = base.copy(activeProfile = base.activeProfile.copy(settings = base.activeProfile.settings.copy(maxTextureResolution = 128)))
        assertEquals(32, find(c, "pack.profile_texture_above_device").suggestedValue)
    }

    // ---------- stabilitas ----------
    @Test fun insufficientDataExplainsMissingInfoAndDoesNotGuess() {
        val rep = suit(ram = null, cores = null, gpuKnown = false, vulkan = null)
        val r = find(input(report = rep), "stability.limited_data")
        assertTrue(r.evidence.any { it.startsWith("Belum terbaca") })
    }
    @Test fun criticalMemoryFlagsCrashRisk() = assertTrue("stability.crash_risk" in ids(input(mem = MemoryPressure.CRITICAL, memPct = 4)))

    // ---------- profil dari analisis kelayakan ----------
    @Test fun profilesPreserveVibrantInPerformanceWhenCapable() {
        val c = DeviceContext(DeviceTier.MID, GraphicsSupport.VULKAN, PerformanceOutlook.UNCERTAIN, VibrantEvidence.SUPPORTED_VERIFIED, com.nexora.bedrocklite.suitability.SuitabilityCategory.RECOMMENDED)
        assertEquals(com.nexora.bedrocklite.profiles.VibrantPreference.FAVOR_PERFORMANCE, BuiltInProfiles.create(ProfileKind.PERFORMANCE, c).settings.vibrant)
        assertEquals(com.nexora.bedrocklite.profiles.VibrantPreference.FAVOR_VISUALS, BuiltInProfiles.create(ProfileKind.VISUAL_PRIORITY, c).settings.vibrant)
        assertEquals(com.nexora.bedrocklite.profiles.VibrantPreference.FAVOR_PERFORMANCE, BuiltInProfiles.create(ProfileKind.BALANCED, c).settings.vibrant)
    }
    @Test fun profilesNeverEnableVibrantForUnverifiedEvenIfCapable() {
        for (e in listOf(VibrantEvidence.UNVERIFIED, VibrantEvidence.INSUFFICIENT_DATA, VibrantEvidence.NOT_SUPPORTED, VibrantEvidence.NOT_INSTALLED)) {
            val c = DeviceContext(DeviceTier.HIGH, GraphicsSupport.VULKAN, PerformanceOutlook.LIKELY_SMOOTH, e, com.nexora.bedrocklite.suitability.SuitabilityCategory.RECOMMENDED)
            for (k in listOf(ProfileKind.BALANCED, ProfileKind.PERFORMANCE, ProfileKind.VISUAL_PRIORITY))
                assertEquals("$e $k", com.nexora.bedrocklite.profiles.VibrantPreference.OFF, BuiltInProfiles.create(k, c).settings.vibrant)
        }
    }
    @Test fun profilesFollowSuitabilityCategories() {
        fun v(kind: ProfileKind, cat: com.nexora.bedrocklite.suitability.SuitabilityCategory) =
            BuiltInProfiles.create(kind, DeviceContext(DeviceTier.HIGH, GraphicsSupport.VULKAN, PerformanceOutlook.LIKELY_SMOOTH, VibrantEvidence.SUPPORTED_VERIFIED, cat)).settings.vibrant
        assertEquals(P.FAVOR_VISUALS, v(ProfileKind.BALANCED, C.RECOMMENDED))
        assertEquals(P.FAVOR_PERFORMANCE, v(ProfileKind.PERFORMANCE, C.RECOMMENDED_WITH_ADJUSTMENTS))
        assertEquals(P.FAVOR_VISUALS, v(ProfileKind.VISUAL_PRIORITY, C.RECOMMENDED_WITH_ADJUSTMENTS))
        assertEquals(P.FAVOR_PERFORMANCE, v(ProfileKind.BALANCED, C.BORDERLINE))
        assertEquals(P.OFF, v(ProfileKind.PERFORMANCE, C.BORDERLINE))
        assertEquals(P.OFF, v(ProfileKind.BALANCED, C.NOT_RECOMMENDED))
        assertEquals(P.OFF, v(ProfileKind.VISUAL_PRIORITY, C.INSUFFICIENT_DATA))
    }
    @Test fun nullSuitabilityKeepsLegacyBehaviour() {
        val c = DeviceContext(DeviceTier.MID, GraphicsSupport.VULKAN, PerformanceOutlook.LIKELY_SMOOTH, VibrantEvidence.SUPPORTED_VERIFIED)
        assertNull(c.suitability)
        assertEquals(com.nexora.bedrocklite.profiles.VibrantPreference.OFF, BuiltInProfiles.create(ProfileKind.PERFORMANCE, c).settings.vibrant)
    }
}
