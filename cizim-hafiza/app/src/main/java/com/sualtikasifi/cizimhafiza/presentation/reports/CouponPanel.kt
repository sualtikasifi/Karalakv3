package com.sualtikasifi.cizimhafiza.presentation.reports

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleStepper
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Overline
import com.sualtikasifi.cizimhafiza.presentation.reports.console.SectionHeader
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import com.sualtikasifi.cizimhafiza.presentation.reports.console.noticeKindOf
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sualtikasifi.cizimhafiza.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.domain.model.ChestTier
import com.sualtikasifi.cizimhafiza.domain.model.Coupon
import com.sualtikasifi.cizimhafiza.domain.model.CouponCodes
import com.sualtikasifi.cizimhafiza.domain.model.CouponExistsException
import com.sualtikasifi.cizimhafiza.domain.repository.CouponRepository
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleTextField
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

data class CouponAdminState(
    val gold: String = "",
    val xp: String = "",
    /** How many chests of each tier the code gives. */
    val chests: Map<ChestTier, Int> = emptyMap(),
    val maxUses: String = "10",
    val days: String = "7",
    /** Several single-use codes at once ("her kazanana ayrı kod"); 1 = one code with [maxUses] uses. */
    val separateCodes: Int = 0,
    val customCode: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val lastCreated: List<String> = emptyList(),
    val recent: List<Coupon> = emptyList(),
    /** Who redeemed one code (nicknames), after "Kullananlar" was tapped. */
    val redeemers: Redeemers? = null,
    /** A label for the code (which video it is for); empty for none. */
    val source: String = "",
    /** What is waiting for a "yes": one code, or all of them; null when nothing is. */
    val pendingDelete: PendingCouponDelete? = null,
    val deleting: Boolean = false
)

/** A deletion asked for and not yet confirmed: [code] is null for "all the codes" ([count] of them). */
data class PendingCouponDelete(val code: String?, val count: Int)

/** The users of one code: their names, and how many of them were new players (null when that could not be told). */
data class Redeemers(val code: String, val names: List<String>, val newPlayers: Int?)

