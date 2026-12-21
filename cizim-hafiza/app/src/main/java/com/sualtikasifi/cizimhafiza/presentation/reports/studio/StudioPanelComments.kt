package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.ElevenLabs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.AutoAwesome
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
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentIdeaRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentLibrary
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind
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
                    "“Başlangıç”a yorumun videonun kaçıncı saniyesinde gelmesini istediğini yaz (boş: öncekinin hemen ardından); önizlemeyi istediğin ana getirip “Şu ana yerleştir”e de basabilirsin. Yazdığın saniye aynen uygulanır; öncekinin üstüne denk gelirse üst üste biner (o zaman yüksekliğini değiştir). " +
                    "“Okunurken video dursun” işaretliyse yorum okunurken video o karede durur, bitince kaldığı yerden devam eder; işaretli değilse video akmaya devam eder.",
                style = Console.Small
            )
            IdeasPicker(st, vm, f)
            LibraryPicker(st, vm, f)
            if (!st.eleven.keySet) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("Seslendirmek için ElevenLabs anahtarı gerekir.", style = Console.Small.copy(color = Console.Critical), modifier = Modifier.weight(1f))
                SmallLink("Ses ayarları") { vm.setRealTab(RealTab.Settings) }
            }
            if (f.comments.isNotEmpty()) {
                Text("Hepsi için (bir yorumun kendi ayarı yoksa bunlar geçerli)", style = Console.Label, modifier = Modifier.padding(top = 8.dp))
                StepSlider("Kartın yeri", f.commentY, COMMENT_Y_MIN..COMMENT_Y_MAX, Y_STEP, ::placeText) { vm.setCommentY(it); vm.previewComment(0) }
                StepSlider("Okuma hızı", f.commentSpeed, CommentTimeline.SPEED_MIN..CommentTimeline.SPEED_MAX, SPEED_STEP, ::speedText, onDone = { f.comments.indexOfFirst { it.voiced }.takeIf { it >= 0 }?.let(vm::listenComment) }) { vm.setCommentSpeed(it) }
                Text("Kartın yeri: %12 en üst, %88 en alt. − ve + ince ayar yapar. Okuma hızı: 1 ElevenLabs'in hızı; yükseldikçe ses hızlanır, kalınlığı değişmez. Sürgüyü bırakınca yorum yeni hızla çalar (önizleme sessizdir). Hızı değiştirmek için yeniden seslendirmek gerekmez.", style = Console.Small)
            }
        }
    }
    f.comments.forEachIndexed { i, c ->
        item(key = "cm-$i") { CommentCardEditor(i, c, st, vm, f.comments, f.commentSpeed, f.commentY) }
    }
    if (f.comments.size < CommentTimeline.MAX) item(key = "cm-new-${f.comments.size}") { NewComment(f.comments.size, st, vm) }
}

/**
 * "Yorum üret (20)": the assistant writes 20 comments for this video (see [CommentIdeaRules]); tick the ones wanted, ★ keeps
 * one as a taste example, ✕ throws it out and teaches the next batch, ✎ corrects its words, "Yenile" writes 20 new ones.
 */
