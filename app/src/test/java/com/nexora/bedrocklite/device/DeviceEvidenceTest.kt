package com.nexora.bedrocklite.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceEvidenceTest {
    private fun report(
        gpu: Measured<GpuInfo> = Measured.Value(GpuInfo("Adreno (TM) 740", "Qualcomm", "OpenGL ES 3.2", false)),
        vulkan: Int = 1, packed: Measured<Int> = Measured.Value((1 shl 22) or (3 shl 12) or 128),
        ram: Measured<Long> = Measured.Value(7600L),
        thermal: Measured<Int> = Measured.Value(0),
    ) = DeviceCapabilityReport(
        manufacturer = "X", model = "Y", androidSdk = 34, abis = listOf("arm64-v8a"),
        totalRamMb = ram, availableRamMb = Measured.Value(3000L), systemLowMemory = Measured.Value(false),
        cpuCores = Measured.Value(8), socModel = Measured.Unavailable("tidak dilaporkan"), gpu = gpu,
        glEsVersion = Measured.Value("3.2"), vulkanLevel = Measured.Value(vulkan), graphicsSupport = GraphicsSupport.VULKAN,
        displayResolution = Measured.Value("1080x2400"), refreshRateHz = Measured.Value(120f), storageFreeMb = Measured.Value(1000L),
        thermalStatus = thermal,
        classification = DeviceClassifier.classify(ClassifierInput(7600, 8, vulkan, 3, true)), measuredAtMillis = 0L,
        powerSaveMode = Measured.Value(false), lowRamDevice = Measured.Value(false),
        mediaPerformanceClass = Measured.Unavailable("tidak dideklarasikan"), vulkanApiVersionPacked = packed,
    )
    private fun List<EvidenceItem>.item(k: String) = first { it.key == k }

    @Test fun everyItemHasSourceAndReliability() {
        val items = DeviceEvidenceBuilder.build(report())
        assertTrue(items.isNotEmpty())
        items.forEach { assertNotNull(it.source); assertNotNull(it.reliability) }
    }
    @Test fun unavailableDataIsExplicitWithReasonAndNoValue() {
        val soc = DeviceEvidenceBuilder.build(report()).item("soc")
        assertNull(soc.value); assertEquals(Reliability.UNAVAILABLE, soc.reliability); assertEquals("tidak dilaporkan", soc.caveat)
    }
    @Test fun gpuUnavailableIsNotInferred() {
        val items = DeviceEvidenceBuilder.build(report(gpu = Measured.Unavailable("EGL gagal")))
        assertNull(items.item("gpu_renderer").value)
        assertEquals(Reliability.UNAVAILABLE, items.item("gpu_renderer").reliability)
    }
    @Test fun gpuNameIsMarkedAsDeclaredAndNotPerformanceProof() {
        val g = DeviceEvidenceBuilder.build(report()).item("gpu_renderer")
        assertEquals(EvidenceSource.GL_DRIVER_QUERY, g.source)
        assertEquals(Reliability.DECLARED_BY_DRIVER_OR_VENDOR, g.reliability)
        assertTrue(g.caveat!!.contains("bukan bukti performa"))
    }
    @Test fun glesDoesNotImplyVulkan() {
        val items = DeviceEvidenceBuilder.build(report(vulkan = -1, packed = Measured.Unavailable("x")))
        assertEquals("3.2", items.item("gles").value)
        assertNull(items.item("vulkan").value)
        assertEquals(Reliability.UNAVAILABLE, items.item("vulkan").reliability)
    }
    @Test fun vulkanDeclaredShowsLevelAndDecodedVersionButNoProofClaim() {
        val v = DeviceEvidenceBuilder.build(report()).item("vulkan")
        assertEquals("Hardware level 1, API 1.3.128", v.value)
        assertTrue(v.caveat!!.contains("Tidak membuktikan"))
    }
    @Test fun thermalIsDescribedAsStatusNotTemperature() {
        assertTrue(DeviceEvidenceBuilder.build(report()).item("thermal").caveat!!.contains("bukan suhu"))
    }
    @Test fun performanceClassIsNotGraphicsMetric() {
        val c = DeviceEvidenceBuilder.build(report()).item("perf_class")
        assertEquals(Reliability.UNAVAILABLE, c.reliability)
    }
    @Test fun cpuCoresOnlyIndicative() {
        assertEquals(Reliability.INDICATIVE_ONLY, DeviceEvidenceBuilder.build(report()).item("cpu_cores").reliability)
    }
    @Test fun ramUnavailablePropagates() {
        val r = DeviceEvidenceBuilder.build(report(ram = Measured.Unavailable("tak terbaca"))).item("ram_total")
        assertNull(r.value); assertEquals("tak terbaca", r.caveat)
    }
    @Test fun vulkanVersionDecode() {
        assertEquals("1.1.0", VulkanVersion.decode((1 shl 22) or (1 shl 12))?.toString())
        assertNull(VulkanVersion.decode(0))
        assertNull(VulkanVersion.decode(-5))
        assertNull(VulkanVersion.decode(77))   // major 0 tidak valid
        assertFalse(VulkanVersion.decode((1 shl 22) or (3 shl 12) or 5)!!.toString().isEmpty())
    }
}
