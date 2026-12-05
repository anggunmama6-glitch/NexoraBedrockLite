package com.nexora.bedrocklite.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private class FailingSink : LogSink {
    override fun append(line: String) = throw IOException("disk penuh")
    override fun readAll(): List<String> = throw IOException("rusak")
    override fun clear() = throw IOException("tidak bisa")
}

class DiagnosticsTest {
    @get:Rule val tmp = TemporaryFolder()
    private var now = 1_000L
    private fun diag(sink: LogSink? = null, capacity: Int = 300) =
        Diagnostics(sink, { now++ }, capacity).also { it.minLevel = LogLevel.DEBUG }

    // ----- sanitizer -----
    @Test fun sanitizerRedactsContentUrisPathsEmailsAndTokens() {
        assertEquals("buka content://<redacted> gagal", LogSanitizer.sanitize("buka content://com.android.providers/tree/primary%3AX/doc gagal"))
        assertEquals("file di <path> hilang", LogSanitizer.sanitize("file di /storage/emulated/0/Download/pack.mcpack hilang"))
        assertEquals("hubungi <email>", LogSanitizer.sanitize("hubungi budi.s@example.com"))
        assertEquals("token <redacted> bocor", LogSanitizer.sanitize("token ABCDEFGHIJKLMNOPQRSTUVWXYZ012345 bocor"))
    }

    @Test fun sanitizerKeepsOrdinaryTextAndVersions() {
        assertEquals("Minecraft 1.21.80.3 terdeteksi", LogSanitizer.sanitize("Minecraft 1.21.80.3 terdeteksi"))
        assertEquals("RAM 50/60 MB", LogSanitizer.sanitize("RAM 50/60 MB"))
    }

    @Test fun sanitizerFlattensWhitespaceAndSeparators() {
        assertEquals("a b c/d", LogSanitizer.sanitize("a\n  b\t c|d"))
    }

    @Test fun sanitizerTruncates() {
        val out = LogSanitizer.sanitize("x ".repeat(500))
        assertTrue(out.length <= LogSanitizer.MAX_MESSAGE)
    }

    // ----- levels, buffer, filter -----
    @Test fun entriesBelowMinLevelAreDropped() {
        val d = diag(); d.minLevel = LogLevel.WARN
        d.i(LogCategory.STARTUP, "info"); d.w(LogCategory.STARTUP, "warn"); d.e(LogCategory.ERROR, "err")
        assertEquals(listOf("warn", "err"), d.entries().map { it.message })
    }

    @Test fun bufferIsBoundedAndKeepsNewest() {
        val d = diag(capacity = 3)
        (1..5).forEach { d.i(LogCategory.MODULE, "m$it") }
        assertEquals(listOf("m3", "m4", "m5"), d.entries().map { it.message })
    }

    @Test fun filterByLevelCategoryAndText() {
        val d = diag()
        d.d(LogCategory.GRAPHICS, "gpu ok"); d.w(LogCategory.THERMAL, "panas"); d.e(LogCategory.GRAPHICS, "egl gagal")
        assertEquals(2, d.entries(LogFilter(minLevel = LogLevel.WARN)).size)
        assertEquals(2, d.entries(LogFilter(categories = setOf(LogCategory.GRAPHICS))).size)
        assertEquals(listOf("egl gagal"), d.entries(LogFilter(categories = setOf(LogCategory.GRAPHICS), minLevel = LogLevel.WARN)).map { it.message })
        assertEquals(listOf("panas"), d.entries(LogFilter(textContains = "PANAS")).map { it.message })
        assertEquals(3, d.entries(LogFilter(textContains = "  ")).size)
    }

    @Test fun errorLogsExceptionClassNameOnly() {
        val d = diag()
        d.error(LogCategory.STORAGE, "tulis gagal", IOException("/data/user/0/secret/path"))
        val m = d.entries().single().message
        assertEquals("tulis gagal (IOException)", m)
        assertFalse("secret" in m)
    }

    @Test fun exportTextMatchesFilterAndRoundTripsThroughParse() {
        val d = diag()
        d.i(LogCategory.LAUNCH, "buka"); d.e(LogCategory.ERROR, "gagal")
        val lines = d.exportText(LogFilter(minLevel = LogLevel.ERROR)).lines()
        assertEquals(1, lines.size)
        val parsed = Diagnostics.parse(lines.single())!!
        assertEquals(LogCategory.ERROR, parsed.category)
        assertEquals("gagal", parsed.message)
    }

    // ----- ketahanan -----
    @Test fun failingSinkNeverThrowsAndIsCounted() {
        val d = diag(FailingSink())
        d.i(LogCategory.MODULE, "a"); d.e(LogCategory.ERROR, "b")
        assertEquals(2, d.entries().size)       // entri tetap tersimpan di memori walau sink gagal
        assertEquals(2, d.sinkFailures)
        d.loadPersisted()                        // sink.readAll gagal: tidak melempar, buffer tidak dirusak
        assertEquals(2, d.entries().size)
        d.clear()                                // sink.clear gagal: tidak melempar, buffer tetap dikosongkan
        assertTrue(d.entries().isEmpty())
        assertEquals(4, d.sinkFailures)
    }

    @Test fun clockFailureNeverThrows() {
        val d = Diagnostics(null, { throw IllegalStateException("jam rusak") })
        d.minLevel = LogLevel.DEBUG
        d.i(LogCategory.MODULE, "aman")
        assertTrue(d.entries().isEmpty())
    }

    @Test fun parseRejectsMalformedLines() {
        assertNull(Diagnostics.parse("bukan log"))
        assertNull(Diagnostics.parse("abc|INFO|STARTUP|x"))
        assertNull(Diagnostics.parse("1|BOGUS|STARTUP|x"))
        assertNull(Diagnostics.parse("1|INFO|NOPE|x"))
    }

    // ----- persistensi -----
    @Test fun persistedEntriesSurviveRestartAndSkipCorruptLines() {
        val f = File(tmp.root, "logs/diag.log")
        val a = diag(FileLogSink(f))
        a.i(LogCategory.STARTUP, "mulai"); a.w(LogCategory.THERMAL, "hangat")
        f.appendText("baris rusak tanpa pemisah\n")
        val b = diag(FileLogSink(f))
        b.loadPersisted()
        assertEquals(listOf("mulai", "hangat"), b.entries().map { it.message })
    }

    @Test fun fileSinkRotatesWhenTooLarge() {
        val f = File(tmp.root, "diag.log")
        val sink = FileLogSink(f, maxBytes = 200)
        repeat(50) { sink.append("1|INFO|MODULE|pesan nomor $it") }
        assertTrue(f.length() <= 400)
        assertTrue(sink.readAll().last().endsWith("49"))
    }

    @Test fun clearRemovesBufferAndFile() {
        val f = File(tmp.root, "diag.log")
        val d = diag(FileLogSink(f))
        d.i(LogCategory.MODULE, "x")
        d.clear()
        assertTrue(d.entries().isEmpty())
        assertFalse(f.exists())
    }
}
