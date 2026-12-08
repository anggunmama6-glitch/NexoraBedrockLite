package com.nexora.bedrocklite.benchmark

import com.nexora.bedrocklite.profiles.ProfileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/**
 * CATATAN PENTING: Nexora TIDAK memiliki sumber ukur resmi untuk FPS Minecraft, jadi Nexora tidak pernah
 * menampilkan FPS Minecraft hasil ukur. Semua angka FPS di sini dimasukkan MANUAL oleh pengguna dari pengamatan
 * sendiri. Hanya suhu/RAM saat sesi dihentikan yang diukur Nexora; keduanya disimpan di kolom terpisah.
 */
enum class StutterLevel { NOT_RECORDED, NONE, SOME, MANY }

/** Status Vibrant Visuals pada sesi, sebagaimana DILAPORKAN pengguna (Nexora tidak bisa membacanya dari Minecraft). */
enum class TriState { UNKNOWN, ON, OFF }

enum class LoadingBehavior { NOT_RECORDED, FAST, NORMAL, SLOW }

/** Kemulusan subjektif menurut pengguna. Urutan enum = dari terburuk ke terbaik (kecuali NOT_RECORDED). */
enum class Smoothness { NOT_RECORDED, UNPLAYABLE, CHOPPY, ACCEPTABLE, SMOOTH, VERY_SMOOTH }

data class BenchmarkEntry(
    val id: String,
    val timeMillis: Long,
    val profileId: String,
    val profileName: String,
    val sessionSeconds: Int?,
    // ---- dimasukkan manual oleh pengguna ----
    val manualAvgFps: Int?,
    val manualMinFps: Int?,
    val stutter: StutterLevel,
    val notes: String,
    // ---- diukur Nexora saat sesi dihentikan (null bila tidak tersedia) ----
    val measuredThermalStatus: Int?,
    val measuredAvailableRamPercent: Int?,
    // ---- ditambahkan di skema 2 (0.5.0); semuanya isian pengguna kecuali dinyatakan lain ----
    /** Versi Minecraft yang dicatat pengguna (boleh diisi dari versi terpasang yang dibaca PackageManager). */
    val minecraftVersion: String? = null,
    val vibrantEnabled: TriState = TriState.UNKNOWN,
    val renderDistance: Int? = null,
    val resourcePacks: List<String> = emptyList(),
    /** FPS tertinggi yang dilihat pengguna (opsional). Min/avg/max semuanya angka isian pengguna. */
    val manualMaxFps: Int? = null,
    val loading: LoadingBehavior = LoadingBehavior.NOT_RECORDED,
    val smoothness: Smoothness = Smoothness.NOT_RECORDED,
)

enum class BenchmarkIssue {
    FPS_OUT_OF_RANGE, MIN_ABOVE_AVG, SESSION_OUT_OF_RANGE, NOTES_INVALID, NOTHING_RECORDED, PROFILE_INVALID, ID_INVALID,
    MAX_BELOW_AVG, RENDER_DISTANCE_OUT_OF_RANGE, VERSION_INVALID, PACKS_INVALID,
}

object BenchmarkValidator {
    const val MAX_NOTES = 200
    const val MAX_SESSION_SECONDS = 24 * 3600
    const val MAX_PACKS = 10
    const val MAX_PACK_NAME = 60
    val RENDER_DISTANCE_RANGE = 2..96
    private val ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val VERSION_REGEX = Regex("^\\d+(\\.\\d+){0,5}$")

    fun validate(e: BenchmarkEntry): List<BenchmarkIssue> {
        val out = mutableListOf<BenchmarkIssue>()
        if (!ID_REGEX.matches(e.id)) out += BenchmarkIssue.ID_INVALID
        if (e.profileId.isBlank() || e.profileId.length > 64 || e.profileName.isBlank() || e.profileName.length > 60) out += BenchmarkIssue.PROFILE_INVALID
        if (listOfNotNull(e.manualAvgFps, e.manualMinFps, e.manualMaxFps).any { it !in 1..1000 }) out += BenchmarkIssue.FPS_OUT_OF_RANGE
        if (e.manualAvgFps != null && e.manualMinFps != null && e.manualMinFps > e.manualAvgFps) out += BenchmarkIssue.MIN_ABOVE_AVG
        if (e.manualMaxFps != null && listOfNotNull(e.manualAvgFps, e.manualMinFps).any { e.manualMaxFps < it }) out += BenchmarkIssue.MAX_BELOW_AVG
        if (e.renderDistance != null && e.renderDistance !in RENDER_DISTANCE_RANGE) out += BenchmarkIssue.RENDER_DISTANCE_OUT_OF_RANGE
        if (e.minecraftVersion != null && !VERSION_REGEX.matches(e.minecraftVersion)) out += BenchmarkIssue.VERSION_INVALID
        if (e.resourcePacks.size > MAX_PACKS || e.resourcePacks.any { it.isBlank() || it.length > MAX_PACK_NAME || it.any(Char::isISOControl) } ||
            e.resourcePacks.distinct().size != e.resourcePacks.size) out += BenchmarkIssue.PACKS_INVALID
        if (e.sessionSeconds != null && e.sessionSeconds !in 0..MAX_SESSION_SECONDS) out += BenchmarkIssue.SESSION_OUT_OF_RANGE
        if (e.notes.length > MAX_NOTES || e.notes.any { it.isISOControl() }) out += BenchmarkIssue.NOTES_INVALID
        if (e.manualAvgFps == null && e.manualMinFps == null && e.manualMaxFps == null && e.stutter == StutterLevel.NOT_RECORDED &&
            e.smoothness == Smoothness.NOT_RECORDED && e.loading == LoadingBehavior.NOT_RECORDED && e.notes.isBlank()) out += BenchmarkIssue.NOTHING_RECORDED
        return out.distinct()
    }

