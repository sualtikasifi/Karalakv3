package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.ElevenLabs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealComment
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal

// "Tom Curtis" comments: written by hand, voiced in ElevenLabs, shown as a card cropped from a social app while read.

/** The "Yorumlar" screen: the comments added so far, each editable and voiced on its own, and the next one's empty fields. */
internal fun LazyListScope.curtisCommentItems(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    item(key = "cm-info") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Yorum okuma", style = Console.Subtitle)
            Text(
                "Her yorum seslendirildiği süre boyunca görünür. Kullanıcı adını ve yorumu yaz, “Yorumu ekle”ye bas; sonraki yorumun alanı açılır. " +
                    "“Seslendir” yorumu seçtiğin ses ile ElevenLabs'e okutur: ilk yorum genç erkek, ikincisi kız sesi olabilir. " +
                    "“Başlangıç”a yorumun videonun kaçıncı saniyesinde gelmesini istediğini yaz (boş: öncekinin hemen ardından); önizlemeyi istediğin ana getirip “Şu ana yerleştir”e de basabilirsin. Bir yorum öncekinin bitişinden önce başlamaz. " +
                    "“Okunurken video dursun” işaretliyse yorum okunurken video o karede durur, bitince kaldığı yerden devam eder; işaretli değilse video akmaya devam eder.",
                style = Console.Small
            )
            if (!st.eleven.keySet) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("Seslendirmek için ElevenLabs anahtarı gerekir.", style = Console.Small.copy(color = Console.Critical), modifier = Modifier.weight(1f))
                SmallLink("Ses ayarları") { vm.setRealTab(RealTab.Settings) }
            }
            if (f.comments.isNotEmpty()) {
                Text("Kartın yeri", style = Console.Label, modifier = Modifier.padding(top = 8.dp))
                val places = listOf(0.36f to "Üst", 0.5f to "Orta", 0.66f to "Alt")
                Segmented(
                    options = places.map { it.second to it.second },
                    selected = places.minByOrNull { kotlin.math.abs(it.first - f.commentY) }?.second ?: "Orta",
                    onSelect = { name -> places.find { it.second == name }?.let { vm.setCommentY(it.first) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    f.comments.forEachIndexed { i, c ->
        item(key = "cm-$i") { CommentCardEditor(i, c, st, vm, f.comments) }
    }
    if (f.comments.size < CommentTimeline.MAX) item(key = "cm-new-${f.comments.size}") { NewComment(f.comments.size, st, vm) }
}

@Composable
private fun CommentCardEditor(i: Int, c: RealComment, st: StudioState, vm: StudioViewModel, all: List<RealComment>) {
    ConsoleCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}. yorum", style = Console.Subtitle, modifier = Modifier.weight(1f))
            SmallLink("Önizle") { vm.previewComment(i) }
        }
        Field("Kullanıcı adı", c.user, { v -> vm.editComment(i) { it.copy(user = v.take(40)) } })
        Field("Yorum", c.text, { v -> vm.editComment(i) { it.withText(v.take(COMMENT_CHARS)) } }, lines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Field("Beğeni (ör. 5.605)", c.likes, { v -> vm.editComment(i) { it.copy(likes = v.take(12)) } }) }
            Column(Modifier.weight(1f)) { Field("Zaman (ör. 3g)", c.age, { v -> vm.editComment(i) { it.copy(age = v.take(12)) } }) }
        }
        StartField(c.startMs, CommentTimeline.earliestAt(all, i), st.previewMs, { ms -> vm.editComment(i, saveNow = true) { it.copy(startMs = ms) } })
        VoicePicker(c.voiceId, st) { id -> vm.editComment(i, saveNow = true) { it.withVoiceId(id) } }
        PauseRow(c.pause) { on -> vm.editComment(i, saveNow = true) { it.copy(pause = on) } }
        Text(
            if (c.voiced) "Ses hazır · ${"%.1f".format(c.voiceMs / 1000f)} sn" else "Seslendirilmedi: kart okuma süresi kadar sessiz görünür.",
            style = Console.Small.copy(color = if (c.voiced) Console.Good else Console.InkMuted)
        )
        val busy = st.real.commentVoicing == i
        val other = st.real.commentVoicing != null
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            ActionButton(Icons.Filled.GraphicEq, if (busy) "Seslendiriliyor…" else "Seslendir", if (other) Console.InkMuted else Console.Accent, Color.White, Modifier.weight(1.3f)) { vm.voiceComment(i) }
            if (c.voiced) ActionButton(Icons.Filled.PlayArrow, "Dinle", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.listenComment(i) }
            ActionButton(Icons.Filled.Delete, "Sil", Console.Surface, Console.Critical, Modifier.weight(0.9f)) { vm.removeComment(i) }
        }
    }
}

