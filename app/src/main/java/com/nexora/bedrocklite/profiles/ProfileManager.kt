package com.nexora.bedrocklite.profiles

import java.io.IOException
import java.util.UUID

enum class ProfileError { NOT_FOUND, BUILTIN_READ_ONLY, NAME_DUPLICATE, LIMIT_REACHED, INVALID, STORAGE_FAILED, IMPORT_INVALID }

sealed interface OpResult<out T> {
    data class Ok<out T>(val value: T) : OpResult<T>
    data class Fail(
        val error: ProfileError,
        val issues: List<ValidationIssue> = emptyList(),
        val detail: String? = null,
    ) : OpResult<Nothing>
}

data class ProfilesState(val selectedId: String, val custom: List<GraphicsProfile>)

/** [recoveredFromCorruption]: berkas rusak dicadangkan lalu pengaturan dikembalikan ke bawaan. */
data class LoadReport(val recoveredFromCorruption: Boolean, val droppedProfiles: Int, val error: String?)

/**
 * Pengelola profil: profil bawaan dibuat dari konteks perangkat (tidak disimpan),
 * profil kustom + pilihan aktif disimpan lewat [ProfileStore]. Setiap perubahan bersifat transaksional:
 * bila penyimpanan gagal, state di memori tidak berubah.
 */
