package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.device.DeviceTier
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileManagerTest {
    private val c = ctx(DeviceTier.MID)
    private fun manager(store: InMemoryProfileStore = InMemoryProfileStore()) =
        ProfileManager(store, counterIds()).also { it.load() }

    private fun ok(r: OpResult<GraphicsProfile>): GraphicsProfile = (r as OpResult.Ok).value
    private fun err(r: OpResult<*>): ProfileError = (r as OpResult.Fail).error

    // ----- load / default -----
    @Test fun freshStartSelectsBalancedWithNoCustomProfiles() {
        val m = manager()
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
        assertTrue(m.state().custom.isEmpty())
        assertEquals(ProfileKind.BALANCED, m.selected(c).kind)
        assertEquals(3, m.all(c).size)
    }

    @Test fun loadReportIsCleanForMissingFile() {
        val report = ProfileManager(InMemoryProfileStore(), counterIds()).load()
        assertEquals(LoadReport(false, 0, null), report)
    }

    // ----- create + persistence -----
    @Test fun createdProfilePersistsAcrossManagerInstances() {
        val store = InMemoryProfileStore()
        val created = ok(manager(store).createCustom("  Hemat Baterai ", SAMPLE_SETTINGS, "uji"))
        assertEquals("Hemat Baterai", created.name)
        assertEquals(ProfileKind.CUSTOM, created.kind)

        val reloaded = manager(store)
        assertEquals(listOf(created), reloaded.state().custom)
    }

    @Test fun selectionPersistsAcrossManagerInstances() {
        val store = InMemoryProfileStore()
        val m = manager(store)
        val p = ok(m.createCustom("Satu", SAMPLE_SETTINGS))
        assertTrue(m.select(p.id) is OpResult.Ok)
        assertEquals(p.id, manager(store).state().selectedId)
        assertTrue(m.select(BuiltInProfiles.PERFORMANCE_ID) is OpResult.Ok)
        assertEquals(BuiltInProfiles.PERFORMANCE_ID, manager(store).state().selectedId)
    }

    @Test fun createRejectsInvalidSettingsAndNames() {
        val m = manager()
        assertEquals(ProfileError.INVALID, err(m.createCustom("ok", SAMPLE_SETTINGS.copy(renderDistanceChunks = 1))))
        assertEquals(ProfileError.INVALID, err(m.createCustom("   ", SAMPLE_SETTINGS)))
        assertTrue(m.state().custom.isEmpty())
    }

    @Test fun invalidCreateCarriesIssueList() {
        val r = manager().createCustom("ok", SAMPLE_SETTINGS.copy(maxTextureResolution = 48)) as OpResult.Fail
        assertTrue(r.issues.any { it.code == IssueCode.TEXTURE_RESOLUTION_INVALID })
    }

    @Test fun nameMustBeUniqueCaseInsensitivelyIncludingBuiltIns() {
        val m = manager()
        ok(m.createCustom("Rapi", SAMPLE_SETTINGS))
        assertEquals(ProfileError.NAME_DUPLICATE, err(m.createCustom("rapi", SAMPLE_SETTINGS)))
        assertEquals(ProfileError.NAME_DUPLICATE, err(m.createCustom("BALANCED", SAMPLE_SETTINGS)))
        assertEquals(ProfileError.NAME_DUPLICATE, err(m.createCustom(" visual priority ", SAMPLE_SETTINGS)))
    }

    @Test fun customProfileCountIsLimited() {
        val m = manager()
        repeat(ProfileLimits.MAX_CUSTOM_PROFILES) { ok(m.createCustom("P$it", SAMPLE_SETTINGS)) }
        assertEquals(ProfileError.LIMIT_REACHED, err(m.createCustom("Lebih", SAMPLE_SETTINGS)))
        assertEquals(ProfileError.LIMIT_REACHED, err(m.duplicate(BuiltInProfiles.BALANCED_ID, c)))
    }

    // ----- select -----
    @Test fun selectingUnknownIdFails() {
        assertEquals(ProfileError.NOT_FOUND, err(manager().select("nope")))
    }

    // ----- update -----
    @Test fun updateChangesSettingsAndPersists() {
        val store = InMemoryProfileStore()
        val m = manager(store)
        val p = ok(m.createCustom("Edit", SAMPLE_SETTINGS))
        val changed = ok(m.update(p.copy(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 30))))
        assertEquals(30, changed.settings.renderDistanceChunks)
        assertEquals(30, manager(store).state().custom.single().settings.renderDistanceChunks)
    }

    @Test fun updateCannotTouchBuiltInOrUnknownProfiles() {
        val m = manager()
        val builtIn = BuiltInProfiles.create(ProfileKind.BALANCED, c)
        assertEquals(ProfileError.BUILTIN_READ_ONLY, err(m.update(builtIn)))
        assertEquals(ProfileError.NOT_FOUND, err(m.update(customProfile("c-404", "Hantu"))))
    }

    @Test fun updateCannotSmuggleBuiltInKindOrCollideNames() {
        val m = manager()
        val a = ok(m.createCustom("A", SAMPLE_SETTINGS))
        ok(m.createCustom("B", SAMPLE_SETTINGS))
        assertEquals(ProfileError.NAME_DUPLICATE, err(m.update(a.copy(name = "b"))))
        val renamedToItself = ok(m.update(a.copy(name = "a")))
        assertEquals("a", renamedToItself.name)
        val forced = ok(m.update(a.copy(kind = ProfileKind.BALANCED)))
        assertEquals(ProfileKind.CUSTOM, forced.kind)
    }

    @Test fun updateRejectsInvalidSettings() {
        val m = manager()
        val a = ok(m.createCustom("A", SAMPLE_SETTINGS))
        assertEquals(ProfileError.INVALID, err(m.update(a.copy(settings = SAMPLE_SETTINGS.copy(renderDistanceChunks = 200)))))
        assertEquals(12, m.state().custom.single().settings.renderDistanceChunks)
    }

    // ----- duplicate -----
    @Test fun duplicateCopiesSettingsWithUniqueName() {
        val m = manager()
        val first = ok(m.duplicate(BuiltInProfiles.BALANCED_ID, c))
        assertEquals("Salinan Balanced", first.name)
        assertEquals(BuiltInProfiles.create(ProfileKind.BALANCED, c).settings, first.settings)
        assertEquals(ProfileKind.CUSTOM, first.kind)
        val second = ok(m.duplicate(BuiltInProfiles.BALANCED_ID, c))
        assertEquals("Salinan Balanced (2)", second.name)
        assertNotEquals(first.id, second.id)
    }

    @Test fun duplicateOfUnknownFails() {
        assertEquals(ProfileError.NOT_FOUND, err(manager().duplicate("nope", c)))
    }

    // ----- reset / delete -----
    @Test fun resetCustomRestoresBalancedSettingsButKeepsIdentity() {
        val m = manager()
        val p = ok(m.createCustom("Rusak", SAMPLE_SETTINGS.copy(renderDistanceChunks = 60)))
        val reset = ok(m.resetCustom(p.id, c))
        assertEquals(BuiltInProfiles.create(ProfileKind.BALANCED, c).settings, reset.settings)
        assertEquals(p.id, reset.id)
        assertEquals("Rusak", reset.name)
        assertEquals(ProfileError.BUILTIN_READ_ONLY, err(m.resetCustom(BuiltInProfiles.BALANCED_ID, c)))
        assertEquals(ProfileError.NOT_FOUND, err(m.resetCustom("nope", c)))
    }

    @Test fun deletingSelectedProfileFallsBackToBalanced() {
        val store = InMemoryProfileStore()
        val m = manager(store)
        val p = ok(m.createCustom("Hapus", SAMPLE_SETTINGS))
        m.select(p.id)
        assertTrue(m.delete(p.id) is OpResult.Ok)
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
        assertTrue(manager(store).state().custom.isEmpty())
    }

    @Test fun deletingOtherProfileKeepsSelection() {
        val m = manager()
        val a = ok(m.createCustom("A", SAMPLE_SETTINGS))
        val b = ok(m.createCustom("B", SAMPLE_SETTINGS))
        m.select(a.id)
        m.delete(b.id)
        assertEquals(a.id, m.state().selectedId)
    }

    @Test fun builtInsAndUnknownProfilesCannotBeDeleted() {
        val m = manager()
        assertEquals(ProfileError.BUILTIN_READ_ONLY, err(m.delete(BuiltInProfiles.PERFORMANCE_ID)))
        assertEquals(ProfileError.NOT_FOUND, err(m.delete("nope")))
    }

    @Test fun resetAllClearsCustomProfilesAndSelectsBalanced() {
        val store = InMemoryProfileStore()
        val m = manager(store)
        val p = ok(m.createCustom("A", SAMPLE_SETTINGS))
        m.select(p.id)
        assertTrue(m.resetAll() is OpResult.Ok)
        assertTrue(m.state().custom.isEmpty())
        assertEquals(BuiltInProfiles.BALANCED_ID, manager(store).state().selectedId)
    }

    // ----- export / import -----
    @Test fun exportThenImportCreatesNewCustomProfileWithoutOverwriting() {
        val m = manager()
        val original = ok(m.createCustom("Asli", SAMPLE_SETTINGS, "d"))
        val text = (m.exportProfile(original.id, c) as OpResult.Ok).value
        val imported = ok(m.importProfile(text))
        assertNotEquals(original.id, imported.id)
        assertEquals("Asli (2)", imported.name)
        assertEquals(original.settings, imported.settings)
        assertEquals(ProfileKind.CUSTOM, imported.kind)
        assertEquals(2, m.state().custom.size)
        assertEquals(original, m.state().custom.first())
    }

    @Test fun importedBuiltInExportBecomesCustom() {
        val m = manager()
        val text = (m.exportProfile(BuiltInProfiles.PERFORMANCE_ID, c) as OpResult.Ok).value
        val imported = ok(m.importProfile(text))
        assertEquals(ProfileKind.CUSTOM, imported.kind)
        assertFalse(imported.id.startsWith(BuiltInProfiles.ID_PREFIX))
        assertEquals("Performance (2)", imported.name)
    }

    @Test fun importOfInvalidContentFailsWithoutChangingState() {
        val m = manager()
        val r = m.importProfile("bukan json") as OpResult.Fail
        assertEquals(ProfileError.IMPORT_INVALID, r.error)
        assertNotNull(r.detail)
        assertTrue(m.state().custom.isEmpty())
    }

    @Test fun importWithOutOfRangeSettingsIsRejected() {
        val doc = JSONObject(ProfileJson.exportProfile(customProfile()))
        doc.getJSONObject("profile").getJSONObject("settings").put("renderDistanceChunks", 5000)
        assertEquals(ProfileError.INVALID, err(manager().importProfile(doc.toString())))
    }

    @Test fun importRespectsProfileLimit() {
        val m = manager()
        repeat(ProfileLimits.MAX_CUSTOM_PROFILES) { ok(m.createCustom("P$it", SAMPLE_SETTINGS)) }
        assertEquals(ProfileError.LIMIT_REACHED, err(m.importProfile(ProfileJson.exportProfile(customProfile()))))
    }

    @Test fun exportOfUnknownProfileFails() {
        assertEquals(ProfileError.NOT_FOUND, err(manager().exportProfile("nope", c)))
    }

    // ----- failure + recovery -----
    @Test fun storageFailureLeavesInMemoryStateUnchanged() {
        val store = InMemoryProfileStore()
        val m = manager(store)
        store.failWrites = true
        assertEquals(ProfileError.STORAGE_FAILED, err(m.createCustom("Gagal", SAMPLE_SETTINGS)))
        assertTrue(m.state().custom.isEmpty())
        assertEquals(ProfileError.STORAGE_FAILED, err(m.select(BuiltInProfiles.PERFORMANCE_ID)))
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
        store.failWrites = false
        assertTrue(m.createCustom("Berhasil", SAMPLE_SETTINGS) is OpResult.Ok)
    }

    @Test fun corruptFileIsBackedUpAndDefaultsRestored() {
        val store = InMemoryProfileStore("{{{ rusak")
        val m = ProfileManager(store, counterIds())
        val report = m.load()
        assertTrue(report.recoveredFromCorruption)
        assertEquals("{{{ rusak", store.corruptBackup)
        assertTrue(m.state().custom.isEmpty())
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
    }

    @Test fun newerSchemaFileIsTreatedAsUnreadableAndBackedUp() {
        val newer = """{"schemaVersion":99,"selectedId":"builtin-balanced","profiles":[]}"""
        val store = InMemoryProfileStore(newer)
        val report = ProfileManager(store, counterIds()).load()
        assertTrue(report.recoveredFromCorruption)
        assertEquals(newer, store.corruptBackup)
    }

    @Test fun invalidProfilesInFileAreDroppedAndReported() {
        val bad = ProfileJson.profileToJson(customProfile("c-2", "Rusak", SAMPLE_SETTINGS.copy(renderDistanceChunks = 999)))
        val good = ProfileJson.profileToJson(customProfile("c-1", "Baik"))
        val text = JSONObject().put("schemaVersion", 1).put("selectedId", "c-2")
            .put("profiles", org.json.JSONArray().put(good).put(bad)).toString()
        val m = ProfileManager(InMemoryProfileStore(text), counterIds())
        val report = m.load()
        assertEquals(1, report.droppedProfiles)
        assertFalse(report.recoveredFromCorruption)
        assertEquals(listOf("c-1"), m.state().custom.map { it.id })
        // selectedId menunjuk profil yang dibuang -> kembali ke Balanced
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
    }

    @Test fun unknownSelectedIdFallsBackToBalanced() {
        val text = """{"schemaVersion":1,"selectedId":"hilang","profiles":[]}"""
        val m = ProfileManager(InMemoryProfileStore(text), counterIds())
        m.load()
        assertEquals(BuiltInProfiles.BALANCED_ID, m.state().selectedId)
    }

    @Test fun selectedFallsBackToBalancedIfStateReferencesMissingProfile() {
        val m = manager()
        assertNull(m.find("c-404", c))
        assertEquals(ProfileKind.BALANCED, m.selected(c).kind)
    }

    @Test fun builtInProfilesFollowDeviceContextWhileSelectionStaysStable() {
        val m = manager()
        m.select(BuiltInProfiles.BALANCED_ID)
        val onMid = m.selected(ctx(DeviceTier.MID)).settings.renderDistanceChunks
        val onHigh = m.selected(ctx(DeviceTier.HIGH)).settings.renderDistanceChunks
        assertTrue(onHigh > onMid)
    }
}
