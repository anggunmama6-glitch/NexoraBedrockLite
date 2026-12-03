package com.nexora.bedrocklite.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatDatabaseParserTest {
    @Test fun parsesBundledEmptyShape() {
        val db = CompatDatabaseParser.parse("""{"schemaVersion":1,"updatedOn":null,"entries":[]}""").getOrThrow()
        assertTrue(db.entries.isEmpty())
        assertNull(db.updatedOn)
    }

    @Test fun parsesEntriesWithNullableFlag() {
        val json = """{"schemaVersion":1,"updatedOn":"2026-01-01","entries":[
            {"versionPrefix":"1.21","vibrantVisualsAvailable":true,"note":"n"},
            {"versionPrefix":"1.20"}]}"""
        val db = CompatDatabaseParser.parse(json).getOrThrow()
        assertEquals(2, db.entries.size)
        assertEquals(true, db.entries[0].vibrantVisualsAvailable)
        assertNull(db.entries[1].vibrantVisualsAvailable)
        assertNull(db.entries[1].note)
    }

    @Test fun rejectsMalformedJson() {
        assertTrue(CompatDatabaseParser.parse("{nope").isFailure)
    }

    @Test fun rejectsUnsupportedSchema() {
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":99,"entries":[]}""").isFailure)
    }

    @Test fun rejectsInvalidPrefix() {
        val json = """{"schemaVersion":1,"entries":[{"versionPrefix":"abc"}]}"""
        assertTrue(CompatDatabaseParser.parse(json).isFailure)
    }
}
