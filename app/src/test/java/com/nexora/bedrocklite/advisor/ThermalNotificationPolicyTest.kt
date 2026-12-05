package com.nexora.bedrocklite.advisor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThermalNotificationPolicyTest {
    private val interval = 600_000L
    private fun policy() = ThermalNotificationPolicy(interval)
    private fun ThermalNotificationPolicy.d(level: ThermalLevel, t: Long, enabled: Boolean = true, rec: Boolean = true) =
        decide(level, t, enabled, rec)

    @Test fun disabledNeverNotifies() {
        val p = policy()
        assertNull(p.d(ThermalLevel.CRITICAL, 0, enabled = false))
        assertNull(p.d(ThermalLevel.HOT, 1, enabled = false))
    }

    @Test fun hotNotifiesOnceThenThrottles() {
        val p = policy()
        assertEquals(ThermalNotice.HOT, p.d(ThermalLevel.HOT, 0))
        assertNull(p.d(ThermalLevel.HOT, 1_000))
        assertNull(p.d(ThermalLevel.HOT, interval - 1))
        assertEquals(ThermalNotice.HOT, p.d(ThermalLevel.HOT, interval))
    }

    @Test fun escalationToCriticalIsImmediate() {
        val p = policy()
        assertEquals(ThermalNotice.HOT, p.d(ThermalLevel.HOT, 0))
        assertEquals(ThermalNotice.CRITICAL, p.d(ThermalLevel.CRITICAL, 10))
        assertNull(p.d(ThermalLevel.CRITICAL, 20))
    }

    @Test fun recoveryOnlyAfterAWarningAndOnlyOnce() {
        val p = policy()
        assertNull(p.d(ThermalLevel.NORMAL, 0))
        p.d(ThermalLevel.HOT, 1)
        assertEquals(ThermalNotice.RECOVERED, p.d(ThermalLevel.NORMAL, 2))
        assertNull(p.d(ThermalLevel.NORMAL, 3))
    }

    @Test fun recoveryCanBeDisabledAndStillResetsState() {
        val p = policy()
        p.d(ThermalLevel.HOT, 1)
        assertNull(p.d(ThermalLevel.NORMAL, 2, rec = false))
        assertNull(p.d(ThermalLevel.NORMAL, 3))
    }

    @Test fun warmAndUnknownKeepStateWithoutNotifying() {
        val p = policy()
        p.d(ThermalLevel.HOT, 1)
        assertNull(p.d(ThermalLevel.WARM, 2))
        assertNull(p.d(ThermalLevel.UNKNOWN, 3))
        assertEquals(ThermalNotice.RECOVERED, p.d(ThermalLevel.NORMAL, 4))
    }

    @Test fun disablingClearsPendingRecovery() {
        val p = policy()
        p.d(ThermalLevel.HOT, 1)
        p.d(ThermalLevel.HOT, 2, enabled = false)
        assertNull(p.d(ThermalLevel.NORMAL, 3))
    }

    @Test fun flappingAroundHotIsThrottled() {
        val p = policy()
        assertEquals(ThermalNotice.HOT, p.d(ThermalLevel.HOT, 0))
        assertEquals(ThermalNotice.RECOVERED, p.d(ThermalLevel.NORMAL, 1_000))
        assertNull(p.d(ThermalLevel.HOT, 2_000))                                     // masih dalam interval
        assertEquals(ThermalNotice.HOT, p.d(ThermalLevel.HOT, interval + 1))
    }
}
