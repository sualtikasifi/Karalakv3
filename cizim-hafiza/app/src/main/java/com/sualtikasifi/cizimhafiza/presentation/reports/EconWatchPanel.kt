package com.sualtikasifi.cizimhafiza.presentation.reports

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.domain.model.GoldSink
import com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ChartPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleChip
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleEmpty
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSkeleton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleTextField
import com.sualtikasifi.cizimhafiza.presentation.reports.console.LineChart
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Overline
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.console.StatTile
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import com.sualtikasifi.cizimhafiza.presentation.reports.console.humanize
import com.sualtikasifi.cizimhafiza.presentation.reports.console.noticeKindOf
import com.sualtikasifi.cizimhafiza.util.PlayerAdmin
import com.sualtikasifi.cizimhafiza.util.PlayerDetails
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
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

// ---------------------------------------------------------------- state

data class EconWatchState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val summary: EconSummary? = null,
    val open: List<EconFinding> = emptyList(),
    /** The latest closed findings; null until the "Kapalı" view is first opened. */
    val closed: List<EconFinding>? = null,
    val allow: List<String> = emptyList(),
    /** The finding (or account) an action is running for: its buttons go quiet. */
    val busy: String? = null,
    val details: Map<String, PlayerDetails> = emptyMap(),
    /** Whether each looked-at account may play gold wagers; null when it could not be read. */
    val stakeBans: Map<String, Boolean?> = emptyMap(),
    val accountsLoading: Set<String> = emptySet()
)

/** A punishment waiting for its confirmation. */
data class EconPunish(val finding: EconFinding, val action: PlayerAdmin.Action, val xp: Int, val gold: Int, val note: String)