    fun sessionSeconds(startMillis: Long, endMillis: Long): Int =
        ((endMillis - startMillis) / 1000).coerceIn(0L, MAX_SESSION_SECONDS.toLong()).toInt()
}

sealed interface BenchResult {
    data object Ok : BenchResult
    data class Invalid(val issues: List<BenchmarkIssue>) : BenchResult
    data class StorageFailed(val detail: String?) : BenchResult
    data object NotFound : BenchResult
}

/** Riwayat observasi (maksimum [MAX_ENTRIES], yang tertua dibuang). Disimpan sebagai JSON dengan penulisan atomik. */
class BenchmarkRepository(
    private val store: ProfileStore,
    private val newId: () -> String = { "b-" + UUID.randomUUID().toString().replace("-", "").take(12) },
) {
    @Volatile private var items: List<BenchmarkEntry> = emptyList()

    /** Mengembalikan jumlah entri tidak valid yang dibuang; berkas rusak dicadangkan lalu dikosongkan. */
    fun load(): Int = synchronized(this) {
        val text: String? = try {
            store.read()
        } catch (e: IOException) {
            null
        }
        if (text == null) {
            items = emptyList()
            return@synchronized 0
        }
        val parsed = runCatching {
            val root = JSONObject(text)
            // Skema lebih baru dari yang dikenal: jangan ditebak/ditimpa; berkas dicadangkan (lihat penanganan null di bawah).
            require(root.optInt("schemaVersion", 1) in 1..SCHEMA_VERSION) { "skema benchmark tidak dikenal" }
            val arr = root.getJSONArray("entries")
            var dropped = 0
            val list = mutableListOf<BenchmarkEntry>()
            for (i in 0 until arr.length()) {
                val e = runCatching { fromJson(arr.getJSONObject(i)) }.getOrNull()
                if (e != null && BenchmarkValidator.validate(e).isEmpty() && list.none { it.id == e.id }) list += e else dropped++
            }
            list.takeLast(MAX_ENTRIES) to dropped
        }.getOrNull()
        if (parsed == null) {
            runCatching { store.backupCorrupt(text) }
            items = emptyList()
            return@synchronized 0
        }
        items = parsed.first
        parsed.second
    }

    fun entries(): List<BenchmarkEntry> = items

    fun nextId(): String = newId()

    fun add(entry: BenchmarkEntry): BenchResult = synchronized(this) {
        val issues = BenchmarkValidator.validate(entry)
        if (issues.isNotEmpty()) return@synchronized BenchResult.Invalid(issues)
        if (items.any { it.id == entry.id }) return@synchronized BenchResult.Invalid(listOf(BenchmarkIssue.ID_INVALID))
        commit((items + entry).takeLast(MAX_ENTRIES))
    }

    fun delete(id: String): BenchResult = synchronized(this) {
        if (items.none { it.id == id }) return@synchronized BenchResult.NotFound
        commit(items.filter { it.id != id })
    }

    /** UI wajib meminta konfirmasi sebelum memanggil ini. */
    fun clear(): BenchResult = synchronized(this) { commit(emptyList()) }

    private fun commit(next: List<BenchmarkEntry>): BenchResult = try {
        val arr = JSONArray()
        next.forEach { arr.put(toJson(it)) }
        store.write(JSONObject().put("schemaVersion", SCHEMA_VERSION).put("entries", arr).toString())
        items = next
        BenchResult.Ok
    } catch (e: IOException) {
        BenchResult.StorageFailed(e.message)
    }

    companion object {
        const val MAX_ENTRIES = 100
        /** 1 = 0.4.0 (tanpa kolom konfigurasi), 2 = 0.5.0. Berkas skema 1 dibaca dengan nilai bawaan lalu ditulis ulang sebagai skema 2. */
        const val SCHEMA_VERSION = 2

        fun toJson(e: BenchmarkEntry): JSONObject = JSONObject()
            .put("id", e.id).put("timeMillis", e.timeMillis).put("profileId", e.profileId).put("profileName", e.profileName)
            .put("sessionSeconds", e.sessionSeconds ?: JSONObject.NULL)
            .put("manualAvgFps", e.manualAvgFps ?: JSONObject.NULL)
            .put("manualMinFps", e.manualMinFps ?: JSONObject.NULL)
            .put("stutter", e.stutter.name).put("notes", e.notes)
            .put("measuredThermalStatus", e.measuredThermalStatus ?: JSONObject.NULL)
            .put("measuredAvailableRamPercent", e.measuredAvailableRamPercent ?: JSONObject.NULL)
            .put("minecraftVersion", e.minecraftVersion ?: JSONObject.NULL)
            .put("vibrantEnabled", e.vibrantEnabled.name)
            .put("renderDistance", e.renderDistance ?: JSONObject.NULL)
            .put("resourcePacks", JSONArray().also { a -> e.resourcePacks.forEach { a.put(it) } })
            .put("manualMaxFps", e.manualMaxFps ?: JSONObject.NULL)
            .put("loading", e.loading.name)
            .put("smoothness", e.smoothness.name)

        fun fromJson(o: JSONObject): BenchmarkEntry {
            fun optInt(k: String): Int? = if (!o.has(k) || o.isNull(k)) null else o.getInt(k)
            fun optStr(k: String): String? = if (!o.has(k) || o.isNull(k)) null else o.getString(k)
            // Nilai enum tak dikenal (mis. dari versi lebih baru) jatuh ke nilai "tidak dicatat", bukan membuang seluruh entri.
            fun <T : Enum<T>> optEnum(k: String, values: Array<T>, default: T): T = optStr(k)?.let { n -> values.firstOrNull { it.name == n } } ?: default
            val packs = o.optJSONArray("resourcePacks")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            return BenchmarkEntry(
                id = o.getString("id"), timeMillis = o.getLong("timeMillis"),
                profileId = o.getString("profileId"), profileName = o.getString("profileName"),
                sessionSeconds = optInt("sessionSeconds"), manualAvgFps = optInt("manualAvgFps"), manualMinFps = optInt("manualMinFps"),
                stutter = StutterLevel.valueOf(o.getString("stutter")), notes = o.optString("notes", ""),
                measuredThermalStatus = optInt("measuredThermalStatus"), measuredAvailableRamPercent = optInt("measuredAvailableRamPercent"),
                minecraftVersion = optStr("minecraftVersion"),
                vibrantEnabled = optEnum("vibrantEnabled", TriState.entries.toTypedArray(), TriState.UNKNOWN),
                renderDistance = optInt("renderDistance"), resourcePacks = packs, manualMaxFps = optInt("manualMaxFps"),
                loading = optEnum("loading", LoadingBehavior.entries.toTypedArray(), LoadingBehavior.NOT_RECORDED),
                smoothness = optEnum("smoothness", Smoothness.entries.toTypedArray(), Smoothness.NOT_RECORDED),
            )
        }
    }
}

