package com.nexora.bedrocklite.settings

import android.content.SharedPreferences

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
