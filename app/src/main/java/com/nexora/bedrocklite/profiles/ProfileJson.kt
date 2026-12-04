package com.nexora.bedrocklite.profiles

import org.json.JSONArray
import org.json.JSONObject

data class ProfilesDocument(val selectedId: String, val custom: List<GraphicsProfile>)

/** [dropped] = jumlah profil di berkas yang dibuang karena tidak valid (dilaporkan, tidak diam-diam). */
data class DecodeOutcome(val document: ProfilesDocument, val dropped: Int)

object ProfileMigration {
    /** Kunci = versi asal. Belum ada langkah karena baru ada satu versi skema. */
    val STEPS: Map<Int, (JSONObject) -> JSONObject> = emptyMap()

    fun migrate(
        root: JSONObject,
        steps: Map<Int, (JSONObject) -> JSONObject> = STEPS,
        target: Int = ProfileJson.SCHEMA_VERSION,
    ): JSONObject {
        var version = root.getInt("schemaVersion")
        require(version >= 1) { "schemaVersion tidak valid: $version" }
        require(version <= target) { "Berkas dibuat Nexora versi lebih baru (schema $version)" }
        var doc = root
        while (version < target) {
            val step = steps[version] ?: throw IllegalArgumentException("Tidak ada langkah migrasi dari schema $version")
            doc = step(doc).put("schemaVersion", version + 1)
            version++
        }
        return doc
    }
}

object ProfileJson {
    const val SCHEMA_VERSION = 1
    const val FORMAT = "nexora-profile"
    const val MAX_DOCUMENT_BYTES = 64 * 1024
    const val MAX_STORE_BYTES = 256 * 1024

    fun settingsToJson(s: GraphicsSettings): JSONObject = JSONObject()
        .put("vibrant", s.vibrant.name)
        .put("renderDistanceChunks", s.renderDistanceChunks)
        .put("fancyLeaves", s.fancyLeaves)
        .put("beautifulSkies", s.beautifulSkies)
        .put("smoothLighting", s.smoothLighting)
        .put("maxTextureResolution", s.maxTextureResolution)

    fun settingsFromJson(o: JSONObject): GraphicsSettings = GraphicsSettings(
        vibrant = VibrantPreference.valueOf(o.getString("vibrant")),
        renderDistanceChunks = o.getInt("renderDistanceChunks"),
        fancyLeaves = o.getBoolean("fancyLeaves"),
        beautifulSkies = o.getBoolean("beautifulSkies"),
        smoothLighting = o.getBoolean("smoothLighting"),
        maxTextureResolution = o.getInt("maxTextureResolution"),
    )

    fun profileToJson(p: GraphicsProfile): JSONObject = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("kind", p.kind.name)
        .put("description", p.description)
        .put("settings", settingsToJson(p.settings))

    fun profileFromJson(o: JSONObject): GraphicsProfile = GraphicsProfile(
        id = o.getString("id"),
        name = o.getString("name"),
        kind = ProfileKind.valueOf(o.getString("kind")),
        description = if (o.has("description") && !o.isNull("description")) o.getString("description") else "",
        settings = settingsFromJson(o.getJSONObject("settings")),
    )

    /** Dokumen satu profil untuk dibagikan antar perangkat. */
    fun exportProfile(p: GraphicsProfile): String = JSONObject()
        .put("format", FORMAT)
        .put("schemaVersion", SCHEMA_VERSION)
        .put("profile", profileToJson(p))
        .toString(2)

    fun importProfile(text: String): Result<GraphicsProfile> = runCatching {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_DOCUMENT_BYTES) { "Dokumen terlalu besar" }
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Bukan berkas profil Nexora" }
        val migrated = ProfileMigration.migrate(root)
        profileFromJson(migrated.getJSONObject("profile"))
    }

    fun encodeDocument(doc: ProfilesDocument): String {
        val arr = JSONArray()
        doc.custom.forEach { arr.put(profileToJson(it)) }
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("selectedId", doc.selectedId)
            .put("profiles", arr)
            .toString()
    }

    fun decodeDocument(text: String): Result<DecodeOutcome> = runCatching {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_STORE_BYTES) { "Berkas profil terlalu besar" }
        val root = ProfileMigration.migrate(JSONObject(text))
        val arr = root.optJSONArray("profiles") ?: JSONArray()
        val seen = mutableSetOf<String>()
        val list = mutableListOf<GraphicsProfile>()
        var dropped = 0
        for (i in 0 until arr.length()) {
            val p = runCatching { profileFromJson(arr.getJSONObject(i)) }.getOrNull()
            val ok = p != null &&
                p.kind == ProfileKind.CUSTOM &&
                !ProfileValidator.hasErrors(ProfileValidator.validate(p)) &&
                list.size < ProfileLimits.MAX_CUSTOM_PROFILES &&
                seen.add(p.id)
            if (ok && p != null) list += p else dropped++
        }
        DecodeOutcome(
            ProfilesDocument(root.optString("selectedId", BuiltInProfiles.BALANCED_ID), list),
            dropped,
        )
    }
}