/** The next comment's empty fields; adding it opens the one after. */
@Composable
private fun NewComment(n: Int, st: StudioState, vm: StudioViewModel) {
    var user by remember(n) { mutableStateOf("") }
    var text by remember(n) { mutableStateOf("") }
    var likes by remember(n) { mutableStateOf("") }
    var age by remember(n) { mutableStateOf("") }
    var pause by remember(n) { mutableStateOf(false) }
    var voiceId by remember(n) { mutableStateOf("") }
    var startMs by remember(n) { mutableStateOf(RealComment.AUTO) }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("${n + 1}. yorum", style = Console.Subtitle)
        Field("Kullanıcı adı", user, { user = it.take(40) })
        Field("Yorum", text, { text = it.take(COMMENT_CHARS) }, lines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Field("Beğeni (ör. 5.605)", likes, { likes = it.take(12) }) }
            Column(Modifier.weight(1f)) { Field("Zaman (ör. 3g)", age, { age = it.take(12) }) }
        }
        StartField(startMs, null, st.previewMs, { startMs = it })
        VoicePicker(voiceId, st) { voiceId = it }
        PauseRow(pause) { pause = it }
        val ready = user.isNotBlank() && text.isNotBlank()
        ActionButton(Icons.Filled.AddCircle, "Yorumu ekle", if (ready) Console.Accent else Console.InkMuted, Color.White, Modifier.fillMaxWidth().padding(top = 6.dp)) {
            if (ready) vm.addComment(user, text, likes, age, pause, voiceId, startMs)
        }
    }
}

/**
 * When the card comes in, in seconds of the finished video ("3.5"); empty: right after the one before it. [earliest] is
 * the soonest it may come (null: not known yet); the preview's moment can be taken as the start.
 */
@Composable
private fun StartField(startMs: Long, earliest: Long?, previewMs: Long, onChange: (Long) -> Unit) {
    fun show(ms: Long) = if (ms < 0L) "" else "%.1f".format(java.util.Locale.US, ms / 1000f)
    var text by remember(startMs) { mutableStateOf(show(startMs)) }
    Field("Başlangıç (sn, boş: öncekinin ardından)", text, { v ->
        text = v
        onChange(if (v.isBlank()) RealComment.AUTO else (v.trim().replace(',', '.').toFloatOrNull()?.let { (it * 1000).toLong().coerceIn(0L, 120_000L) } ?: return@Field))
    })
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Text(
            if (earliest != null && startMs >= 0L && startMs < earliest) "En erken ${show(earliest)} sn: önceki yorum o zamana kadar ekranda." else "Önizleme şu an ${show(previewMs)} sn'de.",
            style = Console.Small, modifier = Modifier.weight(1f)
        )
        SmallLink("Şu ana yerleştir") { onChange(previewMs); text = show(previewMs) }
    }
}

/** The ElevenLabs voice that reads this comment: the one in the voice settings, or any other one of the list. */
@Composable
private fun VoicePicker(voiceId: String, st: StudioState, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val voices = (st.eleven.voices + ElevenLabs.PRESETS).distinctBy { it.id }.take(24)
    val current = voices.find { it.id == voiceId }
    val label = if (voiceId.isBlank()) "Ses ayarlarındaki ses" else current?.let { "${it.name} (${it.note})" } ?: "Kendi sesin"
    Text("Okuyan ses", style = Console.Label, modifier = Modifier.padding(top = 6.dp))
    Surface(
        shape = RoundedCornerShape(10.dp), color = Console.Surface, border = BorderStroke(1.dp, Console.Border),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable { open = !open }
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = Console.Subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(if (open) "Kapat" else "Değiştir", style = Console.Small.copy(color = Console.Accent))
        }
    }
    if (open) {
        val options = listOf(ElevenLabs.Voice("", "Ses ayarlarındaki ses", "hepsi aynı ses")) + voices
        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                row.forEach { v ->
                    val on = v.id == voiceId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (on) Console.AccentSoft else Console.Surface,
                        border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) Console.Accent else Console.Border),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onPick(v.id); open = false }
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(v.name, style = Console.Subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(v.note, style = Console.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PauseRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Checkbox(checked = on, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
        Text("Okunurken video dursun", style = Console.Small)
    }
}
