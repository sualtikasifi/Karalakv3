package com.sualtikasifi.cizimhafiza.presentation.reports

import com.sualtikasifi.cizimhafiza.domain.model.BugReport
import com.sualtikasifi.cizimhafiza.domain.model.BugReportCategory
import com.sualtikasifi.cizimhafiza.domain.model.BugReportEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/** The inbox sorted on the phone (FeedbackTriage) and "4 dile çevir" (PanelTranslate), without a network or a device. */
class FeedbackTriageTest {
    private val now = 1_766_000_000_000L
    private val hour = 3_600_000L

    private fun entry(
        id: String, text: String, uid: String = "u$id", hoursAgo: Long = 1, suggestion: Boolean = false,
        seen: Boolean = false, version: String? = "2.4.0", device: String? = "SM-A525F"
    ) = BugReportEntry(
        report = BugReport(
            id = id, category = if (suggestion) BugReportCategory.SUGGESTION else BugReportCategory.COMPLAINT,
            description = text, submittedAtMillis = now - hoursAgo * hour, seenAtMillis = if (seen) now else null
        ),
        uid = uid, appVersionName = version, deviceModel = device
    )

    private fun topics(text: String) = FeedbackTriage.topicsOf(text)
    private fun kind(text: String, suggestion: Boolean = false) =
        FeedbackTriage.kindOf(text, if (suggestion) BugReportCategory.SUGGESTION else BugReportCategory.COMPLAINT)

    @Test
    fun `folding reads Turkish letters, capitals and accents alike`() {
        assertEquals("cokuyor", FeedbackTriage.fold("ÇÖKÜYOR"))
        assertEquals("ilginc i", FeedbackTriage.fold("İlginç  I"))
        assertEquals("nao funciona dificil", FeedbackTriage.fold("Não funciona difícil"))
        assertEquals("doesnt work", FeedbackTriage.fold("doesn’t work"))
    }

    @Test
    fun `subjects are found in all four languages`() {
        assertTrue(FeedbackTopic.Crash in topics("Oyun sürekli çöküyor"))
        assertTrue(FeedbackTopic.Crash in topics("oyun cok kasiyor"))
        assertTrue(FeedbackTopic.Crash in topics("The game keeps closing"))
        assertTrue(FeedbackTopic.Crash in topics("O jogo trava toda hora"))
        assertTrue(FeedbackTopic.Crash in topics("El juego se cierra solo"))
        assertTrue(FeedbackTopic.Ads in topics("Çok fazla reklam var"))
        assertTrue(FeedbackTopic.Ads in topics("too many ads"))
        assertTrue(FeedbackTopic.Ads in topics("muitos anúncios"))
        assertTrue(FeedbackTopic.Chest in topics("Kasa açılmıyor"))
        assertTrue(FeedbackTopic.Duel in topics("Düello daveti gelmedi"))
        assertTrue(FeedbackTopic.Words in topics("Kelimeler çok tekrar ediyor"))
        assertTrue(FeedbackTopic.Login in topics("Google ile giriş yapamıyorum"))
        assertTrue(FeedbackTopic.Online in topics("Odaya giremiyorum, bağlantı kopuyor"))
        assertTrue(FeedbackTopic.League in topics("Lig sıralaması yanlış"))
        assertTrue(FeedbackTopic.Money in topics("Altınlarım gitti"))
        assertEquals(listOf(FeedbackTopic.Other), topics("Merhaba, güzel olmuş"))
    }

    @Test
    fun `look-alike words do not make a subject`() {
        // "kasa" is the chest, "kasıyor" is lag; "çok" is "very", not "çök"; "altında" is "under"; "bugün" is "today"
        assertFalse(FeedbackTopic.Crash in topics("Kasa ödülü az"))
        assertFalse(FeedbackTopic.Chest in topics("Oyun kasıyor"))
        assertFalse(FeedbackTopic.Crash in topics("Çok güzel bir oyun"))
        assertFalse(FeedbackTopic.Money in topics("Ekranın altında bir çizgi var"))
        assertFalse(FeedbackTopic.League in topics("Ligar o som"))
    }

