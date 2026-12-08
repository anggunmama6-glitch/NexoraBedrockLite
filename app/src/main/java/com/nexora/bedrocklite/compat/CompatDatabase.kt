package com.nexora.bedrocklite.compat

import org.json.JSONArray
import org.json.JSONObject

/**
 * [vibrantVisualsAvailable] null = belum terverifikasi.
 * Klaim true/false WAJIB punya [source] (URL https resmi) dan [verifiedOn] (YYYY-MM-DD); parser menolak sebaliknya.
 * Skema 3 juga mewajibkan [evidence]. Entri tanpa [evidence] (skema 2) diterima tetapi dinilai INSUFFICIENT_EVIDENCE oleh
 * [CompatibilityIntelligence], bukan "terverifikasi".
 */
data class VersionEntry(
    val versionPrefix: String,
    val vibrantVisualsAvailable: Boolean?,
    val note: String?,
    val source: String? = null,
    val verifiedOn: String? = null,
    /** Ringkasan bukti (mis. kutipan catatan rilis). Skema 3 mewajibkannya untuk setiap klaim; skema 2 lama boleh kosong. */
    val evidence: String? = null,
    /** Versi game persis yang diperiksa saat verifikasi. Null = tidak dirinci (berlaku untuk seluruh prefix). */
    val verifiedGameVersion: String? = null,
)

data class CompatDatabase(
    val schemaVersion: Int,
    val updatedOn: String?,
    val entries: List<VersionEntry>,
    /** Klaim tanpa sumber dari berkas skema lama yang dibuang saat migrasi (dilaporkan, tidak diam-diam). */
    val droppedUnsourcedClaims: Int = 0,
) {
    companion object {
        const val SUPPORTED_SCHEMA = 3
        val EMPTY = CompatDatabase(SUPPORTED_SCHEMA, null, emptyList())
    }
}

object CompatDatabaseParser {
    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val VERSION_REGEX = Regex("^\\d+(\\.\\d+)*$")
    const val MAX_EVIDENCE_LENGTH = 500

    /** Tanggal kalender nyata (menolak 2026-02-31). */
    fun isRealDate(text: String): Boolean = DATE_REGEX.matches(text) && runCatching { java.time.LocalDate.parse(text) }.isSuccess

    /**
     * Skema 1 (tanpa sumber) dimigrasikan dengan membuang semua klaim true/false menjadi "belum terverifikasi",
     * karena klaim tanpa sumber tidak boleh dianggap bukti. Skema 2 menuntut sumber untuk setiap klaim.
     */
    fun parse(json: String): Result<CompatDatabase> = runCatching {
        val root = JSONObject(json)
        val schema = root.getInt("schemaVersion")
        require(schema in 1..CompatDatabase.SUPPORTED_SCHEMA) { "schemaVersion $schema tidak didukung" }
        val arr = root.optJSONArray("entries") ?: JSONArray()
        var dropped = 0
        val entries = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val prefix = o.getString("versionPrefix").trim()
            require(prefix.isNotEmpty() && prefix.all { it.isDigit() || it == '.' }) { "versionPrefix tidak valid: '$prefix'" }
            val claim = if (!o.has("vibrantVisualsAvailable") || o.isNull("vibrantVisualsAvailable")) null
            else o.getBoolean("vibrantVisualsAvailable")
            val note = o.optStringOrNull("note")
            if (schema == 1) {
                if (claim != null) dropped++
                VersionEntry(prefix, null, note)
            } else {
                val source = o.optStringOrNull("source")
                val verifiedOn = o.optStringOrNull("verifiedOn")
                if (claim != null) {
                    require(source != null && source.startsWith("https://")) { "Klaim untuk '$prefix' wajib punya source https" }
                    require(verifiedOn != null && isRealDate(verifiedOn)) { "Klaim untuk '$prefix' wajib punya verifiedOn YYYY-MM-DD yang valid" }
                }
                val evidence = o.optStringOrNull("evidence")?.also { require(it.length <= MAX_EVIDENCE_LENGTH) { "evidence '$prefix' terlalu panjang" } }
                if (claim != null && schema >= 3) require(evidence != null) { "Klaim untuk '$prefix' wajib punya evidence (skema 3)" }
                val verifiedVersion = o.optStringOrNull("verifiedGameVersion")?.trim()?.also {
                    require(VERSION_REGEX.matches(it) && (it == prefix || it.startsWith("$prefix."))) { "verifiedGameVersion '$it' tidak cocok dengan prefix '$prefix'" }
                }
                VersionEntry(prefix, claim, note, source, verifiedOn, evidence, verifiedVersion)
            }
        }
        require(entries.map { it.versionPrefix }.toSet().size == entries.size) { "versionPrefix duplikat" }
        CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, root.optStringOrNull("updatedOn"), entries, dropped)
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
