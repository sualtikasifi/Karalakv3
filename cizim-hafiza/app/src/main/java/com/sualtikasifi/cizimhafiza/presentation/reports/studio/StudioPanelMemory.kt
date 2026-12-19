package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryHook
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPace
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPicker
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPlan
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemorySource
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline
import java.util.Locale
import kotlin.math.roundToInt

// "Hafıza Testi" screens of the studio panel: the drawings, the hook, the pace, the sound, the preview, the video.

/** "Hafıza Testi" screen by screen: 1 drawings · 2 episode and hook · 3 pace and break · 4 sound · 5 preview · 6 make and share. */
internal fun memoryFlow(st: StudioState, vm: StudioViewModel, context: Context): List<FlowStep> {
    val m = st.memory
    val dealt = m.items.size >= MemoryTimeline.MIN_COUNT
    val plan = vm.memoryPlan(st)
    val hooks = vm.memoryHooks(st)
    val steps = listOf(
        FlowStep("Çizimler", "Çizimler", dealt, if (dealt) null else "Çizimler hazırlanıyor…", blocksNext = !dealt) {
            languageItems(st, vm)
            memoryStepDrawings(st, vm)
        },
        FlowStep("Kanca", "Bölüm ve açılış cümlesi", dealt) { memoryStepHook(st, vm, hooks) },
        FlowStep("Tempo", "Tempo ve mola", dealt) { memoryStepPace(st, vm) },
        FlowStep("Ses", "Ses, müzik ve efektler", st.voiceOn && m.music != null) { memoryStepSound(st, vm, plan) },
        FlowStep("Önizleme", "Önizle", false) { memoryStepPreview(st, vm, plan) },
        FlowStep("Üret", "Videoyu oluştur ve paylaş", st.video != null) {
            renderItems(st, vm)
            resultItems(st, vm, context)
        }
    )
    check(steps.size == MEMORY_STEPS) { "Hafıza Testi has $MEMORY_STEPS screens" }
    return steps
}

