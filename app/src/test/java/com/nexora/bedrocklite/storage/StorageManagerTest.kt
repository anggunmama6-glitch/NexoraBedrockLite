package com.nexora.bedrocklite.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class StorageManagerTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var files: File
    private lateinit var cache: File
    private lateinit var manager: NexoraStorageManager

    @Before fun setUp() {
        files = tmp.newFolder("files")
        cache = tmp.newFolder("cache")
        manager = NexoraStorageManager(files, cache)
    }

    private fun write(f: File, bytes: Int) { f.parentFile?.mkdirs(); f.writeBytes(ByteArray(bytes)) }
    private fun entry(r: StorageReport, a: StorageArea) = r.entries.single { it.area == a }

    // ----- warning -----
    @Test fun warningThresholds() {
        assertEquals(StorageWarning.UNKNOWN, StorageMath.warning(null))
        assertEquals(StorageWarning.UNKNOWN, StorageMath.warning(-1))
        assertEquals(StorageWarning.CRITICAL, StorageMath.warning(StorageMath.CRITICAL_BYTES - 1))
        assertEquals(StorageWarning.LOW, StorageMath.warning(StorageMath.CRITICAL_BYTES))
        assertEquals(StorageWarning.LOW, StorageMath.warning(StorageMath.LOW_BYTES - 1))
        assertEquals(StorageWarning.OK, StorageMath.warning(StorageMath.LOW_BYTES))
    }

    // ----- analyze -----
    @Test fun analyzeSeparatesAreasAndMarksDeletable() {
        write(File(files, "profiles.json"), 100)
        write(File(files, "benchmarks.json"), 50)
        write(File(files, "profiles.json.corrupt"), 30)
        write(File(files, "profiles.json.tmp"), 20)
        write(File(files, "logs/diag.log"), 400)
        write(File(cache, "a.bin"), 1000)
        write(File(cache, "sub/b.bin"), 500)
        val r = manager.analyze(10L, 100L)

        assertEquals(150L to 2, entry(r, StorageArea.CONFIG).let { it.bytes to it.fileCount })
        assertEquals(50L to 2, entry(r, StorageArea.BACKUPS).let { it.bytes to it.fileCount })
        assertEquals(400L to 1, entry(r, StorageArea.LOGS).let { it.bytes to it.fileCount })
        assertEquals(1500L to 2, entry(r, StorageArea.CACHE).let { it.bytes to it.fileCount })
        assertFalse(entry(r, StorageArea.CONFIG).deletable)
        assertTrue(entry(r, StorageArea.CACHE).deletable)
        assertEquals(2100L, r.nexoraTotalBytes)
        assertEquals(1950L, r.reclaimableBytes)
        assertEquals(10L, r.deviceFreeBytes)
        assertEquals(StorageWarning.CRITICAL, r.warning)
    }

    @Test fun analyzeHandlesMissingDirectories() {
        val m = NexoraStorageManager(File(tmp.root, "nope1"), File(tmp.root, "nope2"))
        val r = m.analyze(null, null)
        assertEquals(0L, r.nexoraTotalBytes)
        assertEquals(StorageWarning.UNKNOWN, r.warning)
    }

    // ----- clean -----
    @Test fun cleanCacheOnlyTouchesCache() {
        write(File(files, "profiles.json"), 10)
        write(File(files, "logs/diag.log"), 10)
        write(File(cache, "x.bin"), 100)
        write(File(cache, "d1/d2/y.bin"), 200)
        val res = manager.clean(setOf(StorageArea.CACHE))
        assertEquals(2, res.deletedFiles)
        assertEquals(300L, res.freedBytes)
        assertEquals(0, res.failedFiles)
        assertTrue(cache.exists())
        assertTrue(cache.listFiles()!!.isEmpty())
        assertTrue(File(files, "profiles.json").exists())
        assertTrue(File(files, "logs/diag.log").exists())
    }

    @Test fun configIsNeverDeletedEvenWhenRequested() {
        write(File(files, "profiles.json"), 10)
        val res = manager.clean(setOf(StorageArea.CONFIG))
        assertEquals(CleanResult(0, 0, 0), res)
        assertTrue(File(files, "profiles.json").exists())
    }

    @Test fun cleanBackupsKeepsLiveConfig() {
        write(File(files, "profiles.json"), 10)
        write(File(files, "profiles.json.corrupt"), 10)
        write(File(files, "profiles.json.tmp"), 10)
        val res = manager.clean(setOf(StorageArea.BACKUPS))
        assertEquals(2, res.deletedFiles)
        assertTrue(File(files, "profiles.json").exists())
        assertFalse(File(files, "profiles.json.corrupt").exists())
    }

    @Test fun cleanLogsRemovesContentsButKeepsDirectory() {
        write(File(files, "logs/a.log"), 10)
        manager.clean(setOf(StorageArea.LOGS))
        assertTrue(File(files, "logs").exists())
        assertTrue(File(files, "logs").listFiles()!!.isEmpty())
    }

    @Test fun cleanWithNoAreasDoesNothing() {
        write(File(cache, "x.bin"), 10)
        assertEquals(CleanResult(0, 0, 0), manager.clean(emptySet()))
        assertTrue(File(cache, "x.bin").exists())
    }

    @Test fun cleanOnMissingDirectoriesIsHarmless() {
        val m = NexoraStorageManager(File(tmp.root, "nope1"), File(tmp.root, "nope2"))
        assertEquals(CleanResult(0, 0, 0), m.clean(StorageArea.entries.toSet()))
    }

    @Test fun symlinkInCacheIsRemovedButTargetIsNeverTouched() {
        val outside = tmp.newFolder("outside")
        val precious = File(outside, "precious.bin").also { write(it, 777) }
        val link = File(cache, "link")
        val created = runCatching { Files.createSymbolicLink(link.toPath(), outside.toPath()) }.isSuccess
        assumeTrue("Symlink tidak didukung di sistem berkas ini", created)

        val before = StorageMath.sizeOf(cache)
        assertEquals(0L to 0, before)               // sizeOf tidak mengikuti symlink
        manager.clean(setOf(StorageArea.CACHE))
        assertFalse(Files.exists(link.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertTrue(precious.exists())
        assertEquals(777L, precious.length())
    }

    @Test fun sizeOfCountsNestedFiles() {
        write(File(cache, "a/b/c.bin"), 5)
        write(File(cache, "a/d.bin"), 7)
        assertEquals(12L to 2, StorageMath.sizeOf(cache))
        assertEquals(0L to 0, StorageMath.sizeOf(File(tmp.root, "tidak-ada")))
    }
}