    @Test
    fun `the words decide the kind, the player's pick only when they do not`() {
        assertEquals(FeedbackKind.Bug, kind("Oyun açılmıyor"))
        assertEquals(FeedbackKind.Bug, kind("Ödül gelmedi"))
        assertEquals(FeedbackKind.Bug, kind("Düelloya giremiyorum"))
        assertEquals(FeedbackKind.Bug, kind("It doesn't work after the update"))
        assertEquals(FeedbackKind.Bug, kind("Não funciona"))
        // a "suggestion" that says the game crashes is a bug
        assertEquals(FeedbackKind.Bug, kind("Yeni mod ekleyin ama önce çökme sorununu çözün, sürekli çöküyor", suggestion = true))
        assertEquals(FeedbackKind.Suggestion, kind("Yeni kelimeler eklensin"))
        assertEquals(FeedbackKind.Suggestion, kind("Please add a dark mode"))
        assertEquals(FeedbackKind.Suggestion, kind("Seria legal ter mais palavras"))
        assertEquals(FeedbackKind.Suggestion, kind("Daha çok kalem rengi", suggestion = true))
        assertEquals(FeedbackKind.Complaint, kind("Reklamlar çok fazla"))
        // not "can't": "I don't understand", "I don't want", and praise that has the word "error" in it
        assertEquals(FeedbackKind.Complaint, kind("Bu kuralı anlamıyorum"))
        assertEquals(FeedbackKind.Complaint, kind("Bu kadar reklam istemiyorum"))
        assertEquals(FeedbackKind.Complaint, kind("Hatasız güzel oyun ama zor"))
        assertEquals(FeedbackKind.Complaint, kind("Bugün rakipler çok iyiydi, haksızlık"))
    }

    @Test
    fun `reports that say the same thing become one card, others stay apart`() {
        val clusters = FeedbackTriage.clusters(
            listOf(
                entry("1", "Düello açarken oyun kapanıyor", hoursAgo = 1),
                entry("2", "Oyun sürekli kapanıyor, düello açınca", hoursAgo = 3),
                entry("3", "Reklamlar çok fazla", hoursAgo = 2),
                entry("4", "çok fazla reklam var", hoursAgo = 5),
                entry("5", "Yeni kelimeler eklensin", hoursAgo = 4)
            )
        )
        assertEquals(3, clusters.size)
        val crash = clusters.first { "1" in it.ids }
        assertEquals(setOf("1", "2"), crash.ids)
        assertEquals("1", crash.lead.id)
        assertEquals(FeedbackKind.Bug, crash.kind)
        assertEquals(2, crash.players)
        assertEquals(setOf("3", "4"), clusters.first { "3" in it.ids }.ids)
        // newest first, each card placed by its newest report
        assertEquals(listOf("1", "3", "5"), clusters.map { it.lead.id })
    }

    @Test
    fun `one player sending the same thing again is one card, and counts once`() {
        val clusters = FeedbackTriage.clusters(
            listOf(
                entry("1", "Kasa açılmıyor", uid = "ali", hoursAgo = 1),
                entry("2", "Kasam hala açılmadı, yardım edin", uid = "ali", hoursAgo = 20),
                entry("3", "Kasa açılmıyor", uid = "veli", hoursAgo = 2),
                entry("4", "Kasa açılmıyor", uid = "ali", hoursAgo = 24 * 10)
            )
        )
        val chest = clusters.first { "1" in it.ids }
        assertTrue(chest.ids.containsAll(setOf("1", "2", "3", "4")))
        assertEquals(2, chest.players)
        assertTrue(chest.unseen)
    }

