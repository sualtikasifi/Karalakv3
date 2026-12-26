package com.sualtikasifi.cizimhafiza.presentation.reports.console

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.sualtikasifi.cizimhafiza.domain.repository.BugReportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** What the assistant is asked to produce. */
enum class AiTask(val title: String, val blurb: String) {
    Event("Etkinlik planı", "Özel bir gün için oyun içi etkinlik, ödüller, kelime paketi ve duyurular"),
    Social("Sosyal medya içeriği", "Paylaşıma hazır video senaryosu, gönderi metni, etiketler"),
    Funnel("Huni raporu", "Oyuncuların nerede bıraktığını verilerle çözümler; neden ve somut çözüm önerir"),
    Growth("Büyüme stratejisi", "Canlı verilere bakıp ücretsiz/az bütçeli büyüme hamleleri"),
    Improve("Geliştirme önerileri", "Geri bildirim ve istatistiklerden ürün iyileştirmeleri"),
    Store("Mağaza sayfası (ASO)", "Play Store başlık, kısa/uzun açıklama, anahtar kelimeler"),
    Ask("Serbest soru", "Oyun bilgisiyle donanmış danışmana istediğini sor")
}

enum class SocialPlatform(val label: String) { Reels("TikTok / Reels / Shorts"), Post("Instagram gönderi / carousel"), X("X (Twitter)"), Community("Ekşi / Reddit / forum") }

data class SavedAnswer(val title: String, val text: String, val at: Long, val model: String = "", val costUsd: Double? = null)

/** One line of the dashboard chat: [fromMe] is the developer, otherwise the assistant. */
data class ChatMsg(val fromMe: Boolean, val text: String, val at: Long)

data class AssistantState(
    val hasKey: Boolean = false,
    val keyPreview: String = "",
    val model: String = OpenRouterClient.DEFAULT_MODEL,
    val webSearch: Boolean = false,
    /** The key's spend as OpenRouter last reported it; null until read (or when it could not be). */
    val usage: KeyUsage? = null,
    val task: AiTask = AiTask.Event,
    val eventName: String = "",
    val eventDate: String = "",
    val platform: SocialPlatform = SocialPlatform.Reels,
    val topic: String = "",
    val question: String = "",
    val running: Boolean = false,
    val answer: AiAnswer? = null,
    val answerTitle: String = "",
    val error: String? = null,
    val history: List<SavedAnswer> = emptyList(),
    val showSettings: Boolean = false,
    /** The dashboard chat (the last [CHAT_KEEP] lines) and what the developer has taught the assistant. */
    val chat: List<ChatMsg> = emptyList(),
    val chatRunning: Boolean = false,
    val chatError: String? = null,
    val memory: List<MemoryNote> = emptyList()
)

/**
 * The panel's AI assistant. Every request carries a brief of the game, today's date with the
 * special days ahead, two weeks of live numbers and the latest player feedback, so the answers are
 * about Karalak as it is today rather than generic advice.
 */
