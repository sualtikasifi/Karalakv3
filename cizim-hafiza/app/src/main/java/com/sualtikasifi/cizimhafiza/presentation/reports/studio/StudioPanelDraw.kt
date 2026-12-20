package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.presentation.common.DrawTool
import com.sualtikasifi.cizimhafiza.presentation.common.DrawableCanvas
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButton
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleButtonStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing

// Step 1 of the real-life formats, third tab: a drawing made on the spot, of any word, that goes into the video like the others.

/** The prefix of the id a drawing made here gets, so the tab can list those (and only those) for taking out again. */
internal const val NEW_DRAWING_PREFIX = "yeni-"

/** "Yeni çizim": a word of your own, drawn by hand; it is added to the chosen drawings and the assistant reads it like any other. */
internal fun LazyListScope.stepNewDrawing(st: StudioState, vm: StudioViewModel) {
    val p = st.real.project
    val chosenIds = p?.reveals?.map { it.sampleId }.orEmpty()
    item(key = "nd-card") { NewDrawingCard(vm, chosenIds.size) }
    val mine = p?.drawings?.filter { it.id.startsWith(NEW_DRAWING_PREFIX) && it.id in chosenIds }.orEmpty()
    if (mine.isNotEmpty()) {
        item(key = "nd-title") { Text("Bu videoya eklediğin çizimler (dokununca çıkar)", style = Console.Label) }
        mine.chunked(3).forEach { row ->
            item(key = "nd-" + row.first().id) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { d ->
                        RealThumb(d.strokes, d.word, chosenIds.indexOf(d.id), Modifier.weight(1f)) {
                            vm.toggleReveal(RecentDrawing(d.id, d.word, d.seconds, d.nickname, d.level, d.frameId, d.strokes))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun NewDrawingCard(vm: StudioViewModel, chosen: Int) {
    var word by remember { mutableStateOf("") }
    // an immutable list swapped whole on each change: the canvas redraws its finished strokes when the list it is given changes
    var strokes by remember { mutableStateOf<List<DrawingStroke>>(emptyList()) }
    var drawing by remember { mutableStateOf(false) }
    // when the first line was started and the last one ended: the time the drawing took, which the card says
    var startedAt by remember { mutableLongStateOf(0L) }
    var endedAt by remember { mutableLongStateOf(0L) }
    val seconds = if (startedAt == 0L) 0 else ((endedAt - startedAt) / 1000L).toInt().coerceIn(1, 99)
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("Yeni çizim", style = Console.Subtitle)
        Text(
            "İstediğin kelimeyi yaz ve aşağıya çiz. “Videoya ekle”ye basınca çizim, havuzdaki çizimler gibi videoya girer: " +
                "asistan kelimeyi ve çizimi okuyup içeriği üretir. Çizim süresi, çizmeye başladığın andan son çizgiye kadar ölçülür (sonra değiştirebilirsin).",
            style = Console.Small
        )
        Spacer(Modifier.height(8.dp))
        Field("Çizilecek kelime", word, { word = it.take(40) })
        Spacer(Modifier.height(8.dp))
        // The drawing is made on a full-screen sheet (the whole phone is the paper, as in the game); this is what it looks like so far.
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp)).background(Color.White)
                .border(1.dp, Console.Border, RoundedCornerShape(12.dp))
                .clickable { drawing = true },
            contentAlignment = Alignment.Center
        ) {
            if (strokes.isEmpty()) Text("Çizmek için dokun", style = Console.Small)
            else StrokeCanvas(strokes = strokes, modifier = Modifier.fillMaxSize().padding(8.dp), strokeWidthPx = 5f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            ActionButton(Icons.Filled.Fullscreen, if (strokes.isEmpty()) "Tam ekran çiz" else "Çizime devam et", Console.Accent, Color.White, Modifier.weight(1.4f)) { drawing = true }
            ActionButton(Icons.Filled.Clear, "Temizle", Console.Surface, Console.Ink, Modifier.weight(1f)) { strokes = emptyList(); startedAt = 0L; endedAt = 0L }
        }
        if (drawing) FullScreenDrawing(
            word = word,
            strokes = strokes,
            onStroke = { s ->
                if (startedAt == 0L) startedAt = System.currentTimeMillis()
                strokes = strokes + listOf(s)
                endedAt = System.currentTimeMillis()
            },
            onProgress = { if (startedAt == 0L) startedAt = System.currentTimeMillis() },
            onErase = { s -> strokes = strokes.filter { it !== s } },
            onUndo = { strokes = strokes.dropLast(1) },
            onClear = { strokes = emptyList(); startedAt = 0L; endedAt = 0L },
            onDone = { drawing = false }
        )
        Text(
            if (strokes.isEmpty()) "$chosen/5 seçili" else "Çizim süresi: $seconds sn · $chosen/5 seçili",
            style = Console.Label, modifier = Modifier.padding(top = 8.dp)
        )
        Spacer(Modifier.height(4.dp))
        DarkButton("Videoya ekle", busy = false, enabled = word.isNotBlank() && strokes.isNotEmpty()) {
            vm.addNewDrawing(word, strokes, seconds.coerceAtLeast(1))
            word = ""; strokes = emptyList(); startedAt = 0L; endedAt = 0L
        }
    }
}

/**
 * The drawing sheet: the whole screen is the paper, like the game's own drawing screen, with the pen and eraser, undo and clear
 * under it and "Bitti" on top. Closing it (Bitti or Back) keeps the strokes and lands on the same Studio page, where the word is
 * written and the drawing is added to the video.
 */
@Composable
internal fun FullScreenDrawing(
    word: String,
    strokes: List<DrawingStroke>,
    onStroke: (DrawingStroke) -> Unit,
    onProgress: (DrawingStroke) -> Unit,
    onErase: (DrawingStroke) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    square: Boolean = false,
    clearLabel: String = "Temizle"
) {
    var tool by remember { mutableStateOf(DrawTool.PEN) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(Console.Bg).systemBarsPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(word.ifBlank { "Yeni çizim" }, style = Console.Subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                ActionButton(Icons.Filled.Check, "Bitti", Console.Accent, Color.White, Modifier.width(130.dp)) { onDone() }
            }
            Spacer(Modifier.height(8.dp))
            // a square sheet keeps a drawing made in the game's square canvas the shape it was
            Box(
                (if (square) Modifier.fillMaxWidth().aspectRatio(1f).align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth().weight(1f))
                    .clip(RoundedCornerShape(16.dp)).background(Color.White)
                    .border(1.dp, Console.Border, RoundedCornerShape(16.dp))
            ) {
                DrawableCanvas(
                    liveStrokes = strokes,
                    onStrokeFinished = onStroke,
                    onStrokeProgress = onProgress,
                    tool = tool,
                    onEraseStroke = onErase,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (square) Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Segmented(
                    options = listOf(DrawTool.PEN.name to "Kalem", DrawTool.ERASER.name to "Silgi"),
                    selected = tool.name,
                    onSelect = { tool = DrawTool.valueOf(it) },
                    modifier = Modifier.weight(1.3f)
                )
                ActionButton(Icons.Filled.Undo, "Geri al", Console.Surface, Console.Ink, Modifier.weight(1f)) { onUndo() }
                ActionButton(Icons.Filled.Clear, clearLabel, Console.Surface, Console.Ink, Modifier.weight(1f)) { onClear() }
            }
        }
    }
}

/**
 * Preview step: the drawing in the video can be fixed by hand, so a part Gemini keeps adding (a beak the bird never had) is drawn
 * into the drawing, or a part it keeps dropping is erased, instead of making clips again and again. The video redraws at once.
 */
@Composable
internal fun DrawingFixCard(d: RealDrawing, vm: StudioViewModel, busy: Boolean) {
    var strokes by remember(d.id) { mutableStateOf<List<DrawingStroke>>(d.strokes) }
    var open by remember { mutableStateOf(false) }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("Çizimi düzelt", style = Console.Subtitle)
        Text(
            "Gemini çizimde olmayan bir şeyi ekliyor ya da olan bir şeyi siliyorsa, çizimi buradan düzelt: eksik parçayı kalemle çiz, fazla çizgiyi silgiyle sil. " +
                "Videodaki çizim ve önizleme hemen yenilenir; yeni klip üretmen gerekmez. Silgi dokunduğun çizgiyi bütün olarak siler.",
            style = Console.Small
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp)).background(Color.White)
                .border(1.dp, Console.Border, RoundedCornerShape(12.dp))
                .clickable(enabled = !busy) { strokes = d.strokes; open = true },
            contentAlignment = Alignment.Center
        ) { StrokeCanvas(strokes = d.strokes, modifier = Modifier.fillMaxSize().padding(8.dp), strokeWidthPx = 5f) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            ActionButton(Icons.Filled.Fullscreen, "Çizimi düzenle", Console.Accent, Color.White, Modifier.weight(1.4f)) { if (!busy) { strokes = d.strokes; open = true } }
            if (d.edited) ActionButton(Icons.Filled.Undo, "Orijinale dön", Console.Surface, Console.Ink, Modifier.weight(1f)) { if (!busy) vm.restoreDrawing(d.id) }
        }
        if (d.edited) Text("Düzenlendi · orijinal çizim saklı", style = Console.Label, modifier = Modifier.padding(top = 8.dp))
        if (open) FullScreenDrawing(
            word = d.word,
            strokes = strokes,
            onStroke = { s -> strokes = strokes + listOf(s) },
            onProgress = {},
            onErase = { s -> strokes = strokes.filter { it !== s } },
            onUndo = { strokes = strokes.dropLast(1) },
            onClear = { strokes = d.originalStrokes ?: d.strokes },
            onDone = { open = false; vm.editDrawingStrokes(d.id, strokes) },
            square = true,
            clearLabel = "Baştan"
        )
    }
}

