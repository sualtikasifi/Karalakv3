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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.BugReportCategory
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleChip
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleIconButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Overline
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which cards the inbox shows: one kind, one subject, only the unread ones, or any mix of these. */
data class FeedbackFilter(val kind: FeedbackKind? = null, val topic: FeedbackTopic? = null, val unseenOnly: Boolean = false) {
    val active: Boolean get() = kind != null || topic != null || unseenOnly
    fun matches(c: FeedbackCluster): Boolean =
        (kind == null || c.kind == kind) && (topic == null || topic in c.topics) && (!unseenOnly || c.unseen)
}

private fun kindColors(kind: FeedbackKind): Pair<Color, Color> = when (kind) {
    FeedbackKind.Bug -> Console.Critical to Console.CriticalSoft
    FeedbackKind.Complaint -> Console.WarningText to Console.WarningSoft
    FeedbackKind.Suggestion -> Console.Blue to Console.BlueSoft
}

private val WHEN = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale("tr"))
private fun at(millis: Long): String = WHEN.format(Instant.ofEpochMilli(millis).atZone(ZoneId.of("Europe/Istanbul")))

/**
 * The last seven days in one card: how many wrote, of which kind, and the five subjects the most players wrote about.
 * A subject or a kind is a tap away from being the list's filter.
 */
