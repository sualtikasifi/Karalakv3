package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.ElevenLabs
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentDirector
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentIdea
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentIdeaRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * "Tom Curtis": the assistant's comment suggestions for the "Yorumlar" screen. [batches] are the 20-comment batches
 * made for the video [sampleId] (newest last), [index] the one shown; [stars] are the texts kept as taste examples and
 * [rejects] the ones never to be written like again (both kept on this phone, across videos).
 */
data class CommentIdeasUi(
    val sampleId: String? = null,
    val batches: List<List<CommentIdea>> = emptyList(),
    val index: Int = 0,
    val busy: Boolean = false,
    val error: String? = null,
    val stars: List<String> = emptyList(),
    val rejects: List<String> = emptyList(),
    /** How many batches were asked for, so each refresh starts from other kinds of commenter. */
    val rounds: Int = 0
) {
    val shown: List<CommentIdea> get() = batches.getOrNull(index).orEmpty()
}

private const val PREF_STARS = "comment_stars"
private const val PREF_REJECTS = "comment_rejects"
private const val STARS_MAX = 40
private const val REJECTS_MAX = 60
private const val BATCHES_MAX = 6
private val listJson = Json

private fun StudioViewModel.loadList(key: String): List<String> =
    runCatching { listJson.decodeFromString(ListSerializer(String.serializer()), prefs().getString(key, null).orEmpty().ifBlank { "[]" }) }.getOrDefault(emptyList())

private fun StudioViewModel.saveList(key: String, list: List<String>) {
    prefs().edit().putString(key, listJson.encodeToString(ListSerializer(String.serializer()), list)).apply()
}

/** What the assistant is told about the video: the word, how long the drawing took, what the real thing is, where it is and what it does. */
private fun commentFacts(d: RealDrawing, rv: RealReveal): String = buildString {
    append("- Kelime: \"").append(d.word.ifBlank { "?" }).append("\"\n")
    if (d.seconds > 0) append("- Çizim süresi: ").append(d.seconds).append(" saniye\n")
    if (rv.kind.isNotBlank()) append("- Türü: ").append(rv.kind).append('\n')
    if (rv.size.isNotBlank()) append("- Gerçek boyutu: ").append(rv.size).append('\n')
    if (rv.scene.isNotBlank()) append("- Gerçek hâlinin yeri: ").append(rv.scene).append('\n')
    if (rv.motion.isNotBlank()) append("- Klipte olan: ").append(rv.motion.trim().take(500)).append('\n')
}

/** Opens the suggestions for the video on screen: the saved stars and dislikes are read, and the first batch is written when there is none yet. */
fun StudioViewModel.openCommentIdeas() {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReal { r ->
        val fresh = r.ideas.sampleId != id
        r.copy(
            ideas = r.ideas.copy(
                sampleId = id, batches = if (fresh) emptyList() else r.ideas.batches, index = if (fresh) 0 else r.ideas.index,
                error = null, stars = loadList(PREF_STARS), rejects = loadList(PREF_REJECTS), rounds = if (fresh) 0 else r.ideas.rounds
            )
        )
    }
    if (_state.value.real.ideas.batches.isEmpty()) writeCommentIdeas()
}

