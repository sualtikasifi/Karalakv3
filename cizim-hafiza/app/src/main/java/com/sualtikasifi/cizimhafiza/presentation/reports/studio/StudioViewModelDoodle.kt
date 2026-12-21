package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAiDirector
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// "Üret" tab of the drawing step: animal doodles drawn on the phone by rules (see DoodleAnimals); the assistant draws only when asked ("Yapay zekâyla çiz").

private const val PREF_DOODLE_FAVS = "doodle_favs"
private const val FAVS_MAX = 60

private fun StudioViewModel.loadFavs(): List<String> =
    runCatching { Json.decodeFromString(ListSerializer(String.serializer()), prefs().getString(PREF_DOODLE_FAVS, null).orEmpty().ifBlank { "[]" }) }.getOrDefault(emptyList())

/** Shows the "Üret" tab; the ★ favourites are read from the phone. */
fun StudioViewModel.setRealDoodleTab() =
    updateReal { it.copy(doodleTab = true, drawTab = false, ownTab = false, friendTab = false, doodleFavs = loadFavs()) }

fun StudioViewModel.setDoodleWord(word: String) = updateReal {
    val same = word.trim().equals(it.doodleWord.trim(), ignoreCase = true)
    it.copy(doodleWord = word.take(30), doodleFavTab = false, doodlePicked = emptyList(), doodleRound = 0, doodleAi = if (same) it.doodleAi else emptyList(), doodleAiError = null)
}

fun StudioViewModel.setDoodleAbsurd(value: Float) = updateReal { it.copy(doodleAbsurd = value.coerceIn(0f, 1f)) }

fun StudioViewModel.setDoodleKind(kind: DoodleAnimals.Kind) = updateReal { it.copy(doodleKind = kind, doodleFavTab = false, doodlePicked = emptyList(), doodleRound = it.doodleRound + 1) }

/** "Yenile": the same ask, new doodles. */
fun StudioViewModel.refreshDoodles() = updateReal { it.copy(doodleRound = it.doodleRound + 1, doodleFavTab = false, doodlePicked = emptyList()) }

fun StudioViewModel.setDoodleFavTab(on: Boolean) = updateReal { it.copy(doodleFavTab = on, doodlePicked = emptyList()) }

fun StudioViewModel.toggleDoodlePick(key: String, room: Int) = updateReal {
    val now = it.doodlePicked
    it.copy(doodlePicked = if (key in now) now - key else if (now.size < room) now + key else now)
}

/** ★: kept (it is drawn again from its word, seed and absurdity) or taken back. */
fun StudioViewModel.toggleDoodleFav(key: String) {
    val cur = _state.value.real.doodleFavs
    val next = if (key in cur) cur - key else (listOf(key) + cur).take(FAVS_MAX)
    prefs().edit().putString(PREF_DOODLE_FAVS, Json.encodeToString(ListSerializer(String.serializer()), next)).apply()
    updateReal { it.copy(doodleFavs = next) }
}

/** The ticked doodles go into the video as drawings, like ones drawn by hand in "Yeni çizim". */
fun StudioViewModel.addDoodles(picked: List<DoodleAnimals.Doodle>) {
    picked.forEachIndexed { i, d -> addNewDrawing(d.word, d.strokes, d.seconds, salt = i) }
    updateReal { it.copy(doodlePicked = emptyList()) }
}

private const val AI_KEEP = 12

/** "Yapay zekâyla çiz": the assistant draws [DoodleAiRules.COUNT] doodles of the typed word; they come to the top of the list. */
fun StudioViewModel.drawDoodlesWithAi() {
    val r = _state.value.real
    val word = r.doodleWord.trim()
    if (word.isEmpty() || r.doodleAiBusy) return
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { _state.update { it.copy(message = "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir.") }; return }
    updateReal { it.copy(doodleAiBusy = true, doodleAiError = null) }
    val seedBase = (System.currentTimeMillis() % 1_000_000).toInt() * 10
    viewModelScope.launch {
        DoodleAiDirector(OpenRouterClient(key), analysisModel()).draw(word, r.doodleAbsurd, r.doodleRound, seedBase)
            .onSuccess { d ->
                updateReal { cur ->
                    // the word may have been changed while the assistant drew
                    if (!cur.doodleWord.trim().equals(word, ignoreCase = true)) cur.copy(doodleAiBusy = false)
                    else cur.copy(doodleAiBusy = false, doodleAi = (d.doodles + cur.doodleAi).take(AI_KEEP), doodlePicked = emptyList(), doodleFavTab = false)
                }
                _state.update { it.copy(aiCost = d.costUsd, aiModel = d.model) }
            }
            .onFailure { e -> updateReal { it.copy(doodleAiBusy = false, doodleAiError = e.message ?: "Çizilemedi") } }
    }
}
