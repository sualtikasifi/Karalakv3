package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCandidate
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCard
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryHook
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryItem
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPace
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPicker
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPlan
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemorySource
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryWords
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// "Hafıza Testi": which drawings go in (the deal), the episode, the lines, the sound. Nothing here reads Firestore: the
// pool drawings are the ones "Gerçek Olsaydı" already keeps (see refreshRecent), Sude's are the ones loadDrawings read.

internal fun StudioViewModel.updateMemory(change: (MemoryUi) -> MemoryUi) = _state.update { it.copy(memory = change(it.memory)) }

/** The settings this phone kept, and the game's words in the four languages (read from the app once, off the main thread). */
internal fun StudioViewModel.loadMemory() {
    val p = prefs()
    val custom = RealMusic.custom(context)
    val music = p.getString(StudioViewModel.MEMORY_MUSIC, RealMusic.TRACKS.firstOrNull()?.first)
        ?.takeIf { n -> n.isNotEmpty() && (RealMusic.TRACKS.any { it.first == n } || n in custom) }
    val last = p.getInt(StudioViewModel.MEMORY_LAST_EPISODE, 0)
    updateMemory {
        it.copy(
            source = MemorySource.of(p.getString(StudioViewModel.MEMORY_SOURCE, null)),
            count = p.getInt(StudioViewModel.MEMORY_COUNT, MemoryTimeline.DEFAULT_COUNT).coerceIn(MemoryTimeline.MIN_COUNT, MemoryTimeline.MAX_COUNT),
            pace = MemoryPace.of(p.getString(StudioViewModel.MEMORY_PACE, null)),
            firstLetter = p.getBoolean(StudioViewModel.MEMORY_FIRST_LETTER, false),
            hook = MemoryHook.of(p.getString(StudioViewModel.MEMORY_HOOK, null)),
            music = music,
            musicVolume = p.getFloat(StudioViewModel.MEMORY_MUSIC_VOLUME, RealMix.DEFAULT_VOLUME).coerceIn(0f, RealMix.MAX_VOLUME),
            sfx = p.getFloat(StudioViewModel.MEMORY_SFX, 0.8f).coerceIn(0f, 1f),
            lastEpisode = last,
            episode = p.getInt(StudioViewModel.MEMORY_EPISODE, last + 1).coerceAtLeast(1),
            step = p.getInt(StudioViewModel.MEMORY_STEP, 1).coerceIn(1, MEMORY_STEPS)
        )
    }
    viewModelScope.launch {
        val words = withContext(Dispatchers.IO) {
            runCatching {
                MemoryWords.parse(StudioLang.entries.associateWith { lang -> context.assets.open(MemoryWords.asset(lang)).bufferedReader().use { it.readText() } })
            }.getOrNull()
        }
        memoryWords = words
        updateMemory { it.copy(wordsLoaded = words != null, error = if (words == null) "Kelime listesi okunamadı." else it.error) }
        ensureMemoryDeal()
    }
}

/**
 * Every drawing that could go into the test in the video's language: the pool's latest rounds (each knows whether its
 * drawer remembered it) and Sude's drawings. A drawing whose word is not one of the game's, is kept out of this language,
 * or is too long for the letter boxes is left out.
 */
internal fun StudioViewModel.memoryCandidates(s: StudioState = _state.value): List<MemoryCandidate> {
    val words = memoryWords ?: return emptyList()
    val lang = s.lang
    fun candidate(item: MemoryItem): MemoryCandidate? {
        val word = words.word(item.wordId, lang) ?: return null
        if (!MemoryPicker.fits(word)) return null
        // the categories are compared in Turkish, so the same category is the same in every language
        return MemoryCandidate(item, word, words.category(item.wordId, StudioLang.Tr).ifBlank { words.category(item.wordId, lang) }, words.difficulty(item.wordId))
    }
    val pool = s.real.recent.mapNotNull { d ->
        val id = words.idOf(d.word) ?: return@mapNotNull null
        candidate(MemoryItem("pool:${d.id}", id, d.strokes, drawerForgot = !d.correct, fromPool = true))
    }
    val own = s.drawings.mapNotNull { d ->
        val id = words.idOf(d.word) ?: (-d.id).takeIf { it > 0 && words.word(it, StudioLang.Tr) != null } ?: return@mapNotNull null
        candidate(MemoryItem("own:$id", id, d.strokes))
    }
    return pool + own
}