@HiltViewModel
class EconWatchViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val admin: PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(EconWatchState())
    val state: StateFlow<EconWatchState> = _state.asStateFlow()

    private fun finding(id: String) = firestore.collection(EconWatch.FINDINGS).document(id)

    /** The summary, every open finding and the allow list, all from the server (the watchdog writes them at night). */
    fun load() {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val summary = async { runCatching { firestore.document(EconWatch.SUMMARY).get(Source.SERVER).await() } }
            val open = async {
                runCatching {
                    firestore.collection(EconWatch.FINDINGS).whereEqualTo("status", EconWatch.OPEN).limit(MAX_OPEN).get(Source.SERVER).await()
                }
            }
            val config = async { runCatching { firestore.document(EconWatch.CONFIG).get(Source.SERVER).await() } }
            val s = summary.await()
            val o = open.await()
            val c = config.await()
            val failure = (o.exceptionOrNull() ?: s.exceptionOrNull())?.message
            _state.update { st ->
                st.copy(
                    loaded = true,
                    loading = false,
                    error = failure,
                    summary = s.getOrNull()?.data?.let(EconWatch::summary) ?: st.summary,
                    open = o.getOrNull()?.documents?.map { EconWatch.finding(it.id, it.data.orEmpty()) }?.let(EconWatch::sorted) ?: st.open,
                    allow = (c.getOrNull()?.get("allow") as? List<*>)?.mapNotNull { it as? String } ?: st.allow
                )
            }
        }
    }

    /** The latest closings, newest first: what was decided and by whom. */
    fun loadClosed(force: Boolean = false) {
        if (_state.value.closed != null && !force) return
        viewModelScope.launch {
            runCatching {
                firestore.collection(EconWatch.FINDINGS).orderBy("resolvedAt", Query.Direction.DESCENDING).limit(MAX_CLOSED)
                    .get(Source.SERVER).await().documents.map { EconWatch.finding(it.id, it.data.orEmpty()) }.filterNot { it.isOpen }
            }.onSuccess { list -> _state.update { it.copy(closed = list) } }
                .onFailure { e -> _state.update { it.copy(closed = emptyList(), error = e.message) } }
        }
    }

    /** One account's record and wager switch, read when it is opened (a handful of reads, only on demand). */
    fun loadAccount(uid: String) {
        val st = _state.value
        if (uid in st.accountsLoading || st.details.containsKey(uid)) return
        _state.update { it.copy(accountsLoading = it.accountsLoading + uid) }
        viewModelScope.launch {
            val details = async { runCatching { admin.details(uid) }.getOrNull() }
            val ban = async { admin.stakeBanned(uid) }
            val d = details.await()
            val b = ban.await()
            _state.update {
                it.copy(
                    accountsLoading = it.accountsLoading - uid,
                    details = if (d != null) it.details + (uid to d) else it.details,
                    stakeBans = it.stakeBans + (uid to b),
                    error = if (d == null) "Hesap kaydı okunamadı" else it.error
                )
            }
        }
    }

    /** Closes [f] without touching the account: handled elsewhere ([EconWatch.RESOLVED]) or a false alarm ([EconWatch.DISMISSED]). */
    fun close(f: EconFinding, status: String, note: String) = act(f.id, if (status == EconWatch.DISMISSED) "Yanlış alarm olarak kapatıldı" else "Çözüldü olarak kapatıldı") {
        val now = System.currentTimeMillis()
        admin.audited(
            if (status == EconWatch.DISMISSED) "econ-dismiss" else "econ-resolve", f.subject,
            "${EconWatch.kindLabel(f.kind)}: ${note.ifBlank { f.title }}"
        ) { batch -> batch.update(finding(f.id), EconWatch.closing(status, note, status, f.size, admin.reviewer, now)) }
        closedLocally(f, status, note, status, now)
    }

    /** Takes back, strikes or bans [p]'s subject and closes the finding as resolved, in one write with its audit line. */
    fun punish(p: EconPunish) = act(p.finding.id, "Uygulandı: oyuncu uygulamayı açınca görecek") {
        val f = p.finding
        val now = System.currentTimeMillis()
        val what = when (p.action) {
            PlayerAdmin.Action.REVOKE -> "geri alma"
            PlayerAdmin.Action.STRIKE -> "ceza"
            PlayerAdmin.Action.BAN -> "kalıcı ban"
        }
        val action = "$what: altın ${p.gold}, XP ${p.xp}"
        admin.penalize(
            f.subject, p.action, p.xp, p.gold, "Ekonomi bekçisi — ${EconWatch.kindLabel(f.kind)}${p.note.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}",
            notice = ViolationNotice(ViolationReason.CHEAT),
            also = { batch -> batch.update(finding(f.id), EconWatch.closing(EconWatch.RESOLVED, p.note, action, f.size, admin.reviewer, now)) }
        ).getOrThrow()
        closedLocally(f, EconWatch.RESOLVED, p.note, action, now)
    }

    /** Switches one account's gold wagers off or on (users/{uid}.stakeBan). */
    fun setStakeBan(f: EconFinding, uid: String, banned: Boolean) = act(uid, if (banned) "Bahisli düellolar kapatıldı" else "Bahisli düellolar açıldı") {
        admin.setStakeBan(uid, banned, "Ekonomi bekçisi: ${f.title}").getOrThrow()
        _state.update { it.copy(stakeBans = it.stakeBans + (uid to banned)) }
    }

    /**
     * Puts [uid] on the watchdog's allow list (a test account, the developer's own) or takes it off. With [dismiss] the finding is
     * closed as a false alarm in the same write.
     */
    fun allow(uid: String, add: Boolean, dismiss: EconFinding? = null) {
        val next = EconWatch.allowAfter(_state.value.allow, uid, add)
        if (next == null) {
            _state.update { it.copy(message = if (add) "Zaten listede ya da liste dolu (en çok ${EconWatch.MAX_ALLOW})" else "Listede yok") }
            return
        }
        act(dismiss?.id ?: uid, if (add) "İzin listesine eklendi" else "İzin listesinden çıkarıldı") {
            val now = System.currentTimeMillis()
            admin.audited(if (add) "econ-allow" else "econ-unallow", uid, if (add) "Ekonomi bekçisi bu hesaba bakmayacak" else "Ekonomi bekçisi bu hesaba yine bakacak") { batch ->
                batch.set(
                    firestore.document(EconWatch.CONFIG),
                    mapOf("allow" to if (add) FieldValue.arrayUnion(uid.trim()) else FieldValue.arrayRemove(uid.trim()), "updatedAt" to now),
                    SetOptions.merge()
                )
                dismiss?.let { batch.update(finding(it.id), EconWatch.closing(EconWatch.DISMISSED, "İzin listesine eklendi", "allow", it.size, admin.reviewer, now)) }
            }
            _state.update { it.copy(allow = next) }
            dismiss?.let { closedLocally(it, EconWatch.DISMISSED, "İzin listesine eklendi", "allow", now) }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun closedLocally(f: EconFinding, status: String, note: String, action: String, now: Long) {
        val done = f.copy(status = status, note = note, action = action, resolvedAt = now, resolvedBy = admin.reviewer, closedAmount = f.size)
        _state.update { st ->
            val summary = st.summary?.let { s ->
                when (f.severity) {
                    "high" -> s.copy(openHigh = (s.openHigh - 1).coerceAtLeast(0))
                    "medium" -> s.copy(openMedium = (s.openMedium - 1).coerceAtLeast(0))
                    else -> s.copy(openLow = (s.openLow - 1).coerceAtLeast(0))
                }
            }
            st.copy(open = st.open.filterNot { it.id == f.id }, closed = st.closed?.let { listOf(done) + it }, summary = summary)
        }
    }

    private fun act(key: String, success: String, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = key, message = null, error = null) }
        viewModelScope.launch {
            val result = runCatching { block() }
            _state.update {
                it.copy(
                    busy = null,
                    message = if (result.isSuccess) success else null,
                    error = result.exceptionOrNull()?.let { e -> "Olmadı: ${e.message ?: e::class.java.simpleName}" }
                )
            }
        }
    }

    private companion object {
        const val MAX_OPEN = 300L
        const val MAX_CLOSED = 60L
    }
}