@Composable
private fun IdeasPicker(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    val room = CommentTimeline.MAX - f.comments.size
    var open by remember { mutableStateOf(false) }
    ActionButton(Icons.Filled.AutoAwesome, "Yorum üret (${CommentIdeaRules.COUNT})", if (room > 0) Console.Accent else Console.InkMuted, Color.White, Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (room > 0) { vm.openCommentIdeas(); open = true }
    }
    var promptOpen by remember { mutableStateOf(false) }
    ActionButton(Icons.Filled.Tune, "Prompt (yorum üretimi)", Console.Surface, Console.Ink, Modifier.fillMaxWidth().padding(top = 6.dp)) { promptOpen = true }
    if (promptOpen) PromptEditorDialog(
        kind = PromptKind.Comments, vm = vm, runLabel = "Kaydet ve üret", onDismiss = { promptOpen = false },
        onRun = { if (room > 0) { vm.openCommentIdeas(); open = true; vm.writeCommentIdeas() } }
    )
    if (!open) return
    val ui = st.real.ideas
    val taken = f.comments.map { CommentLibrary.key(it) }.toSet() + f.comments.map { StudioCopy.normalize(it.text) }
    val list = ui.shown.filter { it.key !in taken }
    var picked by remember { mutableStateOf(listOf<String>()) }
    var editing by remember { mutableStateOf<String?>(null) }
    val chosen = list.filter { it.id in picked }.take(room.coerceAtLeast(0))
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Yorum önerileri") },
        text = {
            Column {
                Text("Bu videoya göre ${CommentIdeaRules.COUNT} yorum. İşaretle (en çok $room tane); ★ beğendiğini örnek yapar, ✕ kötüyü bir daha getirtmez, ✎ düzeltir.", style = Console.Small)
                if (ui.batches.size > 1) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    SmallLink("‹ Önceki") { vm.showCommentBatch(ui.index - 1) }
                    Text("  Parti ${ui.index + 1} / ${ui.batches.size}  ", style = Console.Small)
                    SmallLink("Sonraki ›") { vm.showCommentBatch(ui.index + 1) }
                }
                if (ui.busy) Text("Asistan yorumları yazıyor…", style = Console.Small.copy(color = Console.Accent), modifier = Modifier.padding(top = 6.dp))
                ui.error?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 6.dp)) }
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    list.forEach { c ->
                        val on = c.id in picked
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                                    picked = if (on) picked - c.id else if (picked.size < room) picked + c.id else picked
                                }
                            ) {
                                Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
                                Column(Modifier.padding(start = 6.dp)) {
                                    Text(c.user + " · " + c.age, style = Console.Label.copy(color = Console.Ink))
                                    if (editing == c.id) Field(null, c.text, { v -> vm.editCommentIdea(c.id, v) }, lines = 3)
                                    else Text(c.text, style = Console.Small.copy(color = Console.Ink))
                                    Text("♥ ${c.likes}" + if (c.type.isNotBlank()) " · ${c.type}" else "", style = Console.Small.copy(color = Console.InkMuted))
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(start = 4.dp)) {
                                val starred = c.text in ui.stars
                                Text(if (starred) "★" else "☆", style = Console.Subtitle.copy(color = if (starred) Console.Warning else Console.InkMuted), modifier = Modifier.clickable { vm.starCommentIdea(c) }.padding(4.dp))
                                Text(if (editing == c.id) "✓" else "✎", style = Console.Subtitle.copy(color = Console.InkMuted), modifier = Modifier.clickable { editing = if (editing == c.id) null else c.id }.padding(4.dp))
                                Text("✕", style = Console.Subtitle.copy(color = Console.InkMuted), modifier = Modifier.clickable { picked = picked - c.id; vm.rejectCommentIdea(c) }.padding(4.dp))
                            }
                        }
                    }
                    if (list.isEmpty() && !ui.busy && ui.error == null && ui.batches.isNotEmpty()) Text("Bu partide eklenmemiş yorum kalmadı: “Yenile”ye bas.", style = Console.Small)
                }
                ActionButton(Icons.Filled.AutoAwesome, if (ui.busy) "Yazılıyor…" else "↻ Yenile (20 yeni)", if (ui.busy) Console.InkMuted else Console.Surface, if (ui.busy) Color.White else Console.AccentInk, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    if (!ui.busy) vm.writeCommentIdeas()
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { vm.addCommentIdeas(chosen); picked = emptyList(); open = false }, enabled = chosen.isNotEmpty()) {
                Text(if (chosen.isEmpty()) "Ekle" else "${chosen.size} yorumu videoya ekle")
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("Kapat") } }
    )
}

/**
 * "Kütüphaneden ekle": the comments of the videos already made, with their recorded voices, picked without typing or
 * voicing again; the least used are on top. A comment written here joins the library when the video is kept.
 */
