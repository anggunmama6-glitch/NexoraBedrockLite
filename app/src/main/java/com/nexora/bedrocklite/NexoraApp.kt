package com.nexora.bedrocklite

import android.app.Application
import android.content.Context
import com.nexora.bedrocklite.advisor.ThermalNotificationPolicy
import com.nexora.bedrocklite.advisor.ThermalNotifier
import com.nexora.bedrocklite.benchmark.BenchmarkRepository
import com.nexora.bedrocklite.device.DeviceAnalyzer
import com.nexora.bedrocklite.diagnostics.Diagnostics
import com.nexora.bedrocklite.diagnostics.FileLogSink
import com.nexora.bedrocklite.diagnostics.LogCategory
import com.nexora.bedrocklite.launch.MinecraftLaunchManager
import com.nexora.bedrocklite.profiles.FileProfileStore
import com.nexora.bedrocklite.profiles.ProfileManager
import com.nexora.bedrocklite.settings.SettingsRepository
import com.nexora.bedrocklite.settings.SharedPrefsKeyValueStore
import com.nexora.bedrocklite.storage.NexoraStorageManager
import java.io.File

/** Wadah dependensi sederhana. Semua dibuat malas (lazy) agar startup tetap ringan. */
class NexoraApp : Application() {
    val diagnostics by lazy { Diagnostics(FileLogSink(File(filesDir, "${NexoraStorageManager.LOGS_DIR}/diagnostics.log"))) }
    val settingsRepository by lazy {
        SettingsRepository(SharedPrefsKeyValueStore(getSharedPreferences("nexora_settings", Context.MODE_PRIVATE)))
    }
    val deviceAnalyzer by lazy { DeviceAnalyzer(this) }
    val launchManager by lazy { MinecraftLaunchManager(this) }
    val profileManager by lazy { ProfileManager(FileProfileStore(filesDir)) }
    val benchmarkRepository by lazy { BenchmarkRepository(FileProfileStore(filesDir, "benchmarks.json")) }
    val storageManager by lazy { NexoraStorageManager(filesDir, cacheDir) }
    val thermalNotifier by lazy { ThermalNotifier(this) }
    val thermalPolicy = ThermalNotificationPolicy()

    /** Mencatat exception yang tidak tertangani (hanya nama kelas) lalu meneruskannya ke handler bawaan; tidak menelan crash. */
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                diagnostics.error(LogCategory.ERROR, "Exception tidak tertangani di thread ${thread.name}", error)
            } catch (ignored: Throwable) {
                // Pencatatan tidak boleh mengubah perilaku crash.
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
