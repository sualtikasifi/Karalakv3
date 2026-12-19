package com.sualtikasifi.cizimhafiza.presentation.reports

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleEmpty
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSkeleton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleTextField
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import com.sualtikasifi.cizimhafiza.presentation.reports.console.humanize
import com.sualtikasifi.cizimhafiza.presentation.reports.console.noticeKindOf
import com.sualtikasifi.cizimhafiza.util.PlayerAdmin
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** One Play review as the play-reviews job keeps it (playReviews/{id}, functions/src/playReviews.ts). */
data class PlayReviewRow(
    val id: String,
    val author: String,
    val stars: Int,
    /** In Turkish: Play's translation when it was translated. */
    val text: String,
    /** As written, when Play translated it ("" otherwise). */
    val original: String,
    /** The language the reply goes in ("tr", "en", "pt", "es", or another the drafts are English for). */
    val lang: String,
    val modified: Long,
    val appVersion: String,
    val device: String,
    val android: Int,
    val status: String,
    val auto: Boolean,
    val flags: List<String>,
    val draft: String,
    val reason: String,
    val reply: String,
    val repliedAt: Long,
    val replyText: String,
    val error: String
)

data class ReviewsSummary(
    val lastRunAt: Long = 0,
    val account: String = "",
    val setupNeeded: Boolean = false,
    /** Play shows the reviews but refuses replies ("Reply to reviews" is missing). */
    val replyOnly: Boolean = false,
    val setupError: String = "",
    val pending: Int = 0,
    val failed: Int = 0,
    val weekCount: Int = 0,
    val weekAvg: Double = 0.0,
    /** One to five stars, the week's count of each. */
    val weekStars: List<Int> = emptyList(),
    val deferred: Int = 0
)

/** Reading what the play-reviews job leaves (pure, for the tests), and the names the page shows. */
object PlayReviewsModel {
    const val REVIEWS = "playReviews"
    const val SUMMARY = "playMeta/reviews"
    const val SETTINGS = "playMeta/settings"
    const val MAX_REPLY = 350

    private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
    private fun Any?.text(): String = this as? String ?: ""

    fun row(id: String, d: Map<String, Any?>): PlayReviewRow = PlayReviewRow(
        id = id, author = d["author"].text(), stars = d["stars"].long().toInt().coerceIn(0, 5),
        text = d["text"].text(), original = d["original"].text(), lang = d["lang"].text().ifBlank { "tr" },
        modified = d["modified"].long(), appVersion = d["appVersion"].text(), device = d["device"].text(),
        android = d["android"].long().toInt(), status = d["status"].text().ifBlank { "pending" }, auto = d["auto"] == true,
        flags = (d["flags"] as? List<*>).orEmpty().mapNotNull { it as? String }, draft = d["draft"].text(), reason = d["reason"].text(),
        reply = d["reply"].text(), repliedAt = d["repliedAt"].long(), replyText = d["replyText"].text(), error = d["error"].text()
    )

    fun summary(d: Map<String, Any?>?): ReviewsSummary {
        if (d == null) return ReviewsSummary()
        val setup = d["setup"] as? Map<*, *>
        val week = d["week"] as? Map<*, *>
        return ReviewsSummary(
            lastRunAt = d["lastRunAt"].long(), account = d["account"].text(),
            setupNeeded = setup?.get("needed") == true, replyOnly = setup?.get("replyOnly") == true, setupError = setup?.get("error").text(),
            pending = d["pending"].long().toInt(), failed = d["failed"].long().toInt(),
            weekCount = week?.get("count").long().toInt(), weekAvg = (week?.get("avg") as? Number)?.toDouble() ?: 0.0,
            weekStars = (week?.get("stars") as? List<*>).orEmpty().map { it.long().toInt() },
            deferred = d["deferred"].long().toInt()
        )
    }

    fun stars(n: Int): String = "★".repeat(n.coerceIn(0, 5)) + "☆".repeat((5 - n).coerceIn(0, 5))

    fun statusLabel(r: PlayReviewRow): String = when (r.status) {
        "pending" -> "Yanıt bekliyor"
        "approved" -> "Gönderilecek"
        "replied" -> if (r.auto) "Otomatik yanıtlandı" else "Yanıtlandı"
        "skipped" -> "Atlandı"
        "failed" -> "Gönderilemedi"
        else -> r.status
    }