/** The words of the last videos made, newest last: a new episode stays away from them while there are others. */
internal fun StudioViewModel.memoryUsedWords(): List<Long> =
    prefs().getString(StudioViewModel.MEMORY_USED, null).orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }

/** The deal's seed: the same episode and "Karıştır" count always deal the same cards from the same drawings. */
internal fun memorySeed(episode: Int, roll: Int): Long = episode * 1_000_003L + roll * 7_919L + 17L

/**
 * Deals the test: [MemoryUi.count] drawings in the order they are shown, and the order they are asked in, with the hardest
 * (when one stands out) asked last. A deal kept from last time comes back as it was while its drawings are still there.
 */
internal fun StudioViewModel.dealMemory(restore: Boolean = false) {
    val s = _state.value
    if (memoryWords == null) return
    val m = s.memory
    val candidates = memoryCandidates(s)
    if (restore) restoredMemoryDeal(candidates)?.let { (items, order) ->
        updateMemory { it.copy(items = items, order = order, error = null) }
        afterMemoryDeal()
        return
    }
    // the drawings it would deal from are still on their way: dealt when they arrive (see ensureMemoryDeal's callers)
    if (memoryWaiting(s)) { updateMemory { it.copy(items = emptyList(), order = emptyList(), error = null) }; return }
    val seed = memorySeed(m.episode, m.roll)
    val picked = MemoryPicker.pick(candidates, m.count, seed, m.source, memoryUsedWords().toSet())
    if (picked.size < MemoryTimeline.MIN_COUNT) {
        val waiting = s.real.loadingRecent || s.loading
        updateMemory {
            it.copy(
                items = emptyList(), order = emptyList(),
                error = when {
                    waiting -> null
                    candidates.isEmpty() -> "Çizim bulunamadı. Havuzu yenile ya da Çizimlerim'i seç."
                    else -> "Bu kaynakta yeterli çizim yok (${picked.size}). Kaynağı “Karışık” yap ya da sayıyı azalt."
                }
            )
        }
        afterMemoryDeal()
        return
    }
    val order = MemoryPicker.recallOrder(picked.size, MemoryPicker.hardest(picked), seed)
    updateMemory { it.copy(items = picked.map { c -> c.item }, order = order, error = if (picked.size < m.count) "Yalnızca ${picked.size} uygun çizim var." else null) }
    afterMemoryDeal()
}

/**
 * Whether the drawings the source deals from have not arrived yet: the pool before its first read (kept or fresh) is
 * done, Sude's drawings while they are being read. A failed read does not wait: what is there is dealt.
 */
private fun memoryWaiting(s: StudioState): Boolean {
    val poolWait = s.memory.source != MemorySource.Own && s.real.recent.isEmpty() && !s.real.recentSynced && s.real.recentError == null
    val ownWait = s.memory.source == MemorySource.Own && s.drawings.isEmpty() && s.loading
    return poolWait || ownWait
}

