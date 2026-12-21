package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealEnding
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealOpening
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealLine
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleChip
import com.sualtikasifi.cizimhafiza.presentation.wordcount.categoryEmoji
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.ElevenLabs
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CardLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CaptionPlace
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealProject
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import java.util.Locale

// "Gerçek Olsaydı" screens of the studio panel: the steps of the wizard, the library and the settings tab.

/** "Gerçek Olsaydı": the latest drawings of players who allowed it, three of them, each turned real with ChatGPT and Gemini. */
/** The names of the five screens of lines and music (see [voiceStepItems]). */
internal val VOICE_STEPS = listOf("Kanca", "Anlatıcı", "Kapanış", "Müzik", "Bitiş sesi")

internal fun voiceDone(n: Int, f: RealReveal?): Boolean = when (n) {
    1 -> f?.hook?.voice != null
    2 -> f?.narration?.voice != null
    3 -> f?.outro?.voice != null
    4 -> f?.music != null
    else -> f?.endLine?.voice != null
}

/** A step that needs the drawing, until one is chosen. */
internal fun LazyListScope.needDrawing() {
    item { ConsoleCard(Modifier.fillMaxWidth()) { Text("Önce 1. adımda bir çizim seç.", style = Console.Small) } }
}

/**
 * "Gerçek Olsaydı" screen by screen (the numbers are the ones [setRealStep] and [REAL_FIRST_VOICE_STEP] speak of):
 * 1 drawing · 2 recipe · 3 ChatGPT · 4 player · 5 picture · 6 scene · 7 Gemini · 8 clip · 9 card · 10 hook · 11 narrator ·
 * 12 closing · 13 music · 14 end · 15 preview · 16 make and share.
 */
internal fun realFlow(st: StudioState, vm: StudioViewModel, context: Context): List<FlowStep> {
    val r = st.real
    val p = r.project
    val hasDrawing = p != null && p.reveals.isNotEmpty()
    val f = p?.opening
    /** A screen of the drawing the video is made of; with several drawings kept, the one the video is made of is picked on top. */
    fun forDrawing(block: LazyListScope.(RealReveal, RealProject) -> Unit): LazyListScope.() -> Unit = {
        if (f == null || p == null) needDrawing()
        else {
            if (p.reveals.size > 1) item(key = "wz-switch") {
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
        FlowStep("ChatGPT", "Görsel için ChatGPT'ye gönder", f?.image != null, content = forDrawing { rv, _ -> stepChatGpt(vm, rv, context) }),
        FlowStep("Oyuncu", "Kartta görünen oyuncu", p != null && f != null && p.drawing(f.sampleId)?.nickname?.isNotBlank() == true, content = forDrawing { rv, pr -> stepPlayer(st, vm, rv, pr) }),
        FlowStep("Görsel", "ChatGPT görselini yükle", f?.image != null, content = forDrawing { rv, _ -> stepUpload(st, vm, rv) }),
        FlowStep("Sahne", "Video senaryosunu seç", f?.sceneChosen == true, content = forDrawing { rv, _ -> stepScene(st, vm, rv) }),
        FlowStep("Gemini", "Gemini'ye gönder", f?.clip != null, content = forDrawing { rv, _ -> stepGemini(vm, rv, context) }),
        FlowStep("Klip", "Gemini videosunu yükle", f?.clip != null, content = forDrawing { rv, _ -> stepClip(st, vm, rv) }),
        FlowStep("Kart", "Karalak kartını yerleştir", f?.clip != null, pinned = { PreviewCard(st, vm, compact = true) }, content = forDrawing { _, _ -> stepCard(st, vm) }),
        FlowStep("Kanca", "Kanca cümlesi", voiceDone(1, f), content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 1) }),
        FlowStep("Anlatıcı", "Anlatıcı cümlesi", voiceDone(2, f), content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 2) }),
        FlowStep("Kapanış", "Kapanış cümlesi", voiceDone(3, f), content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 3) }),
        FlowStep("Müzik", "Müzik", voiceDone(4, f), content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 4) }),
        if (st.format == StudioFormat.RealOrganic) FlowStep("Son", "Filigran ve döngü", true, content = forDrawing { _, _ -> item { OrganicEndCard(st.real, vm) } })
        else FlowStep("Bitiş", "Bitiş kartı ve sesi", voiceDone(5, f), content = forDrawing { rv, pr -> voiceStepItems(st, vm, rv, pr, 5) }),
        FlowStep("Önizleme", "Önizle", false) { item { PreviewCard(st, vm) } },
        FlowStep("Üret", "Videoyu oluştur ve paylaş", st.video != null) {
            renderItems(st, vm)
            resultItems(st, vm, context)
        }
    )
    check(steps.size == REAL_STEPS) { "Gerçek Olsaydı has $REAL_STEPS screens" }
    return steps
}

