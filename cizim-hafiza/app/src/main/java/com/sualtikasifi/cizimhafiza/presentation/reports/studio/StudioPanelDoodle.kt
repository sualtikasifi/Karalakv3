package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleCard
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleChip
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals
import kotlin.math.roundToInt

/**
 * The "Üret" tab of the drawing step: type an animal (or leave it empty for a mixed pool) and amateur, absurd doodles of it
 * come up, drawn on the phone by rules (see [DoodleAnimals]); tick the ones wanted and they go into the video as drawings.
 * It is the same step "Tom Curtis" and "Gerçek Olsaydı" start from.
 */
internal fun LazyListScope.stepDoodle(st: StudioState, vm: StudioViewModel) {
    val r = st.real
    val word = r.doodleWord.trim()
    val chosen = r.project?.reveals?.size ?: 0
    val room = (StudioViewModel.MAX_REVEALS - chosen).coerceAtLeast(0)
    val doodles = if (r.doodleFavTab) r.doodleFavs.mapNotNull { DoodleAnimals.fromKey(it) }
    else if (word.isNotEmpty()) r.doodleAi + DoodleAnimals.batch(word, r.doodleAbsurd, r.doodleRound, DOODLE_COUNT_TYPED)
    else DoodleAnimals.mixed(r.doodleAbsurd, r.doodleRound, DOODLE_COUNT_MIXED, r.doodleKind)
    item(key = "dd-card") {
        ConsoleCard(Modifier.fillMaxWidth()) {
            Text("Karalama üret", style = Console.Subtitle)
            Text(
                "Hayvanı yaz; oyuncuların çizimine benzeyen amatör, absürt karalamalar çıkar. Kelimeyi boş bırakırsan her seferinde farklı hayvanlardan karışık bir havuz gelir. " +
                    "Çizimler telefonda kurallarla çizilir (ücretsiz, yapay zeka yok). Listede olmayan bir hayvan için “Yapay zekâyla çiz” asistana çizdirir (küçük bir metin çağrısı, görsel üretimi değil). Seçtiğin çizim, elle çizdiğin gibi videoya girer.",
                style = Console.Small
            )
            Field("Hayvan (boş: karışık)", r.doodleWord, { vm.setDoodleWord(it) })
            if (word.isEmpty()) Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DoodleAnimals.Kind.entries.forEach { k -> ConsoleChip(k.label, !r.doodleFavTab && r.doodleKind == k, { vm.setDoodleKind(k) }) }
            }
            StepSlider("Absürtlük", r.doodleAbsurd, 0f..1f, 0.05f, { "%" + (it * 100).roundToInt() }) { vm.setDoodleAbsurd(it) }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                Text("daha tanınır", style = Console.Small, modifier = Modifier.weight(1f))
                Text("daha tuhaf", style = Console.Small)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionButton(Icons.Filled.Refresh, "Yenile", Console.Surface, Console.Ink, Modifier.weight(1f)) { vm.refreshDoodles() }
                ActionButton(Icons.Filled.AddCircle, "★ Favoriler (${r.doodleFavs.size})", if (r.doodleFavTab) Console.Accent else Console.Surface, if (r.doodleFavTab) Color.White else Console.Ink, Modifier.weight(1f)) {
                    vm.setDoodleFavTab(!r.doodleFavTab)
                }
            }
            if (word.isNotEmpty() && !r.doodleFavTab) {
                ActionButton(Icons.Filled.AddCircle, if (r.doodleAiBusy) "Asistan çiziyor…" else "Yapay zekâyla çiz (4)", Console.Accent, Color.White, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    if (!r.doodleAiBusy) vm.drawDoodlesWithAi()
                }
                r.doodleAiError?.let { Text(it, style = Console.Small.copy(color = Console.Critical), modifier = Modifier.padding(top = 6.dp)) }
                val (template, exact) = DoodleAnimals.resolve(word)
                if (!exact) Text(
                    if (DoodleAnimals.knows(word)) "“$word” için kendi şablonu yok: $template şablonuyla çizildi (yaklaşık). Doğrusu için “Yapay zekâyla çiz”."
                    else "“$word” hayvan listesinde yok: genel dört ayaklı şablonla çizildi (yaklaşık). Doğrusu için “Yapay zekâyla çiz”.",
                    style = Console.Small.copy(color = Console.InkMuted), modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
    if (doodles.isEmpty()) item(key = "dd-empty") { Text(if (r.doodleFavTab) "Henüz favori yok: bir çizimin ☆'sına dokun." else "Çizim bulunamadı.", style = Console.Small) }
    doodles.chunked(3).forEachIndexed { rowIndex, row ->
        item(key = "dd-row-$rowIndex-${row.first().key}") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    val order = r.doodlePicked.indexOf(d.key)
                    Box(Modifier.weight(1f)) {
                        RealThumb(d.strokes, "${d.word} · ${d.seconds} sn" + if (d.ai) " · yz" else "", order, Modifier.fillMaxWidth()) { vm.toggleDoodlePick(d.key, room) }
                        val fav = d.key in r.doodleFavs
                        if (!d.ai) Text(
                            if (fav) "★" else "☆",
                            style = Console.Subtitle.copy(color = if (fav) Console.Warning else Console.InkMuted),
                            modifier = Modifier.align(Alignment.TopEnd).clickable { vm.toggleDoodleFav(d.key) }.padding(6.dp)
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    item(key = "dd-add") {
        val picked = doodles.filter { it.key in r.doodlePicked }.sortedBy { r.doodlePicked.indexOf(it.key) }
        val ready = picked.isNotEmpty()
        ActionButton(Icons.Filled.AddCircle, if (ready) "Seçilenleri videoya ekle (${picked.size})" else if (room == 0) "En fazla ${StudioViewModel.MAX_REVEALS} çizim" else "Çizim seç (en çok $room)", if (ready) Console.Accent else Console.InkMuted, Color.White, Modifier.fillMaxWidth()) {
            if (ready) vm.addDoodles(picked)
        }
    }
}

private const val DOODLE_COUNT_TYPED = 6
private const val DOODLE_COUNT_MIXED = 9
