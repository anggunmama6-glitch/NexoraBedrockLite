package com.nexora.bedrocklite.resources

import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.Measured
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

enum class PackKind { RESOURCE, BEHAVIOR, SKIN, UNKNOWN }

data class PackManifest(
    val name: String,
    val description: String?,
    val uuid: String,
    val version: List<Int>,
    val minEngineVersion: List<Int>?,
    val kind: PackKind,
    val formatVersion: Int?,
) {
    val versionText: String get() = version.joinToString(".")
}

object PackManifestParser {
    const val MAX_BYTES = 64 * 1024
    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    fun parse(raw: String): Result<PackManifest> = runCatching {
        val text = raw.removePrefix("\uFEFF")
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "manifest.json terlalu besar" }
        val root = JSONObject(text)
        val header = root.getJSONObject("header")
        val name = header.getString("name").trim()
        require(name.isNotEmpty()) { "Nama pack kosong" }
        val uuid = header.getString("uuid").trim()
        require(UUID_REGEX.matches(uuid)) { "UUID pack tidak valid" }
        val version = parseVersion(header.get("version"))
        val minEngine = if (header.has("min_engine_version")) parseVersion(header.get("min_engine_version")) else null
        PackManifest(
            name = name.take(200),
            description = header.optString("description", "").trim().take(500).takeIf { it.isNotEmpty() },
            uuid = uuid.lowercase(),
            version = version,
            minEngineVersion = minEngine,
            kind = kindOf(root.optJSONArray("modules")),
            formatVersion = if (root.has("format_version")) root.optInt("format_version", -1).takeIf { it >= 0 } else null,
        )
    }

    private fun parseVersion(v: Any): List<Int> {
        val parts: List<Int> = when (v) {
            is JSONArray -> (0 until v.length()).map { v.getInt(it) }
            is String -> v.trim().split('.').map { it.toInt() }
            else -> throw IllegalArgumentException("Format versi tidak dikenal")
        }
        require(parts.size == 3 && parts.all { it >= 0 }) { "Versi harus tiga angka non-negatif" }
        return parts
    }

    private fun kindOf(modules: JSONArray?): PackKind {
        val types = (0 until (modules?.length() ?: 0)).mapNotNull { modules?.optJSONObject(it)?.optString("type")?.lowercase() }.toSet()
        return when {
            "resources" in types -> PackKind.RESOURCE
            "data" in types || "script" in types -> PackKind.BEHAVIOR
            "skin_pack" in types -> PackKind.SKIN
            else -> PackKind.UNKNOWN
        }
    }
}

object PngSize {
    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val IHDR = byteArrayOf(0x49, 0x48, 0x44, 0x52)

    /** Membaca lebar/tinggi dari 24 byte pertama berkas PNG (signature + chunk IHDR); null bila bukan PNG valid. */
    fun readDimensions(head: ByteArray): Pair<Int, Int>? {
        if (head.size < 24) return null
        if (!head.copyOfRange(0, 8).contentEquals(SIGNATURE)) return null
        if (!head.copyOfRange(12, 16).contentEquals(IHDR)) return null
        val w = int32(head, 16)
        val h = int32(head, 20)
        return if (w in 1..MAX_DIMENSION && h in 1..MAX_DIMENSION) w to h else null
    }

    private fun int32(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

    private const val MAX_DIMENSION = 16384
}

object TextureResolution {
    const val MIN_SAMPLES = 3

    /** Median lebar sampel tekstur blok; null bila sampel kurang (tidak ditebak). */
    fun estimate(widths: List<Int>): Int? =
        if (widths.size < MIN_SAMPLES) null else widths.sorted()[widths.size / 2]
}

data class ZipInspection(
    val manifestText: String?,
    val manifestTooLarge: Boolean,
    val textureWidths: List<Int>,
    val scannedEntries: Int,
    /** True bila pemindaian berhenti karena batas keamanan; info bisa tidak lengkap. */
    val truncated: Boolean,
)

object ZipPackInspector {
    const val MAX_ENTRIES = 5000
    const val MAX_COMPRESSED_BYTES = 64L * 1024 * 1024
    const val MAX_SAMPLES = 24

    private class ScanLimitException : IOException("batas pemindaian")

    private class LimitedInputStream(private val inner: InputStream, private val max: Long) : InputStream() {
        private var read = 0L
        override fun read(): Int {
            val b = inner.read()
            if (b >= 0 && ++read > max) throw ScanLimitException()
            return b
        }
        override fun read(buf: ByteArray, off: Int, len: Int): Int {
            val n = inner.read(buf, off, len)
            if (n > 0) { read += n; if (read > max) throw ScanLimitException() }
            return n
        }
        override fun close() = inner.close()
    }

