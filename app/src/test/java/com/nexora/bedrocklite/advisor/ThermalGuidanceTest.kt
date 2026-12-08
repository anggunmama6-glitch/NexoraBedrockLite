package com.nexora.bedrocklite.advisor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalGuidanceTest {
    private val min = 60_000L
    private fun g(status: Int?, sdk: Int = 34, history: List<ThermalEvent> = emptyList(), now: Long = 100 * min) =
        ThermalGuidanceEngine.assess(status, sdk, history, now)

    @Test fun apiBelow29IsUnavailableNotNormal() {
        val r = g(0, sdk = 28)
        assertEquals(ThermalCondition.UNAVAILABLE, r.condition)
        assertEquals(ThermalUnavailableReason.API_TOO_OLD, r.unavailableReason)
        assertNull(r.rawStatus)
    }
    @Test fun api29IsSupported() = assertEquals(ThermalCondition.NORMAL, g(0, sdk = 29).condition)
    @Test fun noReadingIsUnavailable() {
        assertEquals(ThermalUnavailableReason.NO_READING, g(null).unavailableReason)
        assertEquals(ThermalCondition.UNAVAILABLE, g(-1).condition)
    }
    @Test fun statusMapping() {
        assertEquals(ThermalCondition.NORMAL, g(0).condition)
        assertEquals(ThermalCondition.NORMAL, g(1).condition)
        assertEquals(ThermalCondition.MODERATE, g(2).condition)
        assertEquals(ThermalCondition.SERIOUS, g(3).condition)
        assertEquals(ThermalCondition.CRITICAL, g(4).condition)
        assertEquals(ThermalCondition.CRITICAL, g(5).condition)
        assertEquals(ThermalCondition.CRITICAL, g(6).condition)
        assertEquals(ThermalCondition.CRITICAL, g(42).condition)
    }
    @Test fun actionsAtFreshTransition() {
        assertEquals(ThermalAction.NONE, g(0).action)
        assertEquals(ThermalAction.MONITOR, g(1).action)
        assertEquals(ThermalAction.MONITOR, g(2).action)
        assertEquals(ThermalAction.REDUCE_GRAPHICS_LOAD, g(3).action)
        assertEquals(ThermalAction.STOP_AND_COOL_DOWN, g(4).action)
    }
    @Test fun sustainedModerateEscalatesToReduceLoad() {
        val h = listOf(ThermalEvent(0, 0), ThermalEvent(80 * min, 2))
        val r = g(2, history = h, now = 100 * min)       // 20 menit
        assertTrue(r.sustainedElevated); assertEquals(ThermalAction.REDUCE_GRAPHICS_LOAD, r.action)
    }
    @Test fun sustainedSeriousEscalatesToBreak() {
        val h = listOf(ThermalEvent(0, 0), ThermalEvent(50 * min, 2), ThermalEvent(60 * min, 3))
        val r = g(3, history = h, now = 100 * min)
        assertTrue(r.sustainedElevated); assertEquals(ThermalAction.TAKE_A_BREAK, r.action)
        assertEquals(50 * min, r.elevatedForMillis)
    }
    @Test fun sustainedBoundaryExactlyTenMinutes() {
        val h = listOf(ThermalEvent(90 * min, 2))
        assertTrue(g(2, history = h, now = 100 * min).sustainedElevated)
        assertFalse(g(2, history = h, now = 100 * min - 1).sustainedElevated)
    }
    @Test fun streakResetsWhenStatusDropsBelowModerate() {
        val h = listOf(ThermalEvent(10 * min, 3), ThermalEvent(30 * min, 0), ThermalEvent(95 * min, 3))
        val r = g(3, history = h, now = 100 * min)
        assertFalse(r.sustainedElevated); assertEquals(5 * min, r.elevatedForMillis)
    }
    @Test fun lightStatusDoesNotCountAsElevated() {
        val h = listOf(ThermalEvent(0, 2), ThermalEvent(50 * min, 1))
        val r = g(1, history = h)
        assertNull(r.elevatedForMillis); assertFalse(r.sustainedElevated)
    }
    @Test fun criticalAlwaysStopsRegardlessOfDuration() = assertEquals(ThermalAction.STOP_AND_COOL_DOWN, g(5, history = listOf(ThermalEvent(99 * min, 5))).action)
    @Test fun unorderedHistoryIsHandled() {
        val h = listOf(ThermalEvent(60 * min, 3), ThermalEvent(0, 0), ThermalEvent(50 * min, 2))
        assertEquals(50 * min, g(3, history = h).elevatedForMillis)
    }
    @Test fun futureEventTimestampDoesNotGoNegative() {
        val r = g(2, history = listOf(ThermalEvent(200 * min, 2)))
        assertEquals(0L, r.elevatedForMillis)
    }
    @Test fun neverClaimsTemperature() {
        for (s in listOf(null, 0, 2, 3, 5)) assertFalse(g(s).isTemperatureMeasurement)
    }
    @Test fun statusNames() {
        assertEquals("SEVERE", ThermalGuidanceEngine.statusName(3))
        assertEquals("UNKNOWN(9)", ThermalGuidanceEngine.statusName(9))
    }
}
