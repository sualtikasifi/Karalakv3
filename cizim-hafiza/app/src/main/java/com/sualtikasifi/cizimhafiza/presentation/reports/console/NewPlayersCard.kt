package com.sualtikasifi.cizimhafiza.presentation.reports.console

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sualtikasifi.cizimhafiza.notifications.DevDigest
import com.sualtikasifi.cizimhafiza.util.NewPlayerStats
import com.sualtikasifi.cizimhafiza.util.NewPlayers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class VideoNote(val id: String, val day: String, val text: String)

data class NewPlayersState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val today: Long = 0,
    val yesterdaySoFar: Long = 0,
    val total: Long = 0,
    /** The last 14 days, oldest first, by the phone's own days. */
    val days: List<Pair<LocalDate, Long>> = emptyList(),
    val languages: List<Pair<String, Int>> = emptyList(),
    val notes: List<VideoNote> = emptyList(),
    val digestOn: Boolean = true
)

/** The Pano's "new players" card: today against yesterday, two weeks, languages, notes pinned to days, the notification switch. */
@HiltViewModel
class NewPlayersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore
) : ViewModel() {
    private val _state = MutableStateFlow(NewPlayersState(digestOn = DevDigest.isEnabled(context)))
    val state: StateFlow<NewPlayersState> = _state.asStateFlow()
    private val stats = NewPlayerStats(firestore)

    fun load() {
        _state.value = _state.value.copy(loading = true, failed = false)
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val zone = ZoneId.systemDefault()
                    val now = ZonedDateTime.now(zone)
                    val w = NewPlayers.windows(now)
                    val today = now.toLocalDate()
                    val dayCounts = (13 downTo 0).map { back ->
                        val d = today.minusDays(back.toLong())
                        async { d to stats.count(NewPlayers.dayStart(d, zone), NewPlayers.dayStart(d.plusDays(1), zone)) }
                    }
                    val sameTimeYesterday = async { stats.count(w.yesterdayStart, w.yesterdaySameTime + 1) }
                    val total = async { stats.total() }
                    val langs = async { stats.languages(w.todayStart) }
                    val notes = async { readNotes() }
                    val counts = dayCounts.map { it.await() }
                    NewPlayersState(
                        loading = false,
                        today = counts.last().second,
                        yesterdaySoFar = sameTimeYesterday.await(),
                        total = total.await(),
                        days = counts,
                        languages = langs.await().toList().sortedByDescending { it.second },
                        notes = notes.await(),
                        digestOn = DevDigest.isEnabled(context)
                    )
                }
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = _state.value.copy(loading = false, failed = true) }
        }
        // the developer's phone: make sure the noon / evening notices are armed
        DevDigest.arm(context)
    }

    private suspend fun readNotes(): List<VideoNote> =
        firestore.collection(NewPlayers.NOTES).orderBy("day", Query.Direction.DESCENDING).limit(6).get().await().documents.mapNotNull { d ->
            VideoNote(d.id, d.getString("day") ?: return@mapNotNull null, d.getString("text") ?: return@mapNotNull null)
        }

    fun setDigest(on: Boolean) {
        DevDigest.setEnabled(context, on)
        _state.value = _state.value.copy(digestOn = on)
    }

    fun addNote(text: String) {
        val t = text.trim().take(140)
        if (t.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                firestore.collection(NewPlayers.NOTES).add(
                    mapOf("day" to LocalDate.now().toString(), "text" to t, "at" to System.currentTimeMillis())
                ).await()
                readNotes()
            }.onSuccess { _state.value = _state.value.copy(notes = it) }
        }
    }

    fun deleteNote(note: VideoNote) {
        viewModelScope.launch {
            runCatching { firestore.collection(NewPlayers.NOTES).document(note.id).delete().await() }
                .onSuccess { _state.value = _state.value.copy(notes = _state.value.notes.filterNot { it.id == note.id }) }
        }
    }
}

