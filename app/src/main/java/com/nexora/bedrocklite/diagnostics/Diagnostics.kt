package com.nexora.bedrocklite.diagnostics

import java.io.File
import java.io.IOException

enum class LogLevel { DEBUG, INFO, WARN, ERROR }

enum class LogCategory {
    STARTUP, MODULE, COMPATIBILITY, MINECRAFT, LAUNCH, PROFILE, STORAGE, RESOURCE, THERMAL, GRAPHICS, BENCHMARK, ERROR,
}

data class LogEntry(val timeMillis: Long, val level: LogLevel, val category: LogCategory, val message: String)

/** Kosong pada [categories] berarti semua kategori. */
data class LogFilter(
    val minLevel: LogLevel = LogLevel.DEBUG,
    val categories: Set<LogCategory> = emptySet(),
    val textContains: String? = null,
) {
    fun matches(e: LogEntry): Boolean =
        e.level >= minLevel &&
            (categories.isEmpty() || e.category in categories) &&
            (textContains.isNullOrBlank() || e.message.contains(textContains, ignoreCase = true))
}

/** Menghapus data sensitif/identitas dari pesan log sebelum disimpan atau diekspor. */
object LogSanitizer {
    const val MAX_MESSAGE = 300
    private val CONTENT_URI = Regex("""content://\S+""")
    private val FILE_URI = Regex("""file://\S+""")
    private val ABS_PATH = Regex("""(?<![\w:/.])/(?:[\w.\-@+]+/)+[\w.\-@+]*""")
    private val EMAIL = Regex("""[\w.+\-]+@[\w\-]+\.[\w.\-]+""")
    private val TOKEN = Regex("""[A-Za-z0-9_\-+/=]{24,}""")
    private val SPACES = Regex("""\s+""")

    fun sanitize(raw: String): String {
        var s = raw
        s = CONTENT_URI.replace(s, "content://<redacted>")
        s = FILE_URI.replace(s, "file://<redacted>")
        s = EMAIL.replace(s, "<email>")
        s = ABS_PATH.replace(s, "<path>")
        s = TOKEN.replace(s, "<redacted>")
        s = SPACES.replace(s, " ").trim()
        s = s.replace('|', '/')
        return if (s.length > MAX_MESSAGE) s.take(MAX_MESSAGE - 1) + "…" else s
    }
}

/** Penyimpanan log persisten. Implementasi boleh melempar IOException; [Diagnostics] tidak pernah meneruskannya. */
interface LogSink {
    @Throws(IOException::class) fun append(line: String)
    @Throws(IOException::class) fun readAll(): List<String>
    @Throws(IOException::class) fun clear()
}

/** Berkas log dengan batas ukuran: bila melebihi [maxBytes], separuh baris tertua dibuang. */
class FileLogSink(private val file: File, private val maxBytes: Long = 128 * 1024) : LogSink {
    @Synchronized override fun append(line: String) {
        file.parentFile?.mkdirs()
        file.appendText(line + "\n", Charsets.UTF_8)
        if (file.length() > maxBytes) {
            val lines = file.readLines(Charsets.UTF_8)
            file.writeText(lines.drop(lines.size / 2).joinToString("\n", postfix = "\n"), Charsets.UTF_8)
        }
    }

    @Synchronized override fun readAll(): List<String> =
        if (file.exists()) file.readLines(Charsets.UTF_8).filter { it.isNotBlank() } else emptyList()

    @Synchronized override fun clear() {
        if (file.exists() && !file.delete()) throw IOException("Gagal menghapus berkas log")
    }
}

/**
 * Pencatat ringan: buffer memori berukuran tetap + sink opsional. Tidak pernah melempar ke pemanggil
 * (kegagalan log tidak boleh membuat aplikasi crash) dan membuang entri di bawah [minLevel].
 */
class Diagnostics(
    private val sink: LogSink? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val capacity: Int = 300,
) {
    init { require(capacity > 0) }

    @Volatile var minLevel: LogLevel = LogLevel.INFO
    private val buffer = ArrayDeque<LogEntry>()

    /** Jumlah kegagalan menulis ke sink (terlihat di tes dan layar Diagnostik). */
    @Volatile var sinkFailures: Int = 0
        private set

    fun log(level: LogLevel, category: LogCategory, message: String) {
        try {
            if (level < minLevel) return
            val entry = LogEntry(clock(), level, category, LogSanitizer.sanitize(message))
            synchronized(buffer) {
                if (buffer.size == capacity) buffer.removeFirst()
                buffer.addLast(entry)
            }
            try {
                sink?.append(format(entry))
            } catch (e: Exception) {
                sinkFailures++
            }
        } catch (e: Exception) {
            // Logging tidak boleh pernah menjatuhkan aplikasi.
        }
    }

    fun d(c: LogCategory, m: String) = log(LogLevel.DEBUG, c, m)
    fun i(c: LogCategory, m: String) = log(LogLevel.INFO, c, m)
    fun w(c: LogCategory, m: String) = log(LogLevel.WARN, c, m)
    fun e(c: LogCategory, m: String) = log(LogLevel.ERROR, c, m)

    /** Mencatat error dengan nama kelas exception saja (tanpa stack trace yang bisa memuat path/data). */
    fun error(category: LogCategory, message: String, t: Throwable?) =
        log(LogLevel.ERROR, category, if (t == null) message else "$message (${t.javaClass.simpleName})")

    fun entries(filter: LogFilter = LogFilter()): List<LogEntry> =
        synchronized(buffer) { buffer.filter(filter::matches) }

    fun exportText(filter: LogFilter = LogFilter()): String =
        entries(filter).joinToString("\n") { format(it) }

    /** Memuat riwayat dari sink saat startup; baris rusak dilewati. */
    fun loadPersisted() {
        try {
            val parsed = (sink?.readAll() ?: return).mapNotNull(::parse).takeLast(capacity)
            synchronized(buffer) {
                buffer.clear()
                buffer.addAll(parsed)
            }
        } catch (e: Exception) {
            sinkFailures++
        }
    }

    fun clear() {
        synchronized(buffer) { buffer.clear() }
        try {
            sink?.clear()
        } catch (e: Exception) {
            sinkFailures++
        }
    }

    companion object {
        fun format(e: LogEntry) = "${e.timeMillis}|${e.level}|${e.category}|${e.message}"

        fun parse(line: String): LogEntry? {
            val p = line.split('|', limit = 4)
            if (p.size != 4) return null
            val time = p[0].toLongOrNull() ?: return null
            val level = LogLevel.entries.firstOrNull { it.name == p[1] } ?: return null
            val cat = LogCategory.entries.firstOrNull { it.name == p[2] } ?: return null
            return LogEntry(time, level, cat, p[3])
        }
    }
}