    @Test
    fun `the week ranks subjects by players and says when it was cut short`() {
        val entries = listOf(
            entry("1", "Oyun çöküyor", uid = "a"), entry("2", "Oyun çöküyor", uid = "b"), entry("3", "Sürekli donuyor", uid = "c"),
            entry("4", "Reklam çok", uid = "a"), entry("5", "Reklam çok", uid = "a"),
            entry("6", "Ses yok", uid = "d"),
            entry("7", "Merhaba", uid = "e"),
            entry("8", "Eski çökme", uid = "f", hoursAgo = 24 * 9)
        )
        val r = FeedbackTriage.triage(entries, now, limit = 150)
        val week = r.week
        assertEquals(7, week.reports)
        assertEquals(5, week.players)
        assertEquals(FeedbackTopic.Crash, week.top.first().topic)
        assertEquals(3, week.top.first().players)
        assertEquals(3, week.top.first().bugs)
        assertEquals(FeedbackTopic.Ads, week.top[1].topic)
        assertEquals(1, week.top[1].players)
        assertEquals(2, week.top[1].reports)
        assertEquals(1, week.unsorted)
        assertTrue(week.complete)
        // a full page that ends inside the week is not the whole week
        val cut = FeedbackTriage.triage(entries.take(7), now, limit = 7)
        assertFalse(cut.week.complete)
        assertTrue(FeedbackTriage.triage(entries, now, limit = 8).week.complete)
    }

    @Test
    fun `a filter keeps the cards of one kind, one subject, or the unread`() {
        val clusters = FeedbackTriage.clusters(
            listOf(entry("1", "Oyun çöküyor"), entry("2", "Reklam çok", seen = true), entry("3", "Yeni mod eklensin", suggestion = true))
        )
        assertEquals(3, clusters.count { FeedbackFilter().matches(it) })
        assertEquals(listOf("1"), clusters.filter { FeedbackFilter(kind = FeedbackKind.Bug).matches(it) }.map { it.lead.id })
        assertEquals(listOf("2"), clusters.filter { FeedbackFilter(topic = FeedbackTopic.Ads).matches(it) }.map { it.lead.id })
        assertEquals(listOf("1", "3"), clusters.filter { FeedbackFilter(unseenOnly = true).matches(it) }.map { it.lead.id }.sorted())
    }

    @Test
    fun `a report's words lose addresses, numbers and names before a public page`() {
        val r = FeedbackTriage.redact("Mailim ali.veli@gmail.com, tel 0532 123 45 67, bak https://x.co/a @ali_k. 1000 altın gitti, 12.12.2026")
        assertFalse(r.contains("gmail"))
        assertFalse(r.contains("0532"))
        assertFalse(r.contains("x.co"))
        assertFalse(r.contains("@ali"))
        assertTrue(r.contains("[e-posta]") && r.contains("[telefon]") && r.contains("[bağlantı]") && r.contains("[kullanıcı]"))
        assertTrue(r.contains("1000 altın gitti"))
        assertTrue(r.contains("12.12.2026"))
    }

    @Test
    fun `the GitHub link opens a filled-in issue with no player in it`() {
        val c = FeedbackTriage.clusters(
            listOf(
                entry("1", "Düello açarken oyun kapanıyor | yardım", uid = "secret-uid-1", hoursAgo = 1),
                entry("2", "Oyun sürekli kapanıyor, düello açınca. Mailim a@b.com", uid = "secret-uid-2", hoursAgo = 3, version = "2.3.9", device = "Redmi Note 8")
            )
        ).single()
        val url = FeedbackTriage.issueUrl(c)
        assertTrue(url.startsWith("https://github.com/sualtikasifi/Karalakv3/issues/new?title="))
        assertFalse(url.contains("+"))
        val title = URLDecoder.decode(url.substringAfter("title=").substringBefore("&"), "UTF-8")
        val body = URLDecoder.decode(url.substringAfter("&body="), "UTF-8")
        assertTrue(title.startsWith("Geri bildirim · Hata: Çökme ve donma · "))
        assertTrue(body.contains("| Kayıt | 2 (2 oyuncu) |"))
        assertTrue(body.contains("| Sürüm | 2.4.0, 2.3.9 |") || body.contains("| Sürüm | 2.3.9, 2.4.0 |"))
        assertTrue(body.contains("> Düello açarken oyun kapanıyor | yardım"))
        assertTrue(body.contains("[e-posta]"))
        assertFalse(body.contains("secret-uid"))
        assertFalse(body.contains("a@b.com"))
    }