/** The deal this phone kept, when every one of its drawings is still among [candidates]. */
private fun StudioViewModel.restoredMemoryDeal(candidates: List<MemoryCandidate>): Pair<List<MemoryItem>, List<Int>>? {
    val saved = prefs().getString(StudioViewModel.MEMORY_DEAL, null) ?: return null
    val (keysPart, orderPart) = saved.split(';').takeIf { it.size == 2 }?.let { it[0] to it[1] } ?: return null
    val byKey = candidates.associateBy { it.item.key }
    val items = keysPart.split('|').map { k -> byKey[k]?.item ?: return null }
    val order = orderPart.split(',').map { it.toIntOrNull() ?: return null }
    if (items.size !in MemoryTimeline.MIN_COUNT..MemoryTimeline.MAX_COUNT || order.sorted() != items.indices.toList()) return null
    return items to order
}

/** Keeps the deal on this phone, and brings the preview and the post text up to date with it. */
private fun StudioViewModel.afterMemoryDeal() {
    val m = _state.value.memory
    prefs().edit().apply {
        if (m.items.isEmpty()) remove(StudioViewModel.MEMORY_DEAL)
        else putString(StudioViewModel.MEMORY_DEAL, m.items.joinToString("|") { it.key } + ";" + m.order.joinToString(","))
    }.apply()
    _state.update { it.copy(video = null) }
    fillMemoryPost()
    if (_state.value.format == StudioFormat.Memory) refreshPreview()
}

/**
 * Deals when nothing is dealt yet (the words or the drawings have just arrived), and keeps a deal whose words all exist
 * in the video's language; a card whose word does not is swapped for another.
 */
internal fun StudioViewModel.ensureMemoryDeal() {
    if (memoryWords == null) return
    val m = _state.value.memory
    if (m.items.isEmpty()) { dealMemory(restore = true); return }
    val words = memoryWords ?: return
    val lang = _state.value.lang
    val missing = m.items.indices.filter { i -> words.word(m.items[i].wordId, lang)?.let(MemoryPicker::fits) != true }
    missing.forEach { swapMemoryCard(it, announce = false) }
}

/** "Karıştır": another deal for the same episode. */
fun StudioViewModel.reshuffleMemory() {
    updateMemory { it.copy(roll = it.roll + 1, swaps = 0) }
    dealMemory()
}

/**
 * Swaps one card for another drawing (one not in the test, of a category not in it when there is one), keeping where it is
 * shown and asked. The order is dealt again when the hardest card changes, so the hardest is still asked last.
 */
fun StudioViewModel.swapMemoryCard(index: Int, announce: Boolean = true) {
    val s = _state.value
    val m = s.memory
    if (index !in m.items.indices) return
    val candidates = memoryCandidates(s)
    val inTest = m.items.map { it.wordId }.toSet()
    val byKey = candidates.associateBy { it.item.key }
    val others = m.items.filterIndexed { i, _ -> i != index }.mapNotNull { byKey[it.key] }
    val usedCategories = others.map { it.category }.toSet()
    val avoid = memoryUsedWords().toSet()
    val swaps = m.swaps + 1
    val r = kotlin.random.Random(memorySeed(m.episode, m.roll) + swaps * 104_729L)
    val open = candidates
        .filter { it.item.wordId !in inTest && MemoryPicker.drawable(it.item.strokes) }
        .filter { c -> when (m.source) { MemorySource.Pool -> c.item.fromPool; MemorySource.Own -> !c.item.fromPool; MemorySource.Mixed -> true } }
        .shuffled(r)
    val next = open.firstOrNull { it.category !in usedCategories && it.item.wordId !in avoid }
        ?: open.firstOrNull { it.item.wordId !in avoid }
        ?: open.firstOrNull()
    if (next == null) {
        if (announce) _state.update { it.copy(message = "Yerine konacak başka çizim yok.") }
        return
    }
    val items = m.items.toMutableList().also { it[index] = next.item }
    val all = items.mapNotNull { byKey[it.key] }
    val hard = if (all.size == items.size) MemoryPicker.hardest(all) else null
    val keepOrder = hard == null || m.order.lastOrNull() == hard
    val order = if (keepOrder) m.order else MemoryPicker.recallOrder(items.size, hard, memorySeed(m.episode, m.roll) + swaps)
    updateMemory { it.copy(items = items, order = order, swaps = swaps, error = null) }
    afterMemoryDeal()
}

