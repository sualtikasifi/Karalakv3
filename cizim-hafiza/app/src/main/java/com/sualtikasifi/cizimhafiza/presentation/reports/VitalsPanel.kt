package com.sualtikasifi.cizimhafiza.presentation.reports

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ChartPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleEmpty
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSection
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSkeleton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.LineChart
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.StatTile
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

data class RateDay(val d: String, val rate: Double?, val perceived: Double?, val users: Long?)

data class VitalIssueRow(
    val id: String,
    val type: String,
    val cause: String,
    val location: String,
    val reports: Long,
    val users: Long,
    val lastAt: Long,
    val firstVersion: String,
    val lastVersion: String,
    val apiLevels: String,
    val uri: String,
    val filed: Long?
)

data class VitalsSummary(
    val lastRunAt: Long = 0,
    val account: String = "",
    val setupNeeded: Boolean = false,
    val setupError: String = "",
    val crashDays: List<RateDay> = emptyList(),
    val anrDays: List<RateDay> = emptyList(),
    val crash: Double? = null,
    val anr: Double? = null,
    val issues: List<VitalIssueRow> = emptyList(),
    val window: String = "7d",
    val errors: List<String> = emptyList()
)

/** Reading vitals/summary (functions/src/playVitals.ts). */
object VitalsModel {
    const val SUMMARY = "vitals/summary"
    /** Google's bad-behaviour thresholds (28 days, the share of daily users who saw it). */
    const val CRASH_LIMIT = 0.0109
    const val ANR_LIMIT = 0.0047

    private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
    private fun Any?.num(): Double? = (this as? Number)?.toDouble()
    private fun Any?.text(): String = this as? String ?: ""

    private fun days(part: Any?): List<RateDay> = ((part as? Map<*, *>)?.get("days") as? List<*>).orEmpty().mapNotNull { e ->
        val m = e as? Map<*, *> ?: return@mapNotNull null
        RateDay(m["d"].text(), m["rate"].num(), m["perceived"].num(), (m["users"] as? Number)?.toLong())
    }

    fun summary(d: Map<String, Any?>?): VitalsSummary {
        if (d == null) return VitalsSummary()
        val setup = d["setup"] as? Map<*, *>
        return VitalsSummary(
            lastRunAt = d["lastRunAt"].long(), account = d["account"].text(),
            setupNeeded = setup?.get("needed") == true, setupError = setup?.get("error").text(),
            crashDays = days(d["crash"]), anrDays = days(d["anr"]),
            crash = (d["crash"] as? Map<*, *>)?.get("latest").num(), anr = (d["anr"] as? Map<*, *>)?.get("latest").num(),
            issues = (d["issues"] as? List<*>).orEmpty().mapNotNull { e ->
                val m = e as? Map<*, *> ?: return@mapNotNull null
                VitalIssueRow(
                    id = m["id"].text(), type = m["type"].text(), cause = m["cause"].text(), location = m["location"].text(),
                    reports = m["reports"].long(), users = m["users"].long(), lastAt = m["lastAt"].long(),
                    firstVersion = m["firstVersion"].text(), lastVersion = m["lastVersion"].text(), apiLevels = m["apiLevels"].text(),
                    uri = m["uri"].text(), filed = (m["filed"] as? Number)?.toLong()
                )
            },
            window = d["window"].text().ifBlank { "7d" },
            errors = (d["errors"] as? List<*>).orEmpty().mapNotNull { it as? String }
        )
    }

    /** 0.0109 → "%1,09". */
    fun pct(x: Double?): String = if (x == null) "—" else "%" + String.format(Locale("tr"), "%.2f", x * 100)

    /** The perceived rate a day, in percent, for the chart. */
    fun chart(days: List<RateDay>): List<ChartPoint> = days.filter { it.perceived != null }.map {
        ChartPoint(it.d.takeLast(5).replace("-", "."), (it.perceived ?: 0.0) * 100)
    }
}

data class VitalsState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val summary: VitalsSummary = VitalsSummary(),
    val fileIssues: Boolean = true,
    val message: String? = null,
    val error: String? = null
)

