package com.nexora.bedrocklite.advisor

import com.nexora.bedrocklite.device.DeviceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryAdvisorTest {
    private fun assess(total: Long?, avail: Long?, low: Boolean? = false, tier: DeviceTier = DeviceTier.MID) =
        MemoryAdvisor.assess(total, avail, low, tier)

    @Test fun percentCalculation() {
        assertEquals(25, MemoryAdvisor.availablePercent(2000, 500))
        assertEquals(100, MemoryAdvisor.availablePercent(2000, 5000)) // dibatasi total
        assertEquals(0, MemoryAdvisor.availablePercent(2000, 0))
        assertEquals(49, MemoryAdvisor.availablePercent(1000, 499)) // pembulatan ke bawah
    }

    @Test fun invalidInputsGiveNullPercent() {
        assertNull(MemoryAdvisor.availablePercent(0, 100))
        assertNull(MemoryAdvisor.availablePercent(-1, 100))
        assertNull(MemoryAdvisor.availablePercent(1000, -1))
    }

    @Test fun pressureThresholds() {
        assertEquals(MemoryPressure.CRITICAL, assess(1000, 99).pressure)
        assertEquals(MemoryPressure.HIGH, assess(1000, 100).pressure)
        assertEquals(MemoryPressure.HIGH, assess(1000, 199).pressure)
        assertEquals(MemoryPressure.MODERATE, assess(1000, 200).pressure)
        assertEquals(MemoryPressure.MODERATE, assess(1000, 349).pressure)
        assertEquals(MemoryPressure.LOW, assess(1000, 350).pressure)
    }

    @Test fun systemLowMemoryFlagForcesCritical() {
        assertEquals(MemoryPressure.CRITICAL, assess(1000, 900, low = true).pressure)
    }

    @Test fun missingDataIsUnknownNotFabricated() {
        val a = assess(null, null, null)
        assertEquals(MemoryPressure.UNKNOWN, a.pressure)
        assertNull(a.availablePercent)
        assertTrue(a.tips.isEmpty())
        assertEquals(MemoryPressure.UNKNOWN, assess(1000, null, null).pressure)
    }

    @Test fun lowFlagStillCriticalEvenWhenNumbersMissing() {
        assertEquals(MemoryPressure.CRITICAL, assess(null, null, true).pressure)
    }

    @Test fun tipsEscalateWithPressure() {
        assertTrue(assess(1000, 800).tips.isEmpty())
        assertTrue(assess(1000, 300, tier = DeviceTier.HIGH).tips.isEmpty())
        val high = assess(1000, 150).tips
        assertTrue(MemoryTip.CLOSE_BACKGROUND_APPS_MANUALLY in high)
        assertTrue(MemoryTip.LOWER_RENDER_DISTANCE in high)
        assertFalse(MemoryTip.USE_SMALLER_TEXTURE_PACK in high)
        assertTrue(MemoryTip.USE_SMALLER_TEXTURE_PACK in assess(1000, 50).tips)
    }

    @Test fun smallRamAdviceOnlyForLowTiersUnderPressure() {
        assertTrue(MemoryTip.SMALL_RAM_DEVICE in assess(1000, 300, tier = DeviceTier.ENTRY).tips)
        assertTrue(MemoryTip.SMALL_RAM_DEVICE in assess(1000, 300, tier = DeviceTier.LOW).tips)
        assertFalse(MemoryTip.SMALL_RAM_DEVICE in assess(1000, 300, tier = DeviceTier.MID).tips)
        assertFalse(MemoryTip.SMALL_RAM_DEVICE in assess(1000, 800, tier = DeviceTier.ENTRY).tips)
    }

    @Test fun tipsHaveNoDuplicates() {
        val tips = assess(1000, 10, tier = DeviceTier.ENTRY).tips
        assertEquals(tips.distinct(), tips)
    }
}
