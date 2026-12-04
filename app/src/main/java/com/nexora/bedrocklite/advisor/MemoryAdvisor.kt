package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.device.DeviceTier

enum class MemoryPressure { LOW, MODERATE, HIGH, CRITICAL, UNKNOWN }

enum class MemoryTip {
    /** Pengguna menutup aplikasi sendiri; Nexora tidak pernah menghentikan aplikasi lain. */
    CLOSE_BACKGROUND_APPS_MANUALLY,
    LOWER_RENDER_DISTANCE,
    USE_SMALLER_TEXTURE_PACK,
    SMALL_RAM_DEVICE,
}

/** [nexoraHeapMb] = heap proses Nexora sendiri, bukan memori Minecraft. */
data class MemorySample(
    val timeMillis: Long,
    val totalMb: Long,
    val availableMb: Long,
    val systemLowMemory: Boolean,
    val nexoraHeapMb: Long,
)

data class MemoryAssessment(
    val pressure: MemoryPressure,
    val availablePercent: Int?,
    val tips: List<MemoryTip>,
)

object MemoryAdvisor {
    fun availablePercent(totalMb: Long, availableMb: Long): Int? =
        if (totalMb <= 0 || availableMb < 0) null else ((availableMb.coerceAtMost(totalMb) * 100) / totalMb).toInt()

    fun assess(totalMb: Long?, availableMb: Long?, systemLowMemory: Boolean?, tier: DeviceTier): MemoryAssessment {
        val percent = if (totalMb != null && availableMb != null) availablePercent(totalMb, availableMb) else null
        val pressure = when {
            systemLowMemory == true -> MemoryPressure.CRITICAL
            percent == null -> MemoryPressure.UNKNOWN
            percent < 10 -> MemoryPressure.CRITICAL
            percent < 20 -> MemoryPressure.HIGH
            percent < 35 -> MemoryPressure.MODERATE
            else -> MemoryPressure.LOW
        }
        val tips = mutableListOf<MemoryTip>()
        if (pressure == MemoryPressure.HIGH || pressure == MemoryPressure.CRITICAL) {
            tips += MemoryTip.CLOSE_BACKGROUND_APPS_MANUALLY
            tips += MemoryTip.LOWER_RENDER_DISTANCE
        }
        if (pressure == MemoryPressure.CRITICAL) tips += MemoryTip.USE_SMALLER_TEXTURE_PACK
        val elevated = pressure == MemoryPressure.MODERATE || pressure == MemoryPressure.HIGH || pressure == MemoryPressure.CRITICAL
        if (elevated && tier <= DeviceTier.LOW) tips += MemoryTip.SMALL_RAM_DEVICE
        return MemoryAssessment(pressure, percent, tips)
    }
}