/** The finished pieces kept on this phone, to watch or to make into a new video. */
internal fun LazyListScope.libraryTab(st: StudioState, vm: StudioViewModel) {
    val r = st.real
    item { Step("★", "Kütüphane", "${r.library.size} kayıt · ${megabytes(r.libraryBytes)}") }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "Ürettiğin görseller ve videolar telefonda otomatik saklanır (uygulamanın boyutunu büyütmez). " +
                    "Kancası, kapanışı ve sesleriyle birlikte; yani her kayıt hazır bir video (stok). Birini seçip yeniden video yapabilirsin.",
                style = Console.Small
            )
        }
    }
    if (r.library.isEmpty()) item { Text("Henüz kayıt yok. Görsel ya da video eklediğin her çizim buraya düşer.", style = Console.Small) }
    r.library.chunked(3).forEach { row ->
        item(key = "lib-" + row.first().id) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it -> LibraryThumb(it, r.librarySelected.indexOf(it.id), vm, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (r.library.isNotEmpty()) item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Projeye almak için kartın köşesindeki yuvarlağa dokun; video ilk seçtiğinle yapılır, diğerleri sırada bekler. Karta dokunursan izlersin.", style = Console.Small)
            Spacer(Modifier.height(8.dp))
            DarkButton(
                text = if (r.librarySelected.isEmpty()) "Video yapmak için kayıt seç" else if (r.librarySelected.size == 1) "Bu kayıtla video yap" else "${r.librarySelected.size} kaydı projeye al",
                busy = false,
                enabled = r.librarySelected.isNotEmpty()
            ) { vm.libraryMakeVideo() }
        }
    }
    r.libraryView?.let { id -> r.library.find { it.id == id }?.let { item { LibraryViewer(it, vm) } } }
    item { HookResults(r.library) }
}

/** What is set once and left: the model that writes, Karalak's voice (ElevenLabs). */
internal fun LazyListScope.settingsTab(st: StudioState, vm: StudioViewModel) {
    item { Step("⚙", "Yazan model") }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Asistan çizimleri okuyup istemleri, sahneleri, kancayı, anlatıcıyı ve kapanışı bu modelle yazar (OpenRouter anahtarı Araçlar › API anahtarları sayfasında).", style = Console.Small)
            Field("Model (OpenRouter kimliği)", st.analysisModel, { vm.setAnalysisModel(it) }, lines = 1)
            st.aiModel?.let { Text("Son yazımı yazan model: $it", style = Console.Small) }
            st.aiCost?.let { Text("Son yazımın maliyeti: " + OpenRouterClient.usd(it), style = Console.Small) }
        }
    }
    item { Step("♪", "Karalak'ın sesi (ElevenLabs)") }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Kanca, anlatıcı, kapanış ve bitiş görselinin cümleleri bu sesle seslendirilir. Ayarı değiştirirsen yeni seslendirmeler değişir; videoya eklenmiş ses değişmez.", style = Console.Small)
            ElevenSettings(st, vm)
            st.voiceError?.let { Text(it, style = Console.Small.copy(color = Console.Critical)) }
        }
    }
}

