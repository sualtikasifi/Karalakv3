package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.util.SecretStore
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// What the studio keeps track of: the log of made videos, and what making them costs. Extensions of [StudioViewModel].

private const val PUBLISH_LOG = "studio_publish_log"
/** The log's name for a "Tom Curtis" video, and what a tap on its line opens. */
internal const val TOM_CURTIS_LOG = "Tom Curtis"
/** The log's name for a "Hafıza Testi" video. */
internal const val MEMORY_LOG = "Hafıza Testi"

/** Reads the log from this phone. */
internal fun StudioViewModel.loadPublishLog() {
    _state.update { it.copy(publishLog = PublishLog.decode(prefs().getString(PUBLISH_LOG, null))) }
}

internal fun StudioViewModel.changeLog(change: (List<PublishEntry>) -> List<PublishEntry>) {
    val next = change(_state.value.publishLog)
    prefs().edit().putString(PUBLISH_LOG, PublishLog.encode(next)).apply()
    _state.update { it.copy(publishLog = next) }
}

/** Puts the video just made into the log (a Düello with its code and wording, a Gerçek Olsaydı with its words). */
internal fun StudioViewModel.recordMadeVideo(s: StudioState) {
    val now = System.currentTimeMillis()
    val entry = when (s.format) {
        StudioFormat.Forgot, StudioFormat.ForgotOrganic -> s.forgot.script?.let { sc ->
            PublishEntry(
                id = now, format = if (s.format == StudioFormat.ForgotOrganic) "Düello-Organik" else "Düello", label = sc.word.trim(),
                detail = "${sc.style.title} · ${sc.mode.title}", code = sc.code, reward = sc.reward, madeAt = now
            )
        }
        StudioFormat.RealLife, StudioFormat.RealOrganic, StudioFormat.TomCurtis -> s.real.project?.let { p ->
            val words = p.shown.mapNotNull { r -> p.drawing(r.sampleId)?.word }.take(3).joinToString(", ")
            val format = when (s.format) {
                StudioFormat.RealOrganic -> "Gerçek Olsaydı-Organik"
                StudioFormat.TomCurtis -> TOM_CURTIS_LOG
                else -> "Gerçek Olsaydı-Ad"
            }
            PublishEntry(id = now, format = format, label = words.ifBlank { "çizimler" }, madeAt = now)
        }
        StudioFormat.Memory -> PublishEntry(
            id = now, format = MEMORY_LOG, label = memoryWordsLine(s).ifBlank { "çizimler" },
            detail = "#${s.memory.episode} · ${s.memory.items.size} çizim · ${s.memory.pace.title} · ${s.lang.label}", madeAt = now
        )
        StudioFormat.Riddle -> null
    } ?: return
    // "Tom Curtis": the episode on the made video is the last one given (a pack opened but never made takes no number)
    if (s.format == StudioFormat.TomCurtis) {
        val episode = s.real.project?.featured?.episode ?: 0
        if (episode > s.real.curtisLastEpisode) {
            prefs().edit().putInt(StudioViewModel.CURTIS_LAST_EPISODE, episode).apply()
            updateReal { it.copy(curtisLastEpisode = episode) }
        }
    }
    val draftId = if (s.format.isForgot) s.forgot.draftId else null
    if (draftId != null) {
        // the draft's own line becomes the made video's (keeping its id); a draft with no line gets one
        changeLog { list -> PublishLog.finish(list, draftId, entry.detail, entry.code, entry.reward, now) ?: PublishLog.record(list, entry.copy(draftId = draftId)) }
    } else changeLog { PublishLog.record(it, entry) }
}

/** Reads how many times the codes of the log's newest lines were used: the number of people each video brought (one read per code, on the button only). */
fun StudioViewModel.refreshCodeUses() {
    if (_state.value.codeUsesLoading) return
    val codes = _state.value.publishLog.filter { !it.draft && it.code.isNotBlank() }.map { it.code }.distinct().take(CODE_USES_SHOWN)
    if (codes.isEmpty()) return
    _state.update { it.copy(codeUsesLoading = true) }
    viewModelScope.launch {
        val found = codes.mapNotNull { code -> couponRepository.find(code).getOrNull()?.let { code to it.usedCount } }.toMap()
        _state.update { it.copy(codeUses = it.codeUses + found, codeUsesLoading = false) }
    }
}

const val CODE_USES_SHOWN = 15

/** Marks a line posted (or takes it back). */
fun StudioViewModel.togglePublished(id: Long) = changeLog { PublishLog.toggle(it, id, System.currentTimeMillis()) }

fun StudioViewModel.deletePublishEntry(id: Long) {
    val e = _state.value.publishLog.firstOrNull { it.id == id }
    changeLog { PublishLog.remove(it, id) }
    if (e != null && e.draftId != 0L) dropDraft(e.draftId)
}

/** Reads what the studio has cost from OpenRouter (the key's spend) and ElevenLabs (this month's credits); each only where its key is set. */
fun StudioViewModel.refreshSpend() {
    if (_state.value.spend.loading) return
    _state.update { it.copy(spend = it.spend.copy(loading = true)) }
    viewModelScope.launch {
        val notes = mutableListOf<String>()
        val key = SecretStore.get(prefs(), AssistantViewModel.KEY)
        val usage = if (key.isBlank()) { notes += "OpenRouter anahtarı yok (Asistan ayarları)."; null }
        else OpenRouterClient(key).usage().also { r -> r.exceptionOrNull()?.let { notes += "OpenRouter okunamadı: ${it.message}" } }.getOrNull()
        val eleven = elevenClient()
        val credits = if (eleven == null) { notes += "ElevenLabs anahtarı yok."; null }
        else eleven.credits().also { r -> r.exceptionOrNull()?.let { notes += "ElevenLabs okunamadı: ${it.message}" } }.getOrNull()
        _state.update {
            it.copy(
                spend = SpendUi(
                    loading = false,
                    openRouterToday = usage?.daily, openRouterMonth = usage?.monthly, openRouterTotal = usage?.total,
                    openRouterLeft = usage?.limitRemaining,
                    elevenUsed = credits?.used, elevenLimit = credits?.limit,
                    note = notes.joinToString("\n").ifBlank { null },
                    readAt = System.currentTimeMillis()
                )
            )
        }
    }
}
