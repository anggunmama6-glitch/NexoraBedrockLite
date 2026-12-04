package com.nexora.bedrocklite.advisor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalAndHistoryTest {
    @Test fun statusMapping() {
        assertEquals(ThermalLevel.UNKNOWN, ThermalAdvisor.level(null))
        assertEquals(ThermalLevel.UNKNOWN, ThermalAdvisor.level(-1))
        assertEquals(ThermalLevel.NORMAL, ThermalAdvisor.level(0))
        assertEquals(ThermalLevel.WARM, ThermalAdvisor.level(1))
        assertEquals(ThermalLevel.WARM, ThermalAdvisor.level(2))
        assertEquals(ThermalLevel.HOT, ThermalAdvisor.level(3))
        assertEquals(ThermalLevel.CRITICAL, ThermalAdvisor.level(4))
        assertEquals(ThermalLevel.CRITICAL, ThermalAdvisor.level(6))
    }

    @Test fun trackerRecordsOnlyChanges() {
        val t = ThermalTracker()
        assertNull(t.currentStatus)
        assertTrue(t.onStatus(0, 10))
        assertFalse(t.onStatus(0, 20))
        assertTrue(t.onStatus(2, 30))
        assertEquals(listOf(ThermalEvent(10, 0), ThermalEvent(30, 2)), t.events())
        assertEquals(2, t.currentStatus)
    }

    @Test fun trackerReturnsToEarlierStatusAsNewEvent() {
        val t = ThermalTracker()
        t.onStatus(0, 1); t.onStatus(3, 2); t.onStatus(0, 3)
        assertEquals(listOf(0, 3, 0), t.events().map { it.status })
    }

    @Test fun trackerHistoryIsBounded() {
        val t = ThermalTracker(capacity = 3)
        (0..5).forEach { t.onStatus(it, it.toLong()) }
        assertEquals(listOf(3, 4, 5), t.events().map { it.status })
    }

    @Test fun historyDropsOldestWhenFull() {
        val h = SampleHistory<Int>(3)
        (1..5).forEach { h.add(it) }
        assertEquals(listOf(3, 4, 5), h.snapshot())
    }

    @Test fun historySnapshotIsACopy() {
        val h = SampleHistory<Int>(3)
        h.add(1)
        val snap = h.snapshot()
        h.add(2)
        assertEquals(listOf(1), snap)
    }

    @Test fun historyClear() {
        val h = SampleHistory<Int>(2)
        h.add(1); h.clear()
        assertTrue(h.snapshot().isEmpty())
    }

    @Test fun historyRejectsNonPositiveCapacity() {
        assertTrue(runCatching { SampleHistory<Int>(0) }.isFailure)
    }
}