/** Puts a card one place earlier or later in the shown order; the asking order follows its cards. */
fun StudioViewModel.moveMemoryCard(index: Int, delta: Int) {
    val m = _state.value.memory
    val to = index + delta
    if (index !in m.items.indices || to !in m.items.indices) return
    val items = m.items.toMutableList().also { java.util.Collections.swap(it, index, to) }
    // the order asks by shown position: the two positions trade places in it too
    val order = m.order.map { when (it) { index -> to; to -> index; else -> it } }
    // a card asked in the place it was shown in would be a test of order, not memory: dealt again then
    val fixed = if (order.withIndex().any { it.index == it.value }) {
        val words = memoryWords
        val byKey = memoryCandidates().associateBy { it.item.key }
        val all = items.mapNotNull { byKey[it.key] }
        MemoryPicker.recallOrder(items.size, if (words != null && all.size == items.size) MemoryPicker.hardest(all) else null, memorySeed(m.episode, m.roll) + m.swaps + 31)
    } else order
    updateMemory { it.copy(items = items, order = fixed) }
    afterMemoryDeal()
}

fun StudioViewModel.setMemorySource(source: MemorySource) {
    prefs().edit().putString(StudioViewModel.MEMORY_SOURCE, source.name).apply()
    updateMemory { it.copy(source = source, swaps = 0) }
    dealMemory()
}

fun StudioViewModel.setMemoryCount(count: Int) {
    val n = count.coerceIn(MemoryTimeline.MIN_COUNT, MemoryTimeline.MAX_COUNT)
    prefs().edit().putInt(StudioViewModel.MEMORY_COUNT, n).apply()
    updateMemory { it.copy(count = n, swaps = 0) }
    dealMemory()
}

fun StudioViewModel.setMemoryPace(pace: MemoryPace) {
    prefs().edit().putString(StudioViewModel.MEMORY_PACE, pace.name).apply()
    updateMemory { it.copy(pace = pace) }
    memoryChanged()
}

fun StudioViewModel.setMemoryFirstLetter(on: Boolean) {
    prefs().edit().putBoolean(StudioViewModel.MEMORY_FIRST_LETTER, on).apply()
    updateMemory { it.copy(firstLetter = on) }
    memoryChanged()
}

/** The opening line: one of the ready ones (null: they take turns by episode). One's own line is cleared by this. */
fun StudioViewModel.setMemoryHook(hook: MemoryHook?) {
    prefs().edit().apply { if (hook == null) remove(StudioViewModel.MEMORY_HOOK) else putString(StudioViewModel.MEMORY_HOOK, hook.name) }.apply()
    updateMemory { it.copy(hook = hook, customHook = "") }
    memoryChanged()
}

fun StudioViewModel.setMemoryCustomHook(text: String) {
    updateMemory { it.copy(customHook = text.take(90)) }
    memoryChanged()
}

/** The break's line: one of the ready ones (-1: they take turns by episode). One's own line is cleared by this. */
fun StudioViewModel.setMemoryDistract(index: Int) {
    updateMemory { it.copy(distract = index, customDistract = "") }
    memoryChanged()
}

fun StudioViewModel.setMemoryCustomDistract(text: String) {
    updateMemory { it.copy(customDistract = text.take(70)) }
    memoryChanged()
}

/** The episode number on the video; another episode deals other cards. */
fun StudioViewModel.setMemoryEpisode(episode: Int) {
    val e = episode.coerceIn(1, 9_999)
    if (e == _state.value.memory.episode) return
    prefs().edit().putInt(StudioViewModel.MEMORY_EPISODE, e).apply()
    updateMemory { it.copy(episode = e, roll = 0, swaps = 0) }
    dealMemory()
}