/** Writes another 20: they are not like the ones already shown or in the video, and the taste examples are the starred ones first. */
fun StudioViewModel.writeCommentIdeas() {
    val s = _state.value
    val p = s.real.project ?: return
    val rv = p.opening ?: return
    val d = p.drawing(rv.sampleId) ?: return
    if (s.real.ideas.busy) return
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { _state.update { it.copy(message = "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir.") }; return }
    val ui = s.real.ideas
    val inVideo = rv.comments.map { it.text }
    val shownBefore = ui.batches.flatten().map { it.text }
    val avoid = (inVideo + shownBefore + ui.rejects).filter { it.isNotBlank() }.distinct().takeLast(CommentIdeaRules.AVOID_MAX)
    // taste: the starred ones, then comments of earlier videos (a different pick every time)
    val library = commentLibrary().map { it.comment.text }
    val examples = (ui.stars.shuffled() + library.shuffled()).distinct().take(CommentIdeaRules.EXAMPLES_MAX)
    val disliked = ui.rejects.takeLast(CommentIdeaRules.DISLIKED_MAX)
    val round = ui.rounds
    updateReal { it.copy(ideas = it.ideas.copy(busy = true, error = null, rounds = it.ideas.rounds + 1)) }
    viewModelScope.launch {
        CommentDirector(OpenRouterClient(key), analysisModel(), s.lang)
            .write(d, commentFacts(d, rv), rv.topLine, examples, avoid, disliked, round, System.currentTimeMillis(), customPromptSystem(PromptKind.Comments), customPromptBody(PromptKind.Comments))
            .onSuccess { w ->
                updateReal { r ->
                    // the video may have been changed while the assistant wrote
                    if (r.ideas.sampleId != rv.sampleId) r.copy(ideas = r.ideas.copy(busy = false))
                    else {
                        val all = (r.ideas.batches + listOf(w.ideas)).takeLast(BATCHES_MAX)
                        r.copy(ideas = r.ideas.copy(busy = false, batches = all, index = all.lastIndex))
                    }
                }
                _state.update { it.copy(aiCost = w.costUsd, aiModel = w.model) }
            }
            .onFailure { e -> updateReal { it.copy(ideas = it.ideas.copy(busy = false, error = e.message ?: "Yazılamadı")) } }
    }
}

/** Another batch already written (older or newer). */
fun StudioViewModel.showCommentBatch(index: Int) =
    updateReal { it.copy(ideas = it.ideas.copy(index = index.coerceIn(0, (it.ideas.batches.size - 1).coerceAtLeast(0)))) }

private fun StudioViewModel.changeIdea(id: String, change: (CommentIdea) -> CommentIdea?) =
    updateReal { r -> r.copy(ideas = r.ideas.copy(batches = r.ideas.batches.map { b -> b.mapNotNull { if (it.id == id) change(it) else it } })) }

/** The suggestion's words corrected by hand before it is picked. */
fun StudioViewModel.editCommentIdea(id: String, text: String) = changeIdea(id) { it.copy(text = text.take(CommentIdeaRules.MAX_CHARS)) }

/** ★: kept as a taste example for the next batches (pressed again, taken back). */
fun StudioViewModel.starCommentIdea(idea: CommentIdea) {
    val cur = _state.value.real.ideas.stars
    val next = if (idea.text in cur) cur - idea.text else (listOf(idea.text) + cur).take(STARS_MAX)
    saveList(PREF_STARS, next)
    updateReal { it.copy(ideas = it.ideas.copy(stars = next)) }
}

/** ✕: it leaves the list, and the next batches are told not to write like it. */
fun StudioViewModel.rejectCommentIdea(idea: CommentIdea) {
    val next = (_state.value.real.ideas.rejects + idea.text).distinct().takeLast(REJECTS_MAX)
    saveList(PREF_REJECTS, next)
    updateReal { it.copy(ideas = it.ideas.copy(rejects = next, stars = it.ideas.stars - idea.text)) }
    saveList(PREF_STARS, _state.value.real.ideas.stars)
    changeIdea(idea.id) { null }
}

/** Puts the picked suggestions into the video, after the comments already there; the voices follow what each commenter sounds like. */
fun StudioViewModel.addCommentIdeas(picked: List<CommentIdea>) {
    val room = CommentTimeline.MAX - (_state.value.real.project?.opening?.comments?.size ?: return)
    appendComments(picked.take(room.coerceAtLeast(0)).map { it.toComment(voiceFor(it.voice)) })
}

private fun voiceFor(hint: String): String = when (hint) {
    "erkek" -> ElevenLabs.PRESETS.firstOrNull { it.name == "Liam" }?.id.orEmpty()
    "kadin" -> ElevenLabs.PRESETS.firstOrNull { it.name == "Jessica" }?.id.orEmpty()
    else -> ""
}
