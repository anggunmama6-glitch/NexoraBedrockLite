package com.nexora.bedrocklite.resources

import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.Measured
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val UUID_A = "11111111-2222-3333-4444-555555555555"
private const val UUID_B = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

private fun manifestJson(
    name: String = "Pack Uji", uuid: String = UUID_A, version: String = "[1,0,0]",
    moduleType: String = "resources", extra: String = "",
) = """{"format_version":2,"header":{"name":"$name","description":"desk","uuid":"$uuid","version":$version,"min_engine_version":[1,16,0]},
"modules":[{"type":"$moduleType","uuid":"$UUID_B","version":[1,0,0]}]$extra}"""

private fun png(width: Int, height: Int = width): ByteArray {
    fun be(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    return byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
        byteArrayOf(0, 0, 0, 13) + "IHDR".toByteArray() + be(width) + be(height) + ByteArray(5) + ByteArray(4)
}

private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
    val bos = ByteArrayOutputStream()
    ZipOutputStream(bos).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    return bos.toByteArray()
}

private fun inspect(bytes: ByteArray, max: Long = ZipPackInspector.MAX_COMPRESSED_BYTES) =
    ZipPackInspector.inspect(ByteArrayInputStream(bytes), max).getOrThrow()

class PackManifestParserTest {
    private fun parse(s: String) = PackManifestParser.parse(s)

    @Test fun parsesResourcePack() {
        val m = parse(manifestJson()).getOrThrow()
        assertEquals("Pack Uji", m.name)
        assertEquals("desk", m.description)
        assertEquals(UUID_A, m.uuid)
        assertEquals("1.0.0", m.versionText)
        assertEquals(listOf(1, 16, 0), m.minEngineVersion)
        assertEquals(PackKind.RESOURCE, m.kind)
        assertEquals(2, m.formatVersion)
    }

    @Test fun kindsFromModules() {
        assertEquals(PackKind.BEHAVIOR, parse(manifestJson(moduleType = "data")).getOrThrow().kind)
        assertEquals(PackKind.BEHAVIOR, parse(manifestJson(moduleType = "script")).getOrThrow().kind)
        assertEquals(PackKind.SKIN, parse(manifestJson(moduleType = "skin_pack")).getOrThrow().kind)
        assertEquals(PackKind.UNKNOWN, parse(manifestJson(moduleType = "weird")).getOrThrow().kind)
    }

    @Test fun missingModulesIsUnknownKindNotFailure() {
        val m = parse("""{"header":{"name":"X","uuid":"$UUID_A","version":[1,0,0]}}""").getOrThrow()
        assertEquals(PackKind.UNKNOWN, m.kind)
        assertNull(m.minEngineVersion)
        assertNull(m.formatVersion)
        assertNull(m.description)
    }

    @Test fun acceptsBomStringVersionAndUppercaseUuid() {
        val m = parse("\uFEFF" + manifestJson(uuid = UUID_A.uppercase(), version = "\"2.3.4\"")).getOrThrow()
        assertEquals("2.3.4", m.versionText)
        assertEquals(UUID_A, m.uuid)
    }

    @Test fun rejectsInvalidManifests() {
        assertTrue(parse("bukan json").isFailure)
        assertTrue(parse("""{"modules":[]}""").isFailure)                             // tanpa header
        assertTrue(parse(manifestJson(uuid = "bukan-uuid")).isFailure)
        assertTrue(parse(manifestJson(name = "   ")).isFailure)
        assertTrue(parse(manifestJson(version = "[1,0]")).isFailure)
        assertTrue(parse(manifestJson(version = "[1,-1,0]")).isFailure)
        assertTrue(parse(manifestJson(version = "\"a.b.c\"")).isFailure)
        assertTrue(parse(manifestJson(version = "5")).isFailure)
    }

