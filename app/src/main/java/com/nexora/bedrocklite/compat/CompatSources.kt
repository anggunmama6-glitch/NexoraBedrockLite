package com.nexora.bedrocklite.compat

/**
 * Sumber data kompatibilitas yang bisa ditambah tanpa mengubah mesin: aset bawaan, berkas pembaruan dari pengguna,
 * atau sumber lain di masa depan. Mesin hanya melihat hasil gabungan [CompatDatabase].
 */
interface CompatDataSource {
    val name: String
    fun load(): Result<CompatDatabase>
}

class JsonTextCompatSource(override val name: String, private val reader: () -> String?) : CompatDataSource {
    override fun load(): Result<CompatDatabase> = runCatching {
        val text = reader() ?: throw IllegalStateException("Sumber '$name' tidak tersedia")
        CompatDatabaseParser.parse(text).getOrThrow()
    }
}

data class SourceLoadReport(val sourceName: String, val error: String?)

data class MergedCompat(val database: CompatDatabase, val reports: List<SourceLoadReport>, val conflicts: List<String>)

object CompatDatabaseMerger {
    /**
     * Menggabungkan beberapa database. Prefix yang sama di beberapa sumber:
     * - klaim sama: dipakai entri dengan verifiedOn terbaru;
     * - klaim berbeda: KONFLIK, klaim dibuang (menjadi UNKNOWN) dan dilaporkan. Nexora tidak memilih salah satu secara diam-diam.
     * Sumber yang gagal dimuat tidak menggagalkan sumber lain, tetapi kegagalannya dilaporkan.
     */
    fun merge(loaded: List<Pair<String, Result<CompatDatabase>>>): MergedCompat {
        val reports = loaded.map { (n, r) -> SourceLoadReport(n, r.exceptionOrNull()?.message) }
        val dbs = loaded.mapNotNull { it.second.getOrNull() }
        val byPrefix = linkedMapOf<String, MutableList<VersionEntry>>()
        dbs.forEach { db -> db.entries.forEach { byPrefix.getOrPut(it.versionPrefix) { mutableListOf() } += it } }
        val conflicts = mutableListOf<String>()
        val entries = byPrefix.map { (prefix, list) ->
            val claims = list.mapNotNull { it.vibrantVisualsAvailable }.toSet()
            when {
                claims.size > 1 -> {
                    conflicts += prefix
                    VersionEntry(prefix, null, "KONFLIK antar sumber data; klaim tidak dipakai")
                }
                else -> list.maxWithOrNull(compareBy<VersionEntry>({ it.vibrantVisualsAvailable != null }, { it.verifiedOn ?: "" }))!!
            }
        }
        val updated = dbs.mapNotNull { it.updatedOn }.maxOrNull()
        return MergedCompat(CompatDatabase(CompatDatabase.SUPPORTED_SCHEMA, updated, entries, dbs.sumOf { it.droppedUnsourcedClaims }), reports, conflicts)
    }
}
