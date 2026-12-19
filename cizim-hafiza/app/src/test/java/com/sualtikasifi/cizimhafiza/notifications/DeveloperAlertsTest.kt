package com.sualtikasifi.cizimhafiza.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperAlertsTest {
    @Test
    fun `a phone is named by its maker and model, once`() {
        assertEquals("Google Pixel 8", DeveloperAlerts.deviceName("google", "Pixel 8"))
        assertEquals("Samsung SM-S918B", DeveloperAlerts.deviceName("samsung", "SM-S918B"))
        assertEquals("OnePlus CPH2449", DeveloperAlerts.deviceName("OnePlus", "OnePlus CPH2449"))
        assertEquals("Pixel 8", DeveloperAlerts.deviceName("", "Pixel 8"))
        assertEquals("Android", DeveloperAlerts.deviceName("", ""))
        assertEquals(60, DeveloperAlerts.deviceName("x", "y".repeat(100)).length)
    }

    @Test
    fun `the same problem replaces its notification, different ones stack`() {
        assertEquals(DeveloperAlerts.notificationId("queue"), DeveloperAlerts.notificationId("queue"))
        assertNotEquals(DeveloperAlerts.notificationId("queue"), DeveloperAlerts.notificationId("job-economy-watch"))
        for (key in listOf("", "queue", "digest-2026-12-18", "x".repeat(500))) {
            val id = DeveloperAlerts.notificationId(key)
            assertTrue(id in 7400 until 17400)
        }
    }
}
