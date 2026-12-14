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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ChartPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ColumnChart
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.FunnelBars
import com.sualtikasifi.cizimhafiza.presentation.reports.console.FunnelRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.LineChart
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Meter
import com.sualtikasifi.cizimhafiza.presentation.reports.console.SectionHeader
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.console.StatTile
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Today
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NewPlayersCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ReadsCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.RuneFunnelCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ToolTile
import java.util.Locale

/**
 * Developer panel "İstatistik": players, opens, games and ads day by day, as charts. Touch a chart
 * to read a single day. Every number comes from AdminStats (see util/AdminStats.kt).
 */
@Composable
fun StatsPanel(viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { if (!state.loaded && !state.loading) viewModel.load() }
    val s = state.series
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = open != null) { open = null }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(com.sualtikasifi.cizimhafiza.presentation.reports.console.Console.Gap),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Gün sınırı UTC (Türkiye saatiyle 03:00)", style = Console.Label, modifier = Modifier.weight(1f))
                if (state.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Console.Accent)
                else com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton(Icons.Filled.Refresh, "Yenile", viewModel::refresh, size = 32.dp)
            }
            Spacer(Modifier.height(8.dp))
            Segmented(
                options = listOf("7" to "7 gün", "30" to "30 gün", "90" to "90 gün"),
                selected = state.days.toString(),
                onSelect = { viewModel.selectDays(it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (state.failed) {
            item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    Text("Okunamadı", style = Console.Subtitle)
                    Text("Geliştirici hesabıyla giriş yapıldığından ve internet olduğundan emin ol.", style = Console.Small)
                }
            }
        }
        if (s == null) {
            if (!state.failed) item { Row(Modifier.fillMaxWidth().padding(32.dp)) { CircularProgressIndicator(color = Console.Accent) } }
            return@LazyColumn
        }
        val all = s.days.indices
        val playerDays = s.players.sum()
        val avg = playerDays.toDouble() / s.size
        val games = s.sumOf(all) { s.games(it) }
        val opens = s.sumOf(all) { s.opens(it) }
        val req = s.sumOf(all) { s.adRequested(it) }
        val earned = s.sumOf(all) { s.adEarned(it) }
        val inters = s.sumOf(all) { s.interstitials(it) }
        val rev = s.sumOf(all) { s.revenueMicros(it) }
        val cur = s.currency()
        val tr = Locale("tr")
        // Filled in by the nightly roll-up; days it has not covered yet are skipped.
        val newDays = s.newPlayers.filterNotNull()
        val d1 = s.d1Return.filterNotNull()
        val d7 = s.d7Return.filterNotNull()
        val hasRetention = newDays.isNotEmpty() || d1.isNotEmpty()
        // Which modes the finished games came from, and how the tutorial ends.
        val byMode = HashMap<String, Long>()
        s.counts.forEach { day -> day.forEach { (k, v) -> if (k.startsWith("games__finished__")) byMode.merge(k.removePrefix("games__finished__"), v, Long::plus) } }
        val tutDone = s.sumOf(all) { s.counts[it]["tutorial__finished__count"] ?: 0L }
        val tutSkip = s.sumOf(all) { s.counts[it]["tutorial__skipped__count"] ?: 0L }
        val hasUsage = byMode.isNotEmpty() || tutDone + tutSkip > 0
        val shown = state.placements.filter { it.shown > 0 }
        val week = (s.size - 7 until s.size)
        val runeOpens = s.sumOf(week) { s.count(it, "rune__open__", true) }

        if (open == null) {
            // every figure is one button, like the tools: the name and the number it comes to, a tap opens the chart
            val tiles = buildList {
                if (s.size >= 2) add(StatEntry("today", Icons.Filled.Today, "Bugün", "${s.players[s.size - 1]} oyuncu · ${s.games(s.size - 1)} oyun", Console.Accent, Console.AccentSoft))
                add(StatEntry("players", Icons.Filled.People, "Aktif oyuncu", "günlük ort. ${Console.compact(avg)}", Console.Blue, Console.BlueSoft))
                add(StatEntry("games", Icons.Filled.SportsEsports, "Biten oyun", "toplam ${Console.compact(games.toDouble())}", Console.Teal, Console.TealSoft))
                add(StatEntry("opens", Icons.Filled.PhoneAndroid, "Uygulama açılışı", "toplam ${Console.compact(opens.toDouble())}", Console.Blue, Console.BlueSoft))
                if (hasRetention) add(StatEntry("retention", Icons.Filled.Repeat, "Yeni ve dönen", if (d1.isNotEmpty()) String.format(tr, "ertesi gün %%%.0f", d1.average() * 100) else "yeni ${newDays.sum()}", Console.Violet, Console.VioletSoft))
                add(StatEntry("newplayers", Icons.Filled.PersonAdd, "Yeni oyuncular", "bugünkü kurulumlar", Console.Violet, Console.VioletSoft))
                if (cur != null) add(StatEntry("revenue", Icons.Filled.Paid, "Reklam geliri", String.format(tr, "%.2f %s", rev / 1_000_000.0, cur), Console.Accent, Console.AccentSoft))
                add(StatEntry("rewarded", Icons.Filled.OndemandVideo, "Ödüllü reklamlar", if (req > 0) Console.percent(earned.toDouble() / req) + " izlendi" else "istek yok", Console.Accent, Console.AccentSoft))
                if (shown.isNotEmpty()) add(StatEntry("inter", Icons.Filled.Slideshow, "Geçiş reklamları", "$inters gösterim", Console.Accent, Console.AccentSoft))
                if (hasUsage) add(StatEntry("usage", Icons.Filled.BarChart, "Kullanım", "moda göre oyun, eğitim", Console.Teal, Console.TealSoft))
                add(StatEntry("reads", Icons.Filled.BarChart, "Okuma dağılımı", "7 gün · Firestore okumaları", Console.Accent, Console.AccentSoft))
                add(StatEntry("runes", Icons.Filled.Map, "Rün hunisi", "7 gün · $runeOpens harita açılışı", Console.Teal, Console.TealSoft))
            }
            tiles.chunked(2).forEach { pair ->
                item(key = "row-" + pair.first().key) {
                    // both buttons of a row as tall as the taller one
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                        pair.forEach { t ->
                            ToolTile(t.icon, t.title, t.sub, Modifier.weight(1f).fillMaxHeight(), tint = t.tint, tintSoft = t.soft, onClick = { open = t.key })
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            return@LazyColumn
        }

        item {
            val title = when (open) {
                "today" -> "Bugün"
                "players" -> "Aktif oyuncu"
                "games" -> "Biten oyun"
                "opens" -> "Uygulama açılışı"
                "retention" -> "Yeni ve dönen oyuncular"
                "newplayers" -> "Yeni oyuncular"
                "revenue" -> "Reklam geliri"
                "rewarded" -> "Ödüllü reklamlar"
                "inter" -> "Geçiş reklamları"
                "usage" -> "Kullanım"
                "reads" -> "Okuma dağılımı"
                else -> "Rün hunisi"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConsoleIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Geri", { open = null }, size = 32.dp)
                Spacer(Modifier.width(8.dp))
                Text(title, style = Console.Subtitle)
            }
        }
        when (open) {
            "today" -> if (s.size >= 2) {
                val t = s.size - 1
                val y = s.size - 2
                fun change(now: Long, before: Long): Double? = if (before <= 0L) null else (now - before).toDouble() / before
                val last7 = (s.size - 7 until s.size)
                val prev7 = (s.size - 14 until s.size - 7)
                val avg7 = s.sumOf(last7) { s.players[it] } / 7.0
                val avgPrev7 = if (prev7.first >= 0) s.sumOf(prev7) { s.players[it] } / 7.0 else 0.0
                val perPlayer = if (s.players[t] > 0) s.games(t).toDouble() / s.players[t] else 0.0
                val reqToday = s.adRequested(t)
                val earnedToday = s.adEarned(t)
                val revToday = s.revenueMicros(t)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
                        StatTile(
                            "Bugün oyuncu", Console.compact(s.players[t].toDouble()), Modifier.weight(1f),
                            change = change(s.players[t], s.players[y]), changeCaption = "düne göre",
                            trend = s.players.map { it.toFloat() }
                        )
                        StatTile(
                            "7 gün ort. oyuncu", Console.compact(avg7), Modifier.weight(1f),
                            change = if (avgPrev7 > 0) (avg7 - avgPrev7) / avgPrev7 else null, changeCaption = "önceki 7 gün"
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
                        StatTile(
                            "Bugün oyun", Console.compact(s.games(t).toDouble()), Modifier.weight(1f),
                            change = change(s.games(t), s.games(y)), changeCaption = "düne göre",
                            trend = (0..t).map { s.games(it).toFloat() }, trendColor = Console.Blue
                        )
                        StatTile("Oyuncu başı oyun", String.format(tr, "%.1f", perPlayer), Modifier.weight(1f), changeCaption = "bugün, derinlik ölçüsü")
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Console.Gap)) {
                        StatTile(
                            "Ödüllü reklam izlendi", if (reqToday > 0) Console.percent(earnedToday.toDouble() / reqToday) else "—", Modifier.weight(1f),
                            changeCaption = "$earnedToday / $reqToday istek"
                        )
                        StatTile(
                            "Reklam geliri (bugün)",
                            if (cur != null) String.format(tr, "%.2f %s", revToday / 1_000_000.0, cur) else "—",
                            Modifier.weight(1f),
                            change = change(revToday, s.revenueMicros(y)), changeCaption = if (cur == null) "AdMob gelir verisi bekleniyor" else "düne göre"
                        )
                    }
                }
            }
            "players" -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Günlük ort. oyuncu", Console.compact(avg), Modifier.weight(1f), changeCaption = "en yüksek ${s.players.maxOrNull() ?: 0}")
                    }
                }
                item {
                    ConsoleCard(Modifier.fillMaxWidth()) {
                        SectionHeader("Aktif oyuncu", subtitle = "Gün içinde uygulamayı açan farklı oyuncu")
                        LineChart(all.map { ChartPoint(s.label(it), s.players[it].toDouble()) })
                    }
                }
            }
            "games" -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Toplam oyun", Console.compact(games.toDouble()), Modifier.weight(1f), changeCaption = "oyuncu-gün başı " + String.format(tr, "%.1f", if (playerDays > 0) games.toDouble() / playerDays else 0.0))
                    }
                }
                item {
                    ConsoleCard(Modifier.fillMaxWidth()) {
                        SectionHeader("Biten oyun", subtitle = "Sonuç ekranına ulaşan her oyun")
                        ColumnChart(all.map { ChartPoint(s.label(it), s.games(it).toDouble()) })
                    }
                }
            }
            "opens" -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Uygulama açılışı", Console.compact(opens.toDouble()), Modifier.weight(1f), changeCaption = "oyuncu-gün başı " + String.format(tr, "%.1f", if (playerDays > 0) opens.toDouble() / playerDays else 0.0))
                    }
                }
                item {
                    ConsoleCard(Modifier.fillMaxWidth()) {
                        SectionHeader("Uygulama açılışı")
                        LineChart(all.map { ChartPoint(s.label(it), s.opens(it).toDouble()) }, color = Console.Blue)
                    }
                }
            }
            "retention" -> item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Yeni oyuncu", Console.compact(newDays.sum().toDouble()), Modifier.weight(1f), changeCaption = "son 30 günde görülmemiş")
                    StatTile(
                        "Ertesi gün dönen",
                        if (d1.isNotEmpty()) String.format(tr, "%%%.0f", d1.average() * 100) else "—",
                        Modifier.weight(1f),
                        changeCaption = if (d7.isNotEmpty()) String.format(tr, "7. gün: %%%.0f", d7.average() * 100) else "7. gün: veri yok"
                    )
                }
            }
            "newplayers" -> item { NewPlayersCard() }
            "revenue" -> if (cur != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile(
                            "Reklam geliri", String.format(tr, "%.2f %s", rev / 1_000_000.0, cur), Modifier.weight(1f),
                            changeCaption = "oyuncu-gün başı " + String.format(tr, "%.3f", if (playerDays > 0) rev / 1_000_000.0 / playerDays else 0.0)
                        )
                    }
                }
                item {
                    ConsoleCard(Modifier.fillMaxWidth()) {
                        SectionHeader("Reklam geliri", subtitle = "AdMob'un gösterim başına bildirdiği tutar, $cur")
                        ColumnChart(all.map { ChartPoint(s.label(it), s.revenueMicros(it) / 1_000_000.0) }, color = Console.Accent, format = { String.format(tr, "%.2f %s", it, cur) })
                    }
                }
            }
            "rewarded" -> item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    SectionHeader("Ödüllü reklamlar", subtitle = "İstenen reklamın ne kadarı sonuna kadar izlendi")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (req > 0) Console.percent(earned.toDouble() / req) else "—", style = Console.Value)
                        Spacer(Modifier.size(10.dp))
                        Text("$earned izlendi · $req istek · $inters geçiş reklamı", style = Console.Small)
                    }
                    Spacer(Modifier.height(8.dp))
                    Meter(if (req > 0) earned.toFloat() / req else 0f)
                    Spacer(Modifier.height(16.dp))
                    val rewarded = state.placements.filter { it.requested > 0 }
                    if (rewarded.isEmpty()) Text("Bu aralıkta ödüllü reklam isteği yok.", style = Console.Small)
                    else FunnelBars(
                        rows = rewarded.map { p ->
                            FunnelRow(
                                label = placementLabel(p.placement),
                                requested = p.requested,
                                earned = p.earned,
                                note = if (p.requested > 0) Console.percent(p.earned.toDouble() / p.requested) else null
                            )
                        },
                        firstLabel = "İstek",
                        secondLabel = "İzlendi"
                    )
                }
            }
            "inter" -> item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    SectionHeader("Geçiş reklamları", subtitle = "Ekrana gelen")
                    shown.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(placementLabel(p.placement), style = Console.Body, modifier = Modifier.weight(1f))
                            Text(Console.compact(p.shown.toDouble()), style = Console.Subtitle)
                        }
                    }
                }
            }
            "usage" -> item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    SectionHeader("Kullanım", subtitle = "Moda göre biten oyun ve eğitim sonu")
                    byMode.entries.sortedByDescending { it.value }.take(8).forEach { (mode, n) ->
                        Text("${mode.replace('_', ' ')}: $n", style = Console.Small)
                    }
                    if (tutDone + tutSkip > 0) Text("Eğitim: $tutDone bitirdi · $tutSkip atladı", style = Console.Small)
                }
            }
            "reads" -> item { ReadsCard(s) }
            else -> item { RuneFunnelCard(s) }
        }
    }
}

private class StatEntry(
    val key: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val sub: String,
    val tint: androidx.compose.ui.graphics.Color,
    val soft: androidx.compose.ui.graphics.Color
)

/** Developer-facing names for the placement ids AdManager's call sites pass. */
internal fun placementLabel(placement: String): String = when (placement) {
    "chest_speedup" -> "Sandık hızlandırma"
    "drawing_time_bonus" -> "Çizim süre bonusu"
    "drawing_time_bonus_online" -> "Çizim süre bonusu (online)"
    "guess_hint" -> "Tahmin ipucu"
    "guess_hint_online" -> "Tahmin ipucu (online)"
    "result_xp_x2" -> "Sonuç ekranı 2x XP"
    "interstitial_daily" -> "Geçiş: Günlük meydan okuma"
    "interstitial_level" -> "Geçiş: Bölümler"
    "interstitial_result_solo" -> "Geçiş: Tek oyun sonucu"
    "interstitial_result_online" -> "Geçiş: Online sonuç"
    "store_daily_joker" -> "Mağaza günlük joker"
    "home_gold" -> "Ana ekran: altın"
    "home_free_chest" -> "Ana ekran: ücretsiz kasa"
    "streak_rescue" -> "Seri kurtarma"
    else -> placement
}