/** A word lower-cased and without Turkish accents, so "kedi", "KEDİ" and "Kédi" find one another. */
private fun foldForSearch(text: String): String = text.lowercase(java.util.Locale("tr"))
    .map { when (it) { 'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; 'é' -> 'e'; else -> it } }
    .joinToString("")

/** Step 1: the latest drawings of the pool; the first one chosen is the video's. */
internal fun LazyListScope.stepChoose(st: StudioState, vm: StudioViewModel) {
    val r = st.real
    val p = r.project
    val chosenIds = p?.reveals?.map { it.sampleId }.orEmpty()
    item {
        Segmented(
            options = listOf("pool" to "Havuz", "own" to "Çizimlerim", "new" to "Yeni çizim", "doodle" to "Üret", "friends" to if (r.friends.any { !it.seen }) "Arkadaşlarım •" else "Arkadaşlarım"),
            selected = if (r.friendTab) "friends" else if (r.doodleTab) "doodle" else if (r.drawTab) "new" else if (r.ownTab) "own" else "pool",
            onSelect = { if (it == "friends") vm.setRealFriendTab() else if (it == "doodle") vm.setRealDoodleTab() else if (it == "new") vm.setRealDrawTab() else vm.setRealOwnTab(it == "own") },
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (r.friendTab) {
        stepFriends(st, vm)
        return
    }
    if (r.doodleTab) {
        stepDoodle(st, vm)
        return
    }
    if (r.drawTab) {
        stepNewDrawing(st, vm)
        return
    }
    if (r.ownTab) {
        item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Text("Sude'nin elle çizdiği çizimler, kelimeye göre sıralı. Her video tek çizimle yapılır: ilk seçtiğin çizim videonun olur, diğerleri hazır bekler (stok).", style = Console.Small)
                Spacer(Modifier.height(8.dp))
                DarkButton(text = if (st.loading) "Okunuyor…" else "Çizimleri yenile", busy = st.loading, enabled = !st.loading) { vm.refreshDrawings() }
                st.drawingsError?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 4.dp)) }
                Text("${chosenIds.size}/5 seçili", style = Console.Label, modifier = Modifier.padding(top = 6.dp))
                if (p != null && p.reveals.isNotEmpty()) SmallLink("Seçimi temizle (kütüphane durur)", Console.Critical) { vm.resetReal() }
            }
        }
        // find a drawing: by a word typed in (accents and capitals do not matter) and by category
        val categories = st.drawings.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
        item(key = "own-find") {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Field("Kelime ara", r.ownQuery, { vm.setOwnQuery(it) })
                if (categories.isNotEmpty()) Row(
                    Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConsoleChip("Tümü", r.ownCategory == null, { vm.setOwnCategory(null) })
                    categories.forEach { c ->
                        ConsoleChip(categoryEmoji(c) + " " + c, r.ownCategory == c, { vm.setOwnCategory(c) })
                    }
                }
            }
        }
        val wanted = foldForSearch(r.ownQuery.trim())
        val shownOwn = st.drawings.filter { d ->
            (r.ownCategory == null || d.category == r.ownCategory) && (wanted.isEmpty() || foldForSearch(d.word).contains(wanted))
        }
        if (r.ownQuery.isNotBlank() || r.ownCategory != null) item(key = "own-count") {
            Text(if (shownOwn.isEmpty()) "Bu aramaya uyan çizim yok." else "${shownOwn.size} çizim bulundu (toplam ${st.drawings.size})", style = Console.Small)
        }
        val own = shownOwn.map { RecentDrawing("sude-${-it.id}", it.word, 20, "Sude", 0, "", it.strokes) }
        val goneOwn = p?.drawings?.filter { d -> d.id in chosenIds && st.drawings.none { "sude-${-it.id}" == d.id } }
            ?.map { RecentDrawing(it.id, it.word, it.seconds, it.nickname, it.level, it.frameId, it.strokes) }.orEmpty()
        (goneOwn + own).chunked(3).forEach { row ->
            item(key = "ro-" + row.first().id) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { d -> RealThumb(d.strokes, d.word, chosenIds.indexOf(d.id), Modifier.weight(1f)) { vm.toggleReveal(d) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        return
    }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "Havuzdaki en son 100 çizim. “Videolarda öne çık” izni veren oyuncunun adı videoda görünür; " +
                    "izin vermeyen anonim kalır (yalnızca çerçevesi görünür, resmi hep varsayılan). Her video tek çizimle yapılır: ilk seçtiğin çizim videonun olur, " +
                    "diğerleri hazır bekler (stok). Sonraki adımlarda aralarında geçiş yapabilirsin.",
                style = Console.Small
            )
            Spacer(Modifier.height(8.dp))
            DarkButton(
                text = if (r.loadingRecent) "Okunuyor…" else if (r.recent.isEmpty()) "Son çizimleri yükle" else "Yenile",
                busy = r.loadingRecent,
                enabled = !r.loadingRecent
            ) { vm.refreshRecent() }
            r.recentError?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 4.dp)) }
            Text("${chosenIds.size}/5 seçili", style = Console.Label, modifier = Modifier.padding(top = 6.dp))
            if (p != null && p.reveals.isNotEmpty()) SmallLink("Seçimi temizle (kütüphane durur)", Console.Critical) { vm.resetReal() }
        }
    }
    // chosen ones the latest list no longer holds stay at the top, so they can still be taken out
    val gone = p?.drawings?.filter { d -> d.id in chosenIds && r.recent.none { it.id == d.id } }
        ?.map { RecentDrawing(it.id, it.word, it.seconds, it.nickname, it.level, it.frameId, it.strokes) }.orEmpty()
    (gone + r.recent).chunked(3).forEach { row ->
        item(key = "rs-" + row.first().id) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    RealThumb(d.strokes, "${d.word} · " + if (d.nickname.isBlank()) "anonim" else "@${d.nickname}", chosenIds.indexOf(d.id), Modifier.weight(1f)) { vm.toggleReveal(d) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Step 2: the assistant reads the drawing and writes the picture prompt for ChatGPT. */
internal fun LazyListScope.stepPrompt(st: StudioState, vm: StudioViewModel, f: RealReveal, context: Context) {
    val r = st.real
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "Asistan (${st.analysisModel}) çizimi okur: kelimeyi, şekli, malzemeyi, boyutu ve mekânı yazar; bunlardan ChatGPT'ye gidecek görsel istemi oluşur. " +
                    "Seçtiğin bütün çizimler için tek seferde yazar.",
                style = Console.Small
            )
            Spacer(Modifier.height(8.dp))
            DarkButton(
                text = if (r.writing) "Asistan hazırlıyor…" else if (f.describe.isBlank()) "Asistan görsel istemini hazırlasın" else "Yeniden hazırlat",
                busy = r.writing,
                enabled = !r.writing
            ) { vm.describeReal() }
            r.writeError?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 4.dp)) }
            st.aiCost?.let { Text("Son yazımın maliyeti: " + OpenRouterClient.usd(it), style = Console.Small, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
    if (f.describe.isNotBlank()) item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("ChatGPT görsel istemi", style = Console.Label)
            val prompt = vm.imagePrompt(f.sampleId).orEmpty()
            Text(prompt, style = Console.Small, modifier = Modifier.padding(top = 6.dp))
            ActionButton(Icons.Filled.ContentCopy, "İstemi kopyala", Console.Surface, Console.Ink, Modifier.fillMaxWidth().padding(top = 8.dp)) { if (prompt.isNotBlank()) copy(context, prompt) }
        }
    }
    item {
        var open by remember { mutableStateOf(false) }
        ConsoleCard(Modifier.fillMaxWidth()) {
            SmallLink(if (open) "Asistanın notlarını gizle" else "Asistanın notlarını düzenle (isteğe bağlı)") { open = !open }
            if (open) NotesEditor(f, vm)
        }
    }
}