// ---------------------------------------------------------------- formatting

private fun fmt(n: Long): String = String.format(Locale("tr"), "%,d", n)

private fun econStamp(millis: Long): String =
    if (millis <= 0) "-" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(millis))

private fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return "-"
    val minutes = (now - millis).coerceAtLeast(0) / 60_000
    return when {
        minutes < 60 -> "${minutes.coerceAtLeast(1)} dk önce"
        minutes < 48 * 60 -> "${minutes / 60} saat önce"
        else -> "${minutes / (24 * 60)} gün önce"
    }
}

private fun severityColors(s: String): Pair<Color, Color> = when (s) {
    "high" -> Console.Critical to Console.CriticalSoft
    "medium" -> Console.WarningText to Console.WarningSoft
    else -> Console.Blue to Console.BlueSoft
}

// ---------------------------------------------------------------- the panel

/**
 * The economy watchdog's desk: what the nightly run found (wallets that grew without a source, gold flowing one way between two
 * accounts, referral farms, ad abuse…), each with its evidence and the accounts involved, and the decision in one tap: take it
 * back, strike, ban, close wagers, or call it a false alarm. Every decision is written with its audit line and closes the finding;
 * the watchdog opens it again only on new evidence.
 */
@Composable
fun EconWatchPanel(viewModel: EconWatchViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var view by rememberSaveable { mutableStateOf("open") }
    var kind by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<EconPunish?>(null) }
    LaunchedEffect(Unit) { viewModel.load() }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Console.Gap)
    ) {
        state.error?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Error) }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (!state.loaded) {
            ConsoleSkeleton(rows = 3, rowHeight = 88.dp)
        } else {
            RunCard(state.summary, state.loading, onRefresh = viewModel::load)
            Segmented(
                options = listOf("open" to "Açık (${state.open.size})", "closed" to "Kapalı", "economy" to "Ekonomi"),
                selected = view,
                onSelect = {
                    view = it
                    if (it == "closed") viewModel.loadClosed()
                }
            )
            when (view) {
                "open" -> {
                    val kinds = state.open.map { it.kind }.distinct()
                    if (kinds.size > 1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ConsoleChip("Tümü", kind.isEmpty(), { kind = "" }, showCheck = false)
                            kinds.forEach { k ->
                                ConsoleChip("${EconWatch.kindLabel(k)} (${state.open.count { it.kind == k }})", kind == k, { kind = if (kind == k) "" else k }, showCheck = false)
                            }
                        }
                    }
                    val shown = state.open.filter { kind.isEmpty() || it.kind == kind }
                    if (shown.isEmpty()) {
                        ConsoleEmpty(
                            Icons.Filled.VerifiedUser, "Açık bulgu yok",
                            body = if (state.summary == null) "Bekçi henüz çalışmadı. GitHub Actions'taki economy-watch işi her gece 04:29'da çalışır; elle de başlatılabilir."
                            else "Son çalışmada şüpheli bir hareket kalmadı."
                        )
                    }
                    shown.forEach { f ->
                        FindingCard(
                            f = f, state = state, expanded = expanded == f.id,
                            onToggle = { expanded = if (expanded == f.id) null else f.id },
                            onLoadAccount = viewModel::loadAccount,
                            onStakeBan = { uid, on -> viewModel.setStakeBan(f, uid, on) },
                            onPunish = { confirm = it },
                            onClose = { status, note -> viewModel.close(f, status, note) },
                            onAllow = { viewModel.allow(f.subject, true, f) }
                        )
                    }
                }
                "closed" -> {
                    val closed = state.closed
                    when {
                        closed == null -> ConsoleSkeleton(rows = 2, rowHeight = 72.dp)
                        closed.isEmpty() -> ConsoleEmpty(Icons.Filled.Shield, "Kapatılmış bulgu yok")
                        else -> closed.forEach { f ->
                            FindingCard(
                                f = f, state = state, expanded = expanded == f.id,
                                onToggle = { expanded = if (expanded == f.id) null else f.id },
                                onLoadAccount = viewModel::loadAccount,
                                onStakeBan = { uid, on -> viewModel.setStakeBan(f, uid, on) },
                                onPunish = {}, onClose = { _, _ -> }, onAllow = {}
                            )
                        }
                    }
                }
                else -> EconomyView(state, onAllow = { uid, add -> viewModel.allow(uid, add) })
            }
        }
    }

    confirm?.let { p ->
        val who = p.finding.nameOf(0)
        val parts = listOfNotNull(
            if (p.gold > 0) "${fmt(p.gold.toLong())} altın" else null,
            if (p.xp > 0) "${fmt(p.xp.toLong())} XP" else null
        )
        val taken = if (parts.isEmpty()) "hiçbir şey geri alınmayacak" else parts.joinToString(" ve ") + " geri alınacak"
        val extra = when (p.action) {
            PlayerAdmin.Action.REVOKE -> ""
            PlayerAdmin.Action.STRIKE -> " Hesaba bir ceza puanı eklenecek."
            PlayerAdmin.Action.BAN -> " Hesap çevrimiçi modlardan ve ligden kalıcı olarak çıkarılacak."
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (p.action == PlayerAdmin.Action.BAN) "Kalıcı ban" else "Emin misin?") },
            text = {
                Text("$who: $taken.$extra Oyuncu uygulamayı açınca \"${ViolationReason.CHEAT.panelLabel}\" sebebini görecek ve bulgu çözüldü olarak kapanacak.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.punish(p)
                    confirm = null
                }) { Text("Uygula", color = Console.Critical) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } }
        )
    }
}

