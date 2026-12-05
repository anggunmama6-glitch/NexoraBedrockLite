package com.nexora.bedrocklite.settings

import android.content.SharedPreferences
import com.nexora.bedrocklite.diagnostics.LogLevel

interface KeyValueStore {
    fun getString(key: String): String?
    fun getBoolean(key: String, default: Boolean): Boolean
    /** Menulis semua pasangan sekaligus; nilai null menghapus kunci. */
    fun putAll(strings: Map<String, String?>, booleans: Map<String, Boolean>)
}

class SharedPrefsKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)
    override fun putAll(strings: Map<String, String?>, booleans: Map<String, Boolean>) {
        prefs.edit().apply {
            strings.forEach { (k, v) -> if (v == null) remove(k) else putString(k, v) }
            booleans.forEach { (k, v) -> putBoolean(k, v) }
        }.apply()
    }
}

data class AppSettings(
    val thermalNotifications: Boolean = false,
    val thermalRecoveryNotifications: Boolean = true,
    val minLogLevel: LogLevel = LogLevel.INFO,
    /** Versi Minecraft yang dikonfirmasi pengguna mendukung Vibrant Visuals (bukan verifikasi Nexora). */
    val vibrantConfirmedVersion: String? = null,
    /** URI pohon dokumen (SAF) yang diizinkan pengguna untuk pemindaian resource pack. */
    val resourceTreeUri: String? = null,
)

class SettingsRepository(private val store: KeyValueStore) {
    fun load(): AppSettings = AppSettings(
        thermalNotifications = store.getBoolean(K_THERMAL, false),
        thermalRecoveryNotifications = store.getBoolean(K_RECOVERY, true),
        minLogLevel = store.getString(K_LOG_LEVEL)?.let { n -> LogLevel.entries.firstOrNull { it.name == n } } ?: LogLevel.INFO,
        vibrantConfirmedVersion = store.getString(K_VIBRANT_VERSION)?.let(::cleanVersion),
        resourceTreeUri = store.getString(K_TREE_URI)?.takeIf { it.startsWith("content://") && it.length <= MAX_URI },
    )

    /** Menerapkan [transform], membersihkan nilai tidak valid, menyimpan, lalu mengembalikan hasil akhir. */
    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(load()).let {
            it.copy(
                vibrantConfirmedVersion = it.vibrantConfirmedVersion?.let(::cleanVersion),
                resourceTreeUri = it.resourceTreeUri?.takeIf { u -> u.startsWith("content://") && u.length <= MAX_URI },
            )
        }
        store.putAll(
            strings = mapOf(
                K_LOG_LEVEL to next.minLogLevel.name,
                K_VIBRANT_VERSION to next.vibrantConfirmedVersion,
                K_TREE_URI to next.resourceTreeUri,
            ),
            booleans = mapOf(K_THERMAL to next.thermalNotifications, K_RECOVERY to next.thermalRecoveryNotifications),
        )
        return next
    }

    private fun cleanVersion(v: String): String? =
        v.trim().takeIf { it.isNotEmpty() && it.length <= 64 && it.all { c -> c.isLetterOrDigit() || c == '.' || c == '-' || c == '_' } }

    private companion object {
        const val K_THERMAL = "thermal_notifications"
        const val K_RECOVERY = "thermal_recovery_notifications"
        const val K_LOG_LEVEL = "min_log_level"
        const val K_VIBRANT_VERSION = "vibrant_confirmed_version"
        const val K_TREE_URI = "resource_tree_uri"
        const val MAX_URI = 2048
    }
}
