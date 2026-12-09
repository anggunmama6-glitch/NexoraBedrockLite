package com.nexora.bedrocklite.resources

import com.nexora.bedrocklite.device.Measured
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackImpactTest {
    private fun p(edge: Int?, size: Long?, name: String = "p") = DiscoveredPack("u/$name", name, false, size, null,
        Measured.Unavailable("x"), if (edge == null) Measured.Unavailable("x") else Measured.Value(edge))
    private val mb = 1024L * 1024

    @Test fun edgeBoundaries() {
        assertEquals(PackImpact.LOW, PackImpactAnalyzer.assess(p(128, mb)).estimatedImpact)
        assertEquals(PackImpact.MODERATE, PackImpactAnalyzer.assess(p(129, mb)).estimatedImpact)
        assertEquals(PackImpact.MODERATE, PackImpactAnalyzer.assess(p(256, mb)).estimatedImpact)
        assertEquals(PackImpact.HIGH, PackImpactAnalyzer.assess(p(257, mb)).estimatedImpact)
    }
    @Test fun sizeBoundaries() {
        assertEquals(PackImpact.LOW, PackImpactAnalyzer.assess(p(16, 150 * mb - 1)).estimatedImpact)
        assertEquals(PackImpact.MODERATE, PackImpactAnalyzer.assess(p(16, 150 * mb)).estimatedImpact)
    }
    @Test fun sizeAloneNeverHigh() {
        assertEquals(PackImpact.MODERATE, PackImpactAnalyzer.assess(p(null, 900 * mb)).estimatedImpact)
        assertEquals(PackImpact.UNKNOWN, PackImpactAnalyzer.assess(p(null, mb)).estimatedImpact)
        assertEquals(PackImpact.UNKNOWN, PackImpactAnalyzer.assess(p(null, null)).estimatedImpact)
    }
    @Test fun measuredLayerIsNeverFilledByNexora() = assertNull(PackImpactAnalyzer.assess(p(512, mb)).measuredGameplayImpact)
    @Test fun negativeSizeTreatedUnknown() = assertEquals(PackImpact.UNKNOWN, PackImpactAnalyzer.assess(p(null, -5)).estimatedImpact)
    @Test fun factsAggregate() {
        val f = PackImpactAnalyzer.facts(listOf(p(512, mb, "a"), p(200, mb, "b"), p(null, null, "c"), p(32, mb, "d")))
        assertEquals(4, f.analyzedPacks); assertEquals(1, f.highImpactPacks); assertEquals(1, f.moderateImpactPacks)
        assertEquals(1, f.unknownImpactPacks); assertEquals(512, f.maxTextureEdge)
        assertEquals(0, PackImpactAnalyzer.facts(emptyList()).analyzedPacks)
    }
}