    @Test
    fun `a long card is cut to fit the address bar, saying how many were left out`() {
        val long = "Oyun düelloda kapanıyor ve tekrar açılmıyor, " + "çok uzun bir açıklama ".repeat(40)
        val c = FeedbackTriage.clusters((1..12).map { entry("$it", long + it, uid = "p$it", hoursAgo = it.toLong()) }).single()
        assertEquals(12, c.size)
        val url = FeedbackTriage.issueUrl(c)
        assertTrue(url.length <= 7000)
        val body = URLDecoder.decode(url.substringAfter("&body="), "UTF-8")
        assertTrue(body.contains("benzer kayıt daha (panelde)"))
    }

    // ---------------------------------------------------------------- 4 dile çevir

    @Test
    fun `the translator is asked for the other three languages within the limits`() {
        val p = PanelTranslate.prompt("tr", PushText("Hafta sonu 2 kat XP!", "Düello'da cumartesi ve pazar 2 kat XP 🎉"), PanelTranslate.targets("tr"), 60, 200)
        assertEquals(listOf("en", "pt", "es"), PanelTranslate.targets("tr"))
        assertEquals(listOf("tr", "pt", "es"), PanelTranslate.targets("en"))
        assertTrue(p.contains("Source language: Turkish"))
        assertTrue(p.contains("Brazilian Portuguese (\"pt\")"))
        assertTrue(p.contains("at most 60 characters") && p.contains("at most 200 characters"))
        val s = PanelTranslate.system(listOf(listOf("Düello", "Duel", "Duelo", "Duelo")))
        assertTrue(s.contains("- Düello | Duel | Duelo | Duelo"))
    }

    @Test
    fun `the answer is read even in a code fence, and refused when a language is missing`() {
        val raw = "```json\n{\"en\": {\"title\": \"Double XP weekend!\", \"body\": \"2x XP in Duel\"}, " +
            "\"pt\": {\"title\": \"XP em dobro!\", \"body\": \"XP em dobro no Duelo\"}, \"es\": {\"title\": \"¡XP doble!\", \"body\": \"\"}}\n```"
        val t = PanelTranslate.parse(raw, listOf("en", "pt", "es"))
        assertNotNull(t)
        assertEquals(PushText("Double XP weekend!", "2x XP in Duel"), t!!["en"])
        assertEquals("", t["es"]!!.body)
        assertNull(PanelTranslate.parse(raw, listOf("en", "de")))
        assertNull(PanelTranslate.parse("Sorry, I cannot help", listOf("en")))
    }

    @Test
    fun `a text over its limit is named, and the push waits for it to be cut`() {
        val texts = mapOf("en" to PushText("x".repeat(64), "ok"), "pt" to PushText("ok", "y".repeat(201)))
        assertEquals(listOf("İngilizce başlık 64/60", "Portekizce metin 201/200"), PanelTranslate.tooLong(texts, 60, 200))
        val problem = PushForm.problem("Merhaba", "Yeni etkinlik", mapOf("en" to PushText("Hello", "z".repeat(230))))
        assertNotNull(problem)
        assertTrue(problem!!.contains("İngilizce metin 230/200"))
        assertNull(PushForm.problem("Merhaba", "Yeni etkinlik", mapOf("en" to PushText("Hello", "New event"))))
        assertEquals("54/60", PushForm.counter(54, 60))
        assertEquals("64/60 · sınırı aşıyor", PushForm.counter(64, 60))
        val done = PanelTranslate.doneMessage("tr", Translation(texts, 0.00042, PanelTranslate.tooLong(texts, 60, 200)))
        assertTrue(done.contains("sınırı aşıyor") && done.contains("$0.0004"))
    }
}