class ProfileManager(
    private val store: ProfileStore,
    private val newId: () -> String = { "c-" + UUID.randomUUID().toString().replace("-", "").take(12) },
) {
    private val lock = Any()
    @Volatile private var current = defaultState()

    fun state(): ProfilesState = current

    fun load(): LoadReport = synchronized(lock) {
        val text = try {
            store.read()
        } catch (e: IOException) {
            current = defaultState()
            return@synchronized LoadReport(false, 0, "Gagal membaca berkas profil: ${e.message}")
        }
        if (text == null) {
            current = defaultState()
            return@synchronized LoadReport(false, 0, null)
        }
        val decoded = ProfileJson.decodeDocument(text)
        val outcome = decoded.getOrNull()
        if (outcome == null) {
            runCatching { store.backupCorrupt(text) }
            current = defaultState()
            return@synchronized LoadReport(true, 0, decoded.exceptionOrNull()?.message)
        }
        val doc = outcome.document
        val selected = if (isKnownId(doc.selectedId, doc.custom)) doc.selectedId else BuiltInProfiles.BALANCED_ID
        current = ProfilesState(selected, doc.custom)
        LoadReport(false, outcome.dropped, null)
    }

    fun builtIn(ctx: DeviceContext): List<GraphicsProfile> = BuiltInProfiles.all(ctx)

    fun all(ctx: DeviceContext): List<GraphicsProfile> = builtIn(ctx) + current.custom

    fun find(id: String, ctx: DeviceContext): GraphicsProfile? {
        val kind = BuiltInProfiles.kindForId(id)
        return if (kind != null) BuiltInProfiles.create(kind, ctx) else current.custom.firstOrNull { it.id == id }
    }

    fun selected(ctx: DeviceContext): GraphicsProfile =
        find(current.selectedId, ctx) ?: BuiltInProfiles.create(ProfileKind.BALANCED, ctx)

    fun select(id: String): OpResult<Unit> = synchronized(lock) {
        val s = current
        if (!isKnownId(id, s.custom)) return@synchronized OpResult.Fail(ProfileError.NOT_FOUND)
        commit(s.copy(selectedId = id))
    }

    fun createCustom(name: String, settings: GraphicsSettings, description: String = ""): OpResult<GraphicsProfile> =
        synchronized(lock) {
            val s = current
            if (s.custom.size >= ProfileLimits.MAX_CUSTOM_PROFILES) return@synchronized OpResult.Fail(ProfileError.LIMIT_REACHED)
            val profile = GraphicsProfile(
                id = newId(),
                name = name.trim(),
                kind = ProfileKind.CUSTOM,
                description = description.trim().take(ProfileLimits.MAX_DESCRIPTION_LENGTH),
                settings = settings,
            )
            val issues = ProfileValidator.validate(profile)
            if (ProfileValidator.hasErrors(issues)) return@synchronized OpResult.Fail(ProfileError.INVALID, issues)
            if (nameTaken(profile.name, null, s)) return@synchronized OpResult.Fail(ProfileError.NAME_DUPLICATE)
            val saved = commit(s.copy(custom = s.custom + profile))
            if (saved is OpResult.Fail) saved else OpResult.Ok(profile)
        }

    fun duplicate(sourceId: String, ctx: DeviceContext): OpResult<GraphicsProfile> = synchronized(lock) {
        val source = find(sourceId, ctx) ?: return@synchronized OpResult.Fail(ProfileError.NOT_FOUND)
        createCustom(uniqueName("Salinan ${source.name}", current), source.settings, source.description)
    }

    fun update(profile: GraphicsProfile): OpResult<GraphicsProfile> = synchronized(lock) {
        val s = current
        if (s.custom.none { it.id == profile.id }) {
            val error = if (BuiltInProfiles.kindForId(profile.id) != null) ProfileError.BUILTIN_READ_ONLY else ProfileError.NOT_FOUND
            return@synchronized OpResult.Fail(error)
        }
        val clean = profile.copy(
            name = profile.name.trim(),
            kind = ProfileKind.CUSTOM,
            description = profile.description.trim().take(ProfileLimits.MAX_DESCRIPTION_LENGTH),
        )
        val issues = ProfileValidator.validate(clean)
        if (ProfileValidator.hasErrors(issues)) return@synchronized OpResult.Fail(ProfileError.INVALID, issues)
        if (nameTaken(clean.name, clean.id, s)) return@synchronized OpResult.Fail(ProfileError.NAME_DUPLICATE)
        val saved = commit(s.copy(custom = s.custom.map { if (it.id == clean.id) clean else it }))
        if (saved is OpResult.Fail) saved else OpResult.Ok(clean)
    }

    /** Mengembalikan pengaturan profil kustom ke nilai Balanced untuk perangkat ini. */
    fun resetCustom(id: String, ctx: DeviceContext): OpResult<GraphicsProfile> = synchronized(lock) {
        val s = current
        val existing = s.custom.firstOrNull { it.id == id }
        if (existing == null) {
            val error = if (BuiltInProfiles.kindForId(id) != null) ProfileError.BUILTIN_READ_ONLY else ProfileError.NOT_FOUND
            return@synchronized OpResult.Fail(error)
        }
        val reset = existing.copy(settings = BuiltInProfiles.create(ProfileKind.BALANCED, ctx).settings)
        val saved = commit(s.copy(custom = s.custom.map { if (it.id == id) reset else it }))
        if (saved is OpResult.Fail) saved else OpResult.Ok(reset)
    }

    /** Hanya profil kustom. UI wajib meminta konfirmasi sebelum memanggil ini. */
    fun delete(id: String): OpResult<Unit> = synchronized(lock) {
        val s = current
        if (BuiltInProfiles.kindForId(id) != null) return@synchronized OpResult.Fail(ProfileError.BUILTIN_READ_ONLY)
        if (s.custom.none { it.id == id }) return@synchronized OpResult.Fail(ProfileError.NOT_FOUND)
        val selected = if (s.selectedId == id) BuiltInProfiles.BALANCED_ID else s.selectedId
        commit(ProfilesState(selected, s.custom.filter { it.id != id }))
    }

    /** Menghapus semua profil kustom dan memilih Balanced. UI wajib meminta konfirmasi. */
    fun resetAll(): OpResult<Unit> = synchronized(lock) { commit(defaultState()) }

    fun exportProfile(id: String, ctx: DeviceContext): OpResult<String> = synchronized(lock) {
        val p = find(id, ctx) ?: return@synchronized OpResult.Fail(ProfileError.NOT_FOUND)
        OpResult.Ok(ProfileJson.exportProfile(p))
    }

    /** Profil impor selalu menjadi profil kustom baru dengan id baru; tidak pernah menimpa profil yang ada. */
    fun importProfile(text: String): OpResult<GraphicsProfile> = synchronized(lock) {
        val s = current
        val parsed = ProfileJson.importProfile(text).let { r ->
            r.getOrNull() ?: return@synchronized OpResult.Fail(ProfileError.IMPORT_INVALID, detail = r.exceptionOrNull()?.message)
        }
        if (s.custom.size >= ProfileLimits.MAX_CUSTOM_PROFILES) return@synchronized OpResult.Fail(ProfileError.LIMIT_REACHED)
        val candidate = parsed.copy(
            id = newId(),
            kind = ProfileKind.CUSTOM,
            name = parsed.name.trim(),
            description = parsed.description.trim().take(ProfileLimits.MAX_DESCRIPTION_LENGTH),
        )
        val issues = ProfileValidator.validate(candidate)
        if (ProfileValidator.hasErrors(issues)) return@synchronized OpResult.Fail(ProfileError.INVALID, issues)
        val stored = candidate.copy(name = uniqueName(candidate.name, s))
        val saved = commit(s.copy(custom = s.custom + stored))
        if (saved is OpResult.Fail) saved else OpResult.Ok(stored)
    }

    // ---------- internal ----------

    private fun defaultState() = ProfilesState(BuiltInProfiles.BALANCED_ID, emptyList())

    private fun isKnownId(id: String, custom: List<GraphicsProfile>): Boolean =
        BuiltInProfiles.kindForId(id) != null || custom.any { it.id == id }

    private fun nameTaken(name: String, excludeId: String?, s: ProfilesState): Boolean {
        val key = name.trim().lowercase()
        if (BuiltInProfiles.NAMES.values.any { it.lowercase() == key }) return true
        return s.custom.any { it.id != excludeId && it.name.trim().lowercase() == key }
    }

    private fun uniqueName(base: String, s: ProfilesState): String {
        val trimmed = base.trim().take(ProfileValidator.MAX_NAME_LENGTH)
        if (!nameTaken(trimmed, null, s)) return trimmed
        var n = 2
        while (true) {
            val suffix = " ($n)"
            val candidate = trimmed.take(ProfileValidator.MAX_NAME_LENGTH - suffix.length) + suffix
            if (!nameTaken(candidate, null, s)) return candidate
            n++
        }
    }

    private fun commit(next: ProfilesState): OpResult<Unit> = try {
        store.write(ProfileJson.encodeDocument(ProfilesDocument(next.selectedId, next.custom)))
        current = next
        OpResult.Ok(Unit)
    } catch (e: IOException) {
        OpResult.Fail(ProfileError.STORAGE_FAILED, detail = e.message)
    }
}