/** Screen 3: the doodle goes to ChatGPT with the picture prompt. */
internal fun LazyListScope.stepChatGpt(vm: StudioViewModel, f: RealReveal, context: Context) {
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "“ChatGPT'ye gönder”: çizim paylaşılır, istem panoya kopyalanır; ChatGPT'de yapıştırıp gönder. " +
                    "ChatGPT görseli üretirken aşağıdan kartta görünecek oyuncuyu ayarla.",
                style = Console.Small
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Share, "ChatGPT'ye gönder", Console.Accent, Color.White, Modifier.weight(1.4f)) { vm.shareDoodle(f.sampleId) }
                ActionButton(Icons.Filled.ContentCopy, "İstem", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.imagePrompt(f.sampleId)?.let { copy(context, it) } }
            }
            if (f.describe.isBlank()) Text("İstem boş görünüyorsa önce 2. adımda asistana hazırlat.", style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** Screen 4: the player shown on the card: name, level, frame, photo and the time the drawing took (set up while ChatGPT makes the picture). */
internal fun LazyListScope.stepPlayer(st: StudioState, vm: StudioViewModel, f: RealReveal, p: RealProject) {
    val r = st.real
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Kartta görünen oyuncu", style = Console.Subtitle)
            Text("Kullanıcı adı, çerçeve, profil fotoğrafı ve çizim süresi. Seviye videoda yazılmaz.", style = Console.Small)
            PlayerEditor(p.drawing(f.sampleId), vm, r.busy != null)
        }
    }
}

