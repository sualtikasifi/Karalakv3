package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.ContentPack
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackChoice
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackDirector
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackStatus
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackStore
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.Packs
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.StyleProfile
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealProject
import com.sualtikasifi.cizimhafiza.util.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

// The "Hazır" page: videos written out ahead in the style of the earlier ones, opened in the studio with everything filled
// in. Extensions of [StudioViewModel].

private const val PACKS_FILE = "studio_packs.json"
private const val PACKS_AUTO = "studio_packs_auto"
private const val PACKS_CHOICE = "studio_packs_choice"
private const val PACKS_AUTO_AT = "studio_packs_auto_at"

/** The page writes a batch by itself when fewer packs made of a drawing than this are waiting… */
internal const val PACKS_LOW = 2
/** …and at most once in this long, so a key that fails or a pool with nothing new is not tried again on every visit. */
internal const val PACKS_AUTO_GAP_MS = 30 * 60_000L
/** How long a batch waits for the pool to be read before it goes on with the list kept from last time. */
private const val POOL_WAIT_MS = 30_000L

/** One save at a time; each writes the list as it is then, so the last one to run always leaves the newest on disk. */
private val packSave = Mutex()

internal fun StudioViewModel.updatePacks(change: (PacksUi) -> PacksUi) = _state.update { it.copy(packs = change(it.packs)) }

private fun StudioViewModel.packStore() = PackStore(File(context.filesDir, PACKS_FILE))

/** The packs kept on this phone and the page's choices. */
internal fun StudioViewModel.loadPacks() {
    val p = prefs()
    updatePacks {
        it.copy(
            auto = p.getBoolean(PACKS_AUTO, true),
            choice = PackChoice.entries.find { c -> c.name == p.getString(PACKS_CHOICE, null) } ?: PackChoice.Mixed,
            keySet = aiKey().isNotBlank()
        )
    }
    viewModelScope.launch {
        val list = withContext(Dispatchers.IO) { packStore().load() }
        updatePacks { it.copy(list = list, loaded = true) }
        if (_state.value.page == StudioPage.Packs) autoPacks()
    }
}

private fun StudioViewModel.changePacks(change: (List<ContentPack>) -> List<ContentPack>) {
    _state.update { s -> s.copy(packs = s.packs.copy(list = change(s.packs.list))) }
    viewModelScope.launch(Dispatchers.IO) { packSave.withLock { runCatching { packStore().save(_state.value.packs.list) } } }
}

/** What the next packs are written from: the log, the library's videos and their results, and the packs used or thrown away. */
fun StudioState.styleProfile(): StyleProfile =
    PackStyle.profile(publishLog, real.library, packs.list, real.curtisSeries, real.curtisLastEpisode)

private fun StudioViewModel.aiKey(): String = SecretStore.get(prefs(), AssistantViewModel.KEY)

/** Opens the "Hazır" page; with few packs waiting, a batch is written by itself (see [PACKS_LOW]). */
fun StudioViewModel.openPacksPage() {
    // the key may have been typed in on the tools page since
    updatePacks { it.copy(keySet = aiKey().isNotBlank()) }
    setPage(StudioPage.Packs)
    autoPacks()
}

internal fun StudioViewModel.autoPacks() {
    val ui = _state.value.packs
    if (!ui.auto || ui.busy || !ui.loaded) return
    if (Packs.waiting(ui.list).count { it.format != StudioFormat.Memory.name } >= PACKS_LOW) return
    // without the key the page says what is missing; nothing to try
    if (aiKey().isBlank()) return
    val now = System.currentTimeMillis()
    if (now - prefs().getLong(PACKS_AUTO_AT, 0L) < PACKS_AUTO_GAP_MS) return
    prefs().edit().putLong(PACKS_AUTO_AT, now).apply()
    makePacks()
}

fun StudioViewModel.setPacksAuto(on: Boolean) {
    prefs().edit().putBoolean(PACKS_AUTO, on).apply()
    updatePacks { it.copy(auto = on) }
}

fun StudioViewModel.setPackChoice(choice: PackChoice) {
    prefs().edit().putString(PACKS_CHOICE, choice.name).apply()
    updatePacks { it.copy(choice = choice) }
}

fun StudioViewModel.clearPacksError() = updatePacks { it.copy(error = null) }

