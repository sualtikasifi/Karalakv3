package com.sualtikasifi.cizimhafiza.presentation.reports.console

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The panel's front page: what needs a look, what is waiting for a decision, and the special days coming up
 * (each one a tap away from an event plan). Every figure and chart lives in the statistics page.
 */
@Composable
fun DashboardPanel(
    onOpenQueue: () -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenStats: () -> Unit,
    onPlanEvent: (SpecialDay) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val st by viewModel.state.collectAsState()
    val s = st.series
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Console.Gap),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // the chat with the panel's model comes first: ask, teach it, plan the ad side together
        item { PanoChatCard() }
        // the screen's name is in the header; here only the day, and a way to read it all again
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale("tr"))),
                    style = Console.Label,
                    modifier = Modifier.weight(1f)
                )
                if (st.loading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Console.Accent)
                else ConsoleIconButton(Icons.Filled.Refresh, "Yenile", viewModel::refresh, size = 32.dp)
            }
        }
        if (st.loading && s == null) {
            item { ConsoleSkeleton(rows = 2, rowHeight = 88.dp) }
        }
        // what needs a look today, red ones first; a tap goes to the place that fixes it
        val alerts = DashboardAlerts.compute(s, st.pendingQueue, st.openReports, st.jobs, System.currentTimeMillis())
        // keyed by position: two jobs that failed give two alerts with the same title, and a repeated key crashes the list
        alerts.forEachIndexed { i, a ->
            item(key = "alert-$i") {
                AlertCard(a) {
                    when (a.target) {
                        "queue" -> onOpenQueue()
                        "stats" -> onOpenStats()
                        else -> onOpenTool(a.target)
                    }
                }
            }
        }
        if (st.failed && s == null) {
            item {
                ConsoleNotice("İstatistikler okunamadı. Bu cihaz geliştirici hesabıyla giriş yapmamış olabilir ya da internet yok.", kind = NoticeKind.Warning)
            }
        }
        item {
            SectionHeader("Bekleyen işler")
            ConsoleCard(Modifier.fillMaxWidth(), padding = 4.dp) {
                WorkRow(Icons.Filled.Inbox, "Onay kuyruğu", "Hızlı Eşleş'e girmeyi bekleyen turlar", st.pendingQueue, onOpenQueue)
                WorkRow(Icons.Filled.Today, "Günlük meydan okuma", "İncelenecek günlük denemeler", st.pendingDaily) { onOpenTool("daily") }
                WorkRow(Icons.Filled.Flag, "Çizim şikayetleri", "Oyuncuların bildirdiği çizimler", st.openReports) { onOpenTool("reports") }
                WorkRow(Icons.Filled.Style, "Okunmamış geri bildirim", "Öneri ve şikayetler", st.unseenFeedback?.toLong()) { onOpenTool("feedback") }
            }
        }
        item {
            SectionHeader("Yaklaşan özel günler", subtitle = "Dokun: yapay zeka etkinlik planı hazırlasın")
        }
        st.special.take(5).forEach { day ->
            item {
                ConsoleCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = { onPlanEvent(day) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Console.AccentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(day.date.dayOfMonth.toString(), style = Console.Subtitle.copy(color = Console.Accent, fontWeight = FontWeight.Bold))
                                Text(day.date.format(DateTimeFormatter.ofPattern("MMM", Locale("tr"))), style = Console.Tick.copy(color = Console.Accent))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(day.name + if (day.estimated) " (tahmini)" else "", style = Console.Subtitle)
                            Text(day.angle, style = Console.Small, maxLines = 2)
                        }
                        Spacer(Modifier.width(8.dp))
                        val left = day.daysLeft()
                        Tag(if (left == 0L) "bugün" else "$left gün", fg = if (left <= 14) Console.Accent else Console.InkSecondary, bg = if (left <= 14) Console.AccentSoft else Console.Grid)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Console.Accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Etkinlik planı hazırla", style = Console.Label.copy(color = Console.Accent))
                    }
                }
            }
        }
    }
}

/** One warning on the front page: a tinted card with what is wrong, a tap away from where it is dealt with. */
@Composable
private fun AlertCard(alert: DashAlert, onClick: () -> Unit) {
    val critical = alert.level == AlertLevel.Critical
    val fg = if (critical) Console.Critical else Console.WarningText
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Console.CardCorner))
            .background(if (critical) Console.CriticalSoft else Console.WarningSoft)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(alert.title, style = Console.Subtitle.copy(color = fg))
            Text(alert.body, style = Console.Small.copy(color = Console.Ink))
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = fg)
    }
}

@Composable
private fun WorkRow(icon: ImageVector, title: String, subtitle: String, count: Long?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Console.InkSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Console.Subtitle)
            Text(subtitle, style = Console.Small)
        }
        when {
            count == null -> Text("—", style = Console.Small)
            count > 0 -> Tag(count.toString(), fg = androidx.compose.ui.graphics.Color.White, bg = Console.Accent)
            else -> Tag("0", fg = Console.GoodText, bg = Console.GoodSoft)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Console.InkMuted)
    }
}