@HiltViewModel
class VitalsViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val admin: PlayerAdmin
) : ViewModel() {
    private val _state = MutableStateFlow(VitalsState())
    val state: StateFlow<VitalsState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val summary = async { firestore.document(VitalsModel.SUMMARY).get(Source.SERVER).await() }
                    val settings = async { firestore.document(PlayReviewsModel.SETTINGS).get(Source.SERVER).await() }
                    summary.await() to settings.await()
                }
            }.onSuccess { (summary, settings) ->
                _state.update {
                    it.copy(loaded = true, loading = false, summary = VitalsModel.summary(summary.data), fileIssues = settings.getBoolean("fileIssues") != false)
                }
            }.onFailure { e -> _state.update { it.copy(loaded = true, loading = false, error = e.message ?: "Okunamadı") } }
        }
    }

    fun setFileIssues(on: Boolean) {
        _state.update { it.copy(fileIssues = on, message = null, error = null) }
        viewModelScope.launch {
            runCatching {
                admin.audited("vitals-issues", if (on) "on" else "off", "") { batch ->
                    batch.set(
                        firestore.document(PlayReviewsModel.SETTINGS),
                        mapOf("fileIssues" to on, "updatedAt" to System.currentTimeMillis()), SetOptions.merge()
                    )
                }
            }.onSuccess {
                _state.update { it.copy(message = if (on) "Ağır çökmeler için GitHub kaydı açılacak." else "GitHub kaydı açılmayacak.") }
            }.onFailure { e -> _state.update { it.copy(fileIssues = !on, error = e.message ?: "Kaydedilemedi") } }
        }
    }
}

private fun vitalsTime(millis: Long): String =
    if (millis <= 0L) "—" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(millis))

