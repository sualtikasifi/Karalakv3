package com.sualtikasifi.cizimhafiza.presentation.reports

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.notifications.DeveloperAlerts
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSkeleton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import com.sualtikasifi.cizimhafiza.presentation.reports.console.humanize
import com.sualtikasifi.cizimhafiza.presentation.reports.console.noticeKindOf
import com.sualtikasifi.cizimhafiza.util.PlayerAdmin
import dagger.hilt.android.lifecycle.HiltViewModel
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

/** One phone on the alert list (adminDevices). */
data class AlertPhone(val id: String, val name: String, val alerts: Boolean, val digest: Boolean, val updatedAt: Long)

/** One line of the server's alert log (adminAlerts/state.log, newest first). */
data class AlertLogRow(
    val at: Long,
    val key: String,
    val title: String,
    val body: String,
    val tab: String,
    val digest: Boolean,
    val sent: Int,
    val error: String
)

/** Reading what the alert jobs (functions/src/adminAlerts.ts, the worker's watchGithub) leave for the panel. */
object AlertLog {
    const val STATE = "adminAlerts/state"

    private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
    private fun Any?.text(): String = this as? String ?: ""

    /** Pure: the stored log → rows, newest first; anything that is not an entry is skipped. */
    fun parse(raw: Any?): List<AlertLogRow> = (raw as? List<*>).orEmpty().mapNotNull { e ->
        val m = e as? Map<*, *> ?: return@mapNotNull null
        AlertLogRow(
            at = m["at"].long(), key = m["key"].text(), title = m["title"].text(), body = m["body"].text(), tab = m["tab"].text(),
            digest = m["digest"] == true, sent = m["sent"].long().toInt(), error = m["error"].text()
        )
    }.sortedByDescending { it.at }

    /** Pure: the signed-up phones, this one first, then the most recently updated. */
    fun phones(docs: List<Pair<String, Map<String, Any?>>>, thisId: String): List<AlertPhone> = docs.map { (id, d) ->
        AlertPhone(id, d["name"].text().ifBlank { "Telefon" }, d["alerts"] == true, d["digest"] == true, d["updatedAt"].long())
    }.sortedWith(compareByDescending<AlertPhone> { it.id == thisId }.thenByDescending { it.updatedAt })

    /** The panel page an alert opens, when it is one this panel has. */
    fun tabOf(name: String): ReportsTab? = ReportsTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** What became of an alert, in a few words. */
    fun outcome(row: AlertLogRow): String = when {
        row.error.isNotBlank() -> "gönderilemedi: ${row.error.take(80)}"
        row.sent == 0 -> "kayıtlı telefon yoktu"
        else -> "${row.sent} telefona gitti"
    }

    /** What a phone gets, in a few words. */
    fun receives(p: AlertPhone): String = when {
        p.alerts && p.digest -> "anlık uyarılar + sabah özeti"
        p.alerts -> "yalnız anlık uyarılar"
        p.digest -> "yalnız sabah özeti"
        else -> "ikisi de kapalı"
    }
}

data class AlertsState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val thisId: String = "",
    val phones: List<AlertPhone> = emptyList(),
    val log: List<AlertLogRow> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null
) {
    val thisPhone: AlertPhone? get() = phones.firstOrNull { it.id == thisId }
}

/** The "Telefon uyarıları" page: this phone's sign-up and switches, the other signed-up phones, and what was sent lately. */
@HiltViewModel
class AlertsViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val alerts: DeveloperAlerts,
    private val admin: PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(AlertsState())
    val state: StateFlow<AlertsState> = _state.asStateFlow()

    fun load() {
        if (_state.value.loading) return
        val thisId = alerts.deviceId()
        _state.update { it.copy(loading = true, error = null, thisId = thisId) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val phones = async { firestore.collection(DeveloperAlerts.DEVICES).limit(20).get(Source.SERVER).await().documents }
                    val log = async { firestore.document(AlertLog.STATE).get(Source.SERVER).await() }
                    phones.await() to log.await()
                }
            }.onSuccess { (phones, log) ->
                _state.update {
                    it.copy(
                        loaded = true, loading = false,
                        phones = AlertLog.phones(phones.map { d -> d.id to (d.data ?: emptyMap()) }, thisId),
                        log = AlertLog.parse(log.get("log"))
                    )
                }
            }.onFailure { e -> _state.update { it.copy(loaded = true, loading = false, error = e.message ?: "Okunamadı") } }
        }
    }

    /** Signs this phone up, or changes what it gets. */
    fun signUp(alertsOn: Boolean, digestOn: Boolean) =
        act(if (_state.value.thisPhone == null) "Bu telefon kaydedildi. Bir test uyarısıyla deneyebilirsin." else "Kaydedildi.") {
            alerts.signUp(alertsOn, digestOn).getOrThrow()
        }

    fun remove(phone: AlertPhone) = act("${phone.name} listeden çıkarıldı.") {
        if (phone.id == _state.value.thisId) alerts.leave().getOrThrow()
        else firestore.collection(DeveloperAlerts.DEVICES).document(phone.id).delete().await()
    }

    /** One alert to this phone through the server (the worker runs the panel's commands every five minutes). */
    fun sendTest() = act("Test uyarısı sıraya alındı: birkaç dakika içinde bu telefona gelir; dokununca bu sayfa açılır.") {
        val id = _state.value.thisId
        admin.audited("alert-test", id.take(8), "test uyarısı") { batch ->
            batch.set(
                firestore.collection("adminCommands").document(),
                mapOf("type" to "admin_test", "deviceId" to id, "by" to admin.reviewer, "createdAt" to FieldValue.serverTimestamp())
            )
        }
    }

    private fun act(success: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, error = null) }
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess {
                    _state.update { it.copy(busy = false, message = success) }
                    load()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = e.message ?: "Yapılamadı") } }
        }
    }
}

