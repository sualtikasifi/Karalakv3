package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleNotice
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.NoticeKind
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Overline
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Tag
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.ContentPack
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackChoice
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackStatus
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.Packs
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import java.util.Locale

// The "Hazır videolar" page of the studio: videos written out ahead in the style of the developer's earlier ones. The
// developer reads them, opens one in the studio with everything filled in, makes the picture, the clip and the voice,
// and posts it with the texts written here.

/** The bar over the studio's pages that leads to the ready videos, with how many are waiting. */
@Composable
internal fun PacksBar(st: StudioState, vm: StudioViewModel) {
    val waiting = Packs.waiting(st.packs.list).size
    val on = st.page == StudioPage.Packs
    Surface(
        shape = RoundedCornerShape(Console.ControlCorner),
        color = if (on) Console.AccentSoft else Console.Surface,
        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) Console.Accent else Console.Border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Console.ControlCorner)).clickable { vm.openPacksPage() }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Console.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Hazır videolar", style = Console.Subtitle, modifier = Modifier.weight(1f))
            when {
                st.packs.busy -> CircularProgressIndicator(color = Console.Accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                waiting > 0 -> Tag("$waiting bekliyor", fg = Color.White, bg = Console.Accent)
                else -> Text("Yaz", style = Console.Label.copy(color = Console.Accent))
            }
        }
    }
}

/** "Açık projeyi kapatıp…": asked when a pack would start its own project while another video is being made. */
@Composable
internal fun PackDialogs(st: StudioState, vm: StudioViewModel) {
    val id = st.packs.confirmOpen ?: return
    val pack = st.packs.list.find { it.id == id }
    AlertDialog(
        onDismissRequest = vm::cancelOpenPack,
        title = { Text("Bu paketle yeni video başlasın mı?") },
        text = {
            Text(
                "Açık videodaki çizimler projeden kalkar; görselleri ve klipleri kütüphanede durur. " +
                    "“${pack?.drawing?.word.orEmpty()}” çizimiyle yeni bir video açılır."
            )
        },
        confirmButton = { TextButton(onClick = { vm.openPack(id, confirmed = true) }) { Text("Başlat") } },
        dismissButton = { TextButton(onClick = vm::cancelOpenPack) { Text("Vazgeç") } }
    )
}

