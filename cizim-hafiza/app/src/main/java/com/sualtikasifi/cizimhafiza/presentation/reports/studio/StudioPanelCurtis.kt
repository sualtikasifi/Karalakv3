package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisGroup
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisEnding
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisOpening
import kotlin.math.roundToLong
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealProject
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal

// "Tom Curtis" screens of the studio panel: the drawing turned real, with no voice, a still layer over the clip, and a loop.

/**
 * "Tom Curtis" screen by screen (the numbers are the ones [setCurtisStep] speaks of): 1 drawing · 2 recipe · 3 ChatGPT ·
 * 4 player (picture, frame, time) · 5 picture · 6 scene · 7 Gemini · 8 clip · 9 layout · 10 music · 11 comments · 12 preview · 13 make and share. It works on
 * the "Gerçek Olsaydı" project, so a drawing prepared on one tab is there on the other; its prompts are its own.
 */
internal fun curtisFlow(st: StudioState, vm: StudioViewModel, context: Context): List<FlowStep> {
    val r = st.real
    val p = r.project
    val hasDrawing = p != null && p.reveals.isNotEmpty()
    val f = p?.opening
    /** A screen of the drawing the video is made of; with several drawings kept, the one the video is made of is picked on top. */
    fun forDrawing(block: LazyListScope.(RealReveal, RealProject) -> Unit): LazyListScope.() -> Unit = {
        if (f == null || p == null) needDrawing()
        else {
            if (p.reveals.size > 1) item(key = "tc-switch") {
                Column {
                    Text("Bu videonun çizimi", style = Console.Label)
                    Segmented(
                        options = p.reveals.map { rv -> rv.sampleId to (p.drawing(rv.sampleId)?.word?.ifBlank { null } ?: "çizim") },
                        selected = f.sampleId,
                        onSelect = { vm.moveRevealFirst(it) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            this.block(f, p)
        }
    }
    val steps = listOf(
        FlowStep("Çizim", "Çizimi seç", hasDrawing, if (hasDrawing) null else "Devam etmek için bir çizim seç.", blocksNext = !hasDrawing) {
            languageItems(st, vm)
            stepChoose(st, vm)
        },
        FlowStep("Tarif", "Asistan çizimi tarif etsin", f?.describe?.isNotBlank() == true, content = forDrawing { rv, _ -> stepPrompt(st, vm, rv, context) }),
        FlowStep("ChatGPT", "Gerçekçi görsel için ChatGPT'ye gönder", f?.image != null, content = forDrawing { rv, _ -> curtisChatGpt(vm, rv, context) }),
        FlowStep("Oyuncu", "Profil fotoğrafı, çerçeve ve süre", p != null && f != null && p.drawing(f.sampleId)?.nickname?.isNotBlank() == true, content = forDrawing { rv, pr ->
            item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    Text("Kartta görünen oyuncu", style = Console.Subtitle)
                    Text(
                        "Çizimi seçince oyuncu kendiliğinden hazır gelir (ad, seviye, çerçeve, resim); “Başka” anında yenisini koyar. Kullanıcı adı, profil fotoğrafı, oyundaki çerçevesi ve çizim süresi. Fotoğraf seçmezsen oyunun varsayılan resmi görünür; " +
                            "çerçevede “Yok”u seçersen fotoğraf beyaz bir halkada durur. Süre, videodaki büyük “… saniyede” yazısıdır. ChatGPT görseli üretirken bunu ayarlayabilirsin.",
                        style = Console.Small
                    )
                    PlayerEditor(pr.drawing(rv.sampleId), vm, r.busy != null, curtis = true)
                }
            }
        }),
        FlowStep("Görsel", "ChatGPT görselini yükle", f?.image != null, content = forDrawing { rv, _ -> stepUpload(st, vm, rv) }),
        FlowStep("Sahne", "Video senaryosunu seç", f?.sceneChosen == true, content = forDrawing { rv, _ -> stepScene(st, vm, rv) }),
        FlowStep("Gemini", "Gemini'ye gönder", f?.clip != null, content = forDrawing { rv, _ -> curtisGemini(vm, rv, context) }),
        FlowStep("Klip", "Gemini videosunu yükle", f?.clip != null, content = forDrawing { rv, _ -> stepClip(st, vm, rv) }),
        FlowStep("Yerleşim", "Açılış ve yerleşim", f?.clip != null, pinned = { PreviewCard(st, vm, compact = true) }, content = forDrawing { rv, pr -> stepCurtisLayout(st, vm, pr.drawing(rv.sampleId), opening = rv) }),
        FlowStep("Müzik", "Arka plan müziği", f?.music != null, content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 4) }),
        FlowStep("Yorumlar", "Yorum okuma", f?.comments?.isNotEmpty() == true, pinned = { PreviewCard(st, vm, compact = true) }, content = forDrawing { rv, _ -> curtisCommentItems(st, vm, rv) }),
        FlowStep("Önizleme", "Önizle", false, content = forDrawing { rv, pr ->
            item(key = "tc-preview") { PreviewCard(st, vm) }
            pr.drawing(rv.sampleId)?.let { d -> item(key = "tc-fix-" + d.id) { DrawingFixCard(d, vm, r.busy != null) } }
        }),
        FlowStep("Üret", "Videoyu oluştur ve paylaş", st.video != null) {
            renderItems(st, vm)
            curtisPostItems(st, vm)
            resultItems(st, vm, context)
        }
    )
    check(steps.size == CURTIS_STEPS) { "Tom Curtis has $CURTIS_STEPS screens" }
    return steps
}

