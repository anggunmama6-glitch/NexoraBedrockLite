package com.nexora.bedrocklite.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

class FileProfileStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun readMissingFileReturnsNull() {
        assertNull(FileProfileStore(tmp.root).read())
    }

    @Test fun writeThenReadRoundTripsAndOverwrites() {
        val s = FileProfileStore(tmp.root)
        s.write("satu")
        assertEquals("satu", s.read())
        s.write("dua")
        assertEquals("dua", s.read())
    }

    @Test fun writeLeavesNoTempFileBehind() {
        FileProfileStore(tmp.root).write("x")
        assertFalse(File(tmp.root, "profiles.json.tmp").exists())
    }

    @Test fun writeCreatesMissingDirectory() {
        val nested = File(tmp.root, "a/b")
        FileProfileStore(nested).write("x")
        assertEquals("x", FileProfileStore(nested).read())
    }

    @Test fun backupCorruptWritesSeparateFile() {
        val s = FileProfileStore(tmp.root)
        s.write("asli")
        s.backupCorrupt("rusak")
        assertEquals("rusak", File(tmp.root, "profiles.json.corrupt").readText())
        assertEquals("asli", s.read())
    }

    @Test fun managerPersistsThroughRealFiles() {
        val store = FileProfileStore(tmp.root)
        val m = ProfileManager(store, counterIds())
        m.load()
        val created = (m.createCustom("Berkas", SAMPLE_SETTINGS) as OpResult.Ok).value
        val again = ProfileManager(FileProfileStore(tmp.root), counterIds())
        again.load()
        assertEquals(listOf(created), again.state().custom)
    }

    @Test fun corruptFileOnDiskIsBackedUpByManager() {
        File(tmp.root, "profiles.json").writeText("sampah")
        val m = ProfileManager(FileProfileStore(tmp.root), counterIds())
        assertTrue(m.load().recoveredFromCorruption)
        assertEquals("sampah", File(tmp.root, "profiles.json.corrupt").readText())
    }

    // ----- ProfileIo -----
    @Test fun readLimitedReadsWithinLimit() {
        val text = ProfileIo.readLimited(ByteArrayInputStream("halo dunia".toByteArray()), 100)
        assertEquals("halo dunia", text)
    }

    @Test fun readLimitedAcceptsExactlyTheLimit() {
        assertEquals("abcd", ProfileIo.readLimited(ByteArrayInputStream("abcd".toByteArray()), 4))
    }

    @Test fun readLimitedRejectsOversizedInput() {
        val r = runCatching { ProfileIo.readLimited(ByteArrayInputStream(ByteArray(20_000)), 10_000) }
        assertTrue(r.exceptionOrNull() is IOException)
    }
}