@HiltViewModel
class AssistantViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore,
    private val bugReports: BugReportRepository
) : ViewModel() {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private var liveContext: String? = null

    init {
        // the panel talked to Gemini directly before OpenRouter; that key and its settings mean nothing now
        prefs.edit().remove("gemini_key").remove("model").remove("web_search").apply()
        val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs, KEY)
        _state.value = _state.value.copy(
            hasKey = key.isNotBlank(),
            keyPreview = preview(key),
            model = prefs.getString(MODEL, OpenRouterClient.DEFAULT_MODEL).orEmpty().trim()
                .let { if (it == OpenRouterClient.OLD_DEFAULT_MODEL) OpenRouterClient.DEFAULT_MODEL else it }
                .ifBlank { OpenRouterClient.DEFAULT_MODEL },
            webSearch = prefs.getBoolean(SEARCH, false),
            history = readHistory(),
            showSettings = key.isBlank(),
            chat = readChat(),
            memory = AiMemory.fromJson(prefs.getString(MEMORY, null)).also { AiMemory.set(it) }
        )
        refreshUsage()
        syncHistory()
        syncMemory()
    }

    private val memoryDocs get() = firestore.collection("adminAiMemory")

    /** Brings the taught notes together with the copy in Firestore (the phone's own copy shows while that is out of reach). */
    private fun syncMemory() {
        viewModelScope.launch {
            runCatching {
                val remote = memoryDocs.limit(AiMemory.MAX_NOTES.toLong() * 2).get().await().documents.mapNotNull { d ->
                    val t = d.getString("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    MemoryNote(t, d.getLong("at") ?: return@mapNotNull null)
                }
                val local = _state.value.memory
                val remoteIds = remote.map { it.id }.toSet()
                local.filter { it.id !in remoteIds }.takeIf { it.isNotEmpty() }?.let { up ->
                    val batch = firestore.batch()
                    up.forEach { batch.set(memoryDocs.document(it.id), mapOf("text" to it.text, "at" to it.at)) }
                    batch.commit().await()
                }
                val merged = AiMemory.tidy(local + remote)
                if (merged != local) setMemory(merged)
            }
        }
    }

    private fun setMemory(list: List<MemoryNote>) {
        prefs.edit().putString(MEMORY, AiMemory.toJson(list)).apply()
        AiMemory.set(list)
        _state.value = _state.value.copy(memory = list)
    }

    /** Teaches the assistant one more thing (from any chat line or typed by hand); every later answer follows it. */
    fun teach(text: String) {
        val t = text.trim().take(AiMemory.MAX_NOTE_CHARS)
        if (t.isEmpty()) return
        val note = MemoryNote(t, System.currentTimeMillis())
        val before = _state.value.memory
        if (before.any { it.text == t }) return
        val list = AiMemory.tidy(before + note)
        setMemory(list)
        viewModelScope.launch {
            runCatching {
                val batch = firestore.batch()
                batch.set(memoryDocs.document(note.id), mapOf("text" to note.text, "at" to note.at))
                before.filter { it !in list }.forEach { batch.delete(memoryDocs.document(it.id)) }
                batch.commit().await()
            }
        }
    }

    fun forget(note: MemoryNote) {
        setMemory(_state.value.memory.filterNot { it.id == note.id })
        viewModelScope.launch { runCatching { memoryDocs.document(note.id).delete().await() } }
    }

    private fun readChat(): List<ChatMsg> = runCatching {
        Json.parseToJsonElement(prefs.getString(CHAT, "[]").orEmpty()).jsonArray.mapNotNull { e ->
            val o = e.jsonObject
            ChatMsg(
                o["me"]?.jsonPrimitive?.contentOrNull == "1",
                o["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                o["at"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        }
    }.getOrDefault(emptyList())

    private fun writeChat(list: List<ChatMsg>) {
        val arr: JsonArray = buildJsonArray { list.forEach { m -> addJsonObject { put("me", if (m.fromMe) "1" else "0"); put("text", m.text); put("at", m.at) } } }
        prefs.edit().putString(CHAT, arr.toString()).apply()
    }

    fun clearChat() { writeChat(emptyList()); _state.value = _state.value.copy(chat = emptyList(), chatError = null) }

    /**
     * One turn of the dashboard chat. The model gets the brief of the game, the live numbers and feedback, the taught notes
     * (added by the client) and the last lines of the talk, and answers as a partner: it also asks, checks and teaches back.
     */
    fun sendChat(text: String) {
        val t = text.trim().take(4000)
        val st = _state.value
        if (t.isEmpty() || st.chatRunning) return
        val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs, KEY)
        if (key.isBlank()) { _state.value = st.copy(chatError = "Önce Asistan sekmesinde OpenRouter anahtarını gir."); return }
        val withMe = (st.chat + ChatMsg(true, t, System.currentTimeMillis())).takeLast(CHAT_KEEP)
        writeChat(withMe)
        _state.value = st.copy(chat = withMe, chatRunning = true, chatError = null)
        viewModelScope.launch {
            val ctx = liveContext ?: buildLiveContext().also { liveContext = it }
            val talk = withMe.takeLast(CHAT_SENT).joinToString("\n\n") { (if (it.fromMe) "Geliştirici: " else "Sen: ") + it.text.take(3000) }
            val prompt = ctx + "\n\n## Sohbet (son mesajlar)\n" + talk + "\n\n## Görev\nGeliştiricinin son mesajına cevap ver."
            OpenRouterClient(key).generate(CHAT_SYSTEM, prompt, _state.value.model, _state.value.webSearch, temperature = 0.8, maxTokens = 3000)
                .onSuccess { a ->
                    val list = (_state.value.chat + ChatMsg(false, a.text.trim(), System.currentTimeMillis())).takeLast(CHAT_KEEP)
                    writeChat(list)
                    _state.value = _state.value.copy(chat = list, chatRunning = false)
                }
                .onFailure { e -> _state.value = _state.value.copy(chatRunning = false, chatError = e.message ?: e::class.simpleName) }
            refreshUsage()
        }
    }

    private val historyDocs get() = firestore.collection("adminAssistantHistory")

    /**
     * Brings the saved answers together with the copy in Firestore: the ones only the phone has go up, the ones only Firestore
     * has (made on another phone) come down. Quiet when it cannot be done (no internet, not the reviewer): the phone's own
     * copy is what shows then, and the next visit tries again.
     */
    private fun syncHistory() {
        viewModelScope.launch {
            runCatching {
                val remote = historyDocs.orderBy("at", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(AssistantHistory.MAX.toLong())
                    .get().await().documents.mapNotNull { d -> d.data?.let(AssistantHistory::fromDoc) }
                val local = _state.value.history
                val up = AssistantHistory.onlyLocal(local, remote)
                if (up.isNotEmpty()) {
                    val batch = firestore.batch()
                    up.forEach { batch.set(historyDocs.document(AssistantHistory.docId(it)), AssistantHistory.toDoc(it)) }
                    batch.commit().await()
                }
                val merged = AssistantHistory.merge(local, remote)
                if (merged != local) {
                    writeHistory(merged)
                    _state.value = _state.value.copy(history = merged)
                }
            }
        }
    }

    /** Sends a new answer up and takes the ones that fell off the end of the list out of Firestore (best effort). */
    private fun pushHistory(added: SavedAnswer, before: List<SavedAnswer>) {
        viewModelScope.launch {
            runCatching {
                val batch = firestore.batch()
                batch.set(historyDocs.document(AssistantHistory.docId(added)), AssistantHistory.toDoc(added))
                AssistantHistory.dropped(before + added).forEach { batch.delete(historyDocs.document(AssistantHistory.docId(it))) }
                batch.commit().await()
            }
        }
    }

    /** Reads the key's spend for the day and the month (shown in the header and the settings card). */
    fun refreshUsage() {
        val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs, KEY)
        if (key.isBlank()) { _state.value = _state.value.copy(usage = null); return }
        viewModelScope.launch {
            OpenRouterClient(key).usage().onSuccess { u -> _state.value = _state.value.copy(usage = u) }
        }
    }

    private fun preview(key: String) = if (key.length > 8) key.take(4) + "…" + key.takeLast(4) else ""

    fun saveSettings(key: String, model: String, webSearch: Boolean) {
        val k = key.trim()
        if (k.isNotEmpty()) com.sualtikasifi.cizimhafiza.util.SecretStore.put(prefs, KEY, k)
        prefs.edit().apply {
            putString(MODEL, model.trim().ifBlank { OpenRouterClient.DEFAULT_MODEL })
            putBoolean(SEARCH, webSearch)
        }.apply()
        val stored = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs, KEY)
        _state.value = _state.value.copy(
            hasKey = stored.isNotBlank(), keyPreview = preview(stored),
            model = model.trim().ifBlank { OpenRouterClient.DEFAULT_MODEL }, webSearch = webSearch, showSettings = stored.isBlank()
        )
        refreshUsage()
    }

    fun forgetKey() {
        prefs.edit().remove(KEY).apply()
        _state.value = _state.value.copy(hasKey = false, keyPreview = "", usage = null, showSettings = true)
    }

    fun toggleSettings() { _state.value = _state.value.copy(showSettings = !_state.value.showSettings) }
    fun selectTask(t: AiTask) { _state.value = _state.value.copy(task = t, error = null) }
    fun setEvent(name: String, date: String) { _state.value = _state.value.copy(eventName = name, eventDate = date) }
    fun setPlatform(p: SocialPlatform) { _state.value = _state.value.copy(platform = p) }
    fun setTopic(t: String) { _state.value = _state.value.copy(topic = t) }
    fun setQuestion(q: String) { _state.value = _state.value.copy(question = q) }

    /** Opened from a special day on the dashboard: straight to an event plan for it. */
    fun planFor(day: SpecialDay) {
        _state.value = _state.value.copy(task = AiTask.Event, eventName = day.name, eventDate = day.date.toString(), answer = null, error = null)
        run()
    }

    fun run() {
        val st = _state.value
        val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs, KEY)
        if (key.isBlank()) { _state.value = st.copy(showSettings = true, error = "Önce OpenRouter anahtarını gir."); return }
        if (st.running) return
        _state.value = st.copy(running = true, error = null)
        viewModelScope.launch {
            val ctx = liveContext ?: buildLiveContext().also { liveContext = it }
            val (title, prompt) = promptFor(_state.value)
            val result = OpenRouterClient(key).generate(SYSTEM, ctx + "\n\n" + prompt, _state.value.model, _state.value.webSearch)
            result.onSuccess { a ->
                val entry = SavedAnswer(title, a.text, System.currentTimeMillis(), a.model, a.costUsd)
                val before = _state.value.history
                val saved = (listOf(entry) + before).take(AssistantHistory.MAX)
                writeHistory(saved)
                pushHistory(entry, before)
                _state.value = _state.value.copy(running = false, answer = a, answerTitle = title, history = saved)
            }.onFailure { e ->
                _state.value = _state.value.copy(running = false, error = e.message ?: e::class.simpleName)
            }
            refreshUsage()
        }
    }

    fun openSaved(s: SavedAnswer) {
        _state.value = _state.value.copy(answer = AiAnswer(s.text, model = SAVED, costUsd = s.costUsd), answerTitle = s.title)
    }
    fun closeAnswer() { _state.value = _state.value.copy(answer = null) }
    fun deleteSaved(s: SavedAnswer) {
        val list = _state.value.history.filterNot { it.at == s.at }
        writeHistory(list); _state.value = _state.value.copy(history = list)
        // and from Firestore, so it does not come back from there (best effort)
        viewModelScope.launch { runCatching { historyDocs.document(AssistantHistory.docId(s)).delete().await() } }
    }
    /** The funnel report, asked for from the Huni tab: fresh numbers, then straight to the answer. */
    fun runFunnelReport() {
        refreshContext()
        _state.value = _state.value.copy(task = AiTask.Funnel, answer = null, error = null)
        run()
    }

    /** Reads the live figures again on the next run, past the shared copy of the statistics. */
    fun refreshContext() { liveContext = null; forceSeries = true }
    private var forceSeries = false

    private suspend fun buildLiveContext(): String {
        val sb = StringBuilder()
        val today = LocalDate.now()
        sb.append("## Bugün\n").append(today).append(" (").append(today.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale("tr"))).append(")\n")
        sb.append("Yaklaşan özel günler: ")
        sb.append(SpecialDays.upcoming(today, 90).joinToString("; ") { "${it.name} ${it.date} (${it.daysLeft(today)} gün)" }).append("\n")
        runCatching { SharedDaySeries.get(firestore, 14, force = forceSeries.also { forceSeries = false }) }.getOrNull()?.let { s ->
            sb.append("\n## Son 14 günün canlı verisi (UTC gün)\n")
            sb.append("gün | aktif oyuncu | açılış | biten oyun | ödüllü reklam istek/izlenen\n")
            s.days.indices.forEach { i ->
                sb.append("${s.days[i]} | ${s.players[i]} | ${s.opens(i)} | ${s.games(i)} | ${s.adRequested(i)}/${s.adEarned(i)}\n")
            }
            s.currency()?.let { cur ->
                val rev = s.days.indices.sumOf { s.revenueMicros(it) } / 1_000_000.0
                sb.append("14 günlük reklam geliri: ").append(String.format(Locale.US, "%.2f", rev)).append(' ').append(cur).append('\n')
            }
        } ?: sb.append("\n(Canlı veri okunamadı.)\n")
        // The funnel of the last 30 days (counters start with the release that carries them), for every task.
        runCatching { SharedDaySeries.get(firestore, 30) }.getOrNull()?.let { sb.append('\n').append(it.funnelText()) }
        bugReports.allReports(25).getOrNull()?.takeIf { it.isNotEmpty() }?.let { list ->
            sb.append("\n## Oyunculardan son geri bildirimler\n")
            list.forEach { e -> sb.append("- [").append(e.report.category.name).append("] ").append(e.report.description.replace('\n', ' ').take(240)).append('\n') }
        }
        return sb.toString()
    }

    private fun promptFor(st: AssistantState): Pair<String, String> = when (st.task) {
        AiTask.Event -> {
            val name = st.eventName.ifBlank { SpecialDays.upcoming().firstOrNull()?.name ?: "Sıradaki özel gün" }
            val date = st.eventDate.ifBlank { SpecialDays.upcoming().firstOrNull()?.date?.toString().orEmpty() }
            "Etkinlik: $name" to """
                # Görev: "$name" ($date) için Karalak'ta oyun içi etkinlik planı
                Elimizdeki araçlar (kod yazmadan, geliştirici panelinden açılabilenler): XP etkinliği (x1.5 / x2, başlangıç-bitiş), kupon kodları (altın / XP / kasa; sosyal medyada dağıtılır), aylık lig ödülü seçimi (kalem/çerçeve), günlük meydan okuma, oyuncuya bildirim. Yeni kelime paketi, kalem, çerçeve ya da tema görseli eklemek kod/çizim işi gerektirir — öner ama maliyetini belirt.
                İstenen bölümler:
                1. **Konsept ve başlık** (3 alternatif isim, etkinlik sloganı)
                2. **Zaman çizelgesi** (gün gün: duyuru, başlangıç, zirve, kapanış; saatleriyle)
                3. **Oyun içi mekanik** (hangi panel aracı, hangi değerlerle; neden oyuncuyu geri getirir)
                4. **Temalı kelime paketi** (30 kelime: kolay/orta/zor, çizilebilir ve eğlenceli; Türkçe)
                5. **Ödüller ve kupon kodları** (kod adları, ne verir, kaç kullanım, nerede paylaşılır)
                6. **Bildirim ve uygulama içi metinler** (3 push bildirimi, en fazla 60 karakter)
                7. **Sosyal medya duyuru paketi** (1 Reels/TikTok senaryosu sahne sahne, 1 gönderi metni, etiketler)
                8. **Ölçüm** (hangi metriğe bakılır, başarı eşiği; yukarıdaki canlı verilere göre gerçekçi hedef)
                9. **Maliyet ve risk** (0 TL ile nasıl yapılır, neye dikkat)
            """.trimIndent()
        }
        AiTask.Social -> "İçerik: ${st.platform.label}" to """
            # Görev: ${st.platform.label} için paylaşıma hazır 4 içerik
            Konu/odak: ${st.topic.ifBlank { "serbest — oyunun en paylaşılabilir anlarını kullan (kötü çizim komedisi, 'ne çizdiğini hatırlayamama', arkadaş düellosu)" }}
            Her içerik için:
            - **Kanca** (ilk 1,5 saniye, ekrana yazı + söylenen cümle)
            - **Senaryo** (sahne sahne, süreleriyle; telefonla tek kişi çekebilmeli, yüz göstermeden de olabilmeli)
            - **Ekran yazıları** ve **açıklama metni** (Türkçe, doğal, ajans dili değil)
            - **Etiketler** (en fazla 6, niş + geniş karışık) ve **ses/trend önerisi**
            - **Paylaşım zamanı** ve **CTA** (indirme bağlantısı / karalak.com / oda kodu)
            - **Neden işe yarar** (tek cümle, hangi psikolojik tetikleyici)
            Platformun kendi diline uy. Ekşi/Reddit gibi topluluklar seçildiyse reklam gibi değil, değer katan dürüst geliştirici paylaşımı yaz ve topluluk kurallarına dikkat et.
        """.trimIndent()
        AiTask.Funnel -> "Huni raporu" to """
            # Görev: Oyuncu kaybı (huni) raporu
            Yukarıdaki "Huni" bölümü, yeni oyuncuların uygulamadaki yolunu gösteriyor: ilk açılış, eğitim, yaş/şart onayı, ilk maç, 3. maç, geri dönüş.
            Rapor şu başlıklarla olsun, hepsi Türkçe ve kısa cümlelerle:
            1. **Özet** (3 cümle: tablo iyi mi kötü mü, en önemli tek bulgu)
            2. **Nerede kaybediyoruz** (adım adım yüzdelerle; en büyük kaybı kırmızı bayrakla işaretle, "çok mu normal?" yorumu yap: mobil oyunda eğitim ve ilk maç arası, D1 %25-40 gibi sektör aralıklarıyla karşılaştır ama bunların yaklaşık olduğunu belirt)
            3. **Olası nedenler** (her büyük kayıp için en çok 3 neden, hangi verinin hangi nedeni desteklediğiyle; yarım bırakılan maç yerleri, son ekran, ziyaret süresi, dil ve sürüm kırılımını kullan)
            4. **Bu hafta yapılacaklar** (en çok 5 madde, her biri: ne, hangi ekran/dosya türü, beklenen etki, efor S/M/L; kod gerektirmeyenleri başa koy: panelden XP etkinliği, kupon, duyuru, bildirim)
            5. **Ölçüm** (bu işlerden sonra hangi adıma bakılır, hedef yüzde)
            6. **Veri yeterli mi?** (az veri varsa açıkça söyle; örneklem 30'un altındaysa yüzdelere güvenme)
            Veride olmayan bir şeyi uydurma; emin olmadığın yerde "veri yok" de.
        """.trimIndent()
        AiTask.Growth -> "Büyüme stratejisi" to """
            # Görev: Karalak'ı sıfıra yakın bütçeyle büyütme planı
            Yukarıdaki canlı verileri yorumla (trend, oyun derinliği, reklam izlenme oranı) ve darboğazı söyle: edinim mi, aktivasyon mu, elde tutma mı, paylaşım mı?
            Sonra öncelik sırasıyla 10 hamle ver. Her biri için: ne yapılacak (somut adımlar), beklenen etki (yüksek/orta/düşük), efor (saat), maliyet (TL), nasıl ölçülür.
            Kurallar: genel geçer tavsiye yok ("sosyal medyayı kullanın" gibi). Türkiye'deki kanallara (TikTok, Instagram, YouTube Shorts, Ekşi Sözlük, Reddit r/Turkey ve r/AndroidGaming, Discord, okul/öğrenci toplulukları, mikro içerik üreticiler) ve oyunun viral mekaniklerine (oda kodu, düello, paylaşılabilir komik çizimler) dayan. Web sürümünün (karalak.com) kurulumsuz oynatma avantajını kullan.
        """.trimIndent()
        AiTask.Improve -> "Geliştirme önerileri" to """
            # Görev: Ürün iyileştirme önerileri
            Geri bildirimleri temalara ayır (kaç kez geçtiğiyle), sonra elde tutmayı ve paylaşımı en çok artıracak 8 geliştirme öner.
            Her biri: sorun → çözüm → beklenen etki → uygulama zorluğu (S/M/L) → riski. Mevcut özellikleri (lig, düello, kasa, rün, günlük meydan okuma) bozmadan.
            En sona "bu hafta yapılacak 3 şey" listesini koy.
        """.trimIndent()
        AiTask.Store -> "Mağaza sayfası (ASO)" to """
            # Görev: Google Play mağaza sayfası optimizasyonu (Türkçe)
            Ver: 5 başlık alternatifi (en fazla 30 karakter), 3 kısa açıklama (en fazla 80 karakter), 1 uzun açıklama (paragraflar + madde işaretleri, anahtar kelimeleri doğal yerleştir, en fazla 4000 karakter), 25 anahtar kelime (Türkçe arama niyetine göre: "çizim oyunu", "arkadaşla oynanan oyun", "kim ne çizdi" vb. — rekabet ve hacim tahminiyle), 8 ekran görüntüsü için üst başlık metni sırasıyla, tanıtım videosunun 30 saniyelik senaryosu.
            Rakip oyunlara (Gartic, Draw Something, skribbl.io, Quick Draw) karşı farkımızı (çiz + hatırla, hafıza oyunu) öne çıkar.
        """.trimIndent()
        AiTask.Ask -> "Soru: ${st.question.take(40)}" to "# Soru\n${st.question.ifBlank { "Bu hafta en çok neye odaklanmalıyım?" }}"
    }

    private fun readHistory(): List<SavedAnswer> = runCatching {
        Json.parseToJsonElement(prefs.getString(HISTORY, "[]").orEmpty()).jsonArray.mapNotNull { e ->
            val o = e.jsonObject
            SavedAnswer(
                o["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                o["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                o["at"]?.jsonPrimitive?.longOrNull ?: 0L,
                o["model"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                o["cost"]?.jsonPrimitive?.doubleOrNull
            )
        }
    }.getOrDefault(emptyList())

    private fun writeHistory(list: List<SavedAnswer>) {
        val arr: JsonArray = buildJsonArray { list.forEach { s -> addJsonObject {
            put("title", s.title); put("text", s.text); put("at", s.at); put("model", s.model)
            s.costUsd?.let { put("cost", it) }
        } } }
        prefs.edit().putString(HISTORY, arr.toString()).apply()
    }

    companion object {
        /** The model name an answer opened from the saved list carries, so the sheet knows not to offer a rerun. */
        const val SAVED = "kayıt"
        /** Shared with the video studio, which writes its captions with the same key and model. */
        internal const val PREFS = "console_ai"
        internal const val KEY = "openrouter_key"
        internal const val MODEL = "or_model"
        private const val SEARCH = "or_web_search"
        private const val HISTORY = "history"
        private const val CHAT = "pano_chat"
        internal const val MEMORY = "ai_memory"
        private const val CHAT_KEEP = 40
        private const val CHAT_SENT = 12

        /** The chat's voice: the same brief, as a partner who teaches and is taught. */
        private val CHAT_SYSTEM get() = SYSTEM + """

            ## Bu sohbette rolün
            Geliştirici seninle panelin ana sayfasında konuşuyor. Birbirinizi eğitiyorsunuz:
            - Geliştirici sana kuralları, tonu ve tercihlerini öğretir (video stüdyosundaki seslendirme ve altyazı metinleri dahil). Yeni bir kural duyduğunda onu tek cümleyle geri söyle ve "Hafızaya ekle" düğmesine basarsa kalıcı olacağını hatırlat; kendi kendine kalıcı not yazdığını iddia etme.
            - Sen de ona öğretirsin: özellikle reklam tarafında (ödüllü/geçiş reklam yerleşimi, izlenme oranı, eCPM, oyuncuyu yormadan gelir artırma) verilere bakıp neyi neden yaptığını anlat, varsayımlarını sorgula, eksik veriyi söyle.
            - Kısa, net ve sohbet gibi yaz; gerektiğinde tek bir açıklayıcı soru sor. Uzun rapor istenmedikçe en çok 8-10 cümle.
            - Verideki sayıları uydurma; canlı veride yoksa "bende yok" de.
        """.trimIndent()

        private val SYSTEM = """
            Sen Karalak'ın kıdemli büyüme pazarlamacısı ve oyun yapımcısısın. Mobil oyunları sıfır bütçeyle viral büyütmüş, Türkiye pazarını ve gençlerin internet kültürünü (TikTok, Instagram, Ekşi Sözlük, Reddit, Discord, okul ortamı) çok iyi bilen birisin.

            ## Oyun
            Karalak: Android (Google Play) ve web (karalak.com, kurulumsuz, iPhone'da da çalışır) çizim + hafıza oyunu. Oyuncu kısa sürede 10 kelime çizer; sonra kendi çizimlerine bakıp hangi kelime olduğunu hatırlayıp yazar. Komedi buradan doğar: kendi çizimini tanıyamamak.
            Modlar: Hızlı Eşleş (aynı kelimeler, rakiple puan yarışı), Arkadaşlarınla Yarış (6 haneli oda kodu, 8 kişiye kadar, takım modu), Günlük Meydan Okuma (herkese aynı 5 kelime, seri), Bölümler (dünya haritası), Çevrimdışı, Düellolar.
            Sistemler: jokerler (ilk harf, harf sayısı, ekstra süre), altın, mağaza (kalemler, çerçeveler), kasalar, rünler (kalıcı bonuslar), aylık global ve arkadaş ligi, başarımlar, giriş serisi.
            Gelir: AdMob ödüllü ve geçiş reklamları (uygulama içi satın alma yok). Ekip: tek geliştirici. Bütçe: neredeyse sıfır. Sosyal medya: @karalaktv (Instagram, TikTok, YouTube).

            ## Yazım kuralları
            - Türkçe yaz; samimi ama profesyonel. Markdown kullan: ## başlık, - madde, **kalın**.
            - Amatör, genel geçer tavsiye verme. Her öneri somut, uygulanabilir, ölçülebilir olsun; örnek metinleri hazır yaz.
            - Verilen canlı verilere dayan; veri azsa bunu söyle ve küçük ölçekte gerçekçi hedef koy.
            - Web araması kullanabiliyorsan güncel trendleri, Türkiye takvimini ve rakipleri kontrol et; uydurma istatistik verme.
            - Sahte yorum, bot takipçi, spam, telif ihlali, yanıltıcı reklam ya da platform kurallarını çiğneyen taktik önerme.
        """.trimIndent()
    }
}