/** Screen 3: the doodle goes to ChatGPT with the prompt for a realistic picture. */
private fun LazyListScope.curtisChatGpt(vm: StudioViewModel, f: RealReveal, context: Context) {
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "“ChatGPT'ye gönder”: çizim paylaşılır, istem panoya kopyalanır; ChatGPT'de yapıştırıp gönder. İstem gerçek bir fotoğraf ister: " +
                    "çizimin tuhaf şekli ve yüz ifadesi aynen kalır, ama her parça gerçek bir malzemeye döner. Nesne görselin alt yarısında durur, üst yarı yazılara kalır. ChatGPT görseli üretirken sonraki adımda oyuncuyu ve süreyi ayarla.",
                style = Console.Small
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Share, "ChatGPT'ye gönder", Console.Accent, Color.White, Modifier.weight(1.4f)) { vm.shareDoodle(f.sampleId) }
                ActionButton(Icons.Filled.ContentCopy, "İstem", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.imagePrompt(f.sampleId)?.let { copy(context, it) } }
            }
            if (f.describe.isBlank()) Text("İstem boş görünüyorsa önce 2. adımda asistana hazırlat.", style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 6.dp))
            Text(
                "Görsel çizgi filme kaçarsa ChatGPT'ye “daha gerçek bir fotoğraf olsun, çizgi film olmasın” yaz.",
                style = Console.Small, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** Screen 6: the picture and the video prompt go to Gemini together; the clip starts on the very picture. */
private fun LazyListScope.curtisGemini(vm: StudioViewModel, f: RealReveal, context: Context) {
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Gemini'ye gönder", style = Console.Label)
            Text(
                "Görsel ve video istemi birlikte gider; Gemini'de Video'yu seçip gönder. Video görselin aynısıyla başlar; çizilen şey gerçeği gibi doğal davranır ama şekli hiç değişmez; " +
                    "yalnızca gerçek sesler olur, müzik ve konuşma olmaz. Seslendirme yok: müziği 10. adımda sen eklersin.",
                style = Console.Small
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Share, "Gemini'ye gönder", Console.Accent, Color.White, Modifier.weight(1.4f)) { vm.shareToGemini(f.sampleId) }
                ActionButton(Icons.Filled.ContentCopy, "İstem", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.videoPrompt(f.sampleId)?.let { copy(context, it) } }
            }
            if (f.image == null) Text("Göndermek için önce görseli yükle.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Screen 9: the three groups placed on the clip, one at a time, with a live preview; and the challenge the message ends on. */
internal fun LazyListScope.stepCurtisLayout(st: StudioState, vm: StudioViewModel, d: RealDrawing?, multiTarget: String? = null, opening: RealReveal? = null) {
    val r = st.real
    if (opening != null) item(key = "tc-head") { HeadCard(opening, d, st, vm) }
    if (opening != null) item(key = "tc-opening") { OpeningCard(opening, st, vm) }
    // "Çoklu video": the picked video has its own place (until it is given one, the shared place); the setters below speak for it
    val c = multiTarget?.let { r.multiLayouts[it] } ?: r.curtis
    val set: (CurtisLayout) -> Unit = { l -> if (multiTarget != null) vm.setMultiLayout(multiTarget, l) else vm.setCurtisLayout(l) }
    // the preview itself is pinned beside this list by the step (FlowStep.pinned), so it stays in view while the sliders move
    item {
        var group by remember { mutableStateOf(CurtisGroup.Card) }
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Neyi yerleştiriyorsun?", style = Console.Label)
            Segmented(
                options = CurtisGroup.entries.map { it.name to it.title },
                selected = group.name,
                onSelect = { group = CurtisGroup.valueOf(it) },
                modifier = Modifier.fillMaxWidth()
            )
            if (group == CurtisGroup.Card) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Checkbox(checked = c.wordOn, onCheckedChange = { on -> set(c.copy(wordOn = on)) }, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
                Text("Kartın altında kelimeyi göster (Kelime: …)", style = Console.Small)
            }
            if (group != CurtisGroup.Card) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Checkbox(checked = c.on(group), onCheckedChange = { on -> vm.setCurtisGroupOn(group, on, multiTarget) }, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
                Text("Videoda göster", style = Console.Small)
            }
            PreciseSlider("Boyut", c.scale(group), CurtisLayout.MIN_SCALE..CurtisLayout.MAX_SCALE) { set(c.with(group, scale = it)) }
            PreciseSlider("Sağa–sola", c.x(group), 0f..1f) { set(c.with(group, x = it)) }
            PreciseSlider("Yukarı–aşağı", c.y(group), 0f..1f) { set(c.with(group, y = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SmallLink("Aynala") { if (multiTarget != null) vm.mirrorMultiLayout(multiTarget) else vm.mirrorCurtisLayout() }
                SmallLink(if (multiTarget != null) "Ortak yerleşime dön" else "Varsayılana dön") { if (multiTarget != null) vm.resetMultiLayout(multiTarget) else vm.resetCurtisLayout() }
            }
            Text(
                "Mesaj ve uygulama bandı varsayılan olarak kapalı: ilk saniyede reklam gibi görünüp kaydırılıyordu. Kart her zaman görünür. " +
                    "Aynala: kart ile mesaj yer değiştirir (nesne görselin öbür yanındaysa). Hepsini ekranın üst yarısında tut: " +
                    "alttaki beşte birlik kısmı ve sağ kenarı TikTok ile Instagram'ın kendi yazıları ve düğmeleri kaplar.",
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
    if (d != null) item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Çizim süresi: ${d.seconds.coerceAtLeast(1)} sn", style = Console.Label)
            Segmented(
                options = (3..8).map { "$it" to "$it sn" },
                selected = d.seconds.toString(),
                onSelect = { vm.setDrawingSeconds(d.id, it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
            Text("Başka bir süre için 4. adımdaki (Oyuncu) alana yaz.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Mesajın sorusu", style = Console.Label)
            CurtisCopy.ASKS.forEachIndexed { i, ask ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.setCurtisAsk(i) }
                ) {
                    RadioButton(selected = r.curtisAsk == i, onClick = { vm.setCurtisAsk(i) }, colors = RadioButtonDefaults.colors(selectedColor = Console.Accent))
                    Text(ask, style = Console.Small)
                }
            }
            Text("Videoda seçtiğin dilde yazılır.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * The hook over the top of the video: one fixed line, the series tag over it ("Gerçek Olsaydı • Bölüm 4"), and the
 * word under the card as the video says it.
 */
@androidx.compose.runtime.Composable
private fun HeadCard(rv: RealReveal, d: RealDrawing?, st: StudioState, vm: StudioViewModel) {
    val r = st.real
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("Kanca ve seri", style = Console.Subtitle)
        Text(
            "Üst ortada videonun başından sonuna duran tek satır. Kısa tut (5–6 kelime): bir bakışta okunmalı. Kelimeyi tekrar etme, o kartın altında yazıyor.",
            style = Console.Small
        )
        // two buttons: the assistant writes a line (again: another); and a box to write the rough idea it makes the line from
        var ideaOpen by remember { mutableStateOf(false) }
        var listOpen by remember { mutableStateOf(false) }
        var ideaText by remember(r.topIdea) { mutableStateOf(r.topIdea) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            ActionButton(
                Icons.Filled.AutoAwesome,
                if (r.topBusy) "Yazılıyor…" else if (rv.topOptions.isNotEmpty()) "Kanca seç (${rv.topOptions.size})" else "Kanca üret",
                Console.Accent, Color.White, Modifier.weight(1f)
            ) { if (!r.topBusy) { if (rv.topOptions.isNotEmpty()) listOpen = true else vm.writeTopLine() } }
            ActionButton(Icons.Filled.Edit, if (r.topIdea.isBlank()) "Fikrimi yaz" else "Fikrim ✓", Console.Surface, Console.Ink, Modifier.weight(1f)) { ideaOpen = true }
        }
        if (r.topIdea.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Yönlendirme: “${r.topIdea.take(80)}${if (r.topIdea.length > 80) "…" else ""}”", style = Console.Small, modifier = Modifier.weight(1f))
            SmallLink("Temizle") { vm.setTopIdea("") }
        }
        if (listOpen) AlertDialog(
            onDismissRequest = { listOpen = false },
            title = { Text("Kanca seç") },
            text = {
                Column {
                    Text("Asistanın tek seferde yazdığı adaylar (paketten açtıysan paketin adayları da burada). Dokun, videoya girsin.", style = Console.Small)
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                        rv.topOptions.forEach { opt ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.setCurtisTopLine(opt); listOpen = false }
                            ) {
                                RadioButton(selected = rv.topLine == opt, onClick = { vm.setCurtisTopLine(opt); listOpen = false }, colors = RadioButtonDefaults.colors(selectedColor = Console.Accent))
                                Text(opt, style = Console.Small.copy(color = Console.Ink))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { if (!r.topBusy) vm.writeTopLine() }) { Text(if (r.topBusy) "Yazılıyor…" else "10 yeni aday") } },
            dismissButton = { TextButton(onClick = { listOpen = false }) { Text("Kapat") } }
        )
        if (ideaOpen) AlertDialog(
            onDismissRequest = { ideaOpen = false },
            title = { Text("Kanca için fikrin") },
            text = {
                Column {
                    Text("Kabaca yaz: yapay zeka bunu daha temiz, kısa ve profesyonel bir kanca satırına çevirir. Yazdığın, sonraki “Yenisini üret” basışlarında da geçerli kalır; silmek için boş bırakıp Üret'e bas.", style = Console.Small)
                    Field("Fikrim", ideaText, { ideaText = it.take(500) }, lines = 5)
                }
            },
            confirmButton = { TextButton(onClick = { vm.setTopIdea(ideaText); ideaOpen = false; vm.writeTopLine() }) { Text("Üret") } },
            dismissButton = { TextButton(onClick = { ideaOpen = false }) { Text("Vazgeç") } }
        )
        Field("Kanca yazısı (boş: yok)", rv.topLine, { vm.setCurtisTopLine(it) })
        Text("Kartın yanında büyük harfle, manşet gibi durur; uzun yazı alt satırlara geçer, kartın altını çok aşarsa küçülür.", style = Console.Small, modifier = Modifier.padding(top = 2.dp))
        Text("Seri etiketi", style = Console.Label, modifier = Modifier.padding(top = 10.dp))
        Field("Seri adı (bu telefonda saklanır, boş: yok)", r.curtisSeries, { vm.setCurtisSeries(it) })
        Field("Bölüm no (boş: numara yok)", if (rv.episode > 0) rv.episode.toString() else "", { v -> vm.setCurtisEpisode(v.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0) }, numeric = true)
        if (r.curtisLastEpisode > 0 && rv.episode != r.curtisLastEpisode + 1) Row(Modifier.padding(top = 4.dp)) {
            SmallLink("Son verilen bölüm ${r.curtisLastEpisode}: bunu ${r.curtisLastEpisode + 1} yap") { vm.setCurtisEpisode(r.curtisLastEpisode + 1) }
        }
        val tag = CurtisCopy.seriesTag(r.curtisSeries, rv.episode, st.lang)
        Text(if (tag.isEmpty()) "Etiket yok." else "Videoda: “$tag”", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        Text("Kartın altındaki kelime", style = Console.Label, modifier = Modifier.padding(top = 10.dp))
        val own = d?.word?.trim().orEmpty().replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale("tr")) else it.toString() }
        Field("Videodaki kelime (boş: “$own”)", rv.wordLabel, { vm.setCurtisWordLabel(it) })
        Text(
            "“${CurtisCopy.wordLabel(st.lang)} …” videonun dilinde yazılır; video Türkçe değilse kelimeyi o dilde yaz. Kelimeyi gizlemek için aşağıda Çizim kartı > “Kartın altında kelimeyi göster”.",
            style = Console.Small, modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/**
 * How the video opens: on the game's own drawing screen, the drawing done on its canvas; a bright line wipes up from the
 * bottom and the real thing is there under it, then the drawing shrinks into its card. And how it ends: the screen comes
 * back down over the clip, so it loops.
 */
@androidx.compose.runtime.Composable
private fun OpeningCard(rv: RealReveal, st: StudioState, vm: StudioViewModel) {
    val ms = CurtisOpening.clamp(rv.openMs)
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("Açılış", style = Console.Subtitle)
        Text(
            "Varsayılan kapalı: video doğrudan gerçek yaratığın ilk hareketiyle açılır. Açarsan video, oyunun çizim ekranıyla açılır (kelime, süre, tuvalde çizim). Alttan parlak bir çizgi yukarı çıkar, ekranı silip gerçek görüntüyü açar " +
                "(gerçek görüntünün üstünde çizim kalmaz); perde kalkınca klip, köşedeki kartıyla birlikte oynar.",
            style = Console.Small
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Checkbox(checked = ms > 0L, onCheckedChange = { on -> vm.setCurtisOpening(if (on) CurtisOpening.DEFAULT_MS else 0L) }, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
            Text("Oyun ekranıyla aç", style = Console.Small)
        }
        if (ms > 0L) {
            StepSlider("Süre", ms / 1000f, CurtisOpening.MIN_MS / 1000f..CurtisOpening.MAX_MS / 1000f, 0.1f, { v -> String.format(java.util.Locale.US, "%.1f sn", v) }) { v ->
                vm.setCurtisOpening((v * 10f).roundToLong() * 100L)
            }
            Text(
                "Perde son ${String.format(java.util.Locale.US, "%.1f", CurtisOpening.wipeMs(ms) / 1000f)} saniyede kalkar; öncesinde oyun ekranı durur. " +
                    "Klibin ilk karesi perdenin altında görünür: Klip adımında başlangıcı, en hareketli anı hemen geleceği yere ayarla.",
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
        } else {
            Text("Kapalı: video ilk karede hareket eden gerçek görüntüyle açılır; Klip adımında başlangıcı en ani hareketin hemen öncesine ayarla.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
        Text("Bitiş", style = Console.Subtitle, modifier = Modifier.padding(top = 12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = rv.endOn, onCheckedChange = { vm.setCurtisEnding(it) }, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
            Text("Sonda oyun ekranına dön (döngü)", style = Console.Small)
        }
        Text(
            "Klibin son ${String.format(java.util.Locale.US, "%.1f", CurtisEnding.MS / 1000f)} saniyesinde oyun ekranı yukarıdan perde gibi iner ve videonun ilk karesi olur; " +
                "video fark edilmeden başa sarar (tekrar izlenme artar). Açılış kapalıysa klip kendi ilk karesine yumuşakça döner.",
            style = Console.Small
        )
    }
}

/** On the last screen: a ready post text (the time, what it would be for real, and the challenge) and the hashtags, in the video's language. */
private fun LazyListScope.curtisPostItems(st: StudioState, vm: StudioViewModel) {
    val p = st.real.project ?: return
    val f = p.featured ?: return
    val d = p.drawing(f.sampleId) ?: return
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Paylaşım metni", style = Console.Label)
            Text(
                "Açıklama ve etiketler videonun dilinde, hazır yazılır; video bitince aşağıda düzenleyebilirsin. Videoda ve metinde “Tom Curtis” adı geçmez.",
                style = Console.Small
            )
            SmallLink("Hazır açıklamayı ve etiketleri yaz") {
                vm.setCaption(CurtisCopy.caption(d.word, d.seconds, st.real.curtisAsk, st.lang))
                vm.setHashtags(CurtisCopy.hashtags(st.lang))
            }
        }
    }
}
