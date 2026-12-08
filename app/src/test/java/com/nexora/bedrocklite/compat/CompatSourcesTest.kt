package com.nexora.bedrocklite.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatSourcesTest {
    private val src = "https://example.invalid/notes"
    private fun db(vararg e: VersionEntry, updated: String? = null) = CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, updated, e.toList())
    private fun e(prefix: String, claim: Boolean?, on: String? = "2026-01-01") =
        VersionEntry(prefix, claim, null, if (claim != null) src else null, if (claim != null) on else null, if (claim != null) "bukti" else null)

    @Test fun mergeKeepsNewestWhenClaimsAgree() {
        val m = CompatDatabaseMerger.merge(listOf(
            "a" to Result.success(db(e("1.21", true, "2026-01-01"))),
            "b" to Result.success(db(e("1.21", true, "2026-05-01"))),
        ))
        assertEquals("2026-05-01", m.database.entries.single().verifiedOn)
        assertTrue(m.conflicts.isEmpty())
    }
    @Test fun mergeConflictDropsClaimAndReports() {
        val m = CompatDatabaseMerger.merge(listOf(
            "a" to Result.success(db(e("1.21", true))),
            "b" to Result.success(db(e("1.21", false))),
        ))
        assertNull(m.database.entries.single().vibrantVisualsAvailable)
        assertEquals(listOf("1.21"), m.conflicts)
    }
    @Test fun mergeFailedSourceDoesNotBreakOthersAndIsReported() {
        val m = CompatDatabaseMerger.merge(listOf(
            "bad" to Result.failure<CompatDatabase>(IllegalStateException("rusak")),
            "ok" to Result.success(db(e("1.20", true))),
        ))
        assertEquals(1, m.database.entries.size)
        assertEquals("rusak", m.reports.first { it.sourceName == "bad" }.error)
        assertNull(m.reports.first { it.sourceName == "ok" }.error)
    }
    @Test fun mergeAllFailedGivesEmptyDatabase() {
        val m = CompatDatabaseMerger.merge(listOf("x" to Result.failure<CompatDatabase>(IllegalStateException("x"))))
        assertTrue(m.database.entries.isEmpty())
    }
    @Test fun mergeUnionOfDistinctPrefixes() {
        val m = CompatDatabaseMerger.merge(listOf("a" to Result.success(db(e("1.20", true))), "b" to Result.success(db(e("1.21", null)))))
        assertEquals(setOf("1.20", "1.21"), m.database.entries.map { it.versionPrefix }.toSet())
    }
    @Test fun jsonTextSourceParsesAndReportsMissing() {
        assertTrue(JsonTextCompatSource("n") { """{"schemaVersion":3,"entries":[]}""" }.load().isSuccess)
        assertTrue(JsonTextCompatSource("n") { null }.load().isFailure)
        assertTrue(JsonTextCompatSource("n") { "bukan json" }.load().isFailure)
    }

    // ---- parser skema 3 ----
    @Test fun schema3RequiresEvidenceForClaims() {
        val noEv = """{"schemaVersion":3,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-01-01"}]}"""
        assertTrue(CompatDatabaseParser.parse(noEv).isFailure)
        val ok = """{"schemaVersion":3,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-01-01","evidence":"kutipan"}]}"""
        assertEquals("kutipan", CompatDatabaseParser.parse(ok).getOrThrow().entries.single().evidence)
    }
    @Test fun schema2ClaimWithoutEvidenceStillParsesButIsNotComplete() {
        val s2 = """{"schemaVersion":2,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-01-01"}]}"""
        val d = CompatDatabaseParser.parse(s2).getOrThrow()
        assertNull(d.entries.single().evidence)
        val v = CompatibilityIntelligence(d, { java.time.LocalDate.of(2026, 6, 1) }).assess(MinecraftInstall(MINECRAFT_PACKAGE, "1.21.1", 1, InstallerHint.UNKNOWN))
        assertEquals(VibrantCompatState.INSUFFICIENT_EVIDENCE, v.state)
    }
    @Test fun parserRejectsImpossibleDate() {
        val bad = """{"schemaVersion":3,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-02-31","evidence":"x"}]}"""
        assertTrue(CompatDatabaseParser.parse(bad).isFailure)
    }
    @Test fun parserVerifiedGameVersionMustMatchPrefix() {
        fun json(v: String) = """{"schemaVersion":3,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":false,"source":"$src","verifiedOn":"2026-01-01","evidence":"x","verifiedGameVersion":"$v"}]}"""
        assertTrue(CompatDatabaseParser.parse(json("1.21.80")).isSuccess)
        assertTrue(CompatDatabaseParser.parse(json("1.20.5")).isFailure)
        assertTrue(CompatDatabaseParser.parse(json("1.210")).isFailure)
        assertTrue(CompatDatabaseParser.parse(json("1.21.x")).isFailure)
    }
    @Test fun parserRejectsOverlongEvidence() {
        val long = "a".repeat(501)
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":3,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-01-01","evidence":"$long"}]}""").isFailure)
    }
    @Test fun shippedAssetDatabaseIsEmptyAndHonest() {
        // Gradle menjalankan tes dengan working dir = app/; harness JVM lokal memakai -Dnexora.projectDir.
        val candidates = listOfNotNull(
            System.getProperty("nexora.projectDir")?.let { java.io.File(it, "app/src/main/assets/compat_db.json") },
            java.io.File("src/main/assets/compat_db.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
        org.junit.Assume.assumeTrue("compat_db.json tidak ditemukan dari working dir", file != null)
        val d = CompatDatabaseParser.parse(file!!.readText()).getOrThrow()
        assertTrue(d.entries.all { it.vibrantVisualsAvailable == null || (it.source != null && it.verifiedOn != null && !it.evidence.isNullOrBlank()) })
    }

    // ---- VersionCompare ----
    @Test fun versionCompare() {
        assertEquals(0, VersionCompare.compare("1.21", "1.21.0"))
        assertTrue(VersionCompare.compare("1.21.80", "1.21.9")!! > 0)
        assertTrue(VersionCompare.compare("1.20.99", "1.21")!! < 0)
        assertNull(VersionCompare.compare("1.21-beta", "1.21"))
        assertNull(VersionCompare.compare("", "1.21"))
        assertNull(VersionCompare.compare("1..2", "1.2"))
        assertNull(VersionCompare.parse("99999999999.1"))
        assertFalse(VersionCompare.parse("1.2")!!.isEmpty())
    }
}