private val DAY_LABEL = DateTimeFormatter.ofPattern("d MMM", Locale("tr"))

/**
 * "Yeni oyuncular": today's new installs since midnight against yesterday over the same stretch, the way to the next round
 * number, two weeks as bars, which languages they speak, and notes pinned to days (a video's day, with what that day brought).
 */
@Composable
fun NewPlayersCard(viewModel: NewPlayersViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    var noteText by remember { mutableStateOf("") }

    ConsoleCard(Modifier.fillMaxWidth()) {
        SectionHeader("Yeni oyuncular", subtitle = "Bu uygulamayı bugün ilk kez açanlar (00:00'dan beri)")
        if (st.failed) {
            ConsoleNotice("Okunamadı. Geliştirici hesabıyla girdiğinden ve internet olduğundan emin ol.", kind = NoticeKind.Warning)
            return@ConsoleCard
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (st.loading) "…" else "${st.today}", style = Console.Value.copy(fontSize = 34.sp))
            Spacer(Modifier.padding(start = 8.dp))
            Text(
                if (st.loading) "" else "dün bu saate kadar ${st.yesterdaySoFar}" + when {
                    st.today > st.yesterdaySoFar -> "  ▲"
                    st.today < st.yesterdaySoFar -> "  ▼"
                    else -> ""
                },
                style = Console.Small, modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        if (!st.loading) {
            val (passed, next) = NewPlayers.milestones(st.total)
            Spacer(Modifier.height(10.dp))
            Text(
                "Toplam ${st.total} oyuncu" + (passed?.let { " · son eşik: $it ✓" }.orEmpty()),
                style = Console.Label
            )
            if (next != null) {
                Spacer(Modifier.height(4.dp))
                val from = passed ?: 0
                Meter(((st.total - from).toFloat() / (next - from)).coerceIn(0f, 1f), color = Console.Good)
                Text("Sonraki eşik $next · ${next - st.total} kaldı", style = Console.Small)
            }
            if (st.days.any { it.second > 0 }) {
                Spacer(Modifier.height(12.dp))
                ColumnChart(st.days.map { ChartPoint(it.first.format(DAY_LABEL), it.second.toDouble()) }, color = Console.Accent, height = 120.dp)
            }
            if (st.languages.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Bugün gelenler: " + st.languages.joinToString(" · ") { "${it.first.uppercase(Locale.ROOT)} ${it.second}" }, style = Console.Small)
            }
            Spacer(Modifier.height(12.dp))
            Text("Video notları", style = Console.Label)
            Spacer(Modifier.height(4.dp))
            val perDay = st.days.associate { it.first.toString() to it.second }
            if (st.notes.isEmpty()) Text("Bir videoyu yayınladığında buraya günün notunu ekle; o günün getirdiği oyuncu sayısı yanında görünür.", style = Console.Small)
            st.notes.forEach { n ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = runCatching { LocalDate.parse(n.day).format(DAY_LABEL) }.getOrDefault(n.day)
                    val brought = perDay[n.day]?.let { " · +$it yeni" }.orEmpty()
                    Text("$label · ${n.text}$brought", style = Console.Small.copy(color = Console.Ink), modifier = Modifier.weight(1f))
                    ConsoleIconButton(Icons.Filled.Close, "Sil", { viewModel.deleteNote(n) }, size = 28.dp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConsoleTextField(noteText, { noteText = it.take(140) }, Modifier.weight(1f), placeholder = "Örn. Reels yayınlandı")
                ConsoleButton("Ekle", { viewModel.addNote(noteText); noteText = "" }, enabled = noteText.isNotBlank())
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Günlük özet bildirimi", style = Console.Label.copy(color = Console.Ink))
                    Text("13:00 ve 22:00'de yalnızca bu telefona; oyunculara gitmez.", style = Console.Small)
                }
                Switch(checked = st.digestOn, onCheckedChange = viewModel::setDigest)
            }
        }
    }
}