    @Test fun rejectsOversizedManifest() {
        val big = manifestJson(extra = ""","pad":"${"x".repeat(PackManifestParser.MAX_BYTES)}"""")
        assertTrue(parse(big).isFailure)
    }

    @Test fun longNameIsTruncated() {
        assertEquals(200, parse(manifestJson(name = "n".repeat(500))).getOrThrow().name.length)
    }
}

class PngAndResolutionTest {
    @Test fun readsDimensions() = assertEquals(32 to 16, PngSize.readDimensions(png(32, 16)))

    @Test fun rejectsBadHeaders() {
        assertNull(PngSize.readDimensions(ByteArray(10)))
        assertNull(PngSize.readDimensions(ByteArray(40)))
        val badChunk = png(16).also { it[12] = 'X'.code.toByte() }
        assertNull(PngSize.readDimensions(badChunk))
        assertNull(PngSize.readDimensions(png(0)))
        assertNull(PngSize.readDimensions(png(20000)))
    }

    @Test fun resolutionNeedsEnoughSamplesAndUsesMedian() {
        assertNull(TextureResolution.estimate(emptyList()))
        assertNull(TextureResolution.estimate(listOf(16, 16)))
        assertEquals(32, TextureResolution.estimate(listOf(16, 32, 64)))
        assertEquals(16, TextureResolution.estimate(listOf(16, 16, 16, 512, 512)))
        assertEquals(64, TextureResolution.estimate(listOf(64, 16, 64, 128, 64)))
    }
}

class ZipPackInspectorTest {
    @Test fun readsRootManifestAndBlockTextureSamples() {
        val r = inspect(zipOf(
            "manifest.json" to manifestJson().toByteArray(),
            "textures/blocks/a.png" to png(32), "textures/blocks/b.png" to png(32), "textures/blocks/c.png" to png(32),
            "textures/items/x.png" to png(512),
        ))
        assertNotNull(r.manifestText)
        assertEquals(listOf(32, 32, 32), r.textureWidths)
        assertEquals(32, TextureResolution.estimate(r.textureWidths))
        assertFalse(r.truncated)
    }

    @Test fun readsManifestOneLevelDownButNotDeeper() {
        assertNotNull(inspect(zipOf("MyPack/manifest.json" to manifestJson().toByteArray())).manifestText)
        assertNull(inspect(zipOf("a/b/manifest.json" to manifestJson().toByteArray())).manifestText)
    }

    @Test fun unsafeEntryNamesAreIgnored() {
        val r = inspect(zipOf(
            "../manifest.json" to manifestJson().toByteArray(),
            "/manifest.json" to manifestJson().toByteArray(),
            "x/../manifest.json" to manifestJson().toByteArray(),
        ))
        assertNull(r.manifestText)
    }

    @Test fun noManifestGivesNull() = assertNull(inspect(zipOf("readme.txt" to "hi".toByteArray())).manifestText)

    @Test fun garbageInputIsNotAnArchiveButDoesNotCrash() {
        val r = inspect(ByteArray(300) { it.toByte() })
        assertNull(r.manifestText)
        assertTrue(r.textureWidths.isEmpty())
    }

    @Test fun oversizedManifestIsFlaggedNotRead() {
        val huge = ByteArray(PackManifestParser.MAX_BYTES + 10) { 'a'.code.toByte() }
        val r = inspect(zipOf("manifest.json" to huge))
        assertTrue(r.manifestTooLarge)
        assertNull(r.manifestText)
    }

    @Test fun textureSamplesAreCapped() {
        val entries = mutableListOf<Pair<String, ByteArray>>("manifest.json" to manifestJson().toByteArray())
        repeat(40) { entries += "textures/blocks/t$it.png" to png(16) }
        val r = inspect(zipOf(*entries.toTypedArray()))
        assertEquals(ZipPackInspector.MAX_SAMPLES, r.textureWidths.size)
    }

