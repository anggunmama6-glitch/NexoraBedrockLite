package com.nexora.bedrocklite.compat

import org.json.JSONArray
import org.json.JSONObject

/** [vibrantVisualsAvailable] null = belum terverifikasi. Jangan diisi tanpa sumber rilis resmi. */
data class VersionEntry(
    val versionPrefix: String,
    val vibrantVisualsAvailable: Boolean?,
    val note: String?,
)

data class CompatDatabase(
    val schemaVersion: Int,
    val updatedOn: String?,
    val entries: List<VersionEntry>,
) {
    companion object {
        const val SUPPORTED_SCHEMA = 1
        val EMPTY = CompatDatabase(SUPPORTED_SCHEMA, null, emptyList())
    }
}

object CompatDatabaseParser {
    fun parse(json: String): Result<CompatDatabase> = runCatching {
        val root = JSONObject(json)
        val schema = root.getInt("schemaVersion")
        require(schema == CompatDatabase.SUPPORTED_SCHEMA) { "schemaVersion $schema tidak didukung" }
        val arr = root.optJSONArray("entries") ?: JSONArray()
        val entries = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val prefix = o.getString("versionPrefix").trim()
            require(prefix.isNotEmpty() && prefix.all { it.isDigit() || it == '.' }) {
                "versionPrefix tidak valid: '$prefix'"
            }
            val vibrant = if (!o.has("vibrantVisualsAvailable") || o.isNull("vibrantVisualsAvailable")) null
            else o.getBoolean("vibrantVisualsAvailable")
            VersionEntry(prefix, vibrant, o.optStringOrNull("note"))
        }
        CompatDatabase(schema, root.optStringOrNull("updatedOn"), entries)
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
