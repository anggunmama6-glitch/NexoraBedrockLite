package com.nexora.bedrocklite.advisor

import android.content.Context
import android.os.Build
import android.os.PowerManager

enum class ThermalLevel { NORMAL, WARM, HOT, CRITICAL, UNKNOWN }

data class ThermalEvent(val timeMillis: Long, val status: Int)

object ThermalAdvisor {
    /** Memetakan PowerManager.THERMAL_STATUS_* (0 NONE, 1 LIGHT, 2 MODERATE, 3 SEVERE, 4+ CRITICAL/EMERGENCY/SHUTDOWN). */
    fun level(status: Int?): ThermalLevel = when {
        status == null || status < 0 -> ThermalLevel.UNKNOWN
        status == 0 -> ThermalLevel.NORMAL
        status <= 2 -> ThermalLevel.WARM
        status == 3 -> ThermalLevel.HOT
        else -> ThermalLevel.CRITICAL
    }
}

/** Mencatat perubahan status termal saja (status yang sama berturut-turut tidak menambah riwayat). */
class ThermalTracker(capacity: Int = 50) {
    private val history = SampleHistory<ThermalEvent>(capacity)
    @Volatile var currentStatus: Int? = null
        private set

    @Synchronized fun onStatus(status: Int, timeMillis: Long): Boolean {
        val changed = currentStatus != status
        currentStatus = status
        if (changed) history.add(ThermalEvent(timeMillis, status))
        return changed
    }

    fun events(): List<ThermalEvent> = history.snapshot()
}

/** Pendengar status termal resmi Android (API 29+). Hanya membaca; tidak mengubah frekuensi CPU/GPU. */
class ThermalMonitor(private val context: Context, private val onStatus: (status: Int, timeMillis: Long) -> Unit) {
    private var listener: PowerManager.OnThermalStatusChangedListener? = null

    /** False bila perangkat di bawah Android 10 sehingga API termal tidak ada. */
    fun start(): Boolean {
        if (Build.VERSION.SDK_INT < 29 || listener != null) return Build.VERSION.SDK_INT >= 29
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val l = PowerManager.OnThermalStatusChangedListener { status -> onStatus(status, System.currentTimeMillis()) }
        listener = l
        power.addThermalStatusListener(context.mainExecutor, l)
        onStatus(power.currentThermalStatus, System.currentTimeMillis())
        return true
    }

    fun stop() {
        if (Build.VERSION.SDK_INT < 29) return
        val l = listener ?: return
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).removeThermalStatusListener(l)
        listener = null
    }
}