@Composable
internal fun VitalsPanel(viewModel: VitalsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.load() }
    val s = state.summary

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Console.Gap)
    ) {
        state.error?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Error) }
        state.message?.let { ConsoleNotice(it, kind = noticeKindOf(it)) }
        if (!state.loaded) {
            ConsoleSkeleton(rows = 3, rowHeight = 100.dp)
            return@Column
        }
        if (s.lastRunAt == 0L) {
            ConsoleNotice("Çökme verisi henüz okunmadı: iş her gece 03:53'te çalışır. Hemen denemek için GitHub > Actions > League scheduled tasks > Run workflow > play-vitals.", kind = NoticeKind.Info)
        }
        if (s.setupNeeded) {
            PlaySetupCard(
                title = "Play çökme verisi için kurulum",
                account = s.account,
                steps = listOf(
                    "Google Cloud Console'da servis hesabının projesinde \"Google Play Developer Reporting API\"yi etkinleştir.",
                    "Play Console > Kullanıcılar ve izinler'de servis hesabına (yorumlar için davet ettiysen aynı hesap) \"Uygulama bilgilerini görüntüle\" iznini ver.",
                    "Ertesi gece çökme ve ANR oranları buraya gelir."
                ),
                error = s.setupError
            )
        }
        s.errors.forEach { ConsoleNotice("Son çalışmada: ${it.take(200)}", kind = NoticeKind.Warning) }
        Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
            StatTile(
                "Çökme (28 gün)", VitalsModel.pct(s.crash), modifier = Modifier.weight(1f),
                changeCaption = "sınır ${VitalsModel.pct(VitalsModel.CRASH_LIMIT)}",
                trend = s.crashDays.mapNotNull { it.perceived?.toFloat() }.takeIf { it.size >= 2 },
                trendColor = if ((s.crash ?: 0.0) > VitalsModel.CRASH_LIMIT) Console.Critical else Console.Good
            )
            StatTile(
                "ANR (28 gün)", VitalsModel.pct(s.anr), modifier = Modifier.weight(1f),
                changeCaption = "sınır ${VitalsModel.pct(VitalsModel.ANR_LIMIT)}",
                trend = s.anrDays.mapNotNull { it.perceived?.toFloat() }.takeIf { it.size >= 2 },
                trendColor = if ((s.anr ?: 0.0) > VitalsModel.ANR_LIMIT) Console.Critical else Console.Good
            )
        }
        if ((s.crash ?: 0.0) > VitalsModel.CRASH_LIMIT || (s.anr ?: 0.0) > VitalsModel.ANR_LIMIT) {
            ConsoleNotice(
                "Google'ın sınırı aşıldı: sürerse Play mağaza sayfasında uyarı gösterir ve uygulamayı aramalarda geri plana atabilir. En çok oyuncuyu etkileyen hatadan başla.",
                kind = NoticeKind.Error
            )
        }
        val crashChart = VitalsModel.chart(s.crashDays)
        if (crashChart.size >= 2) {
            ConsoleSection("Günlük çökme oranı", subtitle = "Oyuncuların gördüğü çökmeler, günlük kullanıcıların yüzdesi") {
                LineChart(crashChart, color = Console.Critical, height = 150.dp, format = { String.format(Locale("tr"), "%%%.2f", it) })
            }
        }
        val anrChart = VitalsModel.chart(s.anrDays)
        if (anrChart.size >= 2) {
            ConsoleSection("Günlük ANR oranı", subtitle = "Uygulamanın yanıt vermediği anlar") {
                LineChart(anrChart, color = Console.Warning, height = 150.dp, format = { String.format(Locale("tr"), "%%%.2f", it) })
            }
        }
        ConsoleSection(
            "En çok etkileyen hatalar",
            subtitle = "${if (s.window == "24h") "Son 24 saat" else "Son 7 gün"} · son okuma ${vitalsTime(s.lastRunAt)}",
            trailing = { ConsoleIconButton(Icons.Filled.Refresh, contentDescription = "Yenile", onClick = viewModel::load, enabled = !state.loading) }
        ) {
            if (s.issues.isEmpty()) {
                ConsoleEmpty(Icons.Filled.BugReport, title = "Kayıtlı hata yok", body = "Play bu dönemde çökme ya da ANR bildirmedi.")
            }
            s.issues.forEachIndexed { i, issue ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Console.Grid))
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (issue.type == "ANR") Tag("ANR", fg = Console.WarningText, bg = Console.WarningSoft) else Tag("Çökme", fg = Console.Critical, bg = Console.CriticalSoft)
                        Tag("${issue.users} oyuncu · ${issue.reports} rapor")
                        issue.filed?.let { Tag("GitHub #$it", fg = Console.Blue, bg = Console.BlueSoft) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(issue.cause.ifBlank { "Nedeni bilinmiyor" }, style = Console.Subtitle.copy(fontSize = 13.5.sp))
                    if (issue.location.isNotBlank()) Text(issue.location, style = Console.Small, maxLines = 3)
                    val meta = listOfNotNull(
                        issue.lastVersion.takeIf { it.isNotBlank() }?.let { v -> if (issue.firstVersion.isNotBlank() && issue.firstVersion != v) "sürüm ${issue.firstVersion}→$v" else "sürüm $v" },
                        issue.apiLevels.takeIf { it.isNotBlank() }?.let { "API $it" },
                        issue.lastAt.takeIf { it > 0 }?.let { "son ${vitalsTime(it)}" }
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = Console.Small.copy(color = Console.InkMuted))
                    if (issue.uri.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.weight(1f))
                            Text("Play Console'da aç", style = Console.Small.copy(color = Console.Blue))
                            Spacer(Modifier.width(2.dp))
                            ConsoleIconButton(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Play Console'da aç", onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(issue.uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            })
                        }
                    }
                }
            }
        }
        ConsoleCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            ConsoleSwitchRow(
                "Ağır çökmeler için GitHub kaydı", state.fileIssues, viewModel::setFileIssues,
                subtitle = "Birden çok oyuncuyu etkileyen yeni bir çökme ya da ANR gece GitHub'da kayıt olarak açılır (gecede en çok 2, her hata için bir kez). " +
                    "Depo herkese açık: kayıtta yalnız hatanın yeri ve sayılar olur, oyuncu bilgisi olmaz."
            )
        }
    }
}