fun StudioViewModel.setMemoryMusic(name: String?) {
    prefs().edit().putString(StudioViewModel.MEMORY_MUSIC, name.orEmpty()).apply()
    updateMemory { it.copy(music = name) }
    _state.update { it.copy(video = null) }
}

fun StudioViewModel.setMemoryMusicVolume(volume: Float) {
    val v = volume.coerceIn(0f, RealMix.MAX_VOLUME)
    prefs().edit().putFloat(StudioViewModel.MEMORY_MUSIC_VOLUME, v).apply()
    updateMemory { it.copy(musicVolume = v) }
    _state.update { it.copy(video = null) }
}

fun StudioViewModel.setMemorySfx(volume: Float) {
    val v = volume.coerceIn(0f, 1f)
    prefs().edit().putFloat(StudioViewModel.MEMORY_SFX, v).apply()
    updateMemory { it.copy(sfx = v) }
    _state.update { it.copy(video = null) }
}

fun StudioViewModel.setMemoryStep(step: Int) {
    val n = step.coerceIn(1, MEMORY_STEPS)
    prefs().edit().putInt(StudioViewModel.MEMORY_STEP, n).apply()
    updateMemory { it.copy(step = n) }
    // the preview screen shows the frame where the drawings are being shown, not the empty first one
    if (n == MEMORY_PREVIEW_STEP && _state.value.previewMs == 0L) setPreviewTime(MemoryTimeline.INTRO_MS + 700L)
}

/** "Yeni video": the next episode, a fresh deal, back on the first screen. */
fun StudioViewModel.newMemory() {
    val next = _state.value.memory.lastEpisode + 1
    prefs().edit().putInt(StudioViewModel.MEMORY_EPISODE, next).apply()
    updateMemory { it.copy(episode = next, roll = 0, swaps = 0, hook = it.hook, customHook = "", distract = -1, customDistract = "", autoCaption = "") }
    _state.update { it.copy(video = null, renderError = null, previewMs = 0L) }
    setMemoryStep(1)
    dealMemory()
    fillMemoryPost(force = true)
}

private fun StudioViewModel.memoryChanged() {
    _state.update { it.copy(video = null) }
    if (_state.value.format == StudioFormat.Memory) refreshPreview()
}

/** How often the game's players remember their own drawing, from the pool rounds already read; null below 30 of them. */
internal fun memoryRate(s: StudioState): Int? {
    val recent = s.real.recent
    // a list kept from an older version marks every drawing remembered: only one read in this session is quoted
    if (!s.real.recentSynced || recent.size < MEMORY_RATE_MIN) return null
    return (recent.count { it.correct } * 100.0 / recent.size).roundToInt()
}

/** The ready opening lines that are true of this deal (see [MemoryHook]). */
internal fun StudioViewModel.memoryHooks(s: StudioState = _state.value): List<MemoryHook> {
    val m = s.memory
    val byKey = memoryCandidates(s).associateBy { it.item.key }
    val all = m.items.mapNotNull { byKey[it.key] }
    val hard = if (all.size == m.items.size && all.isNotEmpty()) MemoryPicker.hardest(all) else null
    val hardLast = hard != null && m.order.lastOrNull() == hard
    val forgotLast = hardLast && hard != null && m.items[hard].drawerForgot
    val rate = memoryRate(s)
    return MemoryHook.entries.filter { h ->
        (!h.needsRate || rate != null) && (!h.needsHardLast || hardLast) && (!h.needsForgot || forgotLast)
    }
}

/** The hook used when none is picked: the ready ones take turns by episode, so the series tries each. */
internal fun StudioViewModel.memoryAutoHook(s: StudioState = _state.value): MemoryHook {
    val ready = memoryHooks(s)
    return ready.getOrNull((s.memory.episode - 1).mod(ready.size.coerceAtLeast(1))) ?: MemoryHook.Count
}