@Composable
private fun LibraryPicker(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    val all = remember(st.real.library, st.real.project, f.comments) { vm.commentLibrary() }
    val room = CommentTimeline.MAX - f.comments.size
    var open by remember { mutableStateOf(false) }
    if (all.isEmpty()) return
    ActionButton(Icons.Filled.AddCircle, "Kütüphaneden ekle (${all.size})", if (room > 0) Console.Accent else Console.InkMuted, Color.White, Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (room > 0) open = true
    }
    if (!open) return
    var picked by remember { mutableStateOf(listOf<String>()) }
    val chosen = all.filter { it.key in picked }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Yorum kütüphanesi") },
        text = {
            Column {
                Text("Geçmiş videolarına eklediğin yorumlar, kayıtlı sesleriyle. İşaretle; sırayla eklenir (en çok $room tane). Ad, yorum ve ses yeniden yazılmaz.", style = Console.Small)
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    all.forEach { lc ->
                        val c = lc.comment
                        val on = lc.key in picked
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                picked = if (on) picked - lc.key else if (picked.size < room) picked + lc.key else picked
                            }.padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
                            Column(Modifier.padding(start = 6.dp)) {
                                Text(c.user + if (c.age.isNotBlank()) " · ${c.age}" else "", style = Console.Label.copy(color = Console.Ink))
                                Text(c.text, style = Console.Small.copy(color = Console.Ink))
                                Text(
                                    buildList {
                                        if (c.likes.isNotBlank()) add("♥ ${c.likes}")
                                        add(if (c.voiced && vm.mediaFile(c.voice.orEmpty()).exists()) "Ses hazır" else "Sesi yok: eklenince seslendirilir")
                                        add(if (lc.uses == 1) "1 videoda" else "${lc.uses} videoda")
                                    }.joinToString(" · "),
                                    style = Console.Small.copy(color = if (c.voiced) Console.Good else Console.InkMuted)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { vm.addLibraryComments(chosen.map { it.comment }); open = false }, enabled = chosen.isNotEmpty()) {
                Text(if (chosen.isEmpty()) "Ekle" else "${chosen.size} yorumu videoya ekle")
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("Kapat") } }
    )
}

@Composable
private fun CommentCardEditor(i: Int, c: RealComment, st: StudioState, vm: StudioViewModel, all: List<RealComment>, globalSpeed: Float, globalY: Float) {
    ConsoleCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}. yorum", style = Console.Subtitle, modifier = Modifier.weight(1f))
            SmallLink("Önizle") { vm.previewComment(i) }
        }
        Field("Kullanıcı adı", c.user, { v -> vm.editComment(i) { it.copy(user = v.take(40)) } })
        Field("Yorum", c.text, { v -> vm.editComment(i) { it.withText(v) } }, lines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Field("Beğeni (ör. 5.605)", c.likes, { v -> vm.editComment(i) { it.copy(likes = v.take(12)) } }) }
            Column(Modifier.weight(1f)) { Field("Zaman (ör. 3g)", c.age, { v -> vm.editComment(i) { it.copy(age = v.take(12)) } }) }
        }
        StartField(c.startMs, if (i == 0) null else CommentTimeline.earliestAt(all, i, globalSpeed), st.previewMs, { ms -> vm.editComment(i, saveNow = true) { it.copy(startMs = ms) } })
        VoicePicker(c.voiceId, st) { id -> vm.editComment(i, saveNow = true) { it.withVoiceId(id) } }
        OwnSlider("Kartın yeri", c.y, globalY, COMMENT_Y_MIN..COMMENT_Y_MAX, unset = -1f, step = Y_STEP, format = ::placeText, onChange = { v -> vm.editComment(i) { it.copy(y = v) }; vm.previewComment(i) })
        OwnSlider("Okuma hızı", c.speed, globalSpeed, CommentTimeline.SPEED_MIN..CommentTimeline.SPEED_MAX, unset = 0f, step = SPEED_STEP, format = ::speedText, onDone = { if (c.voiced) vm.listenComment(i) }, onChange = { v -> vm.editComment(i) { it.copy(speed = v) } })
        PauseRow(c.pause) { on -> vm.editComment(i, saveNow = true) { it.copy(pause = on) } }
        Text(
            if (c.voiced) "Ses hazır · ${"%.1f".format(c.voiceMs / 1000f)} sn (videoda ${"%.1f".format(c.readMs(globalSpeed) / 1000f)} sn)" else "Seslendirilmedi: kart okuma süresi kadar sessiz görünür.",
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
        Field("Yorum", text, { text = it }, lines = 4)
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
            if (earliest != null && startMs >= 0L && startMs < earliest) "Önceki yorum ${show(earliest)} sn'ye kadar ekranda: üst üste biner." else "Önizleme şu an ${show(previewMs)} sn'de.",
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

/** A comment's own value of a setting the whole video has too: it follows the video's until it is moved, and goes back with "Hepsiyle aynı". */
@Composable
private fun OwnSlider(label: String, own: Float, global: Float, range: ClosedFloatingPointRange<Float>, unset: Float, step: Float, format: (Float) -> String, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    val isOwn = own != unset
    StepSlider(label, if (isOwn) own else global, range, step, format, reset = if (isOwn) ({ onChange(unset) }) else null, onDone = onDone, onChange = onChange)
}

/**
 * A setting on a slider the whole card's width, with − and + on its sides for a fine step; above it its name, its value
 * and (for a comment's own value) "Hepsiyle aynı".
 */
@Composable
internal fun StepSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, format: (Float) -> String,
    reset: (() -> Unit)? = null, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit
) {
    fun snap(v: Float) = (kotlin.math.round(v / step) * step).coerceIn(range.start, range.endInclusive)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = Console.Label, modifier = Modifier.weight(1f))
            Text(format(value), style = Console.Subtitle)
            if (reset != null) {
                Spacer(Modifier.width(10.dp))
                SmallLink("Hepsiyle aynı", onClick = reset)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton("−", value > range.start) { onChange(snap(value - step)); onDone?.invoke() }
            Slider(
                value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, onValueChangeFinished = onDone,
                colors = SliderDefaults.colors(thumbColor = Console.Accent, activeTrackColor = Console.Accent),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
            )
            StepButton("+", value < range.endInclusive) { onChange(snap(value + step)); onDone?.invoke() }
        }
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape, color = if (enabled) Console.AccentSoft else Console.Surface,
        border = BorderStroke(1.dp, if (enabled) Console.Accent else Console.Border),
        modifier = Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = Console.Subtitle.copy(color = if (enabled) Console.Accent else Console.InkMuted, fontSize = 22.sp))
        }
    }
}

private const val Y_STEP = 0.02f
private const val SPEED_STEP = 0.05f

/** Where the card sits, as a share of the height from the top: "%50". */
private fun placeText(y: Float) = "%" + (y * 100).roundToInt()

private fun speedText(v: Float) = String.format(java.util.Locale.US, "%.2fx", v)

@Composable
private fun PauseRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Checkbox(checked = on, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
        Text("Okunurken video dursun", style = Console.Small)
    }
}
