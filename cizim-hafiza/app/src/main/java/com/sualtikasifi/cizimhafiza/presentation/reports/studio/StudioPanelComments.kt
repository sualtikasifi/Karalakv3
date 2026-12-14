package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.layout.Arrangement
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
                "Yorumlar sırayla ekrana gelir; her biri seslendirildiği süre boyunca görünür (giriş sesinden sonra başlar). " +
                    "Kullanıcı adını ve yorumu yaz, “Yorumu ekle”ye bas; sonraki yorumun alanı açılır. “Seslendir” yorumu ElevenLabs ile okutur. " +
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
        item(key = "cm-$i") { CommentCardEditor(i, c, st.real.commentVoicing, vm) }
    }
    if (f.comments.size < CommentTimeline.MAX) item(key = "cm-new-${f.comments.size}") { NewComment(f.comments.size, vm) }
}

@Composable
private fun CommentCardEditor(i: Int, c: RealComment, voicing: Int?, vm: StudioViewModel) {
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
        PauseRow(c.pause) { on -> vm.editComment(i, saveNow = true) { it.copy(pause = on) } }
        Text(
            if (c.voiced) "Ses hazır · ${"%.1f".format(c.voiceMs / 1000f)} sn" else "Seslendirilmedi: kart okuma süresi kadar sessiz görünür.",
            style = Console.Small.copy(color = if (c.voiced) Console.Good else Console.InkMuted)
        )
        val busy = voicing == i
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            ActionButton(Icons.Filled.GraphicEq, if (busy) "Seslendiriliyor…" else "Seslendir", if (busy || voicing != null) Console.InkMuted else Console.Accent, Color.White, Modifier.weight(1.3f)) { vm.voiceComment(i) }
            if (c.voiced) ActionButton(Icons.Filled.PlayArrow, "Dinle", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.listenComment(i) }
            ActionButton(Icons.Filled.Delete, "Sil", Console.Surface, Console.Critical, Modifier.weight(0.9f)) { vm.removeComment(i) }
        }
    }
}

/** The next comment's empty fields; adding it opens the one after. */
@Composable
private fun NewComment(n: Int, vm: StudioViewModel) {
    var user by remember(n) { mutableStateOf("") }
    var text by remember(n) { mutableStateOf("") }
    var likes by remember(n) { mutableStateOf("") }
    var age by remember(n) { mutableStateOf("") }
    var pause by remember(n) { mutableStateOf(false) }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("${n + 1}. yorum", style = Console.Subtitle)
        Field("Kullanıcı adı", user, { user = it.take(40) })
        Field("Yorum", text, { text = it.take(COMMENT_CHARS) }, lines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Field("Beğeni (ör. 5.605)", likes, { likes = it.take(12) }) }
            Column(Modifier.weight(1f)) { Field("Zaman (ör. 3g)", age, { age = it.take(12) }) }
        }
        PauseRow(pause) { pause = it }
        val ready = user.isNotBlank() && text.isNotBlank()
        ActionButton(Icons.Filled.AddCircle, "Yorumu ekle", if (ready) Console.Accent else Console.InkMuted, Color.White, Modifier.fillMaxWidth().padding(top = 6.dp)) {
            if (ready) vm.addComment(user, text, likes, age, pause)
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