/** The hook this video opens with (a picked one only while it is still true of the deal). */
internal fun StudioViewModel.memoryHookFor(s: StudioState = _state.value): MemoryHook =
    s.memory.hook?.takeIf { it in memoryHooks(s) } ?: memoryAutoHook(s)

/** Everything the video is made of, or null while the deal is not ready. */
internal fun StudioViewModel.memoryPlan(s: StudioState): MemoryPlan? {
    val words = memoryWords ?: return null
    val m = s.memory
    if (m.items.size < MemoryTimeline.MIN_COUNT || m.order.size != m.items.size) return null
    val lang = s.lang
    val cards = m.items.map { item ->
        val word = words.word(item.wordId, lang) ?: return null
        MemoryCard(word, words.category(item.wordId, lang), item.strokes, item.drawerForgot)
    }
    val rate = memoryRate(s)
    val total = (cards.size * m.pace.encodeMs / 1000.0).roundToInt()
    fun filled(text: String) = MemoryCopy.fill(text, cards.size, total, rate)
    val hook = m.customHook.trim().ifEmpty { MemoryCopy.hook(memoryHookFor(s), lang) }
    val lines = MemoryCopy.distractions(lang)
    val distract = m.customDistract.trim().ifEmpty { lines[(if (m.distract in lines.indices) m.distract else (m.episode - 1)).mod(lines.size)] }
    return MemoryPlan(
        lang = lang, cards = cards, order = m.order, pace = m.pace,
        hook = filled(hook), distract = filled(distract), cta = filled(MemoryCopy.cta(lang)),
        episode = m.episode, firstLetter = m.firstLetter, rate = rate,
        seed = memorySeed(m.episode, m.roll)
    )
}

/**
 * The post text for this episode in the video's language. Text typed by hand is never overwritten; [force] replaces what
 * this format wrote before (a new episode, another language).
 */
internal fun StudioViewModel.fillMemoryPost(force: Boolean = false) {
    val s = _state.value
    if (s.format != StudioFormat.Memory) return
    val m = s.memory
    val count = m.items.size.takeIf { it > 0 } ?: m.count
    val caption = MemoryCopy.caption(s.lang, m.episode, count)
    val written = s.caption.isBlank() || s.caption == m.autoCaption
    val tagsWritten = s.hashtags.isBlank() || s.hashtags == DEFAULT_TAGS || StudioLang.entries.any { s.hashtags == MemoryCopy.hashtags(it) }
    if (!written && !force) return
    _state.update {
        it.copy(
            caption = if (written || force) caption else it.caption,
            hashtags = if (tagsWritten || force) MemoryCopy.hashtags(s.lang) else it.hashtags,
            memory = it.memory.copy(autoCaption = caption)
        )
    }
}

/** A made video's words go on the list the next episodes stay away from, and its episode becomes the last one made. */
internal fun StudioViewModel.memoryMade(s: StudioState) {
    val m = s.memory
    val used = (memoryUsedWords().filter { id -> m.items.none { it.wordId == id } } + m.items.map { it.wordId }).takeLast(MEMORY_USED_MAX)
    val last = maxOf(m.lastEpisode, m.episode)
    prefs().edit().putString(StudioViewModel.MEMORY_USED, used.joinToString(",")).putInt(StudioViewModel.MEMORY_LAST_EPISODE, last).apply()
    updateMemory { it.copy(lastEpisode = last) }
}

/** The words shown on the video, in the order they are shown, in the video's language (for the log and the library). */
internal fun StudioViewModel.memoryWordsLine(s: StudioState): String {
    val words = memoryWords ?: return ""
    return s.memory.items.mapNotNull { words.word(it.wordId, s.lang) }.joinToString(", ")
}

/** Pool rounds needed before the players' recall rate is quoted. */
internal const val MEMORY_RATE_MIN = 30

/** How many words of the last videos a new episode stays away from. */
internal const val MEMORY_USED_MAX = 60