/** Waits for the pool to be read in this session (it is read once a session), or for the read to fail. */
private suspend fun StudioViewModel.awaitPool() {
    if (_state.value.real.recentSynced) return
    ensureRecentFresh()
    withTimeoutOrNull(POOL_WAIT_MS) {
        state.first { it.real.recentSynced || (!it.real.loadingRecent && it.real.recentError != null) }
    }
}

/**
 * Writes a batch: [PackCopy.BATCH] packs in the formats of [choice] (the developer's own mix by default) from the pool's
 * newest drawings of words not used yet, with the assistant, in the studio's language; and, in the mixed batch, the
 * next "Hafıza Testi" when none is waiting (written without the assistant, so it comes even with no key).
 */
fun StudioViewModel.makePacks(choice: PackChoice = _state.value.packs.choice) {
    val start = _state.value
    if (start.packs.busy) return
    if (Packs.waiting(start.packs.list).size >= Packs.MAX_WAITING) {
        updatePacks { it.copy(error = "Bekleyen ${Packs.MAX_WAITING} paket var: önce birkaçını kullan ya da sil.") }
        return
    }
    val key = aiKey()
    updatePacks { it.copy(busy = true, error = null, keySet = key.isNotBlank(), stage = "Havuzdaki son çizimler okunuyor…") }
    viewModelScope.launch {
        awaitPool()
        val s = _state.value
        val now = System.currentTimeMillis()
        val fresh = mutableListOf<ContentPack>()
        if (choice == PackChoice.Mixed && Packs.waiting(s.packs.list).none { it.format == StudioFormat.Memory.name }) {
            fresh += PackCopy.memoryPack(s.lang, s.memory.lastEpisode + 1, now)
        }
        var error: String? = null
        if (key.isBlank()) {
            error = "Çizimli paketler için Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir."
        } else {
            val profile = s.styleProfile()
            val wanted = PackStyle.slots(choice, profile, PackCopy.BATCH)
            val shown = PackCopy.pick(s.real.recent, profile.usedWords, wanted)
            val slots = PackCopy.fit(wanted, shown)
            when {
                s.real.recent.isEmpty() -> error = "Havuz okunamadı: ${s.real.recentError ?: "bağlantıyı kontrol et"}."
                slots.isEmpty() && wanted.all { it.isForgot } -> error = "Havuzda çizeninin bilemediği, kelimesi kullanılmamış çizim yok; Düello paketi yazılamadı."
                slots.isEmpty() -> error = "Havuzdaki çizimlerin kelimeleri zaten kullanılmış; havuz yenilenince tekrar dene."
                else -> {
                    updatePacks { it.copy(stage = "Asistan ${shown.size} çizime bakıp ${slots.size} paket yazıyor…") }
                    PackDirector(OpenRouterClient(key), analysisModel(), s.lang).write(slots, shown, profile, now)
                        .onSuccess { w ->
                            fresh += w.packs
                            updatePacks { it.copy(lastCost = w.costUsd, lastModel = w.model) }
                            _state.update { it.copy(aiCost = w.costUsd, aiModel = w.model) }
                        }
                        .onFailure { e -> error = e.message ?: "Yazılamadı" }
                }
            }
        }
        if (fresh.isNotEmpty()) changePacks { Packs.add(it, fresh) }
        updatePacks { it.copy(busy = false, stage = "", error = error) }
    }
}

/** "Bitti": made and posted; it leaves the list and the next packs lean on it. */
fun StudioViewModel.finishPack(id: String) = changePacks { Packs.setStatus(it, id, PackStatus.Done, System.currentTimeMillis()) }

/** "Sil": thrown away; it leaves the list and the next packs stay away from it. */
fun StudioViewModel.dismissPack(id: String) = changePacks { Packs.setStatus(it, id, PackStatus.Dismissed, System.currentTimeMillis()) }

fun StudioViewModel.cancelOpenPack() = updatePacks { it.copy(confirmOpen = null) }

/**
 * "Stüdyoda aç": the pack's video opened on the step where the developer's own work starts, with everything written
 * filled in. A "Tom Curtis" or "Gerçek Olsaydı" pack starts its own project (asking first when another one is open; its
 * pictures and clips stay in the library) and opens on the ChatGPT step; a Düello opens on its code; "Hafıza Testi"
 * deals the next episode and opens on the preview. The studio's language becomes the pack's.
 *
 * Opened again while its video is still being made, it goes on where the work was: the step, the draft, the deal and
 * anything typed by hand stay as they are, and only what is still blank is filled in.
 */
