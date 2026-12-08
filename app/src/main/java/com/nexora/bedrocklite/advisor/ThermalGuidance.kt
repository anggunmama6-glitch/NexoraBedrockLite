package com.nexora.bedrocklite.advisor

/**
 * Status termal Android BUKAN suhu dalam derajat Celsius dan bukan pengukuran presisi: itu tingkat pembatasan yang
 * dilaporkan sistem (PowerManager.THERMAL_STATUS_*, Android 10+). Nexora tidak pernah menampilkan suhu karangan.
 */
enum class ThermalCondition { UNAVAILABLE, NORMAL, MODERATE, SERIOUS, CRITICAL }

enum class ThermalAction { NONE, MONITOR, REDUCE_GRAPHICS_LOAD, TAKE_A_BREAK, STOP_AND_COOL_DOWN }

enum class ThermalUnavailableReason { API_TOO_OLD, NO_READING }

data class ThermalGuidance(
    val condition: ThermalCondition,
    /** Nilai mentah PowerManager.THERMAL_STATUS_*; null bila tidak tersedia. */
    val rawStatus: Int?,
    val action: ThermalAction,
    /** True bila status sedang/serius/kritis sudah bertahan lama (perkiraan dari riwayat perubahan, bukan pengukuran suhu). */
    val sustainedElevated: Boolean,
    val elevatedForMillis: Long?,
    val unavailableReason: ThermalUnavailableReason?,
) {
    /** Selalu benar: status ini bukan suhu. Disediakan agar UI wajib memuat penjelasannya. */
    val isTemperatureMeasurement: Boolean get() = false
}

object ThermalGuidanceEngine {
    const val MIN_API = 29

    /**
     * Lamanya status >= MODERATE yang dianggap "bertahan". Heuristik Nexora: pembatasan yang menetap berarti sesi bermain
     * sendiri menjaga perangkat tetap panas, sehingga jeda lebih berguna daripada hanya menunggu.
     */
    const val SUSTAINED_MILLIS = 10 * 60 * 1000L

    fun statusName(status: Int): String = when (status) {
        0 -> "NONE"; 1 -> "LIGHT"; 2 -> "MODERATE"; 3 -> "SEVERE"; 4 -> "CRITICAL"; 5 -> "EMERGENCY"; 6 -> "SHUTDOWN"
        else -> "UNKNOWN($status)"
    }

    fun assess(status: Int?, sdk: Int, history: List<ThermalEvent>, nowMillis: Long): ThermalGuidance {
        if (sdk < MIN_API) return unavailable(ThermalUnavailableReason.API_TOO_OLD)
        if (status == null || status < 0) return unavailable(ThermalUnavailableReason.NO_READING)

        val condition = when {
            status <= 1 -> ThermalCondition.NORMAL
            status == 2 -> ThermalCondition.MODERATE
            status == 3 -> ThermalCondition.SERIOUS
            else -> ThermalCondition.CRITICAL
        }
        val elevatedFor = if (status >= 2) elevatedDuration(history, nowMillis) else null
        val sustained = elevatedFor != null && elevatedFor >= SUSTAINED_MILLIS
        val action = when (condition) {
            ThermalCondition.NORMAL -> if (status == 1) ThermalAction.MONITOR else ThermalAction.NONE
            ThermalCondition.MODERATE -> if (sustained) ThermalAction.REDUCE_GRAPHICS_LOAD else ThermalAction.MONITOR
            ThermalCondition.SERIOUS -> if (sustained) ThermalAction.TAKE_A_BREAK else ThermalAction.REDUCE_GRAPHICS_LOAD
            ThermalCondition.CRITICAL -> ThermalAction.STOP_AND_COOL_DOWN
            ThermalCondition.UNAVAILABLE -> ThermalAction.NONE
        }
        return ThermalGuidance(condition, status, action, sustained, elevatedFor, null)
    }

    private fun unavailable(r: ThermalUnavailableReason) =
        ThermalGuidance(ThermalCondition.UNAVAILABLE, null, ThermalAction.NONE, false, null, r)

    /** Durasi (batas bawah) sejak awal rentetan status >= 2 yang berakhir di perubahan terbaru; riwayat harus urut waktu. */
    internal fun elevatedDuration(history: List<ThermalEvent>, nowMillis: Long): Long? {
        var start: Long? = null
        for (e in history.sortedBy { it.timeMillis }) {
            if (e.status >= 2) { if (start == null) start = e.timeMillis } else start = null
        }
        return start?.let { (nowMillis - it).coerceAtLeast(0L) }
    }
}
