package com.nexora.bedrocklite.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceClassifierTest {
    private fun input(ram: Long? = 1800, cores: Int? = 8, vulkan: Int? = 1, gl: Int? = 3) =
        ClassifierInput(ram, cores, vulkan, gl)

    @Test fun ramClassBuckets() {
        assertEquals(2, DeviceClassifier.ramClassGb(1800))
        assertEquals(3, DeviceClassifier.ramClassGb(2800))
        assertEquals(4, DeviceClassifier.ramClassGb(3700))
        assertEquals(6, DeviceClassifier.ramClassGb(5600))
        assertEquals(8, DeviceClassifier.ramClassGb(7500))
    }

    @Test fun twoGbDeviceIsCappedAtLowEvenWithStrongCpuAndGpuApi() {
        val c = DeviceClassifier.classify(input(ram = 1800))
        assertEquals(DeviceTier.LOW, c.tier)
        assertTrue(c.tierCappedByRam)
    }

    @Test fun fourGbDeviceIsCappedAtMid() {
        val c = DeviceClassifier.classify(input(ram = 3700))
        assertEquals(DeviceTier.MID, c.tier)
        assertTrue(c.tierCappedByRam)
    }

    @Test fun eightGbStrongDeviceIsHigh() {
        val c = DeviceClassifier.classify(input(ram = 7500))
        assertEquals(DeviceTier.HIGH, c.tier)
        assertEquals(Confidence.FULL, c.confidence)
    }

    @Test fun sameRamDifferentHardwareGivesDifferentTier() {
        val strong = DeviceClassifier.classify(input(ram = 3700, cores = 8, vulkan = 1, gl = 3))
        val weak = DeviceClassifier.classify(input(ram = 3700, cores = 4, vulkan = DeviceClassifier.NO_VULKAN, gl = 2))
        assertNotEquals(strong.tier, weak.tier)
    }

    @Test fun missingSignalsLowerConfidenceAndAreListed() {
        val c = DeviceClassifier.classify(ClassifierInput(null, null, null, null))
        assertEquals(Confidence.LIMITED, c.confidence)
        assertEquals(setOf(Signal.RAM, Signal.CPU, Signal.GRAPHICS_API), c.missingSignals)
        assertEquals(DeviceTier.ENTRY, c.tier)
    }

    @Test fun nonPositiveRamCountsAsMissing() {
        val c = DeviceClassifier.classify(input(ram = 0))
        assertTrue(Signal.RAM in c.missingSignals)
    }

    @Test fun softwareRendererForcesEntryTierEvenOnStrongHardware() {
        val c = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3, gpuRendererKnown = true, gpuIsSoftware = true))
        assertEquals(DeviceTier.ENTRY, c.tier)
        assertTrue(c.softwareRenderer)
    }

    @Test fun unknownGpuRendererLowersConfidenceOnlyWhenReportedUnknown() {
        val known = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3, gpuRendererKnown = true))
        assertEquals(Confidence.FULL, known.confidence)
        val missing = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3, gpuRendererKnown = false))
        assertEquals(Confidence.LIMITED, missing.confidence)
        assertEquals(setOf(Signal.GPU_RENDERER), missing.missingSignals)
        val notConsidered = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3))
        assertEquals(Confidence.FULL, notConsidered.confidence)
    }

    @Test fun hardwareGpuDoesNotChangeTier() {
        val hw = DeviceClassifier.classify(ClassifierInput(7500, 8, 1, 3, gpuRendererKnown = true, gpuIsSoftware = false))
        assertEquals(DeviceTier.HIGH, hw.tier)
    }
}
