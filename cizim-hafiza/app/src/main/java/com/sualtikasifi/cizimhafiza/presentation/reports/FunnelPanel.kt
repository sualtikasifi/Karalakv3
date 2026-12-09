package com.sualtikasifi.cizimhafiza.presentation.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.DaySeries
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Meter
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.SectionHeader
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.console.SharedDaySeries
import com.sualtikasifi.cizimhafiza.presentation.reports.console.StatTile
import com.sualtikasifi.cizimhafiza.util.Funnel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class FunnelUiState(
    val days: Int = 7,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val series: DaySeries? = null
)

/** Reads the same shared statistics as İstatistik (one copy for the whole panel) and hands the funnel counters on. */
@HiltViewModel
class FunnelViewModel @Inject constructor(private val firestore: FirebaseFirestore) : ViewModel() {
    private val _state = MutableStateFlow(FunnelUiState())
    val state: StateFlow<FunnelUiState> = _state.asStateFlow()

    fun selectDays(days: Int) { _state.value = _state.value.copy(days = days); load() }
    fun refresh() = load(force = true)

    fun load(force: Boolean = false) {
        val days = _state.value.days
        _state.value = _state.value.copy(loading = true, failed = false)
        viewModelScope.launch {
            runCatching { SharedDaySeries.get(firestore, days, force) }
                .onSuccess { _state.value = FunnelUiState(days = days, series = it) }
                .onFailure { _state.value = _state.value.copy(loading = false, failed = true) }
        }
    }
}

private fun pct(x: Double?) = x?.let { String.format(Locale("tr"), "%%%.0f", it * 100) } ?: "—"

/**
 * Developer panel "Huni": where new players drop out, step by step (first open, tutorial, age and terms, first match, third
 * match), where visits end, which matches are left half-way, how long visits last, and the next-day / third-day / seventh-day
 * return. [onAskAi] opens the Assistant on its funnel report, which reads the same numbers.
 */
@Composable
fun FunnelPanel(onAskAi: () -> Unit, viewModel: FunnelViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { if (state.series == null && !state.loading) viewModel.load() }
    val s = state.series

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Console.Gap),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Her adım cihaz başına bir kez sayılır", style = Console.Label, modifier = Modifier.weight(1f))
                if (state.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Console.Accent)
                else ConsoleIconButton(Icons.Filled.Refresh, "Yenile", viewModel::refresh, size = 32.dp)
            }
            Spacer(Modifier.height(8.dp))
            Segmented(
                options = listOf("3" to "3 gün", "7" to "7 gün", "14" to "14 gün", "30" to "30 gün"),
                selected = state.days.toString(),
                onSelect = { viewModel.selectDays(it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            ConsoleButton("Yapay zekâyla yorumla", onAskAi, Modifier.fillMaxWidth(), icon = Icons.Filled.AutoAwesome)
        }
        if (state.failed) item { ConsoleNotice("Okunamadı. Geliştirici hesabıyla giriş yaptığından ve internet olduğundan emin ol.", kind = NoticeKind.Error) }
        if (s == null) {
            if (!state.failed) item { Row(Modifier.fillMaxWidth().padding(32.dp)) { CircularProgressIndicator(color = Console.Accent) } }
            return@LazyColumn
        }
        val c = Funnel.sum(s.counts)
        val rows = Funnel.rows(c)
        val worst = Funnel.biggestDrop(rows)
        fun avg(l: List<Double?>) = l.filterNotNull().takeIf { it.isNotEmpty() }?.average()

        if (rows.first().count == 0L) {
            item {
                ConsoleNotice(
                    "Bu aralıkta huni verisi yok. Sayaçlar, huniyi içeren sürümü yükleyen cihazlardan gelmeye başlar; eski sürümler bu verileri göndermez.",
                    kind = NoticeKind.Warning
                )
            }
        }
        item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("Yeni oyuncunun yolu", subtitle = "Çubuk: ilk açılışa göre. Kırmızı: en büyük kayıp.")
                rows.forEach { r ->
                    val bad = worst != null && r.step === worst.step
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.step.label, style = Console.Label, modifier = Modifier.weight(1f))
                        Text("${r.count}", style = Console.Value.copy(color = if (bad) Console.Critical else Console.Ink))
                    }
                    Spacer(Modifier.height(4.dp))
                    Meter(r.ofFirst?.toFloat() ?: 0f, color = if (bad) Console.Critical else Console.Accent)
                    Text(
                        "ilkten ${pct(r.ofFirst)}" + (r.ofPrevious?.let { " · öncekinden ${pct(it)}" } ?: "") + if (bad) " · en büyük kayıp" else "",
                        style = Console.Small.copy(color = if (bad) Console.Critical else Console.InkSecondary)
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Ertesi gün döndü", pct(avg(s.d1Return)), Modifier.weight(1f), changeCaption = "bir gün önce aktif olanlardan")
                StatTile("3. gün", pct(avg(s.d3Return)), Modifier.weight(1f), changeCaption = "7. gün: ${pct(avg(s.d7Return))}")
            }
        }
        val side = Funnel.BRANCHES.map { it to Funnel.branch(c, it.key) }.filter { it.second > 0 }
        if (side.isNotEmpty()) item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("Yan adımlar", subtitle = "Bazı oyuncuların yaptığı, yolu bağlamayan işler")
                side.forEach { (step, n) -> RowLine(step.label, "$n") }
            }
        }
        val exits = Funnel.exits(c)
        if (exits.isNotEmpty()) item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("Uygulama nerede bırakılıyor", subtitle = "Her ziyaretin son ekranı")
                val total = exits.sumOf { it.second }.toDouble()
                exits.take(8).forEach { (name, n) -> RowLine(name, "$n · ${pct(n / total)}") }
            }
        }
        val quits = Funnel.quits(c)
        if (quits.isNotEmpty()) item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("Yarım bırakılan maçlar", subtitle = "Sonuç ekranına varmadan çıkılan yer")
                quits.take(8).forEach { (name, n) -> RowLine(name, "$n") }
            }
        }
        val sessions = Funnel.sessions(c)
        if (sessions.sumOf { it.second } > 0) item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("Ziyaret süresi", subtitle = "Uygulama ekrandayken geçen süre")
                val total = sessions.sumOf { it.second }.toDouble()
                sessions.forEach { (label, n) ->
                    RowLine(label, "$n · ${pct(n / total)}")
                    Meter((n / total).toFloat())
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        val langs = Funnel.split(c, "first_open", "lang_")
        val versions = Funnel.split(c, "first_open", "v").filter { it.first.removePrefix("v").all(Char::isDigit) }
        if (langs.isNotEmpty() || versions.isNotEmpty()) item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                SectionHeader("İlk açılış kırılımı", subtitle = "Dile ve sürüm koduna göre yeni cihazlar")
                langs.forEach { (k, n) -> RowLine(k.removePrefix("lang_").uppercase(Locale.ROOT), "$n") }
                if (langs.isNotEmpty() && versions.isNotEmpty()) Spacer(Modifier.height(6.dp))
                versions.take(6).forEach { (k, n) -> RowLine("sürüm ${k.removePrefix("v")}", "$n") }
            }
        }
        item {
            ConsoleNotice(
                "Kişisel veri tutulmaz; yaşı belirsiz ya da 13 altı olabilecek oyuncular sayılmaz. Gün sınırı UTC.",
                kind = NoticeKind.Info
            )
        }
    }
}

@Composable
private fun RowLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Console.Label, modifier = Modifier.weight(1f))
        Text(value, style = Console.Label.copy(color = Console.Ink))
    }
}
