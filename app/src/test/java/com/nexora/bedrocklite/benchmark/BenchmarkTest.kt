package com.nexora.bedrocklite.benchmark

import com.nexora.bedrocklite.profiles.InMemoryProfileStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun entry(
    id: String = "b-1", time: Long = 1000, profile: String = "builtin-balanced", name: String = "Balanced",
    avg: Int? = 45, min: Int? = 30, stutter: StutterLevel = StutterLevel.SOME, notes: String = "", seconds: Int? = 300,
) = BenchmarkEntry(id, time, profile, name, seconds, avg, min, stutter, notes, measuredThermalStatus = 1, measuredAvailableRamPercent = 40)

class BenchmarkValidatorTest {
    private fun issues(e: BenchmarkEntry) = BenchmarkValidator.validate(e)

    @Test fun validEntryHasNoIssues() = assertTrue(issues(entry()).isEmpty())

    @Test fun fpsRange() {
        assertTrue(BenchmarkIssue.FPS_OUT_OF_RANGE in issues(entry(avg = 0)))
        assertTrue(BenchmarkIssue.FPS_OUT_OF_RANGE in issues(entry(avg = 1001)))
        assertTrue(BenchmarkIssue.FPS_OUT_OF_RANGE in issues(entry(min = -5)))
        assertTrue(issues(entry(avg = 1000, min = 1)).isEmpty())
    }

    @Test fun minCannotExceedAverage() {
        assertTrue(BenchmarkIssue.MIN_ABOVE_AVG in issues(entry(avg = 30, min = 40)))
        assertTrue(issues(entry(avg = 30, min = 30)).isEmpty())
        assertTrue(issues(entry(avg = null, min = 40)).isEmpty())
    }

    @Test fun sessionRange() {
        assertTrue(BenchmarkIssue.SESSION_OUT_OF_RANGE in issues(entry(seconds = -1)))
        assertTrue(BenchmarkIssue.SESSION_OUT_OF_RANGE in issues(entry(seconds = BenchmarkValidator.MAX_SESSION_SECONDS + 1)))
        assertTrue(issues(entry(seconds = null)).isEmpty())
    }

    @Test fun notesRules() {
        assertTrue(BenchmarkIssue.NOTES_INVALID in issues(entry(notes = "x".repeat(201))))
        assertTrue(BenchmarkIssue.NOTES_INVALID in issues(entry(notes = "a\u0007b")))
        assertTrue(issues(entry(notes = "x".repeat(200))).isEmpty())
    }

    @Test fun mustRecordSomething() {
        assertTrue(BenchmarkIssue.NOTHING_RECORDED in issues(entry(avg = null, min = null, stutter = StutterLevel.NOT_RECORDED, notes = " ")))
        assertTrue(issues(entry(avg = null, min = null, stutter = StutterLevel.NOT_RECORDED, notes = "terasa halus")).isEmpty())
        assertTrue(issues(entry(avg = null, min = null, stutter = StutterLevel.NONE)).isEmpty())
    }

    @Test fun idAndProfileRules() {
        assertTrue(BenchmarkIssue.ID_INVALID in issues(entry(id = "a b")))
        assertTrue(BenchmarkIssue.PROFILE_INVALID in issues(entry(profile = "")))
        assertTrue(BenchmarkIssue.PROFILE_INVALID in issues(entry(name = " ")))
    }

    @Test fun sessionSecondsAreClamped() {
        assertEquals(90, BenchmarkValidator.sessionSeconds(0, 90_500))
        assertEquals(0, BenchmarkValidator.sessionSeconds(5_000, 1_000))
        assertEquals(BenchmarkValidator.MAX_SESSION_SECONDS, BenchmarkValidator.sessionSeconds(0, Long.MAX_VALUE / 2))
    }
}

class BenchmarkRepositoryTest {
    private fun repo(store: InMemoryProfileStore = InMemoryProfileStore()) = BenchmarkRepository(store).also { it.load() }

    @Test fun addPersistsAndReloads() {
        val store = InMemoryProfileStore()
        assertEquals(BenchResult.Ok, repo(store).add(entry()))
        assertEquals(listOf(entry()), repo(store).entries())
    }

    @Test fun measuredAndManualFieldsSurviveRoundTripAsNullable() {
        val store = InMemoryProfileStore()
        val e = entry(avg = null, min = null, stutter = StutterLevel.NONE, seconds = null).copy(measuredThermalStatus = null, measuredAvailableRamPercent = null)
        repo(store).add(e)
        val loaded = repo(store).entries().single()
        assertNull(loaded.manualAvgFps); assertNull(loaded.sessionSeconds); assertNull(loaded.measuredThermalStatus)
        assertEquals(e, loaded)
    }

    @Test fun invalidEntryIsRejectedAndNotStored() {
        val r = repo()
        val res = r.add(entry(avg = 5000))
        assertTrue(res is BenchResult.Invalid)
        assertTrue(r.entries().isEmpty())
    }

    @Test fun duplicateIdIsRejected() {
        val r = repo()
        r.add(entry())
        assertTrue(r.add(entry(avg = 50)) is BenchResult.Invalid)
        assertEquals(1, r.entries().size)
    }

    @Test fun historyIsCappedKeepingNewest() {
        val r = repo()
        repeat(BenchmarkRepository.MAX_ENTRIES + 5) { r.add(entry(id = "b-$it", time = it.toLong())) }
        assertEquals(BenchmarkRepository.MAX_ENTRIES, r.entries().size)
        assertEquals("b-${BenchmarkRepository.MAX_ENTRIES + 4}", r.entries().last().id)
        assertEquals("b-5", r.entries().first().id)
    }

