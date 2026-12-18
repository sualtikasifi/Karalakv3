package com.sualtikasifi.cizimhafiza.presentation.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Play pages as they read what the jobs leave (functions/src/playReviews.ts, playVitals.ts, playGrowth.ts): numbers
 * arrive as Long or Double, a missing field as nothing, and the review editor starts from the right text.
 */
class PlayPanelsTest {
    private val review = mapOf(
        "author" to "Ana", "stars" to 2L, "text" to "Sürekli donuyor", "original" to "Trava toda hora", "lang" to "pt",
        "modified" to 1_700_000_000_000L, "appVersion" to "1.2.0 (120)", "device" to "a52q", "android" to 34L,
        "status" to "pending", "flags" to listOf("çökme/donma", 7), "draft" to "Obrigado pela avaliação…", "reason" to "çökme/donma"
    )

    @Test
    fun `a review document becomes a row, odd values and all`() {
        val r = PlayReviewsModel.row("gp:1", review)
        assertEquals(2, r.stars)
        assertEquals("pt", r.lang)
        assertEquals(listOf("çökme/donma"), r.flags)
        assertEquals(34, r.android)
        assertFalse(r.auto)
        val bare = PlayReviewsModel.row("gp:2", mapOf("stars" to 9L))
        assertEquals(5, bare.stars)
        assertEquals("pending", bare.status)
        assertEquals("tr", bare.lang)
    }

    @Test
    fun `the editor starts from the reply on Play, the approved text, or the draft`() {
        val r = PlayReviewsModel.row("gp:1", review)
        assertEquals("Obrigado pela avaliação…", PlayReviewsModel.startText(r))
        assertEquals("Desculpe!", PlayReviewsModel.startText(r.copy(status = "failed", replyText = "Desculpe!")))
        assertEquals("No Play", PlayReviewsModel.startText(r.copy(status = "replied", reply = "No Play", replyText = "old")))
        assertEquals("Otomatik yanıtlandı", PlayReviewsModel.statusLabel(r.copy(status = "replied", auto = true)))
        assertEquals("★★☆☆☆", PlayReviewsModel.stars(2))
    }

    @Test
    fun `the AI is told the language and where the feedback screen is in it`() {
        val prompt = PlayReviewsModel.aiPrompt(PlayReviewsModel.row("gp:1", review))
        assertTrue(prompt.contains("Portekizce"))
        assertTrue(prompt.contains("Relatar um Problema, nos Ajustes"))
        assertTrue(prompt.contains("Trava toda hora"))
        assertTrue(prompt.contains("Sürekli donuyor"))
        // another language: the reply is English
        val german = PlayReviewsModel.aiPrompt(PlayReviewsModel.row("gp:3", review + mapOf("lang" to "de")))
        assertTrue(german.contains("İngilizce"))
        assertTrue(german.contains("Report a Bug in Settings"))
    }

    @Test
    fun `the reviews summary, with and without a setup problem`() {
        val s = PlayReviewsModel.summary(
            mapOf(
                "lastRunAt" to 5L, "account" to "sa@x.iam.gserviceaccount.com", "pending" to 3L, "failed" to 1L,
                "week" to mapOf("count" to 12L, "avg" to 4.3, "stars" to listOf(1L, 0L, 1L, 3L, 7L)),
                "setup" to mapOf("needed" to true, "replyOnly" to true, "error" to "403")
            )
        )
        assertEquals(3, s.pending)
        assertEquals(4.3, s.weekAvg, 0.0001)
        assertEquals(listOf(1, 0, 1, 3, 7), s.weekStars)
        assertTrue(s.setupNeeded)
        assertTrue(s.replyOnly)
        assertFalse(PlayReviewsModel.summary(mapOf("setup" to null)).setupNeeded)
        assertEquals(ReviewsSummary(), PlayReviewsModel.summary(null))
    }

    @Test
    fun `vitals give the rates, the chart in percent and the issues`() {
        val s = VitalsModel.summary(
            mapOf(
                "lastRunAt" to 9L,
                "crash" to mapOf("latest" to 0.0123, "days" to listOf(
                    mapOf("d" to "2026-12-15", "rate" to 0.02, "perceived" to 0.012, "users" to 900L),
                    mapOf("d" to "2026-12-16", "perceived" to null)
                )),
                "anr" to mapOf("latest" to 0.001, "days" to emptyList<Any>()),
                "issues" to listOf(mapOf("id" to "abc", "type" to "ANR", "cause" to "Input dispatching timed out", "reports" to 12L, "users" to 4L, "filed" to 101L)),
                "window" to "24h",
                "errors" to listOf("hata listesi: 500")
            )
        )
        assertEquals(0.0123, s.crash!!, 1e-9)
        assertEquals("%1,23", VitalsModel.pct(s.crash))
        assertEquals("—", VitalsModel.pct(null))
        assertEquals(1, VitalsModel.chart(s.crashDays).size)
        assertEquals(1.2, VitalsModel.chart(s.crashDays)[0].value, 1e-9)
        assertEquals("12.15", VitalsModel.chart(s.crashDays)[0].label)
        assertEquals(101L, s.issues[0].filed)
        assertEquals("24h", s.window)
        assertEquals(listOf("hata listesi: 500"), s.errors)
        assertNull(VitalsModel.summary(mapOf("crash" to null)).crash)
    }

    @Test
    fun `growth reads both halves and what the developer pastes`() {
        val s = GrowthModel.summary(
            mapOf(
                "lastRunAt" to 1L,
                "play" to mapOf(
                    "days" to listOf(mapOf("d" to "2026-12-15", "installs" to 45L, "uninstalls" to 6L, "active" to 0L)),
                    "campaigns" to listOf(mapOf("campaign" to "hafiza_testi", "source" to "tiktok", "acquisitions" to 9L, "visitors" to 30L)),
                    "setup" to null
                ),
                "ga4" to mapOf("setup" to mapOf("needed" to true, "error" to "403 PERMISSION_DENIED"))
            )
        )
        assertTrue(s.play.on)
        assertFalse(s.play.setupNeeded)
        assertEquals(45L, s.installs[0].installs)
        assertEquals("hafiza_testi", s.campaigns[0].campaign)
        assertTrue(s.ga4.setupNeeded)
        assertFalse(GrowthModel.summary(mapOf("play" to null)).play.on)
        assertEquals("%30", GrowthModel.conversion(9, 30))
        assertEquals("—", GrowthModel.conversion(9, 0))
        assertEquals("pubsite_prod_rev_0123456789", GrowthModel.bucketOf("gs://pubsite_prod_rev_0123456789/stats/installs/"))
        assertEquals("pubsite_prod_rev_0123456789", GrowthModel.bucketOf(" pubsite_prod_rev_0123456789 "))
        assertEquals("", GrowthModel.bucketOf("gs://my-bucket/stats"))
        assertEquals("123456789", GrowthModel.propertyOf("properties/123456789"))
        assertEquals("", GrowthModel.propertyOf("G-ABC123"))
    }

    @Test
    fun `the AI's answer is kept as plain text`() {
        assertEquals("Obrigado!", PanelAi.plain("\"Obrigado!\""))
        assertEquals("Thanks a lot.", PanelAi.plain("Yanıt: Thanks a lot."))
        assertEquals("Gracias", PanelAi.plain("```\nGracias\n```"))
    }
}
