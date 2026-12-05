package com.nexora.bedrocklite.compat

import org.json.JSONArray
import org.json.JSONObject

/**
 * [vibrantVisualsAvailable] null = belum terverifikasi.
 * Klaim true/false WAJIB punya [source] (URL https resmi) dan [verifiedOn] (YYYY-MM-DD); parser menolak sebaliknya.
 */
data class VersionEntry(
    val versionPrefix: String,
    val vibrantVisualsAvailable: Boolean?,
    val note: String?,
    val source: String? = null,
    val verifiedOn: String? = null,
)

data class CompatDatabase(
    val schemaVersion: Int,
    val updatedOn: String?,
    val entries: List<VersionEntry>,
    /** Klaim tanpa sumber dari berkas skema lama yang dibuang saat migrasi (dilaporkan, tidak diam-diam). */
    val droppedUnsourcedClaims: Int = 0,
) {
    companion object {
        const val SUPPORTED_SCHEMA = 2
        val EMPTY = CompatDatabase(SUPPORTED_SCHEMA, null, emptyList())
    }
}

object CompatDatabaseParser {
    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /**
     * Skema 1 (tanpa sumber) dimigrasikan dengan membuang semua klaim true/false menjadi "belum terverifikasi",
     * karena klaim tanpa sumber tidak boleh dianggap bukti. Skema 2 menuntut sumber untuk setiap klaim.
     */
    fun parse(json: String): Result<CompatDatabase> = runCatching {
        val root = JSONObject(json)
        val schema = root.getInt("schemaVersion")
        require(schema == 1 || schema == CompatDatabase.SUPPORTED_SCHEMA) { "schemaVersion $schema tidak didukung" }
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
                    require(verifiedOn != null && DATE_REGEX.matches(verifiedOn)) { "Klaim untuk '$prefix' wajib punya verifiedOn YYYY-MM-DD" }
                }
                VersionEntry(prefix, claim, note, source, verifiedOn)
            }
        }
        require(entries.map { it.versionPrefix }.toSet().size == entries.size) { "versionPrefix duplikat" }
        CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, root.optStringOrNull("updatedOn"), entries, dropped)
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