/** Screen 5: the picture ChatGPT made comes in. */
internal fun LazyListScope.stepUpload(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    val r = st.real
    val anyBusy = r.busy != null
    item {
        val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importImage(f.sampleId, it) } }
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("ChatGPT'nin ürettiği görsel", style = Console.Label)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Box(Modifier.size(110.dp).clip(RoundedCornerShape(10.dp)).background(Console.Grid), contentAlignment = Alignment.Center) {
                    val image = f.image
                    if (image != null) AsyncImage(model = vm.mediaFile(image), contentDescription = "Gerçek hâli", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Text("görsel\nyok", style = Console.Small, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    ActionButton(Icons.Filled.Download, if (f.image == null) "Görsel yükle" else "Görseli değiştir", Console.Accent, Color.White, Modifier.fillMaxWidth()) {
                        if (!anyBusy) imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (f.image != null) SmallLink("Görseli kaldır", Console.Critical) { vm.removeImage(f.sampleId) }
                }
                if (r.busy == f.sampleId) CircularProgressIndicator(Modifier.size(18.dp), color = Console.Accent, strokeWidth = 2.dp)
            }
        }
    }
}

/** Screen 6: three scenes written by looking at the picture; one is chosen (or written by hand). */
internal fun LazyListScope.stepScene(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    val r = st.real
    val anyBusy = r.busy != null
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Video senaryosu", style = Console.Label)
            Text("Asistan görsele bakarak 3 sahne yazar; birini seçersin, video istemi ona göre kurulur.", style = Console.Small)
            // optional: an idea of the developer's own steers the three scenes (the assistant and its rules stay the same)
            Field("Kendi fikrin (isteğe bağlı)", r.sceneIdea, vm::setSceneIdea, lines = 4)
            Text("Boş bırakırsan asistan kendi fikirlerini yazar. Yazarsan üç senaryo da bu fikre göre kurulur; sahne kuralları aynen geçerli kalır.", style = Console.Small)
            val withIdea = r.sceneIdea.isNotBlank()
            ActionButton(
                Icons.Filled.Refresh,
                if (r.pitching == f.sampleId) "Fikirler yazılıyor…" else if (withIdea) "Fikrime göre 3 senaryo yaz" else if (f.pitches.isEmpty()) "Fotoğrafa bakarak 3 senaryo yaz" else "Üç yeni senaryo yaz",
                Console.Surface, Console.Ink, Modifier.fillMaxWidth().padding(top = 6.dp)
            ) { if (!anyBusy && r.pitching == null) vm.writePitches(f.sampleId) }
            if (f.image == null) Text("Senaryolar için önce görseli yükle.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
            r.pitchError?.takeIf { r.pitching == null }?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 4.dp)) }
            f.pitches.forEachIndexed { i, pitch ->
                val picked = pitch.scene.take(1800) == f.motion
                Column(
                    Modifier.fillMaxWidth().padding(top = 8.dp).background(Console.Surface, RoundedCornerShape(12.dp))
                        .then(if (picked) Modifier.border(2.dp, Console.Accent, RoundedCornerShape(12.dp)) else Modifier).padding(12.dp)
                ) {
                    Text("${i + 1}) " + pitch.joke.ifBlank { "Fikir" }, style = Console.Label)
                    Text(pitch.scene, style = Console.Small, modifier = Modifier.padding(top = 4.dp))
                    SmallLink(if (picked) "Seçili ✓" else "Bu senaryoyu seç") { if (!picked) vm.choosePitch(f.sampleId, i) }
                }
            }
        }
    }
}

/** Screen 7: the picture and the video prompt go to Gemini together. */
internal fun LazyListScope.stepGemini(vm: StudioViewModel, f: RealReveal, context: Context) {
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Gemini'ye gönder", style = Console.Label)
            Text("Görsel ve video istemi birlikte gider; Gemini'de Video'yu seçip gönder (sesli üretir). Üretirken sonraki adıma geçip seslendirmeleri hazırlayabilirsin.", style = Console.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Share, "Gemini'ye gönder", Console.Accent, Color.White, Modifier.weight(1.4f)) { vm.shareToGemini(f.sampleId) }
                ActionButton(Icons.Filled.ContentCopy, "İstem", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.videoPrompt(f.sampleId)?.let { copy(context, it) } }
            }
            if (f.image == null) Text("Göndermek için önce görseli yükle.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
    item {
        var open by remember { mutableStateOf(false) }
        ConsoleCard(Modifier.fillMaxWidth()) {
            SmallLink(if (open) "Video notlarını gizle" else "Video notlarını düzenle (isteğe bağlı)") { open = !open }
            if (open) {
                Field("Gerçek boyutu (ör. yaklaşık 15 cm, avuca sığar)", f.size, { vm.setRevealSize(f.sampleId, it) }, lines = 1)
                Field("Değişmeyenler (ör. sert plastik: bükülmez, esnemez)", f.fixed, { vm.setRevealFixed(f.sampleId, it) }, lines = 2)
            }
        }
    }
}

