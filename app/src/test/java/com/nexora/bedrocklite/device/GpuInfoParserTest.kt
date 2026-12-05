package com.nexora.bedrocklite.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuInfoParserTest {
    private fun info(r: String?, v: String? = null, ver: String? = null) = GpuInfoParser.parse(r, v, ver)

    @Test fun nullOrBlankRendererIsUnavailableNotGuessed() {
        assertTrue(info(null) is Measured.Unavailable)
        assertTrue(info("   ") is Measured.Unavailable)
        assertTrue(info("") is Measured.Unavailable)
    }

    @Test fun rendererWithControlCharactersIsRejected() {
        assertTrue(info("Fake\u0000GPU") is Measured.Unavailable)
    }

    @Test fun validRendererIsReportedVerbatimTrimmed() {
        val g = (info("  Driver GPU X1  ", " Vendor Inc ", "OpenGL ES 3.2 abc") as Measured.Value).value
        assertEquals("Driver GPU X1", g.renderer)
        assertEquals("Vendor Inc", g.vendor)
        assertEquals("OpenGL ES 3.2 abc", g.glVersion)
        assertFalse(g.isSoftwareRenderer)
    }

    @Test fun blankVendorAndVersionBecomeNull() {
        val g = (info("GPU", " ", "") as Measured.Value).value
        assertEquals(null, g.vendor)
        assertEquals(null, g.glVersion)
    }

    @Test fun softwareRenderersAreDetectedFromTheString() {
        listOf("Google SwiftShader", "llvmpipe (LLVM 15)", "softpipe", "Software Rasterizer").forEach {
            assertTrue(it, (info(it) as Measured.Value).value.isSoftwareRenderer)
        }
        assertFalse((info("Some Hardware GPU") as Measured.Value).value.isSoftwareRenderer)
    }

    @Test fun overlongRendererIsTruncated() {
        val g = (info("A".repeat(500)) as Measured.Value).value
        assertEquals(120, g.renderer.length)
    }
}