@HiltViewModel
class CouponAdminViewModel @Inject constructor(
    private val couponRepository: CouponRepository,
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val admin: com.sualtikasifi.cizimhafiza.util.PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(CouponAdminState())
    val state: StateFlow<CouponAdminState> = _state.asStateFlow()

    fun update(block: CouponAdminState.() -> CouponAdminState) = _state.update { it.block().copy(message = null) }

    fun refresh() {
        viewModelScope.launch {
            couponRepository.recent(40).onSuccess { list -> _state.update { it.copy(recent = list) } }
                .onFailure { _state.update { s -> s.copy(message = "Liste yüklenemedi.") } }
        }
    }

    /** Ends a code now: its expiry is set to a moment in the past, which the redeem check already treats as expired. */
    fun close(code: String) {
        viewModelScope.launch {
            runCatching {
                admin.audited("coupon-close", code, "süre şimdi bitirildi") { b -> b.update(firestore.collection("coupons").document(code), "expiresAt", 1L) }
            }.onSuccess {
                _state.update { it.copy(message = "$code kapatıldı.") }
                couponRepository.publishLive()
                refresh()
            }.onFailure { _state.update { it.copy(message = "Kapatılamadı (internet ya da yetki).") } }
        }
    }

    fun askDelete(code: String?) = _state.update { it.copy(pendingDelete = PendingCouponDelete(code, if (code == null) it.recent.size else 1), message = null) }

    fun cancelDelete() = _state.update { it.copy(pendingDelete = null) }

    /**
     * Wipes a code whole: who used it first (in batches, a code can have thousands), then the code itself with its audit line.
     * Both go, so the same name can be made again later: a code that remembered its old users would refuse them.
     */
    private suspend fun wipe(code: String) {
        val ref = firestore.collection("coupons").document(code)
        while (true) {
            val used = ref.collection("redemptions").limit(400).get().await().documents
            if (used.isEmpty()) break
            val batch = firestore.batch()
            used.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
        admin.audited("coupon-delete", code, "kod ve kullanım kayıtları silindi") { b -> b.delete(ref) }
    }

    /** Deletes the confirmed one (or every) code. */
    fun confirmDelete() {
        val pending = _state.value.pendingDelete ?: return
        if (_state.value.deleting) return
        _state.update { it.copy(pendingDelete = null, deleting = true, message = null) }
        viewModelScope.launch {
            var done = 0
            val result = runCatching {
                val codes = if (pending.code != null) listOf(pending.code)
                else firestore.collection("coupons").limit(1000).get().await().documents.map { it.id }
                for (code in codes) { wipe(code); done++ }
            }
            couponRepository.publishLive()
            _state.update {
                it.copy(
                    deleting = false,
                    redeemers = null,
                    message = if (result.isSuccess) {
                        if (pending.code != null) "${pending.code} silindi." else "$done kod silindi."
                    } else "Silinemedi ($done kod silindi; internet ya da yetki)."
                )
            }
            refresh()
        }
    }

    fun showRedeemers(code: String) {
        viewModelScope.launch {
            runCatching {
                val docs = firestore.collection("coupons").document(code).collection("redemptions").limit(60).get().await().documents
                // all the names at once instead of one after another: sixty round trips in a row took a minute
                val names = coroutineScope {
                    docs.map { d ->
                        async {
                            runCatching { firestore.collection("users").document(d.id).get().await().getString("nickname") }.getOrNull()
                                ?.takeIf { it.isNotBlank() } ?: d.id.take(8)
                        }
                    }.awaitAll()
                }
                val created = _state.value.recent.firstOrNull { it.code == code }?.createdAtMillis ?: 0L
                Redeemers(code, names, newPlayersAmong(docs.map { it.id }.toSet(), created))
            }.onSuccess { r -> _state.update { it.copy(redeemers = r) } }
                .onFailure { _state.update { it.copy(message = "Liste yüklenemedi.") } }
        }
    }

    /**
     * How many of the users were new players, from the nightly roll-up's list of each day's new players (adminSummaryUids) for
     * the days since the code was made; null when no such day has been rolled up yet. Today is never in it.
     */
    private suspend fun newPlayersAmong(uids: Set<String>, createdAtMillis: Long): Int? {
        val days = CouponStats.days(createdAtMillis, System.currentTimeMillis())
        if (days.isEmpty() || uids.isEmpty()) return null
        val lists = coroutineScope {
            days.map { day ->
                async {
                    runCatching { firestore.collection("adminSummaryUids").document(day).get().await() }.getOrNull()
                        ?.takeIf { it.exists() && it.get("newUids") != null }
                        ?.let { doc -> (doc.get("newUids") as? List<*>).orEmpty().mapNotNull { it as? String } }
                }
            }.awaitAll()
        }
        if (lists.all { it == null }) return null
        return CouponStats.newAmong(uids, lists.filterNotNull().flatten().toSet())
    }

    fun hideRedeemers() = _state.update { it.copy(redeemers = null) }

    fun create() {
        val s = _state.value
        if (s.busy) return
        val gold = s.gold.toIntOrNull() ?: 0
        val xp = s.xp.toIntOrNull() ?: 0
        val maxUses = if (s.separateCodes > 0) 1 else (s.maxUses.toIntOrNull() ?: 0)
        val days = s.days.toIntOrNull() ?: 0
        val problem = CouponForm.problem(gold, xp, s.chests.values.sum(), maxUses, s.separateCodes, s.customCode)
        if (problem != null) {
            _state.update { it.copy(message = problem) }
            return
        }
        val expires = CouponForm.expiresAt(days, System.currentTimeMillis())
        _state.update { it.copy(busy = true, message = null, lastCreated = emptyList()) }
        viewModelScope.launch {
            val custom = s.separateCodes == 0 && s.customCode.isNotBlank()
            val count = if (custom) 1 else s.separateCodes.coerceAtLeast(1)
            val done = mutableListOf<String>()
            var failed = false
            var taken: String? = null
            repeat(count) {
                var code = if (custom) CouponCodes.normalize(s.customCode)!! else CouponCodes.generate()
                var attempts = 1
                while (true) {
                    val result = couponRepository.create(Coupon(code, gold, xp, s.chests.filterValues { it > 0 }, maxUses, 0, expires, source = s.source.trim()))
                    if (result.isSuccess) { done += code; break }
                    val error = result.exceptionOrNull()
                    if (error is CouponExistsException && !custom && attempts < CouponForm.MAX_NAME_ATTEMPTS) {
                        // a drawn name that is already in use: draw another, never touch the existing code
                        code = CouponCodes.generate()
                        attempts++
                        continue
                    }
                    if (error is CouponExistsException && custom) taken = code else failed = true
                    break
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    lastCreated = done,
                    message = when {
                        taken != null -> CouponForm.takenMessage(taken!!)
                        failed -> "Bazı kodlar oluşturulamadı (internet ya da yetki)."
                        else -> "${done.size} kod oluşturuldu."
                    }
                )
            }
            refresh()
        }
    }
}

/** The Developer Panel's Kupon tab: make codes and see how often each one has been used. */
@Composable
internal fun CouponPanel(viewModel: CouponAdminViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.refresh() }
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.spacedBy(Console.Gap),
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
    ) {
        ConsoleSection("Yeni kupon", subtitle = "Ödül, dağıtım ve süre") {
            // Reward: gold and XP side by side, then one stepper per chest tier.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ConsoleTextField(
                    value = state.gold,
                    onValueChange = { v -> viewModel.update { copy(gold = v.filter(Char::isDigit).take(6)) } },
                    label = "Altın",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                ConsoleTextField(
                    value = state.xp,
                    onValueChange = { v -> viewModel.update { copy(xp = v.filter(Char::isDigit).take(6)) } },
                    label = "XP",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Overline(stringResource(R.string.coupon_panel_chests, CouponCodes.MAX_CHESTS))
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(ChestTier.SILVER to "Çırak", ChestTier.GOLD to "Sanatçı", ChestTier.RARE to "Sürpriz").forEach { (tier, name) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(name, style = Console.Label, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        ConsoleStepper(
                            value = state.chests[tier] ?: 0,
                            onChange = { n -> viewModel.update { copy(chests = chests + (tier to n.coerceIn(0, CouponCodes.MAX_CHESTS))) } },
                            min = 0, max = CouponCodes.MAX_CHESTS
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // How it is given out.
            Overline(stringResource(R.string.coupon_panel_distribution))
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 3, 5, 10, 20).forEach { n ->
                    ConsoleChip(
                        label = if (n == 0) "Tek ortak kod" else "$n ayrı kod",
                        selected = state.separateCodes == n,
                        onClick = { viewModel.update { copy(separateCodes = n) } }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (state.separateCodes == 0) {
                    ConsoleTextField(
                        value = state.maxUses,
                        onValueChange = { v -> viewModel.update { copy(maxUses = v.filter(Char::isDigit).take(5)) } },
                        label = "Kaç kişi",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                ConsoleTextField(
                    value = state.days,
                    onValueChange = { v -> viewModel.update { copy(days = v.filter(Char::isDigit).take(3)) } },
                    label = "Gün", supporting = "0 = süresiz",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.separateCodes == 0) {
                Spacer(Modifier.height(10.dp))
                ConsoleTextField(
                    value = state.customCode,
                    onValueChange = { v -> viewModel.update { copy(customCode = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(CouponCodes.MAX_LENGTH)) } },
                    label = "Kod", placeholder = "Boş bırakılırsa otomatik",
                    textStyle = Console.Body.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(10.dp))
            ConsoleTextField(
                value = state.source,
                onValueChange = { v -> viewModel.update { copy(source = v.take(60)) } },
                label = "Hangi video için (isteğe bağlı)", placeholder = "ör. Düello · 7 Kas",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            ConsoleButton(text = "Kodu oluştur", onClick = viewModel::create, enabled = !state.busy, loading = state.busy, icon = Icons.Filled.ConfirmationNumber, modifier = Modifier.fillMaxWidth())
        }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (state.lastCreated.isNotEmpty()) {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Oluşturulan kodlar", style = Console.Subtitle, modifier = Modifier.weight(1f))
                    if (state.lastCreated.size > 1) {
                        // all of them at once, one per line, ready to paste into a message
                        ConsoleButton("Hepsini kopyala", {
                            copyToClipboard(context, state.lastCreated.joinToString("\n"), "${state.lastCreated.size} kod kopyalandı")
                        }, icon = Icons.Filled.ContentCopy, height = 32.dp, style = ConsoleButtonStyle.Tonal)
                    }
                }
                Spacer(Modifier.height(8.dp))
                state.lastCreated.forEach { code -> CodeChip(code) { copyToClipboard(context, code) } }
            }
        }
        val bySource = CouponStats.bySource(state.recent)
        if (bySource.isNotEmpty()) {
            SectionHeader("Videolara göre kullanım", subtitle = "Son kodlardan: hangi videonun kodu kaç kişiye kullandırdı")
            ConsoleCard(Modifier.fillMaxWidth(), padding = 4.dp) {
                bySource.forEachIndexed { i, row ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(Console.Grid))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.source, style = Console.Subtitle, maxLines = 1)
                            Text("${row.codes} kod · ${row.used}/${row.capacity} kullanım", style = Console.Small)
                        }
                        Tag("${row.used} kişi", fg = Console.AccentInk, bg = Console.AccentSoft)
                    }
                }
            }
        }
        if (state.recent.isNotEmpty()) {
            SectionHeader(stringResource(R.string.coupon_panel_recent))
            ConsoleButton(
                "Hepsini sil", { viewModel.askDelete(null) },
                enabled = !state.deleting, loading = state.deleting, height = 34.dp, style = ConsoleButtonStyle.DangerSoft
            )
            ConsoleCard(Modifier.fillMaxWidth(), padding = 4.dp) {
                state.recent.forEachIndexed { i, c ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(Console.Grid))
                    val reward = listOfNotNull(
                        c.gold.takeIf { it > 0 }?.let { "$it altın" },
                        c.xp.takeIf { it > 0 }?.let { "$it XP" },
                        c.chests[ChestTier.SILVER]?.let { "$it Çırak" },
                        c.chests[ChestTier.GOLD]?.let { "$it Sanatçı" },
                        c.chests[ChestTier.RARE]?.let { "$it Sürpriz" }
                    ).joinToString(", ")
                    // the developer panel is Turkish throughout, so its dates are too
                    val until = if (c.expiresAtMillis > 0) SimpleDateFormat("d MMM", Locale("tr")).format(Date(c.expiresAtMillis)) else "süresiz"
                    val closed = c.expiresAtMillis in 1..System.currentTimeMillis()
                    val full = c.usedCount >= c.maxUses
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                c.code,
                                style = Console.Subtitle.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).clickable { copyToClipboard(context, c.code) },
                                maxLines = 1
                            )
                            when {
                                closed -> Tag("kapalı", fg = Console.InkSecondary, bg = Console.Grid)
                                full -> Tag("doldu", fg = Console.WarningText, bg = Console.WarningSoft)
                                else -> Tag("açık", fg = Console.GoodText, bg = Console.GoodSoft)
                            }
                        }
                        Text("$reward · $until", style = Console.Small)
                        if (c.source.isNotBlank()) Text(c.source, style = Console.Small.copy(color = Console.AccentInk), maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UsageBar(c.usedCount, c.maxUses, Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text("${c.usedCount}/${c.maxUses}", style = Console.Label)
                        }
                        run {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                                // a code that is over: the line to paste under the video, one tap
                                CouponStats.closingComment(c, System.currentTimeMillis())?.let { line ->
                                    ConsoleButton("Yorum metni", { copyToClipboard(context, line, "Yorum metni kopyalandı") }, height = 30.dp, style = ConsoleButtonStyle.Tonal)
                                }
                                if (c.usedCount > 0) {
                                    ConsoleButton("Kullananlar (${c.usedCount})", { viewModel.showRedeemers(c.code) }, height = 30.dp, style = ConsoleButtonStyle.Secondary)
                                }
                                if (!closed && !full) {
                                    ConsoleButton("Kapat", { viewModel.close(c.code) }, height = 30.dp, style = ConsoleButtonStyle.DangerSoft)
                                }
                                // every code can be deleted: this is what frees its name to be made again
                                ConsoleButton("Sil", { viewModel.askDelete(c.code) }, enabled = !state.deleting, height = 30.dp, style = ConsoleButtonStyle.DangerSoft)
                            }
                        }
                        state.redeemers?.takeIf { it.code == c.code }?.let { r ->
                            Text(
                                r.names.joinToString(", ").ifEmpty { "-" } +
                                    (r.newPlayers?.let { "\n$it yeni oyuncu (gece özetine göre, bugün hariç)" } ?: ""),
                                style = Console.Small.copy(color = Console.Ink),
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Console.SurfaceAlt)
                                    .clickable { viewModel.hideRedeemers() }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    state.pendingDelete?.let { p ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text(if (p.code != null) "${p.code} silinsin mi?" else "Tüm kodlar silinsin mi?") },
            text = {
                Text(
                    if (p.code != null) "Kod ve kimlerin kullandığı kaydı silinir. Aynı kodu sonra yeniden oluşturabilirsin; onu daha önce kullananlar yeniden kullanabilir."
                    else "Bütün kodlar (açık olanlar ve listede görünmeyenler dahil) ile kullanım kayıtları silinir. Bu geri alınamaz. Çok sayıda kayıt varsa her kayıt bir Firestore okuması sayılır ve günlük ücretsiz kotadan (50 bin) yer; bir seferde en fazla 1000 kod silinir, kalanlar için işlemi tekrarla."
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = viewModel::confirmDelete) { Text("Sil", color = Console.Critical) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = viewModel::cancelDelete) { Text("Vazgeç") } }
        )
    }
}

/** How much of a coupon is used: a thin bar, accent while there is room, grey once full. */
@Composable
private fun UsageBar(used: Int, max: Int, modifier: Modifier = Modifier) {
    val f = if (max <= 0) 0f else (used.toFloat() / max).coerceIn(0f, 1f)
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Console.Grid)) {
        Box(Modifier.fillMaxWidth(f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (f >= 1f) Console.InkMuted else Console.Accent))
    }
}

/** A freshly made code, big and monospaced, with a copy button: the line that gets pasted into a message. */
@Composable
private fun CodeChip(code: String, onCopy: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(Console.ControlCorner))
            .background(Console.AccentSoft)
            .clickable(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(code, style = Console.Title.copy(fontFamily = FontFamily.Monospace, color = Console.AccentInk, letterSpacing = 1.sp), modifier = Modifier.weight(1f))
        Icon(Icons.Filled.ContentCopy, contentDescription = "Kopyala", tint = Console.AccentInk, modifier = Modifier.size(18.dp))
    }
}

private fun copyToClipboard(context: Context, text: String, message: String = "Kopyalandı: $text") {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Karalak kuponu", text))
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
