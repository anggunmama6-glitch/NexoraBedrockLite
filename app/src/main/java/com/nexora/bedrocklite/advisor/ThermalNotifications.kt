package com.nexora.bedrocklite.advisor

/** TEST hanya dipakai tombol "kirim notifikasi uji"; kebijakan tidak pernah menghasilkannya. */
enum class ThermalNotice { HOT, CRITICAL, RECOVERED, TEST }

/**
 * Kebijakan notifikasi (logika murni): satu notifikasi per tingkat dalam [minIntervalMillis], eskalasi HOT->CRITICAL
 * boleh langsung, notifikasi pemulihan hanya setelah ada peringatan sebelumnya dan bila diizinkan.
 */
class ThermalNotificationPolicy(private val minIntervalMillis: Long = 10 * 60 * 1000L) {
    private val last = mutableMapOf<ThermalNotice, Long>()
    private var elevatedNotified = false

    @Synchronized
    fun decide(level: ThermalLevel, nowMillis: Long, enabled: Boolean, recoveryEnabled: Boolean): ThermalNotice? {
        if (!enabled) { elevatedNotified = false; return null }
        return when (level) {
            ThermalLevel.HOT -> throttled(ThermalNotice.HOT, nowMillis)
            ThermalLevel.CRITICAL -> throttled(ThermalNotice.CRITICAL, nowMillis)
            ThermalLevel.NORMAL -> if (elevatedNotified) {
                elevatedNotified = false
                if (recoveryEnabled) ThermalNotice.RECOVERED else null
            } else null
            ThermalLevel.WARM, ThermalLevel.UNKNOWN -> null
        }
    }

    private fun throttled(n: ThermalNotice, now: Long): ThermalNotice? {
        val prev = last[n]
        if (prev != null && now - prev < minIntervalMillis) return null
        last[n] = now
        elevatedNotified = true
        return n
    }
}