/** When the watchdog last ran, what it looked at, and what is waiting. */
@Composable
private fun RunCard(summary: EconSummary?, loading: Boolean, onRefresh: () -> Unit) {
    ConsoleCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ekonomi bekçisi", style = Console.Title)
                Text(
                    if (summary == null) "Henüz çalışmadı" else "Son çalışma ${econStamp(summary.lastRunAt)} (${ago(summary.lastRunAt)})",
                    style = Console.Small
                )
            }
            ConsoleSecondaryButton("Yenile", onRefresh, enabled = !loading, icon = Icons.Filled.Refresh, height = 34.dp)
        }
        if (summary != null) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                severityColors("high").let { (fg, bg) -> Tag("Yüksek ${summary.openHigh}", fg, bg) }
                severityColors("medium").let { (fg, bg) -> Tag("Orta ${summary.openMedium}", fg, bg) }
                severityColors("low").let { (fg, bg) -> Tag("Düşük ${summary.openLow}", fg, bg) }
            }
            val s = summary.scanned
            Spacer(Modifier.height(6.dp))
            Text(
                "Bu gece: ${fmt(s["backups"] ?: 0)} bulut kaydı, ${fmt(s["wagers"] ?: 0)} bahisli düello, ${fmt(s["giftDocs"] ?: 0)} hediye sayacı, " +
                    "${fmt(s["referrals"] ?: 0)} davet, ${fmt(s["leagueRows"] ?: 0)} lig sırası, ${fmt(s["adRows"] ?: 0)} reklam cihazı incelendi.",
                style = Console.Small
            )
        }
    }
}