    /**
     * Memindai arsip secara streaming (tanpa mengekstrak ke disk): mengambil manifest.json di root atau satu tingkat
     * di bawahnya dan sampel header PNG di textures/blocks. Nama entri berbahaya diabaikan; tidak ada yang ditulis.
     */
    fun inspect(input: InputStream, maxCompressedBytes: Long = MAX_COMPRESSED_BYTES): Result<ZipInspection> = runCatching {
        val zip = ZipInputStream(LimitedInputStream(input, maxCompressedBytes))
        var manifest: String? = null
        var tooLarge = false
        val widths = mutableListOf<Int>()
        var entries = 0
        var truncated = false
        try {
            while (true) {
                val e = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) { truncated = true; break }
                if (e.isDirectory) continue
                val name = e.name.replace('\\', '/')
                if (name.startsWith("/") || name.split('/').any { it == ".." }) continue
                val isManifest = name == "manifest.json" || (name.count { it == '/' } == 1 && name.endsWith("/manifest.json"))
                if (isManifest && manifest == null && !tooLarge) {
                    val bytes = readUpTo(zip, PackManifestParser.MAX_BYTES + 1)
                    if (bytes.size > PackManifestParser.MAX_BYTES) tooLarge = true else manifest = String(bytes, Charsets.UTF_8)
                } else if (widths.size < MAX_SAMPLES && name.endsWith(".png", ignoreCase = true) && isBlockTexture(name)) {
                    PngSize.readDimensions(readUpTo(zip, 24))?.let { widths += it.first }
                }
                if ((manifest != null || tooLarge) && widths.size >= MAX_SAMPLES) break
            }
        } catch (e: ScanLimitException) {
            truncated = true
        }
        ZipInspection(manifest, tooLarge, widths, entries, truncated)
    }

    private fun isBlockTexture(name: String): Boolean {
        val n = name.lowercase()
        return "textures/blocks/" in n || "textures/block/" in n
    }

    private fun readUpTo(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < max) {
            val n = input.read(buf, 0, minOf(buf.size, max - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }
}

// ---------------- model & analisis ----------------

data class DiscoveredPack(
    val documentUri: String,
    val fileName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
    val manifest: Measured<PackManifest>,
    val textureResolution: Measured<Int>,
    val scanNote: String? = null,
) {
    val displayName: String get() = (manifest as? Measured.Value)?.value?.name ?: fileName
    val resolutionOrNull: Int? get() = (textureResolution as? Measured.Value)?.value
}

enum class Suitability { UNKNOWN_RESOLUTION, FITS, ABOVE_PROFILE_LIMIT, ABOVE_DEVICE_RECOMMENDATION }

enum class DuplicateStatus { UNIQUE, SAME_VERSION_DUPLICATE, OTHER_VERSION_PRESENT }

enum class PackSort { NAME, SIZE, RESOLUTION }

object PackAnalysis {
    /** Perangkat yang lebih lemah menang atas batas profil: saran perangkat lebih penting daripada preferensi profil. */
    fun suitability(resolution: Int?, profileMaxTexture: Int, tier: DeviceTier): Suitability = when {
        resolution == null -> Suitability.UNKNOWN_RESOLUTION
        resolution > BuiltInProfiles.maxRecommendedTexture(tier) -> Suitability.ABOVE_DEVICE_RECOMMENDATION
        resolution > profileMaxTexture -> Suitability.ABOVE_PROFILE_LIMIT
        else -> Suitability.FITS
    }

    /** Hanya membandingkan pack yang manifest-nya terbaca; hasil dikunci dengan documentUri. */
    fun duplicates(packs: List<DiscoveredPack>): Map<String, DuplicateStatus> {
        val byUuid = packs.mapNotNull { p -> (p.manifest as? Measured.Value)?.value?.let { p to it } }.groupBy { it.second.uuid }
        return packs.associate { p ->
            val m = (p.manifest as? Measured.Value)?.value
            val group = if (m == null) emptyList() else byUuid[m.uuid].orEmpty()
            val status = when {
                m == null || group.size < 2 -> DuplicateStatus.UNIQUE
                group.count { it.second.version == m.version } > 1 -> DuplicateStatus.SAME_VERSION_DUPLICATE
                else -> DuplicateStatus.OTHER_VERSION_PRESENT
            }
            p.documentUri to status
        }
    }

    fun sort(packs: List<DiscoveredPack>, mode: PackSort): List<DiscoveredPack> = when (mode) {
        PackSort.NAME -> packs.sortedBy { it.displayName.lowercase() }
        PackSort.SIZE -> packs.sortedWith(compareByDescending<DiscoveredPack> { it.sizeBytes != null }.thenByDescending { it.sizeBytes ?: 0L }.thenBy { it.displayName.lowercase() })
        PackSort.RESOLUTION -> packs.sortedWith(compareByDescending<DiscoveredPack> { it.resolutionOrNull != null }.thenByDescending { it.resolutionOrNull ?: 0 }.thenBy { it.displayName.lowercase() })
    }
}
