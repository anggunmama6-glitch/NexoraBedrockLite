package com.nexora.bedrocklite.compat

import com.nexora.bedrocklite.device.ClassifierInput
import com.nexora.bedrocklite.device.Confidence
import com.nexora.bedrocklite.device.DeviceClassification
import com.nexora.bedrocklite.device.DeviceClassifier
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilityEngineTest {
    private fun install(version: String? = "1.21.80.3", hint: InstallerHint = InstallerHint.GOOGLE_PLAY) =
        MinecraftInstall(MINECRAFT_PACKAGE, version, 1L, hint)

    private fun device(tier: DeviceTier, confidence: Confidence = Confidence.FULL) =
        DeviceClassification(tier, 0, 4, confidence, emptySet(), false)

    private fun db(vararg e: VersionEntry) = CompatDatabase(1, "test", e.toList())

    @Test fun notInstalled() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY).assess(null, device(DeviceTier.HIGH), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.NOT_INSTALLED, r.versionAvailability)
        assertEquals(PerformanceOutlook.NOT_ASSESSED, r.vibrantOutlook)
        assertEquals(listOf(CompatWarning.NOT_INSTALLED), r.warnings)
    }

    @Test fun emptyDatabaseNeverClaimsSupport() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY).assess(install(), device(DeviceTier.HIGH), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.UNKNOWN, r.versionAvailability)
        assertTrue(CompatWarning.DATABASE_EMPTY in r.warnings)
    }

    @Test fun unknownVersionWithPopulatedDatabase() {
        val e = VersionEntry("1.20", true, null)
        val r = CompatibilityEngine(db(e)).assess(install("1.21.80.3"), device(DeviceTier.MID), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.UNKNOWN, r.versionAvailability)
        assertTrue(CompatWarning.VERSION_NOT_IN_DATABASE in r.warnings)
    }

    @Test fun unreadableVersion() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY).assess(install(null), device(DeviceTier.MID), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.UNKNOWN, r.versionAvailability)
        assertTrue(CompatWarning.VERSION_UNREADABLE in r.warnings)
    }

    @Test fun databaseSaysNotAvailable() {
        val r = CompatibilityEngine(db(VersionEntry("1.21", false, "x")))
            .assess(install("1.21.80.3"), device(DeviceTier.HIGH), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.NOT_AVAILABLE, r.versionAvailability)
        assertEquals(PerformanceOutlook.NOT_ASSESSED, r.vibrantOutlook)
    }

    @Test fun databaseSaysAvailableOnHighVulkanDeviceIsLikelySmooth() {
        val r = CompatibilityEngine(db(VersionEntry("1.21", true, null)))
            .assess(install("1.21.80.3"), device(DeviceTier.HIGH), GraphicsSupport.VULKAN)
        assertEquals(VersionAvailability.AVAILABLE, r.versionAvailability)
        assertEquals(PerformanceOutlook.LIKELY_SMOOTH, r.vibrantOutlook)
    }

    @Test fun entryTierIsUnlikelyEvenIfVersionAvailable() {
        val r = CompatibilityEngine(db(VersionEntry("1.21", true, null)))
            .assess(install(), device(DeviceTier.ENTRY), GraphicsSupport.VULKAN)
        assertEquals(PerformanceOutlook.UNLIKELY, r.vibrantOutlook)
        assertTrue(CompatWarning.ENTRY_TIER_DEVICE in r.warnings)
    }

    @Test fun gles2OnlyIsUnlikely() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY)
            .assess(install(), device(DeviceTier.HIGH), GraphicsSupport.GLES2_OR_LOWER)
        assertEquals(PerformanceOutlook.UNLIKELY, r.vibrantOutlook)
        assertTrue(CompatWarning.NO_MODERN_GRAPHICS_API in r.warnings)
    }

    @Test fun limitedDataNeverGivesLikelySmooth() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY)
            .assess(install(), device(DeviceTier.HIGH, Confidence.LIMITED), GraphicsSupport.VULKAN)
        assertEquals(PerformanceOutlook.UNCERTAIN, r.vibrantOutlook)
        assertTrue(CompatWarning.LIMITED_DEVICE_DATA in r.warnings)
    }

    @Test fun nonStoreInstallIsFlagged() {
        val r = CompatibilityEngine(CompatDatabase.EMPTY)
            .assess(install(hint = InstallerHint.OTHER_INSTALLER), device(DeviceTier.MID), GraphicsSupport.VULKAN)
        assertTrue(CompatWarning.NON_STORE_INSTALL in r.warnings)
    }

    @Test fun longestDottedPrefixWinsAndRespectsBoundaries() {
        val engine = CompatibilityEngine(db(VersionEntry("1.21", null, "a"), VersionEntry("1.21.80", true, "b")))
        assertEquals("b", engine.findEntry("1.21.80.3")?.note)
        assertEquals("a", engine.findEntry("1.21.9")?.note)
        assertNull(engine.findEntry("1.210.1"))
    }

    @Test fun classifierOutputFeedsEngine() {
        val c = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3))
        val r = CompatibilityEngine(db(VersionEntry("1.21", true, null)))
            .assess(install(), c, GraphicsSupport.VULKAN)
        assertEquals(PerformanceOutlook.LIKELY_SMOOTH, r.vibrantOutlook)
    }
}