@Composable
private fun FindingCard(
    f: EconFinding,
    state: EconWatchState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLoadAccount: (String) -> Unit,
    onStakeBan: (String, Boolean) -> Unit,
    onPunish: (EconPunish) -> Unit,
    onClose: (String, String) -> Unit,
    onAllow: () -> Unit
) {
    val (fg, bg) = severityColors(f.severity)
    ConsoleCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(EconWatch.severityLabel(f.severity), fg, bg)
            Spacer(Modifier.width(6.dp))
            Tag(EconWatch.kindLabel(f.kind))
            if (!f.isOpen) {
                Spacer(Modifier.width(6.dp))
                Tag(if (f.status == EconWatch.DISMISSED) "Yanlış alarm" else "Çözüldü", Console.GoodText, Console.GoodSoft)
            }
            Spacer(Modifier.weight(1f))
            Text(ago(if (f.isOpen) f.lastSeenAt else f.resolvedAt), style = Console.Small.copy(fontSize = 11.sp))
        }
        Spacer(Modifier.height(6.dp))
        Text(f.title, style = Console.Subtitle)
        f.lines.firstOrNull()?.let { Text(it, style = Console.Small, maxLines = if (expanded) 20 else 2) }
        if (expanded) FindingDetail(f, state, onLoadAccount, onStakeBan, onPunish, onClose, onAllow)
    }
}

