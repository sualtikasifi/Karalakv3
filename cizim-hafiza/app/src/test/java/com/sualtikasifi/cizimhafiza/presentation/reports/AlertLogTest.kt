package com.sualtikasifi.cizimhafiza.presentation.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The alert log and the phone list as the panel reads them. functions/src/adminAlerts.ts and the worker's watchGithub write
 * them (numbers arrive as Long, a missing field as nothing at all), and the tab an alert names must be one of the panel's.
 */
class AlertLogTest {
    @Test
    fun `the log is read newest first and odd entries are skipped`() {
        val rows = AlertLog.parse(
            listOf(
                mapOf("at" to 100L, "key" to "queue", "title" to "Onay kuyruğu birikti", "body" to "60 tur", "tab" to "Queue", "digest" to false, "sent" to 2L),
                "not an entry",
                mapOf("at" to 300L, "key" to "digest-2026-12-18", "title" to "Sabah özeti", "body" to "…", "tab" to "Dashboard", "digest" to true, "sent" to 1L),
                mapOf("at" to 200L, "key" to "job-x", "title" to "Arka plan işi hata verdi", "error" to "FCM down")
            )
        )
        assertEquals(listOf("digest-2026-12-18", "job-x", "queue"), rows.map { it.key })
        assertTrue(rows[0].digest)
        assertEquals(0, rows[1].sent)
        assertEquals("", rows[1].tab)
        assertEquals(emptyList<AlertLogRow>(), AlertLog.parse(null))
        assertEquals(emptyList<AlertLogRow>(), AlertLog.parse("x"))
    }

    @Test
    fun `what became of an alert is said in a few words`() {
        val row = AlertLogRow(1L, "k", "t", "b", "Jobs", false, 2, "")
        assertEquals("2 telefona gitti", AlertLog.outcome(row))
        assertEquals("kayıtlı telefon yoktu", AlertLog.outcome(row.copy(sent = 0)))
        assertEquals("gönderilemedi: FCM down", AlertLog.outcome(row.copy(sent = 0, error = "FCM down")))
    }

    @Test
    fun `this phone comes first, then the most recently updated`() {
        val phones = AlertLog.phones(
            listOf(
                "a" to mapOf("name" to "Tablet", "alerts" to false, "digest" to true, "updatedAt" to 50L),
                "me" to mapOf("name" to "Pixel 8", "alerts" to true, "digest" to true, "updatedAt" to 10L),
                "b" to mapOf("alerts" to true, "updatedAt" to 90L)
            ),
            thisId = "me"
        )
        assertEquals(listOf("me", "b", "a"), phones.map { it.id })
        assertEquals("Telefon", phones[1].name)
        assertEquals("anlık uyarılar + sabah özeti", AlertLog.receives(phones[0]))
        assertEquals("yalnız anlık uyarılar", AlertLog.receives(phones[1]))
        assertEquals("yalnız sabah özeti", AlertLog.receives(phones[2]))
        assertEquals("ikisi de kapalı", AlertLog.receives(phones[2].copy(digest = false)))
    }

    @Test
    fun `every page the server's alerts open is a page of the panel`() {
        // the tabs functions/src/adminAlerts.ts and worker/duel-push/src/admin.js put on their alerts
        for (tab in listOf("Jobs", "Queue", "Reports", "EconWatch", "Dashboard", "Alerts")) {
            assertEquals(tab, AlertLog.tabOf(tab)?.name)
        }
        assertEquals(ReportsTab.EconWatch, AlertLog.tabOf("econwatch"))
        assertNull(AlertLog.tabOf(""))
        assertNull(AlertLog.tabOf("Nowhere"))
    }
}