class VibrantEvidenceTest {
    private fun install(v: String? = "1.21.80.3") = MinecraftInstall(MINECRAFT_PACKAGE, v, 1L, InstallerHint.GOOGLE_PLAY)
    private fun dev(c: Confidence = Confidence.FULL) = DeviceClassification(DeviceTier.HIGH, 0, 8, c, emptySet(), false)
    private fun db(flag: Boolean?) = CompatDatabase(2, "t", listOf(VersionEntry("1.21", flag, null, "https://x.invalid", "2026-01-01")))
    private fun report(db: CompatDatabase, i: MinecraftInstall? = install(), d: DeviceClassification = dev(), confirmed: String? = null) =
        CompatibilityEngine(db).assess(i, d, GraphicsSupport.VULKAN, confirmed)

    @Test fun notInstalled() = assertEquals(VibrantEvidence.NOT_INSTALLED, report(db(true), i = null).vibrantEvidence)

    @Test fun verifiedOnlyWhenSourcedDatabaseSaysAvailable() =
        assertEquals(VibrantEvidence.SUPPORTED_VERIFIED, report(db(true)).vibrantEvidence)

    @Test fun databaseNegativeBeatsEverythingElse() {
        assertEquals(VibrantEvidence.NOT_SUPPORTED, report(db(false), confirmed = "1.21.80.3").vibrantEvidence)
        assertEquals(VibrantEvidence.NOT_SUPPORTED, report(db(false), d = dev(Confidence.LIMITED)).vibrantEvidence)
    }

    @Test fun unknownVersionIsUnverifiedNeverSupported() {
        assertEquals(VibrantEvidence.UNVERIFIED, report(db(null)).vibrantEvidence)
        assertEquals(VibrantEvidence.UNVERIFIED, report(CompatDatabase.EMPTY).vibrantEvidence)
        assertEquals(VibrantEvidence.UNVERIFIED, report(db(true), i = install("1.19.0")).vibrantEvidence)
    }

    @Test fun unreadableVersionIsUnverified() =
        assertEquals(VibrantEvidence.UNVERIFIED, report(db(true), i = install(null)).vibrantEvidence)

    @Test fun limitedDeviceDataIsInsufficientEvenIfDatabaseSaysAvailable() {
        assertEquals(VibrantEvidence.INSUFFICIENT_DATA, report(db(true), d = dev(Confidence.LIMITED)).vibrantEvidence)
        assertEquals(VibrantEvidence.INSUFFICIENT_DATA, report(CompatDatabase.EMPTY, d = dev(Confidence.LIMITED)).vibrantEvidence)
    }

    @Test fun userConfirmationAppliesOnlyToExactInstalledVersion() {
        assertEquals(VibrantEvidence.SUPPORTED_USER_CONFIRMED, report(CompatDatabase.EMPTY, confirmed = "1.21.80.3").vibrantEvidence)
        assertEquals(VibrantEvidence.UNVERIFIED, report(CompatDatabase.EMPTY, confirmed = "1.21.70.1").vibrantEvidence)
        assertEquals(VibrantEvidence.UNVERIFIED, report(CompatDatabase.EMPTY, i = install(null), confirmed = "1.21.80.3").vibrantEvidence)
    }

    @Test fun allowsEnableOnlyForPositiveEvidence() {
        val allowed = VibrantEvidence.entries.filter { it.allowsEnableRecommendation }
        assertEquals(listOf(VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED), allowed)
    }
}

class DeviceOutlookTest {
    private fun dev(tier: DeviceTier, c: Confidence = Confidence.FULL) =
        DeviceClassification(tier, 0, 4, c, emptySet(), false)
    private val engine = CompatibilityEngine(CompatDatabase.EMPTY)

    @Test fun outlookIsIndependentOfInstallation() {
        assertEquals(PerformanceOutlook.LIKELY_SMOOTH, engine.deviceOutlook(dev(DeviceTier.MID), GraphicsSupport.VULKAN))
        assertEquals(PerformanceOutlook.UNCERTAIN, engine.deviceOutlook(dev(DeviceTier.LOW), GraphicsSupport.VULKAN))
        assertEquals(PerformanceOutlook.UNCERTAIN, engine.deviceOutlook(dev(DeviceTier.HIGH), GraphicsSupport.GLES3_ONLY))
        assertEquals(PerformanceOutlook.UNLIKELY, engine.deviceOutlook(dev(DeviceTier.ENTRY), GraphicsSupport.VULKAN))
        assertEquals(PerformanceOutlook.UNLIKELY, engine.deviceOutlook(dev(DeviceTier.HIGH), GraphicsSupport.GLES2_OR_LOWER))
        assertEquals(PerformanceOutlook.UNCERTAIN, engine.deviceOutlook(dev(DeviceTier.HIGH, Confidence.LIMITED), GraphicsSupport.VULKAN))
    }

    @Test fun deviceOutlookNeverReturnsNotAssessed() {
        DeviceTier.entries.forEach { t ->
            GraphicsSupport.entries.forEach { g ->
                Confidence.entries.forEach { c ->
                    assertTrue(engine.deviceOutlook(dev(t, c), g) != PerformanceOutlook.NOT_ASSESSED)
                }
            }
        }
    }
}