private fun stampOf(millis: Long): String =
    if (millis <= 0L) "—" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(millis))

@Composable
internal fun AlertsPanel(onOpenTab: (ReportsTab) -> Unit, viewModel: AlertsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.load() }
    // read on every pass: coming back from the system settings redraws the page
    val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Console.Gap)
    ) {
        state.error?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Error) }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (!state.loaded) {
            ConsoleSkeleton(rows = 3, rowHeight = 88.dp)
            return@Column
        }
        val me = state.thisPhone
        ConsoleSection("Bu telefon", subtitle = DeveloperAlerts.deviceName()) {
            Spacer(Modifier.height(8.dp))
            if (!permitted) {
                ConsoleNotice("Bildirim izni kapalı: uyarılar gelse de görünmez.", kind = NoticeKind.Warning)
                Spacer(Modifier.height(8.dp))
                ConsoleSecondaryButton("Bildirim ayarlarını aç", onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            if (me == null) {
                Text(
                    "Bu telefon uyarı almıyor. Kaydedince sunucu bir sorun gördüğünde buraya bildirim gönderir, her sabah da dünün özetini.",
                    style = Console.Small
                )
                Spacer(Modifier.height(10.dp))
                ConsoleButton(
                    "Bu telefona uyarı gönderilsin", onClick = { viewModel.signUp(alertsOn = true, digestOn = true) },
                    modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.NotificationsActive, enabled = !state.busy, loading = state.busy
                )
            } else {
                ConsoleSwitchRow(
                    "Anlık uyarılar", me.alerts, { viewModel.signUp(alertsOn = it, digestOn = me.digest) },
                    subtitle = "Bir iş hata verince ya da durunca, onay kuyruğu 50 turu ya da şikayetler 10'u geçince, ekonomi bekçisi bir şey bulunca",
                    enabled = !state.busy
                )
                ConsoleSwitchRow(
                    "Sabah özeti", me.digest, { viewModel.signUp(alertsOn = me.alerts, digestOn = it) },
                    subtitle = "Her sabah 09:47 civarı: dünün oyuncuları, oyunları, reklam geliri, bekleyen işler",
                    enabled = !state.busy
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConsoleSecondaryButton(
                        "Test uyarısı", onClick = viewModel::sendTest, modifier = Modifier.weight(1f),
                        enabled = !state.busy, icon = Icons.AutoMirrored.Filled.Send
                    )
                    ConsoleButton(
                        "Kaydı sil", onClick = { viewModel.remove(me) }, modifier = Modifier.weight(1f),
                        enabled = !state.busy, style = ConsoleButtonStyle.DangerSoft
                    )
                }
            }
        }
        ConsoleNotice(
            "Gece 00:00–08:00 arası uyarılar bekletilir, sabah gelir. Aynı sorun için kısa sürede ikinci bildirim gelmez. " +
                "GitHub'daki zamanlanmış işler durursa Cloudflare işçisi haber verir.",
            kind = NoticeKind.Info
        )
        ConsoleSection("Kayıtlı telefonlar", subtitle = "${state.phones.size} telefon") {
            if (state.phones.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Henüz kayıtlı telefon yok.", style = Console.Small)
            }
            state.phones.forEach { p ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (p.id == state.thisId) " · bu telefon" else "", style = Console.Subtitle.copy(fontSize = 13.5.sp))
                        Text("${AlertLog.receives(p)} · ${stampOf(p.updatedAt)}", style = Console.Small)
                    }
                    if (p.id != state.thisId) {
                        ConsoleIconButton(Icons.Filled.Close, contentDescription = "Listeden çıkar", onClick = { viewModel.remove(p) }, enabled = !state.busy)
                    }
                }
            }
        }
        ConsoleSection(
            "Son uyarılar", subtitle = "Sunucunun gönderdiği son 50 uyarı",
            trailing = { ConsoleIconButton(Icons.Filled.Refresh, contentDescription = "Yenile", onClick = viewModel::load, enabled = !state.loading) }
        ) {
            if (state.log.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Henüz uyarı gönderilmedi. Her şey yolundaysa burası boş kalır.", style = Console.Small)
            }
            state.log.forEachIndexed { i, row ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Console.Grid))
                val tab = AlertLog.tabOf(row.tab)
                AlertLogItem(row, onOpen = tab?.let { t -> { onOpenTab(t) } })
            }
        }
    }
}

@Composable
private fun AlertLogItem(row: AlertLogRow, onOpen: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Console.ControlCorner))
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (row.digest) Tag("Özet", fg = Console.Blue, bg = Console.BlueSoft) else Tag("Uyarı", fg = Console.WarningText, bg = Console.WarningSoft)
            Spacer(Modifier.width(8.dp))
            Text(stampOf(row.at), style = Console.Small)
            Spacer(Modifier.weight(1f))
            Text(
                AlertLog.outcome(row),
                style = Console.Small.copy(color = if (row.error.isNotBlank()) Console.Critical else Console.InkMuted),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(row.title, style = Console.Subtitle.copy(fontSize = 13.5.sp))
        if (row.body.isNotBlank()) Text(row.body, style = Console.Small, maxLines = 8)
    }
}
