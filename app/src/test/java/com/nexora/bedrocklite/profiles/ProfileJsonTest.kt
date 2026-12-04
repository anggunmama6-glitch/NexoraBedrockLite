package com.nexora.bedrocklite.profiles

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileJsonTest {
    @Test fun profileRoundTrip() {
        val p = customProfile()
        assertEquals(p, ProfileJson.profileFromJson(ProfileJson.profileToJson(p)))
    }

    @Test fun exportImportRoundTrip() {
        val p = customProfile()
        assertEquals(p, ProfileJson.importProfile(ProfileJson.exportProfile(p)).getOrThrow())
    }

    @Test fun importRejectsWrongFormat() {
        assertTrue(ProfileJson.importProfile("""{"format":"other","schemaVersion":1,"profile":{}}""").isFailure)
    }

    @Test fun importRejectsMalformedAndEmpty() {
        assertTrue(ProfileJson.importProfile("{oops").isFailure)
        assertTrue(ProfileJson.importProfile("").isFailure)
    }

    @Test fun importRejectsOversizedDocument() {
        val big = ProfileJson.exportProfile(customProfile()).replace("deskripsi", "x".repeat(ProfileJson.MAX_DOCUMENT_BYTES))
        assertTrue(ProfileJson.importProfile(big).isFailure)
    }

    @Test fun importRejectsInvalidEnumAndMissingFields() {
        val good = JSONObject(ProfileJson.exportProfile(customProfile()))
        good.getJSONObject("profile").getJSONObject("settings").put("vibrant", "ULTRA")
        assertTrue(ProfileJson.importProfile(good.toString()).isFailure)

        val missing = JSONObject(ProfileJson.exportProfile(customProfile()))
        missing.getJSONObject("profile").getJSONObject("settings").remove("renderDistanceChunks")
        assertTrue(ProfileJson.importProfile(missing.toString()).isFailure)
    }

    @Test fun importRejectsNewerSchema() {
        val doc = JSONObject(ProfileJson.exportProfile(customProfile())).put("schemaVersion", ProfileJson.SCHEMA_VERSION + 1)
        val r = ProfileJson.importProfile(doc.toString())
        assertTrue(r.isFailure)
    }

    @Test fun importRejectsMissingSchemaVersion() {
        val doc = JSONObject(ProfileJson.exportProfile(customProfile()))
        doc.remove("schemaVersion")
        assertTrue(ProfileJson.importProfile(doc.toString()).isFailure)
    }

    @Test fun migrationAppliesStepsInOrderAndStampsVersion() {
        val steps = mapOf<Int, (JSONObject) -> JSONObject>(
            1 to { o: JSONObject -> o.put("a", 1) },
            2 to { o: JSONObject -> o.put("b", o.getInt("a") + 1) },
        )
        val out = ProfileMigration.migrate(JSONObject().put("schemaVersion", 1), steps, target = 3)
        assertEquals(3, out.getInt("schemaVersion"))
        assertEquals(2, out.getInt("b"))
    }

    @Test fun migrationFailsWhenStepMissing() {
        val r = runCatching { ProfileMigration.migrate(JSONObject().put("schemaVersion", 1), emptyMap(), target = 2) }
        assertTrue(r.isFailure)
    }

    @Test fun migrationRejectsInvalidVersions() {
        assertTrue(runCatching { ProfileMigration.migrate(JSONObject().put("schemaVersion", 0)) }.isFailure)
        assertTrue(runCatching { ProfileMigration.migrate(JSONObject().put("schemaVersion", 99)) }.isFailure)
    }

    @Test fun documentRoundTrip() {
        val doc = ProfilesDocument("c-2", listOf(customProfile("c-1", "A"), customProfile("c-2", "B")))
        val out = ProfileJson.decodeDocument(ProfileJson.encodeDocument(doc)).getOrThrow()
        assertEquals(doc, out.document)
        assertEquals(0, out.dropped)
    }

    @Test fun decodeDropsInvalidBuiltInKindAndDuplicateProfilesAndCountsThem() {
        val good = ProfileJson.profileToJson(customProfile("c-1", "Baik"))
        val badRange = ProfileJson.profileToJson(customProfile("c-2", "Rusak", SAMPLE_SETTINGS.copy(renderDistanceChunks = 500)))
        val builtInKind = ProfileJson.profileToJson(GraphicsProfile("builtin-balanced", "Balanced", ProfileKind.BALANCED, "", SAMPLE_SETTINGS))
        val duplicate = ProfileJson.profileToJson(customProfile("c-1", "Kembar"))
        val garbage = JSONObject().put("id", "c-9")
        val text = JSONObject().put("schemaVersion", 1).put("selectedId", "c-1")
            .put("profiles", org.json.JSONArray().put(good).put(badRange).put(builtInKind).put(duplicate).put(garbage)).toString()
        val out = ProfileJson.decodeDocument(text).getOrThrow()
        assertEquals(listOf("c-1"), out.document.custom.map { it.id })
        assertEquals("Baik", out.document.custom.single().name)
        assertEquals(4, out.dropped)
    }

    @Test fun decodeCapsProfileCount() {
        val arr = org.json.JSONArray()
        repeat(ProfileLimits.MAX_CUSTOM_PROFILES + 3) { arr.put(ProfileJson.profileToJson(customProfile("c-$it", "P$it"))) }
        val text = JSONObject().put("schemaVersion", 1).put("profiles", arr).toString()
        val out = ProfileJson.decodeDocument(text).getOrThrow()
        assertEquals(ProfileLimits.MAX_CUSTOM_PROFILES, out.document.custom.size)
        assertEquals(3, out.dropped)
    }

    @Test fun decodeDefaultsSelectionWhenAbsentAndRejectsGarbage() {
        val out = ProfileJson.decodeDocument("""{"schemaVersion":1}""").getOrThrow()
        assertEquals(BuiltInProfiles.BALANCED_ID, out.document.selectedId)
        assertTrue(ProfileJson.decodeDocument("not json").isFailure)
        assertFalse(ProfileJson.decodeDocument("""{"schemaVersion":2}""").isSuccess)
    }
}