/** Step 1: where the drawings come from, how many, and the deal itself: each card swappable and movable. */
private fun LazyListScope.memoryStepDrawings(st: StudioState, vm: StudioViewModel) {
    val m = st.memory
    item(key = "mem-source") {
        Column {
            Text("Kaynak", style = Console.Label)
            Spacer(Modifier.height(4.dp))
            Segmented(
                options = MemorySource.entries.map { it.name to it.title },
                selected = m.source.name,
                onSelect = { vm.setMemorySource(MemorySource.valueOf(it)) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                when (m.source) {
                    MemorySource.Pool -> "Oyuncuların son turları. Çizeninin hatırlayamadığı bir çizim varsa teste girer: en zor kart odur, en sona sorulur."
                    MemorySource.Own -> "Sude'nin elle çizdiği çizimler."
                    MemorySource.Mixed -> "Önce oyuncuların çizimleri; yetmezse Sude'ninkiler."
                },
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text("Çizim sayısı", style = Console.Label)
            Spacer(Modifier.height(4.dp))
            Segmented(
                options = (MemoryTimeline.MIN_COUNT..MemoryTimeline.MAX_COUNT).map { "$it" to "$it" },
                selected = "${m.count}",
                onSelect = { vm.setMemoryCount(it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
            Text("5 çizim ≈ 25 sn, en çok izlenen uzunluk. 3–4 kolay test, 6–8 zor test.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
    item(key = "mem-actions") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(Icons.Filled.Shuffle, "Karıştır", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.reshuffleMemory() }
            if (m.source == MemorySource.Own) {
                ActionButton(Icons.Filled.Refresh, if (st.loading) "Okunuyor…" else "Çizimleri yenile", if (st.loading) Console.InkMuted else Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.refreshDrawings() }
            } else {
                val busy = st.real.loadingRecent
                ActionButton(Icons.Filled.Refresh, if (busy) "Okunuyor…" else "Havuzu yenile", if (busy) Console.InkMuted else Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.refreshRecent() }
            }
        }
    }
    m.error?.let { err ->
        item(key = "mem-error") {
            Surface(shape = RoundedCornerShape(12.dp), color = Console.WarningSoft, modifier = Modifier.fillMaxWidth()) {
                Text(err, style = Console.Small.copy(color = Console.WarningText), modifier = Modifier.padding(12.dp))
            }
        }
    }
    if (m.items.isEmpty()) {
        if (m.error == null) item(key = "mem-wait") {
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Console.Accent) }
        }
        return
    }
    val words = vm.memoryWords
    val last = m.order.lastOrNull()
    val candidates = vm.memoryCandidates(st).associateBy { it.item.key }
    val hardest = m.items.mapNotNull { candidates[it.key] }.takeIf { it.size == m.items.size }?.let { MemoryPicker.hardest(it) }
    item(key = "mem-help") {
        Text(
            "Gösterim sırası soldan sağa. Çizime dokun: başka çizimle değişir. ‹ › yerini değiştirir. Sağ üstteki numara sorulma sırası.",
            style = Console.Small
        )
    }
    m.items.withIndex().chunked(3).forEachIndexed { row, cells ->
        item(key = "mem-row-$row") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cells.forEach { (i, item) ->
                    MemoryThumb(
                        strokes = item.strokes,
                        word = words?.word(item.wordId, st.lang).orEmpty(),
                        shown = i + 1,
                        asked = m.order.indexOf(i) + 1,
                        forgot = item.drawerForgot,
                        hardestLast = i == last && i == hardest,
                        canLeft = i > 0, canRight = i < m.items.lastIndex,
                        onSwap = { vm.swapMemoryCard(i) }, onLeft = { vm.moveMemoryCard(i, -1) }, onRight = { vm.moveMemoryCard(i, 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - cells.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    item(key = "mem-order") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Sorulma sırası", style = Console.Label)
            Text(m.order.joinToString("  →  ") { i -> m.items.getOrNull(i)?.let { words?.word(it.wordId, st.lang) }.orEmpty() }, style = Console.Body)
            Text(
                if (hardest != null && last == hardest) "En zor çizim en sona soruluyor: kancada “Sonuncusu en zoru” kullanılabilir."
                else "Hiçbir çizim gösterildiği sırada sorulmaz: test sıra değil, hafıza ölçer.",
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
            val rate = memoryRate(st)
            Text(
                if (rate != null) "Havuzdaki son ${st.real.recent.size} çizimde oyuncular kendi çizimini %$rate oranla hatırladı. Bu oran kancada ve sonuç ekranında kullanılır."
                else "Oyuncuların hatırlama oranı, havuz bu oturumda okununca (en az $MEMORY_RATE_MIN çizim) kancada ve sonuç ekranında kullanılır.",
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** One card of the deal: the drawing (tap: swap), its word in the video's language, where it is shown and asked. */
@Composable
private fun MemoryThumb(
    strokes: List<com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke>, word: String, shown: Int, asked: Int, forgot: Boolean, hardestLast: Boolean,
    canLeft: Boolean, canRight: Boolean, onSwap: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit, modifier: Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Console.Surface,
        border = BorderStroke(if (hardestLast) 2.dp else 1.dp, if (hardestLast) Console.Accent else Console.Border),
        modifier = modifier.clip(RoundedCornerShape(12.dp))
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable(onClick = onSwap)) {
                StrokeCanvas(strokes = strokes, modifier = Modifier.fillMaxSize().padding(8.dp), strokeWidthPx = 4f)
                Badge("$shown", Console.Dark, Modifier.align(Alignment.TopStart))
                if (asked > 0) Badge("S$asked", if (hardestLast) Console.Accent else Console.Blue, Modifier.align(Alignment.TopEnd))
                if (forgot) {
                    Text(
                        "çizeni unuttu", style = Console.Label.copy(color = Color.White),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Console.Critical).padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                word.uppercase(Locale.ROOT).ifBlank { "—" }, style = Console.Label.copy(color = Console.Ink, fontWeight = FontWeight.SemiBold),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)) {
                Arrow("‹", canLeft, onLeft)
                Text("değiştir", style = Console.Small.copy(color = Console.Accent), textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable(onClick = onSwap).padding(vertical = 6.dp))
                Arrow("›", canRight, onRight)
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color, modifier: Modifier) {
    Text(
        text, style = Console.Label.copy(color = Color.White, fontWeight = FontWeight.Bold),
        modifier = modifier.padding(4.dp).clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

@Composable
private fun Arrow(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        symbol, style = Console.Title.copy(color = if (enabled) Console.Ink else Console.Border), textAlign = TextAlign.Center,
        modifier = Modifier.width(30.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp)
    )
}

/** Step 2: the episode (each deals other drawings) and the opening line, in the video's language. */
private fun LazyListScope.memoryStepHook(st: StudioState, vm: StudioViewModel, hooks: List<MemoryHook>) {
    val m = st.memory
    item(key = "mem-episode") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bölüm #${m.episode}", style = Console.Title)
                    Text(
                        (if (m.lastEpisode > 0) "Son yapılan: #${m.lastEpisode}. " else "") + "Her bölüm başka çizimlerle gelir; seri numarası izleyiciyi sonraki bölüme çağırır.",
                        style = Console.Small
                    )
                }
                StepButton("−") { vm.setMemoryEpisode(m.episode - 1) }
                Spacer(Modifier.width(6.dp))
                StepButton("+") { vm.setMemoryEpisode(m.episode + 1) }
            }
            Text("Videonun üstünde: ${MemoryCopy.seriesTag(st.lang, m.episode)}", style = Console.Small, modifier = Modifier.padding(top = 6.dp))
        }
    }
    item(key = "mem-hook-title") {
        Column {
            Text("Açılış cümlesi", style = Console.Subtitle)
            Text("İlk karede ekranda yazar, Karalak söyler: izleyici ilk 2 saniyede kalır ya da geçer. Turuncu kelimeler vurgulanır.", style = Console.Small)
        }
    }
    val filled = { h: MemoryHook -> memoryFilled(st, MemoryCopy.hook(h, st.lang)) }
    val custom = m.customHook.isNotBlank()
    val auto = vm.memoryAutoHook(st)
    item(key = "mem-hook-auto") {
        LineOption("Otomatik · ${auto.title}", filled(auto), selected = !custom && m.hook == null) { vm.setMemoryHook(null) }
    }
    hooks.forEach { h ->
        item(key = "mem-hook-${h.name}") {
            LineOption(h.title, filled(h), selected = !custom && m.hook == h) { vm.setMemoryHook(h) }
        }
    }
    item(key = "mem-hook-custom") {
        Column {
            Field("Kendi cümlen (vurgu için *yıldız* içine al)", m.customHook, vm::setMemoryCustomHook, lines = 2)
            val missing = MemoryHook.entries - hooks.toSet()
            if (missing.isNotEmpty()) Text(
                buildList {
                    if (MemoryHook.Rate in missing) add("“${MemoryHook.Rate.title}” havuz bu oturumda okununca (en az $MEMORY_RATE_MIN çizim) çıkar.")
                    if (MemoryHook.Last in missing || MemoryHook.ArtistForgot in missing) add("“${MemoryHook.Last.title}” en zor çizim en sona sorulunca, “${MemoryHook.ArtistForgot.title}” o çizimi çizeni de unutmuşsa çıkar.")
                }.joinToString(" "),
                style = Console.Small, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** Step 3: how fast the cards go, whether the first letters are given, and what Karalak says over the break. */
private fun LazyListScope.memoryStepPace(st: StudioState, vm: StudioViewModel) {
    val m = st.memory
    item(key = "mem-pace") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Tempo", style = Console.Subtitle)
            Spacer(Modifier.height(6.dp))
            Segmented(
                options = MemoryPace.entries.map { it.name to it.title },
                selected = m.pace.name,
                onSelect = { vm.setMemoryPace(MemoryPace.valueOf(it)) },
                modifier = Modifier.fillMaxWidth()
            )
            val n = m.items.size.takeIf { it > 0 } ?: m.count
            val seconds = (MemoryTimeline(n.coerceIn(MemoryTimeline.MIN_COUNT, MemoryTimeline.MAX_COUNT), m.pace).totalMs / 1000.0).roundToInt()
            Text(
                "Her çizim ${secs(m.pace.encodeMs)} sn görünür, her soruda ${secs(m.pace.askMs)} sn düşünme süresi var. Video ≈ $seconds sn (sesle biraz uzayabilir).",
                style = Console.Small, modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("İlk harfi göster", style = Console.Subtitle)
                    Text("Kutularda her cevabın ilk harfi yazar: daha kolay test, daha çok doğru, daha çok skor yorumu.", style = Console.Small)
                }
                Switch(checked = m.firstLetter, onCheckedChange = vm::setMemoryFirstLetter, colors = SwitchDefaults.colors(checkedTrackColor = Console.Accent))
            }
        }
    }
    item(key = "mem-distract-title") {
        Column {
            Text("Moladaki cümle", style = Console.Subtitle)
            Text("Karalak araya girip dikkat dağıtır: hatırlamak zorlaşır, sonuç daha çok konuşulur.", style = Console.Small)
        }
    }
    val lines = MemoryCopy.distractions(st.lang)
    val custom = m.customDistract.isNotBlank()
    item(key = "mem-distract-auto") {
        LineOption("Otomatik (bölüme göre sırayla)", lines[(m.episode - 1).mod(lines.size)], selected = !custom && m.distract !in lines.indices) { vm.setMemoryDistract(-1) }
    }
    lines.forEachIndexed { i, line ->
        item(key = "mem-distract-$i") { LineOption(null, line, selected = !custom && m.distract == i) { vm.setMemoryDistract(i) } }
    }
    item(key = "mem-distract-custom") { Field("Kendi cümlen", m.customDistract, vm::setMemoryCustomDistract) }
}

/** Step 4: Karalak's voice (the three lines), the music under the video, and how loud the effects are. */
private fun LazyListScope.memoryStepSound(st: StudioState, vm: StudioViewModel, plan: MemoryPlan?) {
    val m = st.memory
    voiceItems(st, vm, sample = plan?.lines()?.firstOrNull())
    item(key = "mem-music") {
        MusicCard(
            m.music, m.musicVolume, true, null, st.real.musicPlaying, st.real.customMusic, vm,
            onPick = vm::setMemoryMusic, onVolume = vm::setMemoryMusicVolume, onAdd = { uri -> vm.addMusic(uri) { vm.setMemoryMusic(it) } },
            underClip = false
        )
    }
    item(key = "mem-sfx") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Efektler", style = Console.Subtitle)
            Text("Kart çevirme, kalem, saat tıkırtısı, doğru cevap zili ve konfeti telefonda üretilir: telif derdi yok. 0 kapatır.", style = Console.Small)
            LabeledSlider("Efekt sesi", m.sfx, 0f..1f) { vm.setMemorySfx(it) }
        }
    }
}

/** Step 5: the preview, and the three lines as they will be said. */
private fun LazyListScope.memoryStepPreview(st: StudioState, vm: StudioViewModel, plan: MemoryPlan?) {
    item(key = "mem-preview") { PreviewCard(st, vm) }
    plan?.let { p ->
        item(key = "mem-lines") {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Text("Karalak'ın cümleleri", style = Console.Subtitle)
                listOf("Açılış" to p.hook, "Mola" to p.distract, "Kapanış" to p.cta).forEach { (name, text) ->
                    Text(name, style = Console.Label, modifier = Modifier.padding(top = 6.dp))
                    Text(accented(text), style = Console.Body)
                }
                Text(
                    "Kapak için ilk kareyi seç: kanca ve kapalı deste orada. Video sonu başa bağlanır; tekrar izlenme süresi uzar.",
                    style = Console.Small, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

/** One choice of a line: its name, the line (accents in the panel's orange), ticked when chosen. */
@Composable
private fun LineOption(title: String?, text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Console.AccentSoft else Console.Surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Console.Accent else Console.Border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            title?.let { Text(it, style = Console.Label.copy(color = if (selected) Console.AccentInk else Console.InkSecondary)) }
            Text(accented(text), style = Console.Body)
        }
    }
}

/** A line with its *marked* words in the panel's orange, as they stand out on the video. */
private fun accented(text: String): AnnotatedString = buildAnnotatedString {
    MemoryCopy.spans(text).forEach { (run, accent) ->
        if (accent) withStyle(SpanStyle(color = Console.AccentInk, fontWeight = FontWeight.Bold)) { append(run) } else append(run)
    }
}

/** A line with this deal's numbers filled in (how many drawings, for how long, the players' rate). */
private fun memoryFilled(st: StudioState, text: String): String {
    val m = st.memory
    val n = m.items.size.takeIf { it > 0 } ?: m.count
    return MemoryCopy.fill(text, n, (n * m.pace.encodeMs / 1000.0).roundToInt(), memoryRate(st))
}

private fun secs(ms: Long): String = String.format(Locale("tr"), "%.1f", ms / 1000.0)
