package com.nexora.bedrocklite.analysis

import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.InstallerHint
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.device.*
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.suitability.SuitabilityCategory
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class VibrantAnalysisTest {
    private fun report(ram: Measured<Long> = Measured.Value(7600L), gpu: Measured<GpuInfo> = Measured.Value(GpuInfo("Adreno", null, null, false)),
                       glEs: Measured<String> = Measured.Value("3.2"), sdk: Int = 34) = DeviceCapabilityReport(
        "X", "Y", sdk, listOf("arm64-v8a"), ram, Measured.Value(3000L), Measured.Value(false), Measured.Value(8), Measured.Unavailable("-"),
        gpu, glEs, Measured.Value(1), GraphicsSupport.VULKAN, Measured.Value("1080x2400"), Measured.Value(60f), Measured.Value(1000L),
        Measured.Value(0), DeviceClassifier.classify(ClassifierInput(7600, 8, 1, 3, true)), 0L,
        powerSaveMode = Measured.Value(false), lowRamDevice = Measured.Value(false),
    )
    private val install = MinecraftInstall("com.mojang.minecraftpe", "1.21.50", 1, InstallerHint.GOOGLE_PLAY)
    private fun core(d: DeviceCapabilityReport, inst: MinecraftInstall? = install, thermal: Int? = null) =
        VibrantAnalysisAssembler.core(d, inst, CompatDatabase.EMPTY, LocalDate.of(2026, 12, 9), null, thermal, emptyList(), emptyList(), 0L)

    @Test fun glEsMajorParsing() {
        assertEquals(3, SuitabilityInputFactory.glEsMajor("3.2")); assertEquals(3, SuitabilityInputFactory.glEsMajor("OpenGL ES 3.0 foo"))
        assertNull(SuitabilityInputFactory.glEsMajor(null)); assertNull(SuitabilityInputFactory.glEsMajor("abc"))
    }
    @Test fun emptyDatabaseNeverYieldsSupportedState() {
        val c = core(report())
        assertFalse(c.verdict.allowsEnableRecommendation)
        assertNotEquals(VibrantCompatState.VERIFIED_SUPPORTED, c.verdict.state)
    }
    @Test fun notInstalledGivesGameNotInstalled() = assertEquals(VibrantCompatState.GAME_NOT_INSTALLED, core(report(), null).verdict.state)
    @Test fun missingGpuAndRamIsNotInferred() {
        val u = Measured.Unavailable("x")
        val d = report(ram = u, gpu = u, glEs = u).copy(cpuCores = u, vulkanLevel = u, availableRamMb = u, thermalStatus = u, powerSaveMode = u, lowRamDevice = u, systemLowMemory = u)
        val c = core(d)
        assertEquals(SuitabilityCategory.INSUFFICIENT_DATA, c.suitability.freshSession.category)
    }
    @Test fun thermalUnavailableOnOldApi() {
        assertEquals(com.nexora.bedrocklite.advisor.ThermalCondition.UNAVAILABLE, core(report(sdk = 28)).thermal.condition)
    }
    @Test fun liveThermalOverridesReport() = assertEquals(3, core(report(), thermal = 3).thermal.rawStatus)
    @Test fun recommendationsRunAndAreStable() {
        val d = report(); val c = core(d)
        val ctx = DeviceContext(d.classification.tier, d.graphicsSupport, com.nexora.bedrocklite.compat.PerformanceOutlook.LIKELY_SMOOTH, c.legacyEvidence, c.suitability.freshSession.category)
        val profile = BuiltInProfiles.all(ctx).first { it.id == BuiltInProfiles.BALANCED_ID }
        val a = VibrantAnalysisAssembler.recommend(c, d, profile, null); val b = VibrantAnalysisAssembler.recommend(c, d, profile, null)
        assertEquals(a.recommendations, b.recommendations)
        assertTrue(a.recommendations.items.none { it.mode == com.nexora.bedrocklite.recommend.ExecutionMode.AUTOMATIC_IN_NEXORA && it.target != com.nexora.bedrocklite.recommend.ActionTarget.NEXORA_APP })
    }
}
