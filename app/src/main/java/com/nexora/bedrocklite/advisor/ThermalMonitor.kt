package com.nexora.bedrocklite.advisor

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