    fun langName(lang: String): String = when (lang) {
        "tr" -> "Türkçe"; "en" -> "İngilizce"; "pt" -> "Portekizce"; "es" -> "İspanyolca"
        "de" -> "Almanca"; "fr" -> "Fransızca"; "ru" -> "Rusça"; "ar" -> "Arapça"; "it" -> "İtalyanca"
        else -> lang.uppercase(Locale.ROOT)
    }

    /** Where the in-app feedback is, in the reply's language (the app's own names: Settings > Report a Bug). */
    fun feedbackPlace(lang: String): String = when (lang) {
        "tr" -> "Ayarlar'daki Sorun Bildir bölümü"
        "pt" -> "Relatar um Problema, nos Ajustes"
        "es" -> "Reportar un Problema, en Ajustes"
        else -> "Report a Bug in Settings"
    }

    /** What the reply editor starts with: an approved or failed reply as it was, else the job's draft. */
    fun startText(r: PlayReviewRow): String = when {
        r.status == "replied" -> r.reply
        r.replyText.isNotBlank() -> r.replyText
        else -> r.draft
    }

    const val AI_SYSTEM = "Karalak adlı bir çizim ve tahmin oyununun geliştiricisi adına Google Play yorumlarına yanıt yazıyorsun. " +
        "Kurallar: yalnızca yanıt metnini yaz, başka hiçbir şey yazma; yorumun yazıldığı dilde yaz; en fazla 320 karakter; " +
        "kısa, sıcak ve saygılı ol; kişinin adını kullanma; tarih veya kesin söz verme; emoji, madde işareti ve bağlantı kullanma; " +
        "yorumda geçen somut konuya değin (çökme, reklam, kelime, mod, düello gibi); bir sorun anlatıyorsa özür dile ve ayrıntıları " +
        "uygulamadaki geri bildirim bölümünden yazmasını iste; öneri varsa teşekkür et ve değerlendireceğini söyle; " +
        "kaba veya alakasız bir yorumda bile sakin ve kibar kal."

    fun aiPrompt(r: PlayReviewRow): String = buildString {
        val lang = if (r.lang in setOf("tr", "en", "pt", "es")) r.lang else "en"
        appendLine("Yorum: ${r.stars} yıldız, uygulama sürümü ${r.appVersion.ifBlank { "bilinmiyor" }}.")
        if (r.original.isNotBlank()) {
            appendLine("Yazıldığı haliyle: ${r.original.take(2000)}")
            appendLine("Türkçe çevirisi: ${r.text.take(2000)}")
        } else appendLine("Metin: ${r.text.take(2000)}")
        appendLine("Yanıtın dili: ${langName(lang)}.")
        appendLine("Uygulamadaki geri bildirim bölümünün o dildeki adı: ${feedbackPlace(lang)}.")
        if (r.draft.isNotBlank()) appendLine("Hazır şablon (daha iyisini yaz, aynı dilde): ${r.draft}")
        append("Yanıtı yaz.")
    }
}

enum class ReviewFilter(val label: String) { Pending("Bekleyen"), Replied("Yanıtlanan"), Other("Atlanan"), All("Tümü") }

data class PlayReviewsState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val filter: ReviewFilter = ReviewFilter.Pending,
    val rows: List<PlayReviewRow> = emptyList(),
    val summary: ReviewsSummary = ReviewsSummary(),
    val autoReply: Boolean = true,
    val busyId: String? = null,
    /** The review whose AI draft is being written. */
    val aiId: String? = null,
    /** AI drafts waiting to be put into their editors: review id → text. */
    val aiDrafts: Map<String, String> = emptyMap(),
    val message: String? = null,
    val error: String? = null
)

