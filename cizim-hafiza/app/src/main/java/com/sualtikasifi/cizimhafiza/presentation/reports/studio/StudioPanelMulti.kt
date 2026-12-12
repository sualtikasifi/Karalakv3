package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Segmented
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal

// "Çoklu video": the clips of several "Tom Curtis" drawings joined into one video, quick fades between them, one music over all.

/**
 * "Çoklu video" screen by screen (the numbers are the ones [setMultiStep] speaks of): 1 videos · 2 layout · 3 music ·
 * 4 preview · 5 make and share. Every video keeps its own drawing, player and time (the still layer is made per drawing);
 * the layout, the challenge and the music are shared. The drawings and clips themselves are prepared in "Tek video".
 */
internal fun multiFlow(st: StudioState, vm: StudioViewModel, context: Context): List<FlowStep> {
    val r = st.real
    val p = r.project
    val picked = p?.shown.orEmpty().filter { it.sampleId !in r.multiOff }
    val ready = picked.isNotEmpty()
    val first = p?.opening
    val steps = listOf(
        FlowStep(
            "Videolar", "Videoları seç, sırala ve ayarla", ready,
            if (ready) null else "Devam etmek için klibi olan en az bir çizim seç.", blocksNext = !ready
        ) { multiVideos(st, vm) },
        FlowStep("Yerleşim", "Kartı, mesajı ve bandı yerleştir", ready, pinned = { PreviewCard(st, vm, compact = true) }) {
            multiPicker(st, vm, picked)
            stepCurtisLayout(st, vm, null, multiTarget(r))
        },
        FlowStep("Müzik", "Tek arka plan müziği", first?.music != null) {
            if (p == null || first == null) needDrawing() else voiceStepItems(st, vm, first, p, 4)
        },
        FlowStep("Önizleme", "Önizle", false) { item { PreviewCard(st, vm) } },
        FlowStep("Üret", "Videoyu oluştur ve paylaş", st.video != null) {
            renderItems(st, vm)
            multiPostItems(st, vm)
            resultItems(st, vm, context)
        }
    )
    check(steps.size == MULTI_STEPS) { "Çoklu video has $MULTI_STEPS screens" }
    return steps
}

/** Screen 2: which video of the joined one is being placed; each has its own place for its card, message and band. */
private fun LazyListScope.multiPicker(st: StudioState, vm: StudioViewModel, picked: List<RealReveal>) {
    val p = st.real.project ?: return
    val target = multiTarget(st.real) ?: return
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Hangi videoyu yerleştiriyorsun?", style = Console.Label)
            Segmented(
                options = picked.mapIndexed { i, rv -> rv.sampleId to "${i + 1}. ${p.drawing(rv.sampleId)?.word.orEmpty().take(8)}".trim() },
                selected = target,
                onSelect = { vm.pickMultiVideo(it) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Her videonun kartı, mesajı ve bandı ayrı yerleşir; birinde kartı sola, ötekinde sağa koyabilirsin. " +
                    "Dokunmadığın video ortak yerleşimi kullanır. Önizleme seçtiğin videonun içinde durur.",
                style = Console.Small, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** Screen 1: every drawing that has a clip, in the order they play, each to be left out, moved, or given its own player and time. */
private fun LazyListScope.multiVideos(st: StudioState, vm: StudioViewModel) {
    val p = st.real.project
    if (p == null || p.shown.isEmpty()) {
        item {
            ConsoleCard(Modifier.fillMaxWidth()) {
                Text(
                    "Henüz klibi olan çizim yok. “Tek video”ya geç; çizimi seç, ChatGPT görselini ve Gemini klibini yükle. " +
                        "Klibi hazır olan her çizim burada listelenir.",
                    style = Console.Small
                )
            }
        }
        return
    }
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text(
                "Videolar sırayla oynar, aralarında hızlı bir geçiş olur. Her videonun kendi çizim kartı, süresi ve oyuncusu vardır; " +
                    "müzik tektir ve baştan sona çalar. Çizim, görsel ve klip eklemek için “Tek video”ya geç.",
                style = Console.Small
            )
        }
    }
    val last = p.shown.lastIndex
    p.shown.forEachIndexed { n, rv ->
        val d = p.drawing(rv.sampleId) ?: return@forEachIndexed
        item(key = "mv-${rv.sampleId}") {
            MultiVideoCard(n, n == last, rv, d, rv.sampleId !in st.real.multiOff, vm, st.real.busy != null)
        }
    }
}

@Composable
private fun MultiVideoCard(index: Int, isLast: Boolean, rv: RealReveal, d: RealDrawing, on: Boolean, vm: StudioViewModel, busy: Boolean) {
    var open by remember(rv.sampleId) { mutableStateOf(false) }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = on, onCheckedChange = { vm.toggleMultiVideo(rv.sampleId) }, colors = CheckboxDefaults.colors(checkedColor = Console.Accent))
            Column(Modifier.weight(1f)) {
                Text("${index + 1}. ${d.word.ifBlank { "çizim" }}", style = Console.Subtitle)
                Text("${d.nickname.ifBlank { "isimsiz" }} · ${d.seconds.coerceAtLeast(1)} sn", style = Console.Small)
            }
            if (index > 0) SmallLink("Yukarı") { vm.moveMultiVideo(rv.sampleId, -1) }
            if (!isLast) SmallLink("Aşağı") { vm.moveMultiVideo(rv.sampleId, 1) }
        }
        SmallLink(if (open) "Oyuncu ve süreyi gizle" else "Oyuncu ve süreyi ayarla") { open = !open }
        if (open) {
            Text("Çizim süresi: ${d.seconds.coerceAtLeast(1)} sn", style = Console.Label, modifier = Modifier.padding(top = 6.dp))
            Segmented(
                options = (3..8).map { "$it" to "$it sn" },
                selected = d.seconds.toString(),
                onSelect = { vm.setDrawingSeconds(d.id, it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
            PlayerEditor(d, vm, busy, curtis = true)
        }
    }
}

/** On the last screen: the post's hashtags in the video's language, and the first video's ready caption to start from. */
private fun LazyListScope.multiPostItems(st: StudioState, vm: StudioViewModel) {
    val p = st.real.project ?: return
    val first = p.shown.firstOrNull { it.sampleId !in st.real.multiOff } ?: return
    val d = p.drawing(first.sampleId) ?: return
    item {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Paylaşım metni", style = Console.Label)
            Text(
                "Açıklama ve etiketler videonun dilinde hazır yazılır; video bitince aşağıda düzenleyebilirsin. Açıklama ilk videonun süresiyle yazılır.",
                style = Console.Small
            )
            SmallLink("Hazır açıklamayı ve etiketleri yaz") {
                vm.setCaption(CurtisCopy.caption(d.word, d.seconds, st.real.curtisAsk, st.lang))
                vm.setHashtags(CurtisCopy.hashtags(st.lang))
            }
        }
    }
}
