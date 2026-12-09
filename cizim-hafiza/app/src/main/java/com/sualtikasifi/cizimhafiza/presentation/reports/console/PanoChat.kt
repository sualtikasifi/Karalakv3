package com.sualtikasifi.cizimhafiza.presentation.reports.console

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * The front page's chat with the panel's model. It knows the game, the live numbers and the player feedback, and what the
 * developer has taught it ("Hafızaya ekle" on any line, or typed in the notes): those notes also steer the video studio's
 * voice-over and captions, so the two of them can grow the ad side together.
 */
@Composable
fun PanoChatCard(viewModel: AssistantViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    var newNote by rememberSaveable { mutableStateOf("") }
    ConsoleCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            "Karalak Asistan",
            subtitle = "Birbirimizi eğitiyoruz · ${st.memory.size} not",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConsoleIconButton(Icons.Filled.School, "Eğitim notları", { showNotes = !showNotes }, size = 32.dp, selected = showNotes)
                    if (st.chat.isNotEmpty()) ConsoleIconButton(Icons.Filled.DeleteSweep, "Sohbeti temizle", viewModel::clearChat, size = 32.dp)
                }
            }
        )
        if (showNotes) {
            Text(
                "Buradaki notlar her yazıda geçerli: sohbet, planlar, video stüdyosunun seslendirme ve altyazıları.",
                style = Console.Small
            )
            Spacer(Modifier.height(8.dp))
            if (st.memory.isEmpty()) Text("Henüz not yok. Bir mesajın altındaki “Hafızaya ekle”ye bas ya da aşağıya yaz.", style = Console.Small)
            st.memory.sortedByDescending { it.at }.forEach { n ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Text(n.text, style = Console.Body, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    ConsoleIconButton(Icons.Filled.Close, "Notu sil", { viewModel.forget(n) }, size = 28.dp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConsoleTextField(
                    value = newNote, onValueChange = { newNote = it.take(AiMemory.MAX_NOTE_CHARS) },
                    placeholder = "Yeni not: ör. seslendirme en fazla 12 saniye olsun",
                    singleLine = false, maxLines = 3, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                ConsoleButton("Ekle", { viewModel.teach(newNote); newNote = "" }, enabled = newNote.isNotBlank(), height = 40.dp)
            }
            Spacer(Modifier.height(12.dp))
        }
        val shown = st.chat.takeLast(6)
        if (shown.isEmpty() && !showNotes) {
            Text(
                "Uygulamanın verilerini biliyorum. Bana nasıl yazmamı istediğini öğret, ben de reklam tarafında ne yapabileceğimizi anlatayım. Örnek: “Reklam izlenme oranımız nasıl, ne yapalım?”",
                style = Console.Small
            )
            Spacer(Modifier.height(8.dp))
        }
        shown.forEach { m ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(if (m.fromMe) 0.88f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (m.fromMe) Console.AccentSoft else Console.SurfaceAlt)
                        .padding(10.dp)
                ) {
                    if (m.fromMe) Text(m.text, style = Console.Body) else MarkdownText(m.text)
                }
                val saved = st.memory.any { it.text == m.text.trim().take(AiMemory.MAX_NOTE_CHARS) }
                Text(
                    if (saved) "Hafızada" else "Hafızaya ekle",
                    style = Console.Label.copy(fontSize = 11.sp, color = if (saved) Console.InkMuted else Console.Accent),
                    modifier = Modifier
                        .padding(top = 2.dp, start = 4.dp, end = 4.dp)
                        .then(if (saved) Modifier else Modifier.clickable { viewModel.teach(m.text) })
                )
            }
        }
        if (st.chatRunning) {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Console.Accent)
                Spacer(Modifier.width(8.dp))
                Text("Yazıyor…", style = Console.Small)
            }
        }
        st.chatError?.let { ConsoleNotice(humanize(it), kind = NoticeKind.Warning) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            ConsoleTextField(
                value = draft, onValueChange = { draft = it.take(4000) },
                placeholder = "Asistana yaz veya onu eğit",
                singleLine = false, maxLines = 5, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            ConsoleIconButton(
                Icons.AutoMirrored.Filled.Send, "Gönder",
                { viewModel.sendChat(draft); draft = "" },
                enabled = draft.isNotBlank() && !st.chatRunning, size = 44.dp
            )
        }
    }
}