@HiltViewModel
class PlayReviewsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore,
    private val admin: PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(PlayReviewsState())
    val state: StateFlow<PlayReviewsState> = _state.asStateFlow()

    private fun query(filter: ReviewFilter): Query {
        val col = firestore.collection(PlayReviewsModel.REVIEWS)
        return when (filter) {
            ReviewFilter.Pending -> col.whereIn("status", listOf("pending", "failed", "approved"))
            ReviewFilter.Replied -> col.whereEqualTo("status", "replied")
            ReviewFilter.Other -> col.whereEqualTo("status", "skipped")
            ReviewFilter.All -> col
        }.orderBy("modified", Query.Direction.DESCENDING).limit(if (filter == ReviewFilter.All) 40L else 50L)
    }

    fun load(filter: ReviewFilter = _state.value.filter) {
        _state.update { it.copy(loading = true, filter = filter, error = null) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val rows = async { query(filter).get(Source.SERVER).await().documents }
                    val summary = async { firestore.document(PlayReviewsModel.SUMMARY).get(Source.SERVER).await() }
                    val settings = async { firestore.document(PlayReviewsModel.SETTINGS).get(Source.SERVER).await() }
                    Triple(rows.await(), summary.await(), settings.await())
                }
            }.onSuccess { (docs, summary, settings) ->
                _state.update {
                    it.copy(
                        loaded = true, loading = false,
                        rows = docs.map { d: DocumentSnapshot -> PlayReviewsModel.row(d.id, d.data ?: emptyMap()) },
                        summary = PlayReviewsModel.summary(summary.data),
                        autoReply = settings.getBoolean("autoReply") != false
                    )
                }
            }.onFailure { e -> _state.update { it.copy(loaded = true, loading = false, error = e.message ?: "Okunamadı") } }
        }
    }

    fun approve(r: PlayReviewRow, text: String) {
        val reply = text.trim().take(PlayReviewsModel.MAX_REPLY)
        if (reply.isEmpty()) { _state.update { it.copy(error = "Yanıt boş olamaz.") }; return }
        decide(r, "review-approve", reply.take(60), "Onaylandı: bir saat içinde Play'e gönderilir.") {
            mapOf("status" to "approved", "replyText" to reply)
        }
    }

    fun skip(r: PlayReviewRow) = decide(r, "review-skip", "", "Atlandı.") { mapOf("status" to "skipped") }

    fun restore(r: PlayReviewRow) = decide(r, "review-restore", "", "Yeniden bekleyenlere alındı.") { mapOf("status" to "pending") }

    private fun decide(r: PlayReviewRow, action: String, detail: String, success: String, fields: () -> Map<String, Any>) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = r.id, message = null, error = null) }
        viewModelScope.launch {
            runCatching {
                admin.audited(action, r.id.takeLast(12), detail) { batch ->
                    batch.update(
                        firestore.collection(PlayReviewsModel.REVIEWS).document(r.id),
                        fields() + mapOf("decidedBy" to admin.reviewer, "decidedAt" to System.currentTimeMillis())
                    )
                }
            }.onSuccess {
                _state.update { it.copy(busyId = null, message = success, aiDrafts = it.aiDrafts - r.id) }
                load()
            }.onFailure { e -> _state.update { it.copy(busyId = null, error = e.message ?: "Kaydedilemedi") } }
        }
    }

    fun setAutoReply(on: Boolean) {
        _state.update { it.copy(autoReply = on, message = null, error = null) }
        viewModelScope.launch {
            runCatching {
                admin.audited("review-auto", if (on) "on" else "off", "") { batch ->
                    batch.set(
                        firestore.document(PlayReviewsModel.SETTINGS),
                        mapOf("autoReply" to on, "updatedAt" to System.currentTimeMillis()), SetOptions.merge()
                    )
                }
            }.onSuccess {
                _state.update { it.copy(message = if (on) "Mutlu yorumlara otomatik teşekkür açık." else "Otomatik teşekkür kapalı: her yorum onayını bekler.") }
            }.onFailure { e -> _state.update { it.copy(autoReply = !on, error = e.message ?: "Kaydedilemedi") } }
        }
    }

    /** A better draft from the developer's own AI key; it goes into the review's editor, nothing is sent. */
    fun aiDraft(r: PlayReviewRow) {
        if (_state.value.aiId != null) return
        _state.update { it.copy(aiId = r.id, message = null, error = null) }
        viewModelScope.launch {
            PanelAi.ask(context, PlayReviewsModel.AI_SYSTEM, PlayReviewsModel.aiPrompt(r), temperature = 0.6, maxTokens = 400)
                .onSuccess { a ->
                    val text = PanelAi.plain(a.text).take(PlayReviewsModel.MAX_REPLY)
                    _state.update { it.copy(aiId = null, aiDrafts = it.aiDrafts + (r.id to text)) }
                }
                .onFailure { e -> _state.update { it.copy(aiId = null, error = e.message ?: "Yapay zekâ yanıt vermedi") } }
        }
    }

    fun aiDraftUsed(id: String) = _state.update { it.copy(aiDrafts = it.aiDrafts - id) }
}