/** Screens 10 to 14: one of Karalak's lines or the music, [vs] being the hook, the narrator, the closing, the music or the line over the end card. */
internal fun LazyListScope.voiceStepItems(st: StudioState, vm: StudioViewModel, f: RealReveal, p: RealProject, vs: Int) {
    val r = st.real
    // Seslendirmek için ElevenLabs anahtarı gerekir: where it is set
    if (vs != 4 && !st.eleven.keySet) item(key = "wz-key") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Seslendirmek için ElevenLabs anahtarı gerekir (Araçlar › API anahtarları).", style = Console.Small.copy(color = Console.Critical), modifier = Modifier.weight(1f))
            SmallLink("Ses ayarları") { vm.setRealTab(RealTab.Settings) }
        }
    }
    when (vs) {
        1 -> {
            item {
                LineCard(RealLine.Hook, p, st, vm) {
                    Text(
                        if (st.format == StudioFormat.RealOrganic) "Video oyun ekranında çizimin hızlandırılmış çizilmesiyle başlar (1 sn), sonra yumuşakça klibe geçer. Kanca beyaz altyazı olarak hemen çıkar ve Karalak söyler; " +
                            "en fazla 5 kelime (≈1,5 sn). Cümleyi seç, seslendir, “Videoya ekle”."
                        else "Video, çizimin oyun ekranında baştan çizilmesiyle başlar. Kanca beyaz altyazı olarak çıkar ve Karalak söyler; " +
                            "en fazla 5 kelime (≈1,5 sn). Cümleyi seç, seslendir, “Videoya ekle”.",
                        style = Console.Small
                    )
                }
            }
            if (st.format != StudioFormat.RealOrganic) item {
                ConsoleCard(Modifier.fillMaxWidth()) {
                    Text("Açılış stili", style = Console.Label)
                    Segmented(
                        options = listOf(RealOpening.Classic.name to "Klasik", RealOpening.Teaser.name to "Önce gerçek hâl"),
                        selected = f.opening.name,
                        onSelect = { id -> vm.setOpening(f.sampleId, RealOpening.valueOf(id)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Klasik: oyun ekranında çizim baştan çizilir. Önce gerçek hâl: video klibin bir anıyla açılır ve çizimin içine çekilir; " +
                            "kapak karesi gerçek nesne olur.",
                        style = Console.Small, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
        2 -> item {
            LineCard(RealLine.Narration, p, st, vm) {
                Text(
                    "Komedi video modeline bırakılmaz, burada yazılır: Karalak klibin üstünde ciddi bir belgesel spikeri gibi konuşur; " +
                        "tuhaf olanı ciddiyetle anlatması komik olur. Klip başladıktan yarım saniye sonra girer, altyazı olarak da görünür. " +
                        "Kısa tut: en fazla 8 kelime (≈3 sn); video toplam 8 sn.",
                    style = Console.Small
                )
            }
        }
        3 -> item {
            LineCard(RealLine.Outro, p, st, vm) {
                Text(
                    "Klibin son saniyelerinde Karalak klipte olana kısa bir tepki verip izleyiciyi yoruma çağırır; altyazı olarak da görünür, klibin sesi o sırada kısılır.",
                    style = Console.Small
                )
            }
        }
        4 -> {
            item {
                MusicCard(
                    f?.music, f?.musicVolume ?: RealMix.DEFAULT_VOLUME, f != null, r.musicOn, r.musicPlaying, r.customMusic, vm,
                    onPick = vm::setMusic, onVolume = vm::setMusicVolume, onAdd = { vm.addMusic(it) }
                )
            }
        }
        else -> {
            item { EndingCard(r, vm) }
            if (r.ending == RealEnding.Card) item {
                LineCard(RealLine.End, p, st, vm) {
                    Text(
                        "Video, oyunun kapanış görseliyle biter. Aşağıdan bir cümle seç, seslendir, “Videoya ekle”: görsel, Karalak o cümleyi söylerken ekranda kalır. " +
                            "Seslendirmezsen ${RealTimeline.END_CARD_SILENT_MS / 1000} saniye sessiz durur.",
                        style = Console.Small
                    )
                }
            }
        }
    }
}

/** Screen 8: the Gemini video comes in, cut where it is still right. */
internal fun LazyListScope.stepClip(st: StudioState, vm: StudioViewModel, f: RealReveal) {
    val r = st.real
    val anyBusy = r.busy != null
    item {
        val clipPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importClip(f.sampleId, it) } }
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Gemini'nin ürettiği video", style = Console.Label)
            Text(if (f.clip != null) "Yüklü · ${(f.clipMs + 999) / 1000} sn kullanılıyor" else "Henüz yüklenmedi.", style = Console.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Movie, if (f.clip == null) "Video yükle" else "Videoyu değiştir", Console.Accent, Color.White, Modifier.weight(1.4f)) {
                    if (!anyBusy) clipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                if (f.clip != null) ActionButton(Icons.Filled.Delete, "Kaldır", Console.Surface, Console.Critical, Modifier.weight(1f)) { vm.removeClip(f.sampleId) }
            }
            if (r.busy == f.sampleId) CircularProgressIndicator(Modifier.size(18.dp).padding(top = 6.dp), color = Console.Accent, strokeWidth = 2.dp)
            if (f.clip != null) ClipCutter(f, vm)
        }
    }
}

/** Screen 9: the Karalak card is placed on the clip, with a live preview. */
internal fun LazyListScope.stepCard(st: StudioState, vm: StudioViewModel) {
    val r = st.real
    // the preview itself is pinned above this list by the step (FlowStep.pinned), so it stays in view while the sliders are moved
    item {
        // the preview opens on a moment where a subtitle is up, so the subtitle's place can be judged at once
        androidx.compose.runtime.LaunchedEffect(Unit) { vm.previewCaption(RealLine.Narration) }
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Karalak kartının yeri ve boyu", style = Console.Label)
            PreciseSlider("Boyut", r.card.scale, CardLayout.MIN_SCALE..CardLayout.MAX_SCALE) { vm.setCard(r.card.copy(scale = it)) }
            PreciseSlider("Sağa–sola", r.card.x, 0f..1f) { vm.setCard(r.card.copy(x = it)) }
            PreciseSlider("Yukarı–aşağı", r.card.y, 0f..1f) { vm.setCard(r.card.copy(y = it)) }
            SmallLink("Varsayılana dön") { vm.resetCard() }
        }
    }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Altyazının yeri", style = Console.Label)
            PreciseSlider("Yukarı–aşağı", r.captionY, CaptionPlace.MIN..CaptionPlace.MAX) { vm.setCaptionY(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SmallLink("Üstte") { vm.setCaptionY(0.12f) }
                SmallLink("Ortada") { vm.setCaptionY(0.5f) }
                SmallLink("Güvenli") { vm.setCaptionY(CaptionPlace.SAFE) }
                SmallLink("Altta") { vm.setCaptionY(CaptionPlace.DEFAULT) }
                SmallLink("Sıfırla") { vm.resetCaptionY() }
            }
            if (r.captionY > CaptionPlace.SAFE_MAX) {
                Text(
                    "Bu yükseklikte TikTok ve Instagram'ın kendi yazıları (kullanıcı adı, açıklama, müzik) altyazıyı kapatabilir. \"Güvenli\" bunun üstünde tutar.",
                    style = Console.Small.copy(color = Console.WarningText), modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}


/** The cut: the clip itself, with a strip of its frames and a handle at each end of the part that is used (see [ClipTrimmer]). */
@androidx.compose.runtime.Composable
private fun ClipCutter(f: RealReveal, vm: StudioViewModel) {
    val name = f.clip ?: return
    val full = maxOf(f.clipFullMs, f.clipStartMs + f.clipMs)
    if (full <= 0L) return
    ClipTrimmer(
        file = vm.realStore.file(name), fullMs = full,
        startMs = f.clipStartMs, endMs = f.clipStartMs + f.clipMs
    ) { start, end -> vm.setClipRange(f.sampleId, start / 1000.0, end / 1000.0) }
}