/** The page: what it does and what it is written from, the button that writes more, and the packs waiting. */
internal fun LazyListScope.packsTab(st: StudioState, vm: StudioViewModel, context: Context) {
    val ui = st.packs
    item(key = "packs-head") { PacksHead(st, vm) }
    val waiting = Packs.waiting(ui.list)
    if (waiting.isEmpty()) {
        item(key = "packs-empty") {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Text(if (ui.busy) "Paketler yazılıyor…" else if (!ui.loaded) "Yükleniyor…" else "Bekleyen paket yok", style = Console.Subtitle)
                if (!ui.busy && ui.loaded) Text("“Yeni paketler hazırla”ya bas: havuzun son çizimlerinden, kelimesi daha önce kullanılmamış olanlar seçilir.", style = Console.Small)
            }
        }
    }
    items(waiting, key = { it.id }) { pack -> PackCard(pack, st, vm, context) }
    item(key = "packs-foot") {
        Text(
            "“Bitti”: videoyu yapıp paylaştın; “Sil”: beğenmedin. İkisi de listeden kalkar ve sonraki paketler bunlara göre yazılır. " +
                "Yorum kartları uydurulmaz: Tom Curtis videosunda okunan yorumlar Yorumlar adımında gerçek izleyici yorumlarından seçilir.",
            style = Console.Small, modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun PacksHead(st: StudioState, vm: StudioViewModel) {
    val ui = st.packs
    // what the packs are written from, read again only when the log, the library or the packs change
    val summary = remember(st.publishLog, st.real.library, ui.list, st.real.curtisSeries, st.real.curtisLastEpisode) { PackStyle.summary(st.styleProfile()) }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Text("Hazır videolar", style = Console.Title)
        Text(
            "Geçmiş videolarının tarzında, havuzun son çizimlerinden yazılır: ekranda ne yazacağı, Karalak'ın cümleleri, görselin ve klibin tarifi, " +
                "açıklama, etiketler, YouTube başlığı ve sabit yorum. “Stüdyoda aç” videoyu her şey doldurulmuş olarak açar; görseli ChatGPT'de, " +
                "klibi Gemini'de üretir, sesi ElevenLabs'le verir, birleştirip paylaşırsın.",
            style = Console.Small
        )
        Spacer(Modifier.height(10.dp))
        Overline("Neye göre yazılıyor")
        summary.forEach { line -> Text("• $line", style = Console.Small, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(10.dp))
        Text("Ne yazılsın?", style = Console.Label)
        Segmented(
            options = PackChoice.entries.map { it.name to it.title },
            selected = ui.choice.name,
            onSelect = { vm.setPackChoice(PackChoice.valueOf(it)) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
        Text(
            when (ui.choice) {
                PackChoice.Mixed -> "Son videolarındaki biçim dağılımına göre ${PACK_BATCH_TEXT}; bekleyen yoksa sıradaki Hafıza Testi de eklenir."
                PackChoice.Curtis -> "Yalnızca Tom Curtis: ${PACK_BATCH_TEXT}."
                PackChoice.Real -> "Yalnızca Gerçek Olsaydı (daha çok yaptığın kesim: reklamlı ya da reklamsız): ${PACK_BATCH_TEXT}."
                PackChoice.Duel -> "Yalnızca Düello: çizeninin bile bilemediği çizimlerden ${PACK_BATCH_TEXT}."
            },
            style = Console.Small, modifier = Modifier.padding(top = 4.dp)
        )
        ConsoleSwitchRow(
            title = "Kendiliğinden hazırla",
            checked = ui.auto,
            onChange = vm::setPacksAuto,
            subtitle = "Sayfayı açtığında bekleyen çizimli paket $PACKS_LOW'den azsa yenileri yazılır (en çok yarım saatte bir).",
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(8.dp))
        DarkButton(if (ui.busy) ui.stage.ifBlank { "Yazılıyor…" } else "Yeni paketler hazırla", busy = ui.busy, enabled = !ui.busy) { vm.makePacks() }
        if (!ui.keySet) {
            ConsoleNotice(
                "OpenRouter anahtarı yok: yalnızca Hafıza Testi paketi hazırlanır. Anahtarı Araçlar › API anahtarları sayfasında gir.",
                Modifier.fillMaxWidth().padding(top = 8.dp), NoticeKind.Warning
            )
        }
        ui.error?.let { err ->
            ConsoleNotice(err, Modifier.fillMaxWidth().padding(top = 8.dp).clickable { vm.clearPacksError() }, NoticeKind.Error)
        }
        ui.lastCost?.let { cost ->
            Text(
                "Son paketlerin maliyeti: $" + String.format(Locale.US, "%.4f", cost) + (ui.lastModel?.let { " · $it" } ?: ""),
                style = Console.Small, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

private val PACK_BATCH_TEXT = "her seferde ${PackCopy.BATCH} paket"

private fun formatTag(pack: ContentPack): Pair<String, Color> = when (pack.studioFormat) {
    StudioFormat.TomCurtis -> "Tom Curtis" to Console.Accent
    StudioFormat.RealOrganic -> "Gerçek Olsaydı · reklamsız" to Console.Teal
    StudioFormat.RealLife -> "Gerçek Olsaydı · reklam" to Console.Teal
    StudioFormat.ForgotOrganic -> "Düello · reklamsız" to Console.Violet
    StudioFormat.Forgot -> "Düello · reklam" to Console.Violet
    StudioFormat.Memory -> "Hafıza Testi" to Console.Blue
    else -> pack.format to Console.InkSecondary
}

@Composable
private fun PackCard(pack: ContentPack, st: StudioState, vm: StudioViewModel, context: Context) {
    val format = pack.studioFormat
    val d = pack.drawing
    ConsoleCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val (tag, color) = formatTag(pack)
            Tag(tag, fg = Color.White, bg = color)
            if (pack.studioLang != StudioLang.Tr) Tag(pack.studioLang.label)
            if (pack.status == PackStatus.Opened) Tag("Açıldı", fg = Console.GoodText, bg = Console.GoodSoft)
            Spacer(Modifier.weight(1f))
            Text(packAge(pack.createdAt), style = Console.Small)
        }
        Text(pack.title, style = Console.Title, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 8.dp)) {
            if (d != null) {
                Surface(shape = RoundedCornerShape(10.dp), color = Color.White, border = BorderStroke(1.dp, Console.Border), modifier = Modifier.size(92.dp)) {
                    StrokeCanvas(strokes = d.strokes, modifier = Modifier.fillMaxSize().padding(6.dp), strokeWidthPx = 4f)
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                if (d != null) {
                    Text(
                        "“${d.word}”" + (if (d.seconds > 0) " · ${d.seconds} sn" else "") + (if (d.nickname.isNotBlank()) " · ${d.nickname}" else ""),
                        style = Console.Subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (!d.correct) Text("Çizeni bile bilemedi", style = Console.Small.copy(color = Console.Violet))
                }
                if (pack.why.isNotBlank()) Text(pack.why, style = Console.Small, modifier = Modifier.padding(top = 2.dp))
            }
        }
        when {
            format == StudioFormat.TomCurtis -> CurtisPart(pack, st, context)
            format != null && format.isReal -> RealPart(pack, context)
            format != null && format.isForgot -> Text(
                "Karalak'ın cümleleri stüdyoda, kod ve ödül seçildikten sonra Kanca adımında yazılır; o adım açıklamayı da yeniden yazar. Buradakini beğendiysen kopyala.",
                style = Console.Small, modifier = Modifier.padding(top = 8.dp)
            )
            else -> Unit
        }
        PostPart(pack, st, context)
        StepsPart(pack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            ActionButton(Icons.Filled.Movie, "Stüdyoda aç", Console.Accent, Color.White, Modifier.weight(1.5f)) { vm.openPack(pack.id) }
            ActionButton(Icons.Filled.CheckCircle, "Bitti", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.finishPack(pack.id) }
            ActionButton(Icons.Filled.Delete, "Sil", Console.Surface, Console.Critical, Modifier.weight(1f)) { vm.dismissPack(pack.id) }
        }
    }
}

/** "Tom Curtis": the line over the top with its other ideas, the word under the card, the series tag, the picture and the scene. */
@Composable
private fun CurtisPart(pack: ContentPack, st: StudioState, context: Context) {
    Section("Üstteki satır")
    if (pack.topLine.isNotBlank()) CopyLine(pack.topLine, context, Console.Subtitle)
    if (pack.topLineOptions.isNotEmpty()) Text("Diğer adaylar: " + pack.topLineOptions.joinToString(" · ") { "“$it”" }, style = Console.Small)
    if (pack.wordLabel.isNotBlank()) Text("Kartın altındaki kelime: ${pack.wordLabel}", style = Console.Small)
    val series = st.real.curtisSeries.trim()
    if (series.isNotEmpty()) Text("Seri etiketi: “$series • Bölüm ${st.real.curtisLastEpisode + 1}” (bölüm numarası video üretilince ilerler)", style = Console.Small)
    PicturePart(pack, context, curtis = true)
    if (pack.joke.isNotBlank() || pack.scene.isNotBlank()) {
        Section("Klibin sahnesi")
        if (pack.joke.isNotBlank()) Text(pack.joke, style = Console.Small.copy(color = Console.Ink, fontStyle = FontStyle.Italic))
        if (pack.scene.isNotBlank()) Expandable(pack.scene)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SmallLink("Gemini istemini kopyala") { copy(context, RealCopy.videoPrompt(pack.drawing?.word.orEmpty(), revealOf(pack, curtis = true), curtis = true)) }
        }
        Text("Görseli yükleyince Sahne adımında görsele bakarak yeni fikirler de yazdırabilirsin.", style = Console.Small)
    }
}

/** "Gerçek Olsaydı": Karalak's three lines, each with its other ideas, and the picture; the scene is written from the picture in the studio. */
@Composable
private fun RealPart(pack: ContentPack, context: Context) {
    Section("Karalak'ın cümleleri")
    LineIdeas("Kanca", pack.hooks, context)
    LineIdeas("Anlatıcı", pack.narrations, context)
    LineIdeas("Kapanış", pack.outros, context)
    Text("İlk adaylar videoya yazılır, diğerleri stüdyoda seçenek olarak durur. Seslendirme stüdyoda ElevenLabs'le.", style = Console.Small, modifier = Modifier.padding(top = 2.dp))
    PicturePart(pack, context, curtis = false)
}

/** What the picture becomes, in a line, and the ChatGPT prompt made of the notes. */
@Composable
private fun PicturePart(pack: ContentPack, context: Context, curtis: Boolean) {
    val r = pack.reveal ?: return
    Section("Görsel")
    val gist = listOf(r.material, r.place, r.size).filter { it.isNotBlank() }.joinToString(" · ")
    if (gist.isNotBlank()) Text(gist, style = Console.Small, maxLines = 3, overflow = TextOverflow.Ellipsis)
    SmallLink("ChatGPT istemini kopyala") { copy(context, RealCopy.imagePrompt(pack.drawing?.word.orEmpty(), revealOf(pack, curtis), curtis)) }
}

/** The post: the text with its tags (ending as the chosen platform needs), the YouTube title and the pinned comment. */
@Composable
private fun PostPart(pack: ContentPack, st: StudioState, context: Context) {
    if (pack.caption.isBlank() && pack.hashtags.isBlank() && pack.ytTitle.isBlank() && pack.pinned.isBlank()) return
    Section("Gönderi")
    val format = pack.studioFormat
    // the formats made to bring players end their text with the way to the app, as the studio's own "Metin" button does
    val linked = format != null && (format.isReal || format == StudioFormat.Memory)
    val platform = if (linked) st.real.platform else null
    if (pack.caption.isNotBlank() || pack.hashtags.isNotBlank()) {
        Text(listOf(pack.caption, pack.hashtags).filter { it.isNotBlank() }.joinToString("\n"), style = Console.Small.copy(color = Console.Ink))
        SmallLink("Açıklamayı kopyala" + (platform?.let { " (${it.label})" } ?: "")) { copy(context, postText(pack.caption, pack.hashtags, platform, pack.studioLang)) }
    }
    if (pack.ytTitle.isNotBlank()) LabeledCopy("YouTube başlığı", pack.ytTitle, context)
    if (pack.pinned.isNotBlank()) LabeledCopy("Sabit yorum", pack.pinned, context)
}

/** What is left to the developer, in order, for the pack's format. */
@Composable
private fun StepsPart(pack: ContentPack) {
    val steps = when (pack.studioFormat) {
        StudioFormat.TomCurtis -> listOf(
            "Stüdyoda aç: ChatGPT adımında çizimi gönder, görseli yükle",
            "Sahneyi kontrol et, Gemini'ye gönder, klibi yükle",
            "Müziği seç; yorum kartlarına gerçek izleyici yorumlarını koy",
            "Üret, paylaş, burada “Bitti”"
        )
        StudioFormat.RealLife, StudioFormat.RealOrganic -> listOf(
            "Stüdyoda aç: ChatGPT adımında çizimi gönder, görseli yükle",
            "Sahne adımında görsele bakarak sahneyi yazdır, Gemini'ye gönder, klibi yükle",
            "Cümleleri ElevenLabs'le seslendir",
            "Üret, paylaş, burada “Bitti”"
        )
        StudioFormat.Forgot, StudioFormat.ForgotOrganic -> listOf(
            "Stüdyoda aç: kodun nasıl verileceğini ve ödülü seç",
            "Karalak'ın cümlelerini yazdır, ElevenLabs'le seslendir",
            "Üret, paylaş, burada “Bitti”"
        )
        StudioFormat.Memory -> listOf("Stüdyoda aç: bölüm hazır, önizle", "Üret, paylaş, burada “Bitti”")
        else -> emptyList()
    }
    if (steps.isEmpty()) return
    Section("Senin işin")
    steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = Console.Small, modifier = Modifier.padding(top = 1.dp)) }
}

@Composable
private fun Section(title: String) {
    Overline(title, Modifier.padding(top = 12.dp, bottom = 3.dp))
}

/** A line to read with a copy button beside it. */
@Composable
private fun CopyLine(text: String, context: Context, style: androidx.compose.ui.text.TextStyle = Console.Small.copy(color = Console.Ink)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style, modifier = Modifier.weight(1f))
        IconButton(onClick = { copy(context, text) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Kopyala", tint = Console.InkSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun LabeledCopy(label: String, text: String, context: Context) {
    Text(label, style = Console.Label, modifier = Modifier.padding(top = 4.dp))
    CopyLine(text, context)
}

/** One of Karalak's lines: the idea that goes in first, the others after it. */
@Composable
private fun LineIdeas(label: String, ideas: List<String>, context: Context) {
    if (ideas.isEmpty()) return
    Text(label, style = Console.Label, modifier = Modifier.padding(top = 4.dp))
    CopyLine(ideas.first(), context, Console.Small.copy(color = Console.Ink))
    if (ideas.size > 1) Text("Diğer: " + ideas.drop(1).joinToString(" · ") { "“$it”" }, style = Console.Small)
}

/** A long text shown in a few lines, opened whole with a tap. */
@Composable
private fun Expandable(text: String) {
    var open by remember(text) { mutableStateOf(false) }
    Text(
        text, style = Console.Small, maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp).clickable { open = !open }
    )
    if (!open && text.length > 160) SmallLink("Tamamını gör") { open = true }
}

/** The pack's notes on a reveal of its own, for the prompts shown before it is opened. */
private fun revealOf(pack: ContentPack, curtis: Boolean): RealReveal =
    pack.applyTo(RealReveal(sampleId = pack.drawing?.id.orEmpty()), curtis)

private fun packAge(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0L) return ""
    val minutes = (now - at).coerceAtLeast(0L) / 60_000L
    return when {
        minutes < 1 -> "az önce"
        minutes < 60 -> "$minutes dk önce"
        minutes < 48 * 60 -> "${minutes / 60} saat önce"
        else -> "${minutes / (24 * 60)} gün önce"
    }
}