private fun dayTime(millis: Long): String =
    if (millis <= 0L) "—" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(millis))

/** What to do so the jobs can read Play: shown until they can. Shared by the reviews, vitals and growth pages. */
@Composable
internal fun PlaySetupCard(title: String, account: String, steps: List<String>, error: String) {
    val clipboard = LocalClipboardManager.current
    ConsoleSection(title, subtitle = "Bir kez yapılır; ücretsiz") {
        steps.forEachIndexed { i, s ->
            Text("${i + 1}. $s", style = Console.Small.copy(color = Console.Ink))
            Spacer(Modifier.height(4.dp))
        }
        if (account.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Servis hesabı", style = Console.Label)
                    Text(account, style = Console.Small.copy(color = Console.Ink))
                }
                ConsoleIconButton(Icons.Filled.ContentCopy, contentDescription = "Kopyala", onClick = { clipboard.setText(AnnotatedString(account)) })
            }
        } else {
            Text("Servis hesabının adresi iş ilk çalıştığında burada görünür (Firebase konsolu > Proje ayarları > Hizmet hesapları).", style = Console.Small)
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Google'ın yanıtı: ${error.take(240)}", style = Console.Small.copy(color = Console.InkMuted))
        }
    }
}

@Composable
internal fun PlayReviewsPanel(viewModel: PlayReviewsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val s = state.summary

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Console.Gap)
    ) {
        state.error?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Error) }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (!state.loaded) {
            ConsoleSkeleton(rows = 3, rowHeight = 110.dp)
            return@Column
        }
        if (s.lastRunAt == 0L) {
            ConsoleNotice("Yorum işi henüz çalışmadı: her saat :47'de çalışır. Hemen denemek için GitHub > Actions > League scheduled tasks > Run workflow > play-reviews.", kind = NoticeKind.Info)
        }
        if (s.setupNeeded) {
            PlaySetupCard(
                title = if (s.replyOnly) "Play yanıt iznini vermiyor" else "Play yorumlarını okumak için kurulum",
                account = s.account,
                steps = if (s.replyOnly) listOf(
                    "Play Console > Kullanıcılar ve izinler'de servis hesabını aç.",
                    "Uygulama izinlerine \"Yorumlara yanıt ver\" iznini ekle.",
                    "Otomatik teşekkürler bekletiliyor${if (s.deferred > 0) " (${s.deferred} yorum)" else ""}; izin gelince altı saat içinde kendiliğinden gider."
                ) else listOf(
                    "Google Cloud Console'da servis hesabının projesinde \"Google Play Android Developer API\"yi etkinleştir.",
                    "Play Console > Kullanıcılar ve izinler > Yeni kullanıcı davet et: aşağıdaki servis hesabı.",
                    "Uygulama izinleri (Karalak): \"Uygulama bilgilerini görüntüle\" ve \"Yorumlara yanıt ver\".",
                    "Bir saat içinde son 7 günün yorumları buraya gelir."
                ),
                error = s.setupError
            )
        }
        ConsoleSection(
            "Son 7 gün",
            subtitle = if (s.lastRunAt > 0) "Son okuma ${dayTime(s.lastRunAt)} · her saat" else null,
            trailing = { ConsoleIconButton(Icons.Filled.Refresh, contentDescription = "Yenile", onClick = { viewModel.load() }, enabled = !state.loading) }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text(if (s.weekCount > 0) String.format(Locale("tr"), "%.1f", s.weekAvg) else "—", style = Console.Value)
                    Text("${s.weekCount} yorum", style = Console.Small)
                }
                Column(Modifier.weight(1f)) {
                    (5 downTo 1).forEach { star ->
                        val n = s.weekStars.getOrNull(star - 1) ?: 0
                        val max = (s.weekStars.maxOrNull() ?: 0).coerceAtLeast(1)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$star★", style = Console.Small, modifier = Modifier.width(28.dp))
                            Box(Modifier.weight(1f).height(6.dp).background(Console.Grid)) {
                                Box(Modifier.fillMaxWidth(n.toFloat() / max).height(6.dp).background(if (star >= 4) Console.Good else if (star == 3) Console.Warning else Console.Critical))
                            }
                            Text("$n", style = Console.Small, modifier = Modifier.width(28.dp).padding(start = 6.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Yanıt bekleyen: ${s.pending}${if (s.failed > 0) " · gönderilemeyen: ${s.failed}" else ""}", style = Console.Small.copy(color = Console.Ink))
            ConsoleSwitchRow(
                "Mutlu yorumlara otomatik teşekkür", state.autoReply, viewModel::setAutoReply,
                subtitle = "4-5 yıldız, sorun ya da öneri içermeyen, Türkçe/İngilizce/Portekizce/İspanyolca yorumlar. Google otomatik yanıtları " +
                    "önermiyor; bu yüzden yalnız bunlara gider, gerisi senin onayını bekler."
            )
        }
        Segmented(
            options = ReviewFilter.entries.map { it.name to it.label },
            selected = state.filter.name,
            onSelect = { key -> viewModel.load(ReviewFilter.valueOf(key)) },
            modifier = Modifier.fillMaxWidth()
        )
        if (state.rows.isEmpty()) {
            ConsoleEmpty(
                Icons.Filled.RateReview,
                title = if (state.filter == ReviewFilter.Pending) "Yanıt bekleyen yorum yok" else "Burada yorum yok",
                body = "Play'in API'si yalnız son 7 günün yazılı yorumlarını verir; yeni gelenler her saat eklenir."
            )
        }
        state.rows.forEach { r ->
            ReviewCard(
                r = r,
                busy = state.busyId == r.id,
                aiBusy = state.aiId == r.id,
                aiDraft = state.aiDrafts[r.id],
                onAiDraftUsed = { viewModel.aiDraftUsed(r.id) },
                onApprove = { text -> viewModel.approve(r, text) },
                onSkip = { viewModel.skip(r) },
                onRestore = { viewModel.restore(r) },
                onAi = { viewModel.aiDraft(r) }
            )
        }
    }
}

@Composable
private fun ReviewCard(
    r: PlayReviewRow,
    busy: Boolean,
    aiBusy: Boolean,
    aiDraft: String?,
    onAiDraftUsed: () -> Unit,
    onApprove: (String) -> Unit,
    onSkip: () -> Unit,
    onRestore: () -> Unit,
    onAi: () -> Unit
) {
    var editing by rememberSaveable(r.id, r.status) { mutableStateOf(r.status == "pending" || r.status == "failed") }
    var text by rememberSaveable(r.id, r.status) { mutableStateOf(PlayReviewsModel.startText(r)) }
    var showOriginal by remember(r.id) { mutableStateOf(false) }
    LaunchedEffect(aiDraft) {
        if (aiDraft != null) {
            text = aiDraft
            editing = true
            onAiDraftUsed()
        }
    }
    val (fg, bg) = when (r.status) {
        "pending" -> Console.WarningText to Console.WarningSoft
        "failed" -> Console.Critical to Console.CriticalSoft
        "approved" -> Console.Blue to Console.BlueSoft
        "replied" -> Console.GoodText to Console.GoodSoft
        else -> Console.InkSecondary to Console.Grid
    }
    ConsoleCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                PlayReviewsModel.stars(r.stars),
                style = Console.Subtitle.copy(color = if (r.stars >= 4) Console.Good else if (r.stars == 3) Console.Warning else Console.Critical, fontSize = 15.sp)
            )
            Spacer(Modifier.width(8.dp))
            Tag(PlayReviewsModel.statusLabel(r), fg = fg, bg = bg)
            Spacer(Modifier.weight(1f))
            Text(dayTime(r.modified), style = Console.Small)
        }
        Spacer(Modifier.height(6.dp))
        Text(r.text, style = Console.Body)
        if (r.original.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                if (showOriginal) r.original else "Aslını göster (${PlayReviewsModel.langName(r.lang)})",
                style = Console.Small.copy(color = if (showOriginal) Console.InkSecondary else Console.Blue),
                modifier = Modifier.clickable { showOriginal = !showOriginal }.padding(vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (r.lang.isNotBlank()) Tag(PlayReviewsModel.langName(r.lang))
            r.flags.forEach { Tag(it, fg = Console.WarningText, bg = Console.WarningSoft) }
            if (r.flags.isEmpty() && r.reason.isNotBlank() && r.status == "pending") Tag(r.reason)
        }
        val meta = listOfNotNull(
            r.author.takeIf { it.isNotBlank() },
            r.device.takeIf { it.isNotBlank() },
            r.android.takeIf { it > 0 }?.let { "Android API $it" },
            r.appVersion.takeIf { it.isNotBlank() }?.let { "sürüm $it" }
        ).joinToString(" · ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(meta, style = Console.Small.copy(color = Console.InkMuted))
        }
        if (r.status == "failed" && r.error.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            ConsoleNotice("Play kabul etmedi: ${r.error.take(200)}", kind = NoticeKind.Error)
        }
        if (r.status == "replied" && !editing) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().background(Console.SurfaceAlt).padding(10.dp)) {
                Text("Yanıtın${if (r.repliedAt > 0) " · ${dayTime(r.repliedAt)}" else ""}", style = Console.Label)
                Text(r.reply, style = Console.Small.copy(color = Console.Ink))
            }
            Spacer(Modifier.height(8.dp))
            ConsoleSecondaryButton("Yanıtı düzenle", onClick = { editing = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy)
        }
        if (r.status == "approved") {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().background(Console.BlueSoft).padding(10.dp)) {
                Text("Sıradaki saatte gönderilecek", style = Console.Label.copy(color = Console.Blue))
                Text(r.replyText, style = Console.Small.copy(color = Console.Ink))
            }
            Spacer(Modifier.height(8.dp))
            ConsoleSecondaryButton("Geri al", onClick = onRestore, modifier = Modifier.fillMaxWidth(), enabled = !busy)
        }
        if (r.status == "skipped") {
            Spacer(Modifier.height(8.dp))
            ConsoleSecondaryButton("Bekleyenlere geri al", onClick = onRestore, modifier = Modifier.fillMaxWidth(), enabled = !busy)
        }
        if (editing && r.status != "approved" && r.status != "skipped") {
            Spacer(Modifier.height(10.dp))
            ConsoleTextField(
                value = text,
                onValueChange = { text = it.take(PlayReviewsModel.MAX_REPLY) },
                modifier = Modifier.fillMaxWidth(),
                label = "Yanıt (${PlayReviewsModel.langName(if (r.lang in setOf("tr", "en", "pt", "es")) r.lang else "en")})",
                singleLine = false,
                minLines = 3,
                supporting = "${text.length} / ${PlayReviewsModel.MAX_REPLY}"
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConsoleSecondaryButton(
                    if (aiBusy) "Yazılıyor…" else "Yapay zekâ taslağı", onClick = onAi, modifier = Modifier.weight(1f),
                    enabled = !aiBusy && !busy, icon = Icons.Filled.AutoAwesome
                )
                ConsoleButton(
                    "Onayla", onClick = { onApprove(text) }, modifier = Modifier.weight(1f),
                    enabled = !busy && text.isNotBlank(), loading = busy, icon = Icons.AutoMirrored.Filled.Send
                )
            }
            if (r.status != "replied") {
                Spacer(Modifier.height(6.dp))
                ConsoleButton("Yanıtlamadan geç", onClick = onSkip, modifier = Modifier.fillMaxWidth(), enabled = !busy, style = ConsoleButtonStyle.Ghost, height = 36.dp)
            } else {
                Spacer(Modifier.height(6.dp))
                ConsoleButton("Vazgeç", onClick = { editing = false; text = PlayReviewsModel.startText(r) }, modifier = Modifier.fillMaxWidth(), style = ConsoleButtonStyle.Ghost, height = 36.dp)
            }
        }
    }
}