@Composable
internal fun FeedbackWeekCard(week: FeedbackWeek, filter: FeedbackFilter, onFilter: (FeedbackFilter) -> Unit, modifier: Modifier = Modifier) {
    ConsoleCard(modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline("Son 7 gün")
                Text(
                    if (week.reports == 0) "Bu hafta geri bildirim yok" else "${week.reports} kayıt · ${week.players} oyuncu",
                    style = Console.Subtitle
                )
            }
        }
        if (week.reports > 0) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FeedbackKind.entries.forEach { k ->
                    val n = week.kinds[k] ?: 0
                    val (fg, bg) = kindColors(k)
                    Text(
                        "${k.label} $n",
                        style = Console.Label.copy(color = fg, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).background(bg)
                            .clickable { onFilter(filter.copy(kind = if (filter.kind == k) null else k)) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (week.top.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Overline("En çok yazılanlar")
                Spacer(Modifier.height(4.dp))
                week.top.forEachIndexed { i, t ->
                    val chosen = filter.topic == t.topic
                    Row(
                        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .background(if (chosen) Console.BlueSoft else Color.Transparent)
                            .clickable { onFilter(filter.copy(topic = if (chosen) null else t.topic)) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", style = Console.Label.copy(color = Console.InkMuted), modifier = Modifier.width(18.dp))
                        Text(t.topic.label, style = Console.Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (t.bugs > 0) {
                            Tag("${t.bugs} hata", fg = Console.Critical, bg = Console.CriticalSoft)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            if (t.players == t.reports) "${t.players} oyuncu" else "${t.players} oyuncu · ${t.reports} kayıt",
                            style = Console.Small
                        )
                    }
                }
            }
            if (week.unsorted > 0) {
                Text("Konusu çıkarılamayan: ${week.unsorted}", style = Console.Small, modifier = Modifier.padding(top = 6.dp))
            }
            if (!week.complete) {
                Text(
                    "Haftanın hepsi yüklenmedi: sayılar en yeni ${FEEDBACK_PAGE} kayda göre.",
                    style = Console.Small.copy(color = Console.WarningText), modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

/** How many reports the inbox loads at once; also the size the week's summary is told it may have been cut at. */
internal const val FEEDBACK_PAGE = DrawingReportsViewModel.FEEDBACK_SHOWN

/** The list's filter: every kind with its count of cards, the unread ones, and the subject picked in the week's card. */
@Composable
internal fun FeedbackFilterRow(clusters: List<FeedbackCluster>, filter: FeedbackFilter, onFilter: (FeedbackFilter) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ConsoleChip(label = "Tümü ${clusters.size}", selected = !filter.active, onClick = { onFilter(FeedbackFilter()) })
        FeedbackKind.entries.forEach { k ->
            val n = clusters.count { it.kind == k }
            if (n > 0 || filter.kind == k) {
                ConsoleChip(label = "${k.label} $n", selected = filter.kind == k, onClick = { onFilter(filter.copy(kind = if (filter.kind == k) null else k)) })
            }
        }
        val unread = clusters.count { it.unseen }
        if (unread > 0 || filter.unseenOnly) {
            ConsoleChip(label = "Okunmamış $unread", selected = filter.unseenOnly, onClick = { onFilter(filter.copy(unseenOnly = !filter.unseenOnly)) })
        }
        filter.topic?.let { t -> ConsoleChip(label = "${t.label} ✕", selected = true, onClick = { onFilter(filter.copy(topic = null)) }) }
    }
}

/**
 * One card of the inbox: a report and the ones that say the same thing. What it is (read from its words), what it is
 * about, how many players wrote it; the newest text in full and the others one tap away. "Görüldü" and delete act on all
 * of them; GitHub opens a new issue with everything filled in, sent only once the developer presses the button there.
 */
@Composable
internal fun FeedbackClusterCard(
    cluster: FeedbackCluster,
    selected: Boolean,
    selecting: Boolean,
    expanded: Boolean,
    onToggleSelect: () -> Unit,
    onExpand: () -> Unit,
    onMarkSeen: () -> Unit,
    onDelete: () -> Unit,
    onIssue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lead = cluster.lead.entry
    val kind = cluster.kind
    val (fg, bg) = kindColors(kind)
    ConsoleCard(
        modifier = modifier.fillMaxWidth(), padding = 12.dp,
        onClick = if (selecting) onToggleSelect else null, onLongClick = onToggleSelect, selected = selected
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Tag(kind.label, fg = fg, bg = bg)
            cluster.topics.take(3).forEach { Tag(it.label) }
            if (cluster.size > 1) {
                Tag(
                    if (cluster.players > 1) "${cluster.size} kayıt · ${cluster.players} oyuncu" else "${cluster.size} kez yazmış",
                    fg = Console.InkSecondary, bg = Console.SurfaceAlt
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = listOfNotNull(at(lead.report.submittedAtMillis), lead.appVersionName, lead.deviceModel).joinToString(" · "),
                style = Console.Small.copy(color = Console.InkMuted),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (cluster.unseen) Box(Modifier.size(8.dp).clip(CircleShape).background(Console.Accent))
        }
        // the player's own pick, when the words say otherwise (an "idea" that says the game crashes)
        val picked = if (lead.report.category == BugReportCategory.SUGGESTION) FeedbackKind.Suggestion else FeedbackKind.Complaint
        if (cluster.size == 1 && kind != picked && !(kind == FeedbackKind.Bug && picked == FeedbackKind.Complaint)) {
            Text(
                "Oyuncunun seçimi: " + stringResource(
                    if (picked == FeedbackKind.Suggestion) R.string.reports_feedback_suggestion else R.string.reports_feedback_complaint
                ),
                style = Console.Small, modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(text = lead.report.description, style = Console.Body)
        if (cluster.size > 1) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (expanded) "Benzerlerini gizle" else "Benzer ${cluster.size - 1} kaydı göster",
                style = Console.Label.copy(color = Console.Blue, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).clickable(onClick = onExpand).padding(vertical = 4.dp)
            )
            if (expanded) {
                cluster.items.drop(1).forEach { t ->
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Console.Grid))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        listOfNotNull(at(t.entry.report.submittedAtMillis), t.entry.appVersionName, t.entry.deviceModel).joinToString(" · ") +
                            if (!t.entry.report.isSeen) " · yeni" else "",
                        style = Console.Small.copy(color = Console.InkMuted), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(t.entry.report.description, style = Console.Small.copy(color = Console.Ink), modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!cluster.unseen) {
                Tag("✓ " + stringResource(R.string.reports_feedback_seen), fg = Console.GoodText, bg = Console.GoodSoft)
            } else {
                ConsoleButton(
                    if (cluster.size > 1) stringResource(R.string.reports_feedback_mark_seen) + " (${cluster.items.count { !it.entry.report.isSeen }})"
                    else stringResource(R.string.reports_feedback_mark_seen),
                    onMarkSeen, icon = Icons.Filled.Check, height = 34.dp, style = ConsoleButtonStyle.Tonal
                )
            }
            Spacer(Modifier.weight(1f))
            ConsoleSecondaryButton("GitHub", onIssue, icon = Icons.AutoMirrored.Filled.OpenInNew, height = 34.dp)
            Spacer(Modifier.width(6.dp))
            ConsoleIconButton(
                icon = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.reports_feedback_delete),
                onClick = onDelete,
                size = 34.dp,
                tint = Console.Critical
            )
        }
    }
}
