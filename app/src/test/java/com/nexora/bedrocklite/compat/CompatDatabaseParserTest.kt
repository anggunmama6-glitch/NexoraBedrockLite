package com.nexora.bedrocklite.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatDatabaseParserTest {
    private val src = "https://example.invalid/release-notes"

    @Test fun parsesBundledEmptyShape() {
        val db = CompatDatabaseParser.parse("""{"schemaVersion":2,"updatedOn":null,"entries":[]}""").getOrThrow()
        assertTrue(db.entries.isEmpty())
        assertNull(db.updatedOn)
        assertEquals(CompatDatabase.SUPPORTED_SCHEMA, db.schemaVersion)
    }

    @Test fun sourcedClaimIsAccepted() {
        val json = """{"schemaVersion":2,"updatedOn":"2026-01-01","entries":[
            {"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"2026-01-01","note":"n"},
            {"versionPrefix":"1.20"}]}"""
        val db = CompatDatabaseParser.parse(json).getOrThrow()
        assertEquals(2, db.entries.size)
        assertEquals(true, db.entries[0].vibrantVisualsAvailable)
        assertEquals(src, db.entries[0].source)
        assertNull(db.entries[1].vibrantVisualsAvailable)
        assertNull(db.entries[1].note)
    }

    @Test fun unsourcedClaimIsRejectedForSchema2() {
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true}]}""").isFailure)
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":false,"source":"$src"}]}""").isFailure)
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"http://insecure","verifiedOn":"2026-01-01"}]}""").isFailure)
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"1.21","vibrantVisualsAvailable":true,"source":"$src","verifiedOn":"kemarin"}]}""").isFailure)
    }

    @Test fun schema1ClaimsAreDroppedAndCounted() {
        val json = """{"schemaVersion":1,"entries":[
            {"versionPrefix":"1.21","vibrantVisualsAvailable":true},
            {"versionPrefix":"1.20","vibrantVisualsAvailable":false},
            {"versionPrefix":"1.19"}]}"""
        val db = CompatDatabaseParser.parse(json).getOrThrow()
        assertEquals(2, db.droppedUnsourcedClaims)
        assertTrue(db.entries.all { it.vibrantVisualsAvailable == null })
        assertEquals(CompatDatabase.SUPPORTED_SCHEMA, db.schemaVersion)
    }

    @Test fun rejectsMalformedJson() {
        assertTrue(CompatDatabaseParser.parse("{nope").isFailure)
    }

    @Test fun rejectsUnsupportedSchema() {
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":99,"entries":[]}""").isFailure)
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":0,"entries":[]}""").isFailure)
    }

    @Test fun rejectsInvalidPrefix() {
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"abc"}]}""").isFailure)
    }

    @Test fun rejectsDuplicatePrefixes() {
        assertTrue(CompatDatabaseParser.parse("""{"schemaVersion":2,"entries":[{"versionPrefix":"1.21"},{"versionPrefix":"1.21"}]}""").isFailure)
    }
}
