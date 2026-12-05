package com.nexora.bedrocklite.settings

import com.nexora.bedrocklite.diagnostics.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapKeyValueStore : KeyValueStore {
    val strings = mutableMapOf<String, String>()
    val booleans = mutableMapOf<String, Boolean>()
    override fun getString(key: String): String? = strings[key]
    override fun getBoolean(key: String, default: Boolean): Boolean = booleans[key] ?: default
    override fun putAll(strings: Map<String, String?>, booleans: Map<String, Boolean>) {
        strings.forEach { (k, v) -> if (v == null) this.strings.remove(k) else this.strings[k] = v }
        this.booleans.putAll(booleans)
    }
}

class SettingsRepositoryTest {
    private val store = MapKeyValueStore()
    private val repo = SettingsRepository(store)

    @Test fun defaultsAreConservative() {
        val s = repo.load()
        assertFalse(s.thermalNotifications)
        assertTrue(s.thermalRecoveryNotifications)
        assertEquals(LogLevel.INFO, s.minLogLevel)
        assertNull(s.vibrantConfirmedVersion)
        assertNull(s.resourceTreeUri)
    }

    @Test fun updatePersistsAndReloads() {
        repo.update { it.copy(thermalNotifications = true, minLogLevel = LogLevel.WARN, vibrantConfirmedVersion = "1.21.80.3") }
        val s = SettingsRepository(store).load()
        assertTrue(s.thermalNotifications)
        assertEquals(LogLevel.WARN, s.minLogLevel)
        assertEquals("1.21.80.3", s.vibrantConfirmedVersion)
    }

    @Test fun clearingNullableValuesRemovesThem() {
        repo.update { it.copy(vibrantConfirmedVersion = "1.0", resourceTreeUri = "content://x/tree/y") }
        repo.update { it.copy(vibrantConfirmedVersion = null, resourceTreeUri = null) }
        assertNull(repo.load().vibrantConfirmedVersion)
        assertNull(repo.load().resourceTreeUri)
        assertFalse("vibrant_confirmed_version" in store.strings)
    }

    @Test fun invalidStoredValuesFallBackToDefaults() {
        store.strings["min_log_level"] = "BOGUS"
        store.strings["vibrant_confirmed_version"] = "bad value with spaces"
        store.strings["resource_tree_uri"] = "http://evil.invalid/x"
        val s = repo.load()
        assertEquals(LogLevel.INFO, s.minLogLevel)
        assertNull(s.vibrantConfirmedVersion)
        assertNull(s.resourceTreeUri)
    }

    @Test fun updateSanitizesBadInput() {
        val s = repo.update { it.copy(vibrantConfirmedVersion = "x".repeat(100), resourceTreeUri = "file:///sdcard") }
        assertNull(s.vibrantConfirmedVersion)
        assertNull(s.resourceTreeUri)
        assertNull(repo.load().vibrantConfirmedVersion)
    }

    @Test fun updateIsAppliedOnTopOfCurrentValues() {
        repo.update { it.copy(thermalNotifications = true) }
        repo.update { it.copy(thermalRecoveryNotifications = false) }
        val s = repo.load()
        assertTrue(s.thermalNotifications)
        assertFalse(s.thermalRecoveryNotifications)
    }
}