/** The opened finding: guidance, every line of evidence, the accounts with their records, and the decision. */
@Composable
private fun FindingDetail(
    f: EconFinding,
    state: EconWatchState,
    onLoadAccount: (String) -> Unit,
    onStakeBan: (String, Boolean) -> Unit,
    onPunish: (EconPunish) -> Unit,
    onClose: (String, String) -> Unit,
    onAllow: () -> Unit
) {
    Column {
        EconWatch.kindAdvice(f.kind).takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(8.dp))
            ConsoleNotice(it, kind = NoticeKind.Info)
        }
        if (f.lines.size > 1) {
            Spacer(Modifier.height(8.dp))
            Overline("Kanıt")
            f.lines.drop(1).forEach { Text("• $it", style = Console.Small.copy(color = Console.Ink), modifier = Modifier.padding(top = 2.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "İlk ${econStamp(f.firstSeenAt)} · son ${econStamp(f.lastSeenAt)} · ${f.seenCount} gece görüldü" +
                (if (EconWatch.isCumulative(f.kind) && f.total != f.amount) " · toplam ${fmt(f.total)}" else ""),
            style = Console.Small.copy(fontSize = 11.sp)
        )
        if (!f.isOpen || f.resolvedAt > 0) {
            Spacer(Modifier.height(6.dp))
            val closedAs = if (f.status == EconWatch.DISMISSED) "Yanlış alarm" else if (f.status == EconWatch.RESOLVED) "Çözüldü" else "Önceki karar"
            ConsoleNotice(
                "$closedAs · ${econStamp(f.resolvedAt)}${f.action.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}" +
                    f.note.takeIf { it.isNotBlank() }?.let { " · \"$it\"" }.orEmpty() +
                    (if (f.isOpen) "" else " — yeni kanıt çıkarsa bekçi kendiliğinden yeniden açar."),
                kind = if (f.isOpen) NoticeKind.Warning else NoticeKind.Success
            )
        }

        Spacer(Modifier.height(10.dp))
        Overline("Hesaplar")
        f.uids.take(MAX_ACCOUNTS_SHOWN).forEachIndexed { i, uid ->
            AccountRow(
                name = f.nameOf(i), uid = uid, subject = i == 0,
                details = state.details[uid], stakeBan = state.stakeBans[uid], hasBan = state.stakeBans.containsKey(uid),
                loading = uid in state.accountsLoading, busy = state.busy != null,
                onLoad = { onLoadAccount(uid) }, onStakeBan = { on -> onStakeBan(uid, on) }
            )
        }
        if (f.uids.size > MAX_ACCOUNTS_SHOWN) Text("+${f.uids.size - MAX_ACCOUNTS_SHOWN} hesap daha", style = Console.Small)

        if (f.isOpen) {
            Spacer(Modifier.height(10.dp))
            Decision(f, busy = state.busy != null, onPunish = onPunish, onClose = onClose, onAllow = onAllow)
        }
    }
}

/** One account of a finding: who it is, its record on demand (balance, this month in and out, strikes) and its wager switch. */
@Composable
private fun AccountRow(
    name: String, uid: String, subject: Boolean,
    details: PlayerDetails?, stakeBan: Boolean?, hasBan: Boolean,
    loading: Boolean, busy: Boolean,
    onLoad: () -> Unit, onStakeBan: (Boolean) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, size = 30.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = Console.Subtitle, maxLines = 1)
                    if (subject) {
                        Spacer(Modifier.width(6.dp))
                        Tag("Konu", Console.AccentInk, Console.AccentSoft)
                    }
                }
                Text(
                    uid, maxLines = 1,
                    style = Console.Small.copy(color = Console.InkMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                    modifier = Modifier.clickable { clipboard.setText(AnnotatedString(uid)) }
                )
            }
            if (details == null) ConsoleSecondaryButton(if (loading) "…" else "Kayıt", onLoad, enabled = !loading, height = 32.dp)
        }
        if (details != null) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Fig("Bakiye", details.goldBalance?.let(::fmt) ?: "-", Modifier.weight(1f))
                Fig("Toplam XP", details.lifetimeXp?.let(::fmt) ?: "-", Modifier.weight(1f))
                Fig("Ceza", details.strikes.toString(), Modifier.weight(1f), alert = details.strikes > 0)
                Fig("Son kayıt", details.lastSavedMillis?.let { ago(it) } ?: "-", Modifier.weight(1f))
            }
            details.goldSources?.let { SourceLines("Bu ay kazanılan altın", it, null) }
            details.goldOut?.let { SourceLines("Bu ay harcanan altın", it, null, labelOf = { GoldSink.labelOf(it) }, flagOdd = false) }
            details.xpSources?.let { SourceLines("Bu ay kazanılan XP", it, null) }
            if (hasBan) {
                if (stakeBan == null) Text("Bahis durumu okunamadı.", style = Console.Small)
                else ConsoleSwitchRow(
                    "Bahisli düello kapalı", checked = stakeBan, onChange = onStakeBan, enabled = !busy,
                    subtitle = "Bahis koyamaz ve hediye gönderemez; açık bahisleri etkilenmez."
                )
            }
        }
    }
}

