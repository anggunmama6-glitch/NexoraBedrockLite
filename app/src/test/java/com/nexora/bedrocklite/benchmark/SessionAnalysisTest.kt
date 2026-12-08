package com.nexora.bedrocklite.benchmark

import com.nexora.bedrocklite.profiles.InMemoryProfileStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun e(
    id: String = "x", vv: TriState = TriState.ON, rd: Int? = 8, sm: Smoothness = Smoothness.SMOOTH, st: StutterLevel = StutterLevel.NONE,
    avg: Int? = 50, secs: Int? = 600, ver: String? = "1.21.50", packs: List<String> = emptyList(), thermal: Int? = 1,
) = BenchmarkEntry(id, 1, "builtin-balanced", "Balanced", secs, avg, null, st, "", thermal, 40,
    minecraftVersion = ver, vibrantEnabled = vv, renderDistance = rd, resourcePacks = packs, smoothness = sm)

class BenchmarkSchema2Test {
    @Test fun roundTripKeepsNewFields() {
        val x = e("a", packs = listOf("P1")).copy(manualMaxFps = 60, loading = LoadingBehavior.SLOW)
        val back = BenchmarkRepository.fromJson(BenchmarkRepository.toJson(x))
        assertEquals(x, back)
    }
    @Test fun schema1FileMigratesWithDefaults() {
        val old = JSONObject().put("id", "old-1").put("timeMillis", 5).put("profileId", "builtin-balanced").put("profileName", "Balanced")
            .put("sessionSeconds", 300).put("manualAvgFps", 40).put("manualMinFps", 30).put("stutter", "SOME").put("notes", "")
        val store = InMemoryProfileStore(JSONObject().put("schemaVersion", 1).put("entries", JSONArray().put(old)).toString())
        val r = BenchmarkRepository(store); assertEquals(0, r.load())
        val got = r.entries().single()
        assertEquals(TriState.UNKNOWN, got.vibrantEnabled); assertNull(got.minecraftVersion); assertTrue(got.resourcePacks.isEmpty())
        r.add(e("new"))
        assertEquals(2, JSONObject(store.read()!!).getInt("schemaVersion"))
    }
    @Test fun newerSchemaIsBackedUpNotOverwritten() {
        val text = JSONObject().put("schemaVersion", 99).put("entries", JSONArray()).toString()
        val store = InMemoryProfileStore(text)
        val r = BenchmarkRepository(store); r.load()
        assertEquals(text, store.corruptBackup); assertTrue(r.entries().isEmpty())
    }
    @Test fun unknownEnumValueFallsBack() {
        val j = BenchmarkRepository.toJson(e("a")).put("smoothness", "FUTURE_VALUE")
        assertEquals(Smoothness.NOT_RECORDED, BenchmarkRepository.fromJson(j).smoothness)
    }
    @Test fun validatorNewRules() {
        fun i(x: BenchmarkEntry) = BenchmarkValidator.validate(x)
        assertTrue(BenchmarkIssue.MAX_BELOW_AVG in i(e().copy(manualMaxFps = 10)))
        assertTrue(BenchmarkIssue.RENDER_DISTANCE_OUT_OF_RANGE in i(e(rd = 1)))
        assertTrue(BenchmarkIssue.RENDER_DISTANCE_OUT_OF_RANGE in i(e(rd = 97)))
        assertTrue(BenchmarkIssue.VERSION_INVALID in i(e(ver = "abc")))
        assertTrue(BenchmarkIssue.PACKS_INVALID in i(e(packs = listOf("A", "A"))))
        assertTrue(BenchmarkIssue.PACKS_INVALID in i(e(packs = listOf(" "))))
        assertTrue(i(e()).isEmpty())
    }
}

class SessionAnalysisTest {
    @Test fun differentVersionsNotComparable() {
        val c = SessionAnalysis.compare(e(ver = "1.21.50"), e(ver = "1.21.60"))
        assertEquals(ComparisonVerdict.NOT_COMPARABLE, c.verdict); assertTrue(c.userEnteredOnly)
    }
    @Test fun smootherSideWinsAndConfoundersListed() {
        val c = SessionAnalysis.compare(e(sm = Smoothness.VERY_SMOOTH, rd = 6, avg = 60), e(sm = Smoothness.CHOPPY, rd = 12, avg = 30, packs = listOf("HD")))
        assertEquals(ComparisonVerdict.A_SMOOTHER, c.verdict); assertEquals(30, c.fpsAvgDelta)
        assertTrue(Confounder.DIFFERENT_RESOURCE_PACKS in c.confounders)
        assertTrue(c.differences.any { it.field == "render distance" })
    }
    @Test fun unratedIsInsufficient() =
        assertEquals(ComparisonVerdict.INSUFFICIENT_DATA, SessionAnalysis.compare(e(sm = Smoothness.NOT_RECORDED), e()).verdict)
    @Test fun unknownVersionAndVibrantFlagged() {
        val c = SessionAnalysis.compare(e(ver = null, vv = TriState.UNKNOWN), e())
        assertTrue(Confounder.VERSION_UNKNOWN in c.confounders && Confounder.VIBRANT_UNKNOWN in c.confounders)
    }
    @Test fun thermalAndLengthConfounders() {
        val c = SessionAnalysis.compare(e(thermal = 1, secs = 300), e(thermal = 3, secs = 1800))
        assertTrue(Confounder.DIFFERENT_THERMAL in c.confounders && Confounder.DIFFERENT_SESSION_LENGTH in c.confounders)
    }
    @Test fun observationsCountOnlyVibrantOn() {
        val o = SessionAnalysis.vibrantObservations(listOf(
            e("1"), e("2", sm = Smoothness.CHOPPY), e("3", st = StutterLevel.MANY, sm = Smoothness.ACCEPTABLE),
            e("4", vv = TriState.OFF), e("5", vv = TriState.UNKNOWN), e("6", secs = 1800)))
        assertEquals(4, o.sessions); assertEquals(2, o.goodSessions); assertEquals(2, o.poorSessions)
        assertEquals(1, o.sessionsWithManyStutter); assertEquals(1, o.longSessions); assertEquals(1, o.longSessionsGood)
    }
    @Test fun observationsFilterByVersionAndEmpty() {
        assertEquals(0, SessionAnalysis.vibrantObservations(listOf(e(ver = "1.21.50")), "1.21.60").sessions)
        assertEquals(0, SessionAnalysis.vibrantObservations(emptyList()).sessions)
    }
    @Test fun tradeoffNeedsTwoSessionsPerDistance() {
        assertNull(SessionAnalysis.observedTradeoff(listOf(e("1", rd = 6), e("2", rd = 12))))
        val t = SessionAnalysis.observedTradeoff(listOf(
            e("1", rd = 6, avg = 60), e("2", rd = 6, avg = 56, sm = Smoothness.VERY_SMOOTH),
            e("3", rd = 12, avg = 30, sm = Smoothness.CHOPPY), e("4", rd = 12, avg = 34, sm = Smoothness.CHOPPY)))
        assertNotNull(t); assertEquals(12, t!!.fromRenderDistance); assertEquals(6, t.toRenderDistance)
        assertTrue(t.smootherAtLower); assertEquals(26, t.observedFpsGain)
    }
}