fun StudioViewModel.openPack(id: String, confirmed: Boolean = false) {
    val pack = _state.value.packs.list.find { it.id == id } ?: return
    val format = pack.studioFormat ?: return
    val lang = pack.studioLang
    when {
        format.isReal -> {
            val d = pack.drawing ?: return
            val open = _state.value.real.project
            val other = open != null && open.reveals.isNotEmpty() && open.reveals.none { it.sampleId == d.id }
            if (other && !confirmed) { updatePacks { it.copy(confirmOpen = id) }; return }
            updatePacks { it.copy(confirmOpen = null) }
            if (_state.value.lang != lang) setLang(lang)
            setFormat(format)
            if (open == null || other) {
                // a project of its own; what the one before had made is in the library already
                updateReal {
                    it.copy(
                        project = RealProject(), confirmReset = false, writeError = null, curtisMulti = false,
                        multiStep = 1, multiOff = emptySet(), multiLayouts = emptyMap(), multiPick = null
                    )
                }
                _state.update { it.copy(video = null, previewMs = 0L, renderError = null) }
            }
            val first = _state.value.real.project?.reveals?.none { it.sampleId == d.id } != false
            if (first) toggleReveal(d.toRecent())
            moveRevealFirst(d.id)
            // the episode is the one after the last video made; it is taken only when this one is made (see recordMadeVideo)
            val r = _state.value.real
            val episode = if (format.isCurtis && r.curtisSeries.isNotBlank()) r.curtisLastEpisode + 1 else 0
            updateReveal(d.id, saveNow = true) { rv -> pack.applyTo(rv, curtis = format.isCurtis).let { if (it.episode == 0) it.copy(episode = episode) else it } }
            if (first) {
                if (format.isCurtis) setCurtisStep(PACK_CURTIS_STEP) else setRealStep(PACK_REAL_STEP)
            }
            setPostTexts(pack, replace = first)
        }
        format == StudioFormat.Memory -> {
            if (_state.value.lang != lang) setLang(lang)
            setFormat(StudioFormat.Memory)
            // the episode in the works is already the next one (an episode is taken when it is made): it is not dealt again
            val m = _state.value.memory
            if (m.episode <= m.lastEpisode || m.items.isEmpty()) {
                newMemory()
                setMemoryStep(MEMORY_PREVIEW_STEP)
            }
        }
        format.isForgot -> {
            val d = pack.drawing ?: return
            if (_state.value.lang != lang) setLang(lang)
            // the last draft comes back with the format; if it is this drawing's and not made yet, it goes on
            setFormat(format)
            val drawing = d.toRecent().toStudio()
            val f = _state.value.forgot
            val same = f.script?.drawingId == drawing.id && !f.done && f.draftVideo == null
            if (!same) newForgot()
            selectForgot(drawing)
            if (!same) setForgotStep(PACK_FORGOT_STEP)
            setPostTexts(pack, replace = !same)
        }
        else -> return
    }
    if (pack.status == PackStatus.New) changePacks { Packs.setStatus(it, id, PackStatus.Opened, System.currentTimeMillis()) }
    _state.update { it.copy(page = StudioPage.Make, openedDraft = it.openedDraft + 1, message = "Paket açıldı: ${pack.title.take(60)}") }
}

/**
 * The pack's post text and tags: in place of what was there when its video is started ([replace]), else only where the
 * studio's are blank, so an edit made since is kept. A pack with none leaves the studio's own.
 */
private fun StudioViewModel.setPostTexts(pack: ContentPack, replace: Boolean) {
    val s = _state.value
    if (pack.caption.isNotBlank() && (replace || s.caption.isBlank())) setCaption(pack.caption)
    if (pack.hashtags.isNotBlank() && (replace || s.hashtags.isBlank())) setHashtags(pack.hashtags)
}

/** Where an opened pack lands: the first step that is the developer's own work (the notes for the picture are written). */
internal const val PACK_CURTIS_STEP = 3
internal const val PACK_REAL_STEP = 3
/** The Düello's code screen: the code and the reward come before its lines are written. */
internal const val PACK_FORGOT_STEP = 2