/** Step 1, fourth tab: the link for friends, and what they sent; a tap puts the drawing in the video (it becomes the Tom Curtis drawing). */
internal fun LazyListScope.stepFriends(st: StudioState, vm: StudioViewModel) {
    val r = st.real
    val p = r.project
    val chosenIds = p?.reveals?.map { it.sampleId }.orEmpty()
    item(key = "fr-card") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Arkadaşlarım", style = Console.Subtitle)
            Text(
                "Bağlantıyı arkadaşlarına gönder: tıklayınca uygulamada çizim ekranı açılır, çizip gönderirler ve çizim buraya düşer. " +
                    "Kelime yazarsan bağlantı o kelimeyi çizdirir; boş bırakırsan herkes kendi kelimesini seçer.",
                style = Console.Small
            )
            Spacer(Modifier.height(8.dp))
            Field("Çizdirilecek kelime (isteğe bağlı)", r.friendWord, { vm.setFriendWord(it) })
            Spacer(Modifier.height(4.dp))
            Text(friendLink(r.friendWord), style = Console.Label)
            Spacer(Modifier.height(8.dp))
            DarkButton("Bağlantıyı gönder", busy = false, enabled = true) { vm.shareFriendLink(r.friendWord) }
            Spacer(Modifier.height(8.dp))
            ActionButton(Icons.Filled.Refresh, if (r.friendsBusy) "Okunuyor…" else "Gelenleri yenile", if (r.friendsBusy) Console.InkMuted else Console.Surface, Console.Ink, Modifier.fillMaxWidth()) { vm.refreshFriends() }
            r.friendsError?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 4.dp)) }
            Text("${chosenIds.size}/5 seçili", style = Console.Label, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (r.friends.isEmpty()) {
        item(key = "fr-empty") { Text(if (r.friendsBusy) "Okunuyor…" else "Henüz gelen çizim yok.", style = Console.Small) }
        return
    }
    item(key = "fr-title") { Text("Gelen çizimler (dokununca videoya girer, tekrar dokununca çıkar)", style = Console.Label) }
    r.friends.chunked(3).forEach { row ->
        item(key = "fr-" + row.first().id) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f ->
                    val label = (if (f.seen) "" else "• ") + f.word + if (f.author.isNotBlank()) " · " + f.author else ""
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        RealThumb(f.strokes, label, chosenIds.indexOf(FRIEND_DRAWING_PREFIX + f.id), Modifier.fillMaxWidth()) { vm.toggleFriendDrawing(f) }
                        var sure by remember(f.id) { mutableStateOf(false) }
                        Spacer(Modifier.height(6.dp))
                        ConsoleButton(
                            if (sure) "Emin misin?" else "Sil",
                            {
                                if (!sure) sure = true else {
                                    if ((FRIEND_DRAWING_PREFIX + f.id) in chosenIds) vm.toggleFriendDrawing(f)
                                    vm.deleteFriendDrawing(f.id)
                                }
                            },
                            Modifier.fillMaxWidth(), icon = Icons.Filled.Delete, height = 36.dp, style = ConsoleButtonStyle.DangerSoft
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    item(key = "fr-delete") {
        val removable = r.friends.filter { it.seen && (FRIEND_DRAWING_PREFIX + it.id) !in chosenIds }
        if (removable.isNotEmpty()) SmallLink("Görülüp videoya girmeyenleri sil (${removable.size})", Console.Critical) { removable.forEach { vm.deleteFriendDrawing(it.id) } }
    }
}