/** What can be done about an open finding: take back / strike / ban with amounts, or close it without touching the account. */
@Composable
private fun Decision(f: EconFinding, busy: Boolean, onPunish: (EconPunish) -> Unit, onClose: (String, String) -> Unit, onAllow: () -> Unit) {
    val (xp0, gold0) = remember(f.id, f.total, f.amount) { EconWatch.suggestedRevoke(f) }
    var gold by rememberSaveable(f.id) { mutableStateOf(if (gold0 > 0) gold0.toString() else "") }
    var xp by rememberSaveable(f.id) { mutableStateOf(if (xp0 > 0) xp0.toString() else "") }
    var note by rememberSaveable(f.id) { mutableStateOf("") }
    val goldN = gold.toLongOrNull()?.coerceIn(0, EconWatch.MAX_REVOKE)?.toInt() ?: 0
    val xpN = xp.toLongOrNull()?.coerceIn(0, EconWatch.MAX_REVOKE)?.toInt() ?: 0
    val digits: (String) -> String = { it.filter(Char::isDigit).take(9) }
    Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(Console.SurfaceAlt).padding(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Overline("Karar · ${f.nameOf(0)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConsoleTextField(gold, { gold = digits(it) }, Modifier.weight(1f), label = "Geri alınacak altın", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                ConsoleTextField(xp, { xp = digits(it) }, Modifier.weight(1f), label = "Geri alınacak XP", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            ConsoleTextField(note, { note = it.take(EconWatch.MAX_NOTE) }, Modifier.fillMaxWidth(), label = "Not (isteğe bağlı)", singleLine = false, maxLines = 3)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ConsoleButton(
                    "Geri al", { onPunish(EconPunish(f, PlayerAdmin.Action.REVOKE, xpN, goldN, note)) },
                    enabled = !busy && goldN + xpN > 0, icon = Icons.Filled.Undo, height = 36.dp
                )
                ConsoleButton(
                    "Ceza ver", { onPunish(EconPunish(f, PlayerAdmin.Action.STRIKE, xpN, goldN, note)) },
                    enabled = !busy, icon = Icons.Filled.Gavel, height = 36.dp, style = ConsoleButtonStyle.DangerSoft
                )
                ConsoleButton(
                    "Kalıcı ban", { onPunish(EconPunish(f, PlayerAdmin.Action.BAN, xpN, goldN, note)) },
                    enabled = !busy, icon = Icons.Filled.Block, height = 36.dp, style = ConsoleButtonStyle.Danger
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ConsoleButton("Çözüldü", { onClose(EconWatch.RESOLVED, note) }, enabled = !busy, icon = Icons.Filled.Check, height = 34.dp, style = ConsoleButtonStyle.Secondary)
                ConsoleButton("Yanlış alarm", { onClose(EconWatch.DISMISSED, note) }, enabled = !busy, height = 34.dp, style = ConsoleButtonStyle.Secondary)
                ConsoleButton("Bu hesaba bakma", onAllow, enabled = !busy, icon = Icons.Filled.Shield, height = 34.dp, style = ConsoleButtonStyle.Ghost)
            }
            Text(
                "Geri alma oyuncunun cihazında uygulanır (bakiye sıfırın altına inmez). \"Bu hesaba bakma\" hesabı izin listesine ekler: test hesapların için.",
                style = Console.Small.copy(fontSize = 11.sp)
            )
        }
    }
}