/**
 * How players reach the rune map and their first rune over the last seven days (the RuneFunnel counters): map opens and
 * where they came from, the mascot's offer and how many took it, first runes with and without the guide, and every rune
 * level bought.
 */
@Composable
internal fun RuneFunnelCard(s: DaySeries) {
    val week = (s.size - 7 until s.size)
    fun sum(key: String, prefix: Boolean = false) = s.sumOf(week) { s.count(it, key, prefix) }
    val opens = sum("rune__open__", prefix = true)
    val sources = listOf(
        Triple("Tabela", sum("rune__open__chip"), Console.Accent),
        Triple("Maskot", sum("rune__open__mascot"), Console.Blue),
        Triple("Teklif", sum("rune__open__prompt"), Console.Violet),
        Triple("Tur", sum("rune__open__tour"), Console.Teal)
    )
    val shown = sum("rune__prompt__shown")
    val tapped = sum("rune__prompt__tapped")
    val guided = sum("rune__first__guided")
    val self = sum("rune__first__self")
    val bought = sum("rune__bought__count")
    ConsoleCard(Modifier.fillMaxWidth()) {
        SectionHeader("Rün hunisi", subtitle = "Son 7 gün · rünler ne kadar fark ediliyor")
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Console.ControlCorner)).background(Console.SurfaceAlt).padding(vertical = 10.dp)) {
            FunnelFigure("Harita açılışı", Console.compact(opens.toDouble()), Modifier.weight(1f))
            FunnelFigure("İlk rün", Console.compact((guided + self).toDouble()), Modifier.weight(1f))
            FunnelFigure("Rün alımı", Console.compact(bought.toDouble()), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Text("Açılışlar nereden", style = Console.Label)
        Spacer(Modifier.height(6.dp))
        // one bar split by source, then the legend with the numbers
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Console.Grid)) {
            if (opens > 0) sources.filter { it.second > 0 }.forEach { (_, n, color) ->
                Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(color))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            sources.forEach { (name, n, color) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                    Spacer(Modifier.width(4.dp))
                    Text("$name $n", style = Console.Small.copy(fontSize = 11.sp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Maskot teklifi: $shown gösterildi · $tapped dokunuldu" + if (shown > 0) " (${Console.percent(tapped.toDouble() / shown)})" else "",
            style = Console.Small.copy(color = Console.Ink)
        )
        Text("İlk rün: $guided rehberle · $self kendiliğinden", style = Console.Small.copy(color = Console.Ink))
    }
}

/**
 * Where the Firestore reads go over the last seven days (the `rd__` counters, see ReadMeter): each source's share of the
 * reads the app counted. Only players on a version that counts are in it, and cache hits are not reads, so set the total
 * against the Usage tab in the Firebase console: what is missing there is read by sources that are not counted.
 */
@Composable
internal fun ReadsCard(s: DaySeries) {
    val week = (s.size - 7 until s.size)
    val rows = com.sualtikasifi.cizimhafiza.util.ReadMeter.Source.entries
        .map { it to s.sumOf(week) { d -> s.count(d, com.sualtikasifi.cizimhafiza.util.ReadMeter.PREFIX + it.key) } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
    val total = rows.sumOf { it.second }
    ConsoleCard(Modifier.fillMaxWidth()) {
        SectionHeader("Okuma dağılımı", subtitle = "Son 7 gün · uygulamanın saydığı Firestore okumaları")
        if (total == 0L) {
            Text("Henüz sayılmış okuma yok. Sayaç, bu sürümü kullanan oyuncular uygulamayı açıp kapattıkça dolar.", style = Console.Small)
            return@ConsoleCard
        }
        Text("${Console.compact(total.toDouble())} okuma sayıldı", style = Console.Value.copy(fontSize = 18.sp))
        Spacer(Modifier.height(10.dp))
        rows.forEach { (source, n) ->
            val share = n.toDouble() / total
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(source.label, style = Console.Body, modifier = Modifier.weight(1f))
                Text(Console.compact(n.toDouble()) + "  " + Console.percent(share), style = Console.Subtitle)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Console.Grid)) {
                Box(Modifier.fillMaxWidth(share.toFloat().coerceIn(0.01f, 1f)).fillMaxHeight().background(Console.Accent))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Yalnızca sayaçlı sürümdeki oyuncular. Önbellekten gelenler okuma sayılmaz. Toplamı Firebase konsolu → Firestore → Usage ile karşılaştır; aradaki fark sayılmayan kaynaklardır.",
            style = Console.Small
        )
    }
}

@Composable
private fun FunnelFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Console.Value.copy(fontSize = 18.sp))
        Text(label, style = Console.Small.copy(fontSize = 11.sp))
    }
}