    @Test fun deleteAndClear() {
        val r = repo()
        r.add(entry("b-1")); r.add(entry("b-2"))
        assertEquals(BenchResult.NotFound, r.delete("nope"))
        assertEquals(BenchResult.Ok, r.delete("b-1"))
        assertEquals(listOf("b-2"), r.entries().map { it.id })
        assertEquals(BenchResult.Ok, r.clear())
        assertTrue(r.entries().isEmpty())
    }

    @Test fun storageFailureLeavesStateUnchanged() {
        val store = InMemoryProfileStore()
        val r = repo(store)
        store.failWrites = true
        assertTrue(r.add(entry()) is BenchResult.StorageFailed)
        assertTrue(r.entries().isEmpty())
    }

    @Test fun corruptFileIsBackedUpAndIgnored() {
        val store = InMemoryProfileStore("{{{")
        val r = BenchmarkRepository(store)
        assertEquals(0, r.load())
        assertEquals("{{{", store.corruptBackup)
        assertTrue(r.entries().isEmpty())
    }

    @Test fun invalidAndDuplicateEntriesInFileAreDroppedAndCounted() {
        val good = BenchmarkRepository.toJson(entry("b-1"))
        val bad = BenchmarkRepository.toJson(entry("b-2", avg = 99999))
        val dup = BenchmarkRepository.toJson(entry("b-1", avg = 50))
        val garbage = JSONObject().put("id", "b-9")
        val text = JSONObject().put("schemaVersion", 1).put("entries", JSONArray().put(good).put(bad).put(dup).put(garbage)).toString()
        val r = BenchmarkRepository(InMemoryProfileStore(text))
        assertEquals(3, r.load())
        assertEquals(listOf("b-1"), r.entries().map { it.id })
    }
}

class BenchmarkAnalysisTest {
    @Test fun summaryGroupsPerProfileUsingOnlyManualValues() {
        val list = listOf(
            entry("1", 1, "p1", "Balanced", avg = 40, min = 20), entry("2", 2, "p1", "Balanced", avg = 50, min = 30, stutter = StutterLevel.MANY),
            entry("3", 3, "p2", "Performance", avg = null, min = null, stutter = StutterLevel.NONE),
        )
        val s = BenchmarkAnalysis.summarize(list)
        assertEquals(listOf("Balanced", "Performance"), s.map { it.profileName })
        val p1 = s.first()
        assertEquals(2, p1.sessions); assertEquals(45.0, p1.averageOfManualAvgFps!!, 0.0001)
        assertEquals(20, p1.lowestManualMinFps); assertEquals(1, p1.manyStutterCount)
        assertNull(s[1].averageOfManualAvgFps); assertNull(s[1].lowestManualMinFps)
    }

    @Test fun summaryUsesLatestProfileNameAndHandlesEmpty() {
        assertTrue(BenchmarkAnalysis.summarize(emptyList()).isEmpty())
        val s = BenchmarkAnalysis.summarize(listOf(entry("1", 1, "p", "Lama"), entry("2", 9, "p", "Baru")))
        assertEquals("Baru", s.single().profileName)
    }

    private fun ins(vararg e: BenchmarkEntry) = BenchmarkAnalysis.insight(e.toList(), "builtin-balanced")

    @Test fun needsAtLeastTwoMeaningfulSessionsOfTheSameProfile() {
        assertEquals(BenchmarkInsight.NOT_ENOUGH_DATA, ins())
        assertEquals(BenchmarkInsight.NOT_ENOUGH_DATA, ins(entry("1", 1, avg = 10)))
        assertEquals(BenchmarkInsight.NOT_ENOUGH_DATA, ins(entry("1", 1, avg = 10), entry("2", 2, profile = "other", avg = 10)))
        assertEquals(BenchmarkInsight.NOT_ENOUGH_DATA,
            ins(entry("1", 1, avg = null, min = null, stutter = StutterLevel.NOT_RECORDED, notes = "x"), entry("2", 2, avg = 10)))
    }

    @Test fun poorWhenMedianBelowThresholdOrRepeatedHeavyStutter() {
        assertEquals(BenchmarkInsight.POOR_OBSERVED, ins(entry("1", 1, avg = 20), entry("2", 2, avg = 25), entry("3", 3, avg = 29)))
        assertEquals(BenchmarkInsight.POOR_OBSERVED,
            ins(entry("1", 1, avg = 60, stutter = StutterLevel.MANY), entry("2", 2, avg = 60, stutter = StutterLevel.MANY)))
    }

    @Test fun goodNeedsConsistentHighFpsAndNoStutter() {
        assertEquals(BenchmarkInsight.GOOD_OBSERVED,
            ins(entry("1", 1, avg = 58, stutter = StutterLevel.NONE), entry("2", 2, avg = 60, stutter = StutterLevel.NONE)))
        assertEquals(BenchmarkInsight.MIXED,
            ins(entry("1", 1, avg = 58, stutter = StutterLevel.NONE), entry("2", 2, avg = 60, stutter = StutterLevel.SOME)))
        assertEquals(BenchmarkInsight.MIXED, ins(entry("1", 1, avg = 58, stutter = StutterLevel.NONE), entry("2", 2, avg = 40, stutter = StutterLevel.NONE)))
    }

    @Test fun onlyTheMostRecentWindowCounts() {
        val old = (1..5).map { entry("o$it", it.toLong(), avg = 10) }
        val recent = listOf(entry("n1", 100, avg = 58, stutter = StutterLevel.NONE), entry("n2", 101, avg = 60, stutter = StutterLevel.NONE), entry("n3", 102, avg = 59, stutter = StutterLevel.NONE))
        assertEquals(BenchmarkInsight.GOOD_OBSERVED, BenchmarkAnalysis.insight(old + recent, "builtin-balanced"))
    }
}