/** The economy as the backups show it: gold held and its trend, what came in and went out, the richest wallets, the allow list. */
@Composable
private fun EconomyView(state: EconWatchState, onAllow: (String, Boolean) -> Unit) {
    val s = state.summary
    if (s == null) {
        ConsoleEmpty(Icons.Filled.Shield, "Henüz veri yok", body = "Bekçinin ilk gece çalışmasından sonra ekonominin özeti burada görünür.")
    } else {
        val series = s.series
        Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
            StatTile(
                "Oyuncuların altını", Console.compact(s.supply.toDouble()), Modifier.weight(1f),
                change = series.takeIf { it.size >= 8 }?.let { val a = it[it.size - 8].supply; if (a > 0) (s.supply - a).toDouble() / a else null },
                changeCaption = "7 güne göre", upIsGood = false,
                trend = series.takeLast(30).map { it.supply.toFloat() }
            )
            StatTile("Aktif cüzdan", fmt(s.accounts), Modifier.weight(1f), changeCaption = "medyan ${fmt(s.median)}")
        }
        val last = series.lastOrNull()
        Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
            StatTile("Giren (gece)", Console.compact((last?.minted ?: 0).toDouble()), Modifier.weight(1f), trend = series.takeLast(30).map { it.minted.toFloat() }, trendColor = Console.Teal)
            StatTile("Çıkan (gece)", Console.compact((last?.burned ?: 0).toDouble()), Modifier.weight(1f), trend = series.takeLast(30).map { it.burned.toFloat() }, trendColor = Console.Violet)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
            StatTile("Bahse girilen", Console.compact(s.staked.toDouble()), Modifier.weight(1f))
            StatTile("Hediye edilen", Console.compact(s.gifted.toDouble()), Modifier.weight(1f))
        }
        if (series.size >= 2) {
            ConsoleSection("Toplam altın", subtitle = "Bulut kaydı olan hesapların bakiyesi, gece gece") {
                LineChart(series.takeLast(60).map { ChartPoint(it.day.takeLast(5).let { d -> "${d.takeLast(2)}.${d.take(2)}" }, it.supply.toDouble()) }, height = 160.dp)
            }
        }
        if (s.minted.isNotEmpty() || s.burned.isNotEmpty()) {
            ConsoleSection("Son gecenin akışı", subtitle = "Yalnızca karşılaştırılabilen kayıtlar: gerçek hacmin bir alt sınırı") {
                if (s.minted.isNotEmpty()) SourceLines("Giren altın", s.minted, null)
                if (s.burned.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    SourceLines("Çıkan altın", s.burned, null, labelOf = { GoldSink.labelOf(it) }, flagOdd = false)
                }
            }
        }
        if (s.top.isNotEmpty()) {
            ConsoleSection("En zengin 10 cüzdan") {
                s.top.forEachIndexed { i, w ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", style = Console.Small, modifier = Modifier.width(24.dp))
                        Text(w.name.ifBlank { w.uid.take(8) }, style = Console.Body, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(fmt(w.gold), style = Console.Subtitle)
                    }
                }
            }
        }
    }
    AllowList(state.allow, busy = state.busy != null, onAllow = onAllow)
}

/** The accounts the watchdog leaves alone (the developer's own, test accounts), with a field to add one by uid. */
@Composable
private fun AllowList(allow: List<String>, busy: Boolean, onAllow: (String, Boolean) -> Unit) {
    var uid by rememberSaveable { mutableStateOf("") }
    ConsoleSection("İzin listesi", subtitle = "Bekçinin bakmadığı hesaplar (${allow.size}/${EconWatch.MAX_ALLOW})") {
        if (allow.isEmpty()) Text("Liste boş.", style = Console.Small)
        allow.forEach { id ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(id, style = Console.Small.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp), maxLines = 1, modifier = Modifier.weight(1f))
                TextButton(onClick = { onAllow(id, false) }, enabled = !busy) { Text("Çıkar", color = Console.Critical) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConsoleTextField(uid, { uid = it.trim().take(128) }, Modifier.weight(1f), placeholder = "Hesap kimliği (uid)")
            Spacer(Modifier.width(8.dp))
            ConsoleSecondaryButton("Ekle", {
                onAllow(uid, true)
                uid = ""
            }, enabled = !busy && uid.isNotBlank(), height = 40.dp)
        }
    }
}

/** One labelled figure in a row of them. */
@Composable
private fun Fig(label: String, value: String, modifier: Modifier = Modifier, alert: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Console.Subtitle.copy(fontSize = 14.sp, color = if (alert) Console.Critical else Console.Ink), maxLines = 1)
        Text(label, style = Console.Small.copy(fontSize = 10.sp), maxLines = 1)
    }
}

private const val MAX_ACCOUNTS_SHOWN = 8