    @Test fun scanLimitMarksResultTruncatedInsteadOfFailing() {
        val filler = ByteArray(5000).also { java.util.Random(7).nextBytes(it) }   // tak terkompresi
        val bytes = zipOf("a.bin" to filler, "b.bin" to filler, "manifest.json" to manifestJson().toByteArray())
        val r = inspect(bytes, max = 300)
        assertTrue(r.truncated)
    }

    @Test fun entryCountLimitTruncates() {
        val entries = (0..ZipPackInspector.MAX_ENTRIES + 5).map { "f$it.txt" to ByteArray(0) }
        val r = inspect(zipOf(*entries.toTypedArray()))
        assertTrue(r.truncated)
    }
}

class PackAnalysisTest {
    private fun pack(uri: String, name: String, uuid: String?, ver: List<Int> = listOf(1, 0, 0), size: Long? = 100, res: Int? = null) =
        DiscoveredPack(
            uri, "$name.mcpack", false, size, null,
            if (uuid == null) Measured.Unavailable("x") else Measured.Value(PackManifest(name, null, uuid, ver, null, PackKind.RESOURCE, 2)),
            if (res == null) Measured.Unavailable("x") else Measured.Value(res),
        )

    @Test fun suitabilityPrefersDeviceLimitOverProfileLimit() {
        assertEquals(Suitability.UNKNOWN_RESOLUTION, PackAnalysis.suitability(null, 64, DeviceTier.MID))
        assertEquals(Suitability.FITS, PackAnalysis.suitability(32, 64, DeviceTier.MID))
        assertEquals(Suitability.ABOVE_PROFILE_LIMIT, PackAnalysis.suitability(128, 64, DeviceTier.MID))
        assertEquals(Suitability.ABOVE_DEVICE_RECOMMENDATION, PackAnalysis.suitability(256, 512, DeviceTier.MID))
        assertEquals(Suitability.ABOVE_DEVICE_RECOMMENDATION, PackAnalysis.suitability(64, 512, DeviceTier.ENTRY))
        assertEquals(Suitability.FITS, PackAnalysis.suitability(32, 512, DeviceTier.ENTRY))
    }

    @Test fun duplicateDetection() {
        val a1 = pack("u1", "A", UUID_A)
        val a2 = pack("u2", "A salinan", UUID_A)
        val a3 = pack("u3", "A baru", UUID_A, ver = listOf(2, 0, 0))
        val b = pack("u4", "B", UUID_B)
        val broken = pack("u5", "rusak", null)
        val d = PackAnalysis.duplicates(listOf(a1, a2, b, broken))
        assertEquals(DuplicateStatus.SAME_VERSION_DUPLICATE, d["u1"])
        assertEquals(DuplicateStatus.SAME_VERSION_DUPLICATE, d["u2"])
        assertEquals(DuplicateStatus.UNIQUE, d["u4"])
        assertEquals(DuplicateStatus.UNIQUE, d["u5"])
        val d2 = PackAnalysis.duplicates(listOf(a1, a3))
        assertEquals(DuplicateStatus.OTHER_VERSION_PRESENT, d2["u1"])
        assertEquals(DuplicateStatus.OTHER_VERSION_PRESENT, d2["u3"])
    }

    @Test fun sorting() {
        val small = pack("1", "Beta", UUID_A, size = 10, res = 16)
        val big = pack("2", "alpha", UUID_B, size = 900, res = 128)
        val unknown = pack("3", "Gamma", null, size = null)
        val all = listOf(small, big, unknown)
        assertEquals(listOf("alpha", "Beta", "Gamma.mcpack"), PackAnalysis.sort(all, PackSort.NAME).map { it.displayName })
        assertEquals(listOf("2", "1", "3"), PackAnalysis.sort(all, PackSort.SIZE).map { it.documentUri })
        assertEquals(listOf("2", "1", "3"), PackAnalysis.sort(all, PackSort.RESOLUTION).map { it.documentUri })
    }
}