data class ProfileBenchmarkSummary(
    val profileId: String,
    val profileName: String,
    val sessions: Int,
    /** Rata-rata dari angka rata-rata yang DIMASUKKAN pengguna (bukan hasil ukur). Null bila tidak ada. */
    val averageOfManualAvgFps: Double?,
    val lowestManualMinFps: Int?,
    val manyStutterCount: Int,
)

enum class BenchmarkInsight { NOT_ENOUGH_DATA, POOR_OBSERVED, GOOD_OBSERVED, MIXED }

object BenchmarkAnalysis {
    const val POOR_AVG_FPS = 30
    const val GOOD_AVG_FPS = 55
    const val RECENT_WINDOW = 3

    fun summarize(entries: List<BenchmarkEntry>): List<ProfileBenchmarkSummary> =
        entries.groupBy { it.profileId }.map { (id, list) ->
            val avgs = list.mapNotNull { it.manualAvgFps }
            ProfileBenchmarkSummary(
                profileId = id,
                profileName = list.maxByOrNull { it.timeMillis }!!.profileName,
                sessions = list.size,
                averageOfManualAvgFps = if (avgs.isEmpty()) null else avgs.average(),
                lowestManualMinFps = list.mapNotNull { it.manualMinFps }.minOrNull(),
                manyStutterCount = list.count { it.stutter == StutterLevel.MANY },
            )
        }.sortedBy { it.profileName.lowercase() }

    /** Kesimpulan dari observasi manual terbaru untuk satu profil; butuh minimal dua sesi bermakna. */
    fun insight(entries: List<BenchmarkEntry>, profileId: String): BenchmarkInsight {
        val recent = entries.filter { it.profileId == profileId && (it.manualAvgFps != null || it.stutter != StutterLevel.NOT_RECORDED) }
            .sortedBy { it.timeMillis }.takeLast(RECENT_WINDOW)
        if (recent.size < 2) return BenchmarkInsight.NOT_ENOUGH_DATA
        val avgs = recent.mapNotNull { it.manualAvgFps }.sorted()
        val many = recent.count { it.stutter == StutterLevel.MANY }
        val median = if (avgs.isEmpty()) null else avgs[avgs.size / 2]
        return when {
            (median != null && median < POOR_AVG_FPS) || many >= 2 -> BenchmarkInsight.POOR_OBSERVED
            avgs.size >= 2 && avgs.all { it >= GOOD_AVG_FPS } && many == 0 && recent.none { it.stutter == StutterLevel.SOME } -> BenchmarkInsight.GOOD_OBSERVED
            else -> BenchmarkInsight.MIXED
        }
    }
}
