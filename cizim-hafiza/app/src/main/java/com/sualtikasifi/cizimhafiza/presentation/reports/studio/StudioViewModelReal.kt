package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.data.local.dao.DrawingResultDao
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.domain.repository.AuthRepository
import com.sualtikasifi.cizimhafiza.domain.repository.AuthState
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.AacEncoder
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Pcm
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.PcmOps
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Placed
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.SpeechSynth
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.ElevenLabs
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.VoiceBank
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.VoiceModel
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.VoiceSpec
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotEmotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotSprites
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotDirector
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotMode
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotRenderer
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotSource
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotChest
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot.ForgotScript
import com.sualtikasifi.cizimhafiza.domain.model.Coupon
import com.sualtikasifi.cizimhafiza.domain.model.CouponCodes
import com.sualtikasifi.cizimhafiza.domain.model.CouponExistsException
import com.sualtikasifi.cizimhafiza.domain.repository.CouponRepository
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.ClipAudio
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CardLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisGroup
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisOpening
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.ClipFrames
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.LibraryItem
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDirector
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealEnding
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealOpening
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.SocialPlatform
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentLibrary
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.LibraryComment
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.TimedWord
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VideoPost
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealComment
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealLine
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealHowto
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMusic
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealPhase
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VoicedLine
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealImages
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealProject
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealRenderer
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealStore
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealTimeline
import com.sualtikasifi.cizimhafiza.data.local.dao.WordDao
import com.sualtikasifi.cizimhafiza.domain.repository.ModerationRepository
import com.sualtikasifi.cizimhafiza.util.GameConstants
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CaptionPlace
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CARD_SCALE
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CARD_X
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CARD_Y
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CAPTION_Y
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.POST_SAME_MS
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.ENDING
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.TAB
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.STEP
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.FLOW_STEP
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CURTIS_ASK
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CURTIS_LAYOUT
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CURTIS_SERIES
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CURTIS_LAST_EPISODE
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.CURTIS_STEP
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.VOICE_STEP
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.LOOP_ON
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.MUSIC_ON
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.WATERMARK_ON
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.HOWTO_ON
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.PLATFORM
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.VOICE_MAX_MS
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.RECENT_MAX
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.RECENT_PAGE
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.RECENT_PAGES
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel.Companion.MAX_REVEALS

// The "Gerçek Olsaydı" half of the studio and its library, as extensions of [StudioViewModel] (which keeps the state they work on).

// ---- Gerçek Olsaydı

internal fun StudioViewModel.updateReal(change: (RealUi) -> RealUi) = _state.update { it.copy(real = change(it.real)) }

/** Changes the project, keeps it on disk and redraws the preview. */
internal fun StudioViewModel.updateProject(saveNow: Boolean = false, change: (RealProject) -> RealProject) {
    var next: RealProject? = null
    _state.update { s ->
        val p = s.real.project ?: return@update s
        next = change(p)
        s.copy(real = s.real.copy(project = next), video = null)
    }
    val p = next ?: return
    // every piece that has a picture or a clip is kept in the library, and kept up to date as it is edited
    val library = libraryWith(p, _state.value.real.library)
    updateReal { it.copy(library = library, libraryBytes = realStore.sizeOf(library.flatMap { i -> i.media })) }
    realSaveJob?.cancel()
    realSaveJob = viewModelScope.launch(Dispatchers.IO) {
        if (!saveNow) delay(400)
        runCatching { realStore.save(p); realStore.saveLibrary(library) }
    }
    loadRealMedia(p)
    refreshPreview()
}

internal fun StudioViewModel.libraryWith(p: RealProject, old: List<LibraryItem>): List<LibraryItem> {
    val now = System.currentTimeMillis()
    var list = old
    p.reveals.filter { it.image != null || it.clip != null }.forEach { r ->
        val d = p.drawing(r.sampleId) ?: return@forEach
        val existing = list.find { it.id == r.sampleId }
        val item = LibraryItem(r.sampleId, existing?.savedAt ?: now, d, r, existing?.posts.orEmpty())
        if (existing == null) list = listOf(item) + list
        else if (existing != item) list = list.map { if (it.id == r.sampleId) item else it }
    }
    return list
}

internal fun StudioViewModel.updateReveal(sampleId: String, saveNow: Boolean = false, change: (RealReveal) -> RealReveal) =
    updateProject(saveNow) { p -> p.copy(reveals = p.reveals.map { if (it.sampleId == sampleId) change(it) else it }) }

/** The project left from last time, if any, and the latest drawings read last time. */
internal fun StudioViewModel.loadReal() {
    val saved = prefs().let { CardLayout(it.getFloat(CARD_SCALE, CardLayout.DEFAULT_SCALE), it.getFloat(CARD_X, CardLayout.DEFAULT_X), it.getFloat(CARD_Y, CardLayout.DEFAULT_Y)).clamped() }
    viewModelScope.launch {
        val (p, recent) = withContext(Dispatchers.IO) { realStore.load() to realStore.loadRecent() }
        val library = withContext(Dispatchers.IO) { realStore.loadLibrary() }
        val prefs = prefs()
        val ending = runCatching { RealEnding.valueOf(prefs.getString(ENDING, null).orEmpty()) }.getOrDefault(RealEnding.Card)
        val platform = SocialPlatform.of(prefs.getString(PLATFORM, null))
        val tab = runCatching { RealTab.valueOf(prefs.getString(TAB, null).orEmpty()) }.getOrDefault(RealTab.Prepare)
        val curtis = prefs.getString(CURTIS_LAYOUT, null)?.let { j -> runCatching { json.decodeFromString(CurtisLayout.serializer(), j).let { l -> if (l.bandX == CurtisLayout.OLD_BAND_X) l.copy(bandX = CurtisLayout.BAND_X) else l }.clamped() }.getOrNull() } ?: CurtisLayout()
        updateReal { it.copy(curtisStep = prefs.getInt(CURTIS_STEP, 1).coerceIn(1, CURTIS_STEPS), curtis = curtis, curtisAsk = prefs.getInt(CURTIS_ASK, 0).mod(CurtisCopy.ASKS.size), curtisSeries = prefs.getString(CURTIS_SERIES, null) ?: CurtisCopy.SERIES_DEFAULT, curtisLastEpisode = prefs.getInt(CURTIS_LAST_EPISODE, 0)) }
        updateReal { it.copy(tab = tab, step = prefs.getInt(FLOW_STEP, 1).coerceIn(1, REAL_STEPS), voiceStep = prefs.getInt(VOICE_STEP, 1).coerceIn(1, 5), project = p, recent = recent, card = saved, captionY = CaptionPlace.clamp(prefs.getFloat(CAPTION_Y, CaptionPlace.DEFAULT)), library = library, libraryBytes = realStore.sizeOf(library.flatMap { i -> i.media }), ending = ending, musicOn = prefs.getBoolean(MUSIC_ON, true), watermark = prefs.getBoolean(WATERMARK_ON, true), loop = prefs.getBoolean(LOOP_ON, true), platform = platform, customMusic = RealMusic.custom(context)) }
        restoreForgotMusic(RealMusic.custom(context))
        p?.let { loadRealMedia(it) }
        loadPromo()
        loadHowto(prefs.getBoolean(HOWTO_ON, true))
        // what was kept from last time is only a first look; the pool is read again right away
        ensureRecentFresh()
        // "Hafıza Testi" deals from these drawings as soon as they are here
        ensureMemoryDeal()
    }
}

/** Reads the pool once per session: the list kept on the phone shows at once, then is replaced by the newest drawings. */
fun StudioViewModel.ensureRecentFresh() {
    val r = _state.value.real
    if (!r.recentSynced && !r.loadingRecent) refreshRecent()
}

/** The how-to video that ships in the app: copied out once, its length read, opened for the preview. */
internal suspend fun StudioViewModel.loadHowto(on: Boolean) {
    val (file, ms, frames) = withContext(Dispatchers.IO) {
        val f = runCatching { RealHowto.ensure(context) }.getOrNull()
        val ms = f?.let { RealImages.clipMs(it) } ?: 0L
        Triple(f?.takeIf { ms > 0 }, ms, f?.takeIf { ms > 0 }?.let { runCatching { ClipFrames(it, exact = false) }.getOrNull() })
    }
    previewHowto?.close()
    previewHowto = frames
    updateReal { it.copy(howto = file, howtoMs = ms.coerceAtMost(RealTimeline.HOWTO_MAX), howtoOn = on) }
    refreshPreview()
}

/** Which page of the studio is open: the steps, the library or the settings. Kept on this phone. */
fun StudioViewModel.setRealTab(tab: RealTab) {
    prefs().edit().putString(TAB, tab.name).apply()
    updateReal { it.copy(tab = tab) }
    setPage(when (tab) { RealTab.Prepare -> StudioPage.Make; RealTab.Library -> StudioPage.Library; RealTab.Settings -> StudioPage.Settings })
}

/** Opens one of the studio's pages (the video's steps, the library, the log, the settings). */
fun StudioViewModel.setPage(page: StudioPage) {
    _state.update { it.copy(page = page) }
}

/** Goes to one of the [REAL_STEPS] screens. Kept on this phone, so the work is picked up where it was left. */
fun StudioViewModel.setRealStep(step: Int) {
    val n = step.coerceIn(1, REAL_STEPS)
    prefs().edit().putInt(FLOW_STEP, n).apply()
    updateReal { it.copy(step = n) }
    // the preview follows the screen: the voice being set, the clip with the card on it, the start
    when (n) {
        in REAL_FIRST_VOICE_STEP until REAL_FIRST_VOICE_STEP + 5 -> setVoiceStep(n - REAL_FIRST_VOICE_STEP + 1)
        9 -> previewLine(RealLine.Narration)
        REAL_PREVIEW_STEP -> setPreviewTime(0L)
        else -> Unit
    }
}

/**
 * Goes to one of the [CURTIS_STEPS] screens of "Tom Curtis", kept on this phone. The preview follows the screen: a
 * moment into the clip while the layer is placed, the start for the last look.
 */
fun StudioViewModel.setCurtisStep(step: Int) {
    val n = step.coerceIn(1, CURTIS_STEPS)
    prefs().edit().putInt(CURTIS_STEP, n).apply()
    updateReal { it.copy(curtisStep = n) }
    when (n) {
        CURTIS_LAYOUT_STEP -> setPreviewTime(CURTIS_LAYOUT_PREVIEW_MS)
        CURTIS_PREVIEW_STEP -> setPreviewTime(0L)
        else -> Unit
    }
}

/** "Çoklu video" on or off: the same drawings and clips, joined into one video or made one by one. */
fun StudioViewModel.setCurtisMulti(on: Boolean) {
    updateReal { it.copy(curtisMulti = on, multiStep = 1) }
    _state.update { it.copy(video = null, previewMs = 0L) }
    refreshPreview()
}

/** Goes to one of the [MULTI_STEPS] screens of "Çoklu video". */
fun StudioViewModel.setMultiStep(step: Int) {
    val n = step.coerceIn(1, MULTI_STEPS)
    updateReal { it.copy(multiStep = n) }
    when (n) {
        MULTI_LAYOUT_STEP -> setPreviewTime(multiLayoutPreviewMs(_state.value.real, multiTarget(_state.value.real)))
        MULTI_PREVIEW_STEP -> setPreviewTime(0L)
        else -> Unit
    }
}

/** The drawing of the joined video whose place is being set: the one picked on the layout screen while it is still in the video, else the first. */
fun multiTarget(r: RealUi): String? {
    val ids = r.project?.shown.orEmpty().filter { it.sampleId !in r.multiOff }.map { it.sampleId }
    return r.multiPick?.takeIf { it in ids } ?: ids.firstOrNull()
}

/** A moment into [sampleId]'s clip in the joined video (a clip shorter than that: its end), where its own place is judged. */
internal fun multiLayoutPreviewMs(r: RealUi, sampleId: String?): Long {
    val joined = r.project?.shown.orEmpty().filter { it.sampleId !in r.multiOff }
    val i = joined.indexOfFirst { it.sampleId == sampleId }
    if (i < 0) return CURTIS_LAYOUT_PREVIEW_MS
    val e = RealTimeline.build(joined, RealRenderer.CURTIS_STILL_MS).firstOrNull { it.phase == RealPhase.Clip && it.index == i } ?: return CURTIS_LAYOUT_PREVIEW_MS
    return e.clipAtMs + minOf(CURTIS_LAYOUT_PREVIEW_MS, e.clipMs / 2)
}

/** Picks the drawing of the joined video to place next, and shows the preview inside its clip. */
fun StudioViewModel.pickMultiVideo(sampleId: String) {
    updateReal { it.copy(multiPick = sampleId) }
    setPreviewTime(multiLayoutPreviewMs(_state.value.real, sampleId))
}

/** Moves or resizes one of the groups of one video of the joined one; the others keep theirs. */
fun StudioViewModel.setMultiLayout(sampleId: String, layout: CurtisLayout) {
    val c = layout.clamped()
    updateReal { it.copy(multiLayouts = it.multiLayouts + (sampleId to c)) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** The video goes back to the shared place. */
fun StudioViewModel.resetMultiLayout(sampleId: String) {
    updateReal { it.copy(multiLayouts = it.multiLayouts - sampleId) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

fun StudioViewModel.mirrorMultiLayout(sampleId: String) {
    val r = _state.value.real
    setMultiLayout(sampleId, (r.multiLayouts[sampleId] ?: r.curtis).mirrored())
}

/** Takes a drawing's clip in or out of the joined video. */
fun StudioViewModel.toggleMultiVideo(sampleId: String) {
    updateReal { it.copy(multiOff = if (sampleId in it.multiOff) it.multiOff - sampleId else it.multiOff + sampleId) }
    _state.update { it.copy(video = null, previewMs = 0L) }
    refreshPreview()
}

/** Moves a drawing's clip one place earlier ([delta] -1) or later (1) in the joined video. */
fun StudioViewModel.moveMultiVideo(sampleId: String, delta: Int) {
    _state.update { it.copy(previewMs = 0L) }
    updateProject { p ->
        val order = p.shown.map { it.sampleId }
        val i = order.indexOf(sampleId)
        val j = i + delta
        if (i < 0 || j !in order.indices) return@updateProject p
        val a = p.reveals.indexOfFirst { it.sampleId == order[i] }
        val b = p.reveals.indexOfFirst { it.sampleId == order[j] }
        val list = p.reveals.toMutableList()
        list[a] = p.reveals[b]
        list[b] = p.reveals[a]
        p.copy(reveals = list)
    }
}

/** Moves or resizes one of the "Tom Curtis" groups; the preview follows at once and the choice is kept on this phone. */
fun StudioViewModel.setCurtisLayout(layout: CurtisLayout) {
    val c = layout.clamped()
    updateReal { it.copy(curtis = c) }
    _state.update { it.copy(video = null) }
    prefs().edit().putString(CURTIS_LAYOUT, json.encodeToString(CurtisLayout.serializer(), c)).apply()
    refreshPreview()
}

fun StudioViewModel.resetCurtisLayout() = setCurtisLayout(CurtisLayout())

/** The card and the message swap sides, for a real thing that stands on the other side of the picture. */
fun StudioViewModel.mirrorCurtisLayout() = setCurtisLayout(_state.value.real.curtis.mirrored())

/** Which challenge the message ends on ([CurtisCopy.ASKS]). Kept on this phone. */
fun StudioViewModel.setCurtisAsk(index: Int) {
    val n = index.mod(CurtisCopy.ASKS.size)
    prefs().edit().putInt(CURTIS_ASK, n).apply()
    updateReal { it.copy(curtisAsk = n) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** Goes to one of the five voice steps (hook, narrator, closing, music, the line over the end card). */
fun StudioViewModel.setVoiceStep(step: Int) {
    val n = step.coerceIn(1, 5)
    prefs().edit().putInt(VOICE_STEP, n).apply()
    updateReal { it.copy(voiceStep = n) }
    previewVoiceStep(n)
}

/** Whether the video of how the game is played comes before the end card. Kept on this phone. */
fun StudioViewModel.setHowtoOn(on: Boolean) {
    prefs().edit().putBoolean(HOWTO_ON, on).apply()
    updateReal { it.copy(howtoOn = on) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** The promo video kept on this phone, if any: its length, and opened for the preview. */
internal suspend fun StudioViewModel.loadPromo() {
    val (file, ms, frames) = withContext(Dispatchers.IO) {
        val f = realStore.promo()
        val ms = f?.let { RealImages.clipMs(it) } ?: 0L
        Triple(f?.takeIf { ms > 0 }, ms, f?.takeIf { ms > 0 }?.let { runCatching { ClipFrames(it, exact = false) }.getOrNull() })
    }
    previewPromo?.close()
    previewPromo = frames
    updateReal { it.copy(promo = file, promoMs = if (file != null) ms.coerceAtMost(RealTimeline.PROMO_MAX) else 0L, promoBusy = false) }
    refreshPreview()
}

/** Makes the picked video the promo that closes every video, in place of any earlier one. */
fun StudioViewModel.importPromo(uri: Uri) {
    if (_state.value.real.promoBusy) return
    updateReal { it.copy(promoBusy = true) }
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                previewPromo?.close()
                previewPromo = null
                val f = realStore.setPromo(uri)
                if (RealImages.clipMs(f) <= 0L) { realStore.clearPromo(); error("Video okunamadı") }
            }
        }
        ok.onFailure { e -> _state.update { it.copy(message = "Tanıtım videosu eklenemedi: ${e.message}") } }
        // a promo that was just picked is meant to be used
        if (ok.isSuccess) setEnding(RealEnding.Promo)
        // a finished video made with the earlier promo is out of date
        _state.update { it.copy(video = null) }
        loadPromo()
    }
}

fun StudioViewModel.removePromo() {
    viewModelScope.launch {
        previewPromo?.close()
        previewPromo = null
        withContext(Dispatchers.IO) { runCatching { realStore.clearPromo() } }
        _state.update { it.copy(video = null) }
        loadPromo()
    }
}

/** What closes the video; kept on this phone. The promo is only used while there is one. */
fun StudioViewModel.setEnding(ending: RealEnding) {
    prefs().edit().putString(ENDING, ending.name).apply()
    updateReal { it.copy(ending = ending) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** The organic cut's corner "Karalak" and its looping end. Kept on this phone. */
fun StudioViewModel.setWatermark(on: Boolean) {
    prefs().edit().putBoolean(WATERMARK_ON, on).apply()
    updateReal { it.copy(watermark = on) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

fun StudioViewModel.setLoop(on: Boolean) {
    prefs().edit().putBoolean(LOOP_ON, on).apply()
    updateReal { it.copy(loop = on) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** Whether the app's music is mixed into the video; off, the video comes out without it. Kept on this phone. */
fun StudioViewModel.setMusicOn(on: Boolean) {
    prefs().edit().putBoolean(MUSIC_ON, on).apply()
    updateReal { it.copy(musicOn = on) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** Where the video will be posted; its post text follows. Kept on this phone. */
fun StudioViewModel.setPlatform(platform: SocialPlatform) {
    prefs().edit().putString(PLATFORM, platform.name).apply()
    updateReal { it.copy(platform = platform) }
}

/** How the video opens (see [RealOpening]); the preview goes back to the very start to show it. */
fun StudioViewModel.setOpening(sampleId: String, opening: RealOpening) {
    updateReveal(sampleId, saveNow = true) { it.copy(opening = opening) }
    setPreviewTime(0L)
}

/**
 * Reads the newest drawings of the whole reviewed pool (switched on or not) again: the latest [RECENT_MAX], newest round first and each
 * round in play order, every one with its word, the seconds that word gives, and its player's level and
 * frame. The name comes only for players who allowed to be featured; the others stay anonymous. What was
 * read last stays when reading fails.
 */
fun StudioViewModel.refreshRecent() {
    if (_state.value.real.loadingRecent) return
    updateReal { it.copy(loadingRecent = true, recentError = null) }
    viewModelScope.launch {
        val read = runCatching {
            // who allowed their name; failing to find out leaves everyone anonymous rather than naming anyone
            val players = moderation.featuredPlayers().getOrDefault(emptyList()).associateBy { it.uid }
            val out = mutableListOf<RecentDrawing>()
            var cursor: Long? = null
            for (page in 0 until RECENT_PAGES) {
                val p = moderation.allPoolRuns(RECENT_PAGE, cursor).getOrThrow()
                for (run in p.runs) {
                    val player = players[run.uid]
                    run.items.forEachIndexed { i, item ->
                        if (out.size < RECENT_MAX && item.strokes.isNotEmpty() && item.word.isNotBlank()) {
                            val word = item.word.trim()
                            val seconds = runCatching { wordDao.findByText(word) }.getOrNull()?.let { GameConstants.drawingDurationSeconds(it.difficulty) } ?: 0
                            out += RecentDrawing("${run.id}#$i", word, seconds, player?.nickname.orEmpty(), player?.level ?: run.level, player?.frameId.orEmpty(), item.strokes, correct = item.isCorrect)
                        }
                    }
                }
                if (out.size >= RECENT_MAX || p.endReached || p.nextCursor == null) break
                cursor = p.nextCursor
            }
            out.toList()
        }
        read.onSuccess { list ->
            withContext(Dispatchers.IO) { runCatching { realStore.saveRecent(list) } }
            updateReal { it.copy(recent = list, loadingRecent = false, recentSynced = true, recentError = if (list.isEmpty()) "Havuzda çizim bulunamadı." else null) }
            ensureMemoryDeal()
            // the players' recall rate is quoted only from a list read in this session
            if (_state.value.format == StudioFormat.Memory) refreshPreview()
        }.onFailure { e ->
            updateReal { it.copy(loadingRecent = false, recentError = "Okunamadı: ${e.message}") }
            ensureMemoryDeal()
        }
    }
}

/** Moves or resizes the Karalak card on the video; the preview follows at once and the choice is kept on this phone. */
fun StudioViewModel.setCard(layout: CardLayout) {
    val c = layout.clamped()
    updateReal { it.copy(card = c) }
    _state.update { it.copy(video = null) }
    prefs().edit().putFloat(CARD_SCALE, c.scale).putFloat(CARD_X, c.x).putFloat(CARD_Y, c.y).apply()
    refreshPreview()
}

fun StudioViewModel.resetCard() = setCard(CardLayout())

/** Moves the subtitles up or down on the video; the preview follows at once and the choice is kept on this phone. */
fun StudioViewModel.setCaptionY(y: Float) {
    val v = CaptionPlace.clamp(y)
    updateReal { it.copy(captionY = v) }
    _state.update { it.copy(video = null) }
    prefs().edit().putFloat(CAPTION_Y, v).apply()
    refreshPreview()
}

fun StudioViewModel.resetCaptionY() = setCaptionY(CaptionPlace.DEFAULT)

/** Clears the choice and every picture and clip, after asking when there are any. */
fun StudioViewModel.resetReal(confirmed: Boolean = false) {
    val current = _state.value.real.project ?: return
    if (!confirmed && current.media.isNotEmpty()) { updateReal { it.copy(confirmReset = true) }; return }
    updateReal { it.copy(project = null, confirmReset = false, writeError = null, step = 1, voiceStep = 1, curtisStep = 1, multiStep = 1, multiOff = emptySet(), multiLayouts = emptyMap(), multiPick = null) }
    prefs().edit().putInt(STEP, 1).putInt(FLOW_STEP, 1).putInt(VOICE_STEP, 1).putInt(CURTIS_STEP, 1).apply()
    _state.update { it.copy(video = null, previewMs = 0L) }
    val kept = _state.value.real.library.flatMap { it.media }.toSet()
    viewModelScope.launch {
        withContext(Dispatchers.IO) { runCatching { realStore.save(null); realStore.prune(kept) } }
        refreshPreview()
    }
}

fun StudioViewModel.cancelResetReal() = updateReal { it.copy(confirmReset = false) }

/** Switches step 1 between the pool and \"Çizimlerim\" (Sude's drawings, read the first time they are asked for). */
fun StudioViewModel.setRealOwnTab(own: Boolean) {
    updateReal { it.copy(ownTab = own, drawTab = false, friendTab = false, doodleTab = false) }
    if (own && _state.value.drawings.isEmpty() && !_state.value.loading) loadDrawings()
}

fun StudioViewModel.setOwnQuery(query: String) = updateReal { it.copy(ownQuery = query.take(40)) }

/** Picks the category "Çizimlerim" is filtered to; the one already picked is dropped again. */
fun StudioViewModel.setOwnCategory(category: String?) = updateReal { it.copy(ownCategory = if (it.ownCategory == category) null else category) }

/** Shows the "Yeni çizim" tab of step 1 (a drawing made on the spot) instead of the pool or "Çizimlerim". */
fun StudioViewModel.setRealDrawTab() = updateReal { it.copy(drawTab = true, ownTab = false, friendTab = false, doodleTab = false) }

/**
 * Adds a drawing made by hand in the panel, of any [word], as one of the video's drawings: from here on it is like a pool
 * one (the assistant reads it, a picture and a clip are made for it). [seconds] is the time the drawing took.
 */
fun StudioViewModel.addNewDrawing(word: String, strokes: List<List<com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint>>, seconds: Int, salt: Int = 0) {
    val w = word.trim().take(40)
    if (w.isEmpty() || strokes.isEmpty()) return
    val before = _state.value.real.project?.reveals?.size ?: 0
    if (before >= MAX_REVEALS) { _state.update { it.copy(message = "En fazla $MAX_REVEALS çizim") }; return }
    toggleReveal(RecentDrawing(NEW_DRAWING_PREFIX + (System.currentTimeMillis() + salt), w, seconds.coerceIn(1, 99), "Sude", 0, "", strokes))
    _state.update { it.copy(message = "“$w” videoya eklendi") }
}

/** Puts a drawing in the video, or takes it out (with its picture and clip); at most [MAX_REVEALS]. */
fun StudioViewModel.toggleReveal(drawing: RecentDrawing) {
    if (_state.value.real.project == null) updateReal { it.copy(project = RealProject()) }
    val p = _state.value.real.project ?: return
    val has = p.reveals.any { it.sampleId == drawing.id }
    if (!has && p.reveals.size >= MAX_REVEALS) { _state.update { it.copy(message = "En fazla $MAX_REVEALS çizim") }; return }
    updateProject { proj ->
        if (has) proj.copy(reveals = proj.reveals.filterNot { it.sampleId == drawing.id }, drawings = proj.drawings.filterNot { it.id == drawing.id })
        else proj.copy(
            reveals = proj.reveals + RealReveal(drawing.id),
            drawings = proj.drawings + RealDrawing(drawing.id, drawing.strokes, drawing.word, drawing.seconds, drawing.nickname, drawing.level, drawing.frameId)
        )
    }
    pruneRealMedia()
    if (!has) autoPlayerProfile(drawing.id)
}

internal fun StudioViewModel.updateDrawing(id: String, change: (RealDrawing) -> RealDrawing) =
    updateProject { p -> p.copy(drawings = p.drawings.map { if (it.id == id) change(it) else it }) }

/** The drawing's strokes after a hand edit (a missing part drawn in, a wrong one erased); the first edit keeps the original for [restoreDrawing]. */
fun StudioViewModel.editDrawingStrokes(id: String, strokes: List<List<com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint>>) {
    if (strokes.isEmpty()) return
    updateDrawing(id) { d -> if (strokes == d.strokes) d else d.copy(strokes = strokes, originalStrokes = d.originalStrokes ?: d.strokes) }
}

/** Back to the drawing as the player made it. */
fun StudioViewModel.restoreDrawing(id: String) = updateDrawing(id) { d -> d.originalStrokes?.let { d.copy(strokes = it, originalStrokes = null) } ?: d }

/** The name on the card; empty makes the player anonymous. A leading @ is dropped (the card adds its own). */
fun StudioViewModel.setPlayerName(id: String, text: String) = updateDrawing(id) { it.copy(nickname = text.trimStart('@', ' ').take(30)) }

/**
 * How many seconds the drawing is said to have taken, by hand: the game's own figure is often longer than a quick
 * drawing really takes, and a shorter time makes the video more exciting. The countdown, the lines the assistant
 * writes, their voices and the picture prompt all read it from the drawing, so this is the one place it is set.
 */
fun StudioViewModel.setDrawingSeconds(id: String, seconds: Int) {
    val secs = seconds.coerceIn(1, 99)
    val p = _state.value.real.project ?: return
    if (p.drawing(id)?.seconds == secs) return
    updateDrawing(id) { it.copy(seconds = secs) }
    val written = p.reveals.firstOrNull { it.sampleId == id }?.let { it.hook.text.isNotBlank() || it.narration.text.isNotBlank() || it.outro.text.isNotBlank() } == true
    // "Tom Curtis" has no spoken lines: its time is only written on the video, which follows at once
    if (written && !_state.value.format.isCurtis) _state.update { it.copy(message = "Süre $secs sn oldu: kanca ve kapanışı yeniden yazdırıp seslendir.") }
    if (_state.value.format.isCurtis) { _state.update { it.copy(video = null) }; refreshPreview() }
}

fun StudioViewModel.setPlayerFrame(id: String, frameName: String?) = updateDrawing(id) { it.copy(frameId = frameName.orEmpty()) }

/** Picks one of the game's own profile pictures for the card's round slot ([avatarId] null or blank: the mascot). */
fun StudioViewModel.setPlayerAvatar(id: String, avatarId: String?) {
    updateDrawing(id) { it.copy(avatar = avatarId.orEmpty(), photo = null) }
    pruneRealMedia()
}

/** Brings a picture from the gallery for the card's round slot. */
fun StudioViewModel.importPlayerPhoto(id: String, uri: Uri) {
    if (_state.value.real.busy != null) return
    updateReal { it.copy(busy = id) }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val name = realStore.import(uri, id + "_pfp", realStore.extensionOf(uri, video = false))
                RealImages.load(realStore.file(name), maxSide = 512) ?: run { realStore.file(name).delete(); error("Görsel açılamadı") }
                name
            }
        }
        updateReal { it.copy(busy = null) }
        result.onSuccess { name ->
            updateDrawing(id) { it.copy(photo = name) }
            pruneRealMedia()
        }.onFailure { e -> _state.update { it.copy(message = "Fotoğraf eklenemedi: ${e.message}") } }
    }
}

fun StudioViewModel.clearPlayerPhoto(id: String) {
    updateDrawing(id) { it.copy(photo = null) }
    pruneRealMedia()
}

fun StudioViewModel.setRevealDescribe(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(describe = text.take(800)) }
fun StudioViewModel.setRevealKind(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(kind = text.take(40)) }
fun StudioViewModel.setRevealParts(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(parts = text.take(1000)) }
fun StudioViewModel.setRevealMaterial(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(material = text.take(400)) }
fun StudioViewModel.setRevealScene(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(scene = text.take(400)) }
fun StudioViewModel.setRevealSize(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(size = text.take(200)) }
fun StudioViewModel.setRevealScaleHint(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(scaleHint = text.take(200)) }
fun StudioViewModel.setRevealFixed(sampleId: String, text: String) = updateReveal(sampleId) { it.copy(fixed = text.take(400)) }

/** The scene ideas are being written for this drawing (null: none). */
/** The most hook lines kept to pick from. */
internal const val TOP_OPTIONS_MAX = 30

fun StudioViewModel.setTopIdea(text: String) = updateReal { it.copy(topIdea = text.take(500)) }

/**
 * "Tom Curtis": the assistant writes the line over the top of the video (see [RealDirector.topLines]) and it goes in the
 * field at once; pressed again, another. With the developer's own text in [RealUi.topIdea] the line is made from it.
 */
fun StudioViewModel.writeTopLine() {
    val s = _state.value
    val p = s.real.project ?: return
    val rv = p.opening ?: return
    val d = p.drawing(rv.sampleId) ?: return
    if (s.real.topBusy) return
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { _state.update { it.copy(message = "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir.") }; return }
    val avoid = (listOf(rv.topLine.trim()) + s.real.topTried).filter { it.isNotEmpty() }.distinct().take(8)
    updateReal { it.copy(topBusy = true) }
    viewModelScope.launch {
        RealDirector(OpenRouterClient(key), analysisModel(), s.lang).topLines(d, rv, s.real.topIdea, avoid, customPromptSystem(PromptKind.Hook), customPromptBody(PromptKind.Hook)).onSuccess { w ->
            val line = w.lines.first()
            // the first one goes in; the rest are kept as the "tried" so the next press does not give them back
            updateReal { it.copy(topBusy = false, topTried = (w.lines + it.topTried).distinct().take(8)) }
            if (_state.value.real.project?.opening?.sampleId == rv.sampleId) {
                setCurtisTopLine(line)
                // every line the one call wrote is kept for the list to pick from (not only the first)
                updateReveal(rv.sampleId) { r -> r.copy(topOptions = (w.lines + r.topOptions).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(TOP_OPTIONS_MAX)) }
            }
            _state.update { it.copy(aiCost = w.costUsd) }
        }.onFailure { e -> updateReal { it.copy(topBusy = false) }; _state.update { it.copy(message = e.message ?: "Yazılamadı") } }
    }
}

fun StudioViewModel.setSceneIdea(text: String) = updateReal { it.copy(sceneIdea = text.take(500)) }

internal fun StudioViewModel.setPitching(sampleId: String?, error: String? = null) = updateReal { it.copy(pitching = sampleId, pitchError = error) }

/**
 * With the real picture in front of it, the assistant thinks up the video scene: three ideas with a joke each, all in one
 * shot and one place, the thing never changing. The picture is needed (it is what the scene is written for).
 */
fun StudioViewModel.writePitches(sampleId: String) {
    val s = _state.value
    val p = s.real.project ?: return
    if (s.real.pitching != null || s.real.writing) return
    val reveal = p.reveals.find { it.sampleId == sampleId } ?: return
    val image = reveal.image
    if (image == null) { setPitching(null, "Önce görseli ekle: sahne, fotoğrafa bakılarak yazılır."); return }
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { setPitching(null, "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir."); return }
    val word = p.drawing(sampleId)?.word.orEmpty()
    setPitching(sampleId)
    viewModelScope.launch {
        val png = withContext(Dispatchers.IO) {
            RealImages.load(realStore.file(image), maxSide = 1024)?.let { bmp ->
                java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            }
        }
        if (png == null) { setPitching(null, "Görsel açılamadı"); return@launch }
        RealDirector(OpenRouterClient(key), analysisModel(), _state.value.lang).pitches(word, reveal, png, curtis = s.format.isCurtis, idea = s.real.sceneIdea).onSuccess { w ->
            updateReveal(sampleId) { it.copy(pitches = w.pitches) }
            updateReal { it.copy(pitching = null, pitchError = null) }
            _state.update { it.copy(aiCost = w.costUsd, aiModel = w.model) }
        }.onFailure { e -> setPitching(null, e.message ?: "Yazılamadı") }
    }
}

/** Takes one of the written ideas as the video's scene (it can still be edited by hand). */
fun StudioViewModel.choosePitch(sampleId: String, index: Int) = updateReveal(sampleId) { r ->
    r.pitches.getOrNull(index)?.let { r.copy(motion = it.scene.take(1800)) } ?: r
}

/**
 * Lets the assistant describe the chosen drawings (their shapes, a detailed scene for each video)
 * and write the post text. Optional: the same fields can be filled in by hand.
 */
fun StudioViewModel.describeReal() {
    val s = _state.value
    val p = s.real.project ?: return
    if (s.real.writing) return
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { updateReal { it.copy(writeError = "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir.") }; return }
    val model = analysisModel()
    val candidates = p.reveals.mapNotNull { r -> p.drawing(r.sampleId) }
    if (candidates.isEmpty()) { updateReal { it.copy(writeError = "Önce en az bir çizim seç") }; return }
    updateReal { it.copy(writing = true, writeError = null) }
    viewModelScope.launch {
        RealDirector(OpenRouterClient(key), model, _state.value.lang).describe(candidates, curtis = s.format.isCurtis).onSuccess { w ->
            updateReal { it.copy(writing = false) }
            val byId = w.reveals.associateBy { it.sampleId }
            updateProject { proj ->
                proj.copy(reveals = proj.reveals.map { r -> byId[r.sampleId]?.let { d -> r.copy(describe = d.describe, kind = d.kind, parts = d.parts, material = d.material, scene = d.scene, size = d.size, scaleHint = d.scaleHint, fixed = d.fixed) } ?: r })
            }
            _state.update { it.copy(caption = w.caption.ifBlank { it.caption }, hashtags = w.hashtags.ifBlank { it.hashtags }, aiCost = w.costUsd, aiModel = w.model) }
        }.onFailure { e -> updateReal { it.copy(writing = false, writeError = e.message ?: "Yazılamadı") } }
    }
}

internal fun StudioViewModel.updateLine(sampleId: String, kind: RealLine, saveNow: Boolean = false, change: (VoicedLine) -> VoicedLine) =
    updateReveal(sampleId, saveNow) { r -> r.withLine(kind, change(r.line(kind))) }

internal fun StudioViewModel.lineError(kind: RealLine, message: String) = updateReal { it.copy(lineErrors = it.lineErrors + (kind to message)) }

/** Moves the preview to where [kind] shows: the very start for the hook, the closing for the closing. */
/** Moves the preview to where the voice step being set shows. */
internal fun StudioViewModel.previewVoiceStep(n: Int) = when (n) {
    1 -> previewLine(RealLine.Hook)
    2 -> previewLine(RealLine.Narration)
    3 -> previewLine(RealLine.Outro)
    5 -> previewLine(RealLine.End)
    else -> setPreviewTime(0L)
}

/** Moves the preview to a moment where the subtitle of [kind] is up and mostly read in, to judge where it sits. */
internal fun StudioViewModel.previewCaption(kind: RealLine) {
    val featured = _state.value.real.project?.featured ?: return
    val events = RealTimeline.build(featured, 0L, featured.endCardMs)
    val at = when (kind) {
        RealLine.Hook -> events.firstOrNull { it.phase == RealPhase.Hook }?.let { minOf(it.startMs + RealTimeline.VOICE_AT + 3000L, it.endMs - 100L) }
        RealLine.Narration -> events.firstOrNull { it.phase == RealPhase.Clip }?.let { minOf(it.clipAtMs + RealTimeline.NARRATION_AT + 3000L, it.endMs - 100L) }
        RealLine.Outro -> events.firstOrNull { it.phase == RealPhase.Outro }?.let { minOf(it.startMs + RealTimeline.VOICE_AT + 3000L, it.endMs - 100L) }
        RealLine.End -> null
    }
    setPreviewTime(at ?: 0L)
}

internal fun StudioViewModel.previewLine(kind: RealLine) {
    val events = _state.value.real.project?.featured?.let { RealTimeline.build(it, 0L, it.endCardMs) }.orEmpty()
    val outro = events.lastOrNull { it.phase == RealPhase.Outro }
    val clip = events.firstOrNull { it.phase == RealPhase.Clip }
    val card = events.lastOrNull { it.phase == RealPhase.EndCard }
    setPreviewTime(
        when {
            kind == RealLine.Narration && clip != null -> clip.startMs + RealTimeline.NARRATION_AT + 900L
            kind == RealLine.Outro && outro != null -> outro.startMs + 400L
            kind == RealLine.End && card != null -> card.startMs + 600L
            else -> 0L
        }
    )
}

/**
 * Has the assistant write ideas for one of Karalak's lines in the video's drawing: [RealCopy.HOOK_COUNT] hooks, or
 * [RealCopy.OUTRO_COUNT] closings. The first is taken while no line is set, so the preview shows it at once; the
 * line already in the video stays on the list, with its voice.
 */
fun StudioViewModel.writeLines(kind: RealLine) {
    val s = _state.value
    val p = s.real.project ?: return
    if (s.real.lineWriting != null) return
    val key = com.sualtikasifi.cizimhafiza.util.SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { lineError(kind, "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir."); return }
    // the lines are the video's copy: written by the strong model that also reads the drawings, not the cheap default
    val model = analysisModel()
    val reveal = p.opening ?: run { lineError(kind, "Önce en az bir çizim seç"); return }
    val drawing = p.drawing(reveal.sampleId) ?: return
    updateReal { it.copy(lineWriting = kind, lineErrors = it.lineErrors - kind) }
    viewModelScope.launch {
        RealDirector(OpenRouterClient(key), model, _state.value.lang).lines(kind, drawing, reveal, invite = s.format == StudioFormat.RealLife, curtis = s.format.isCurtis).onSuccess { w ->
            updateReal { it.copy(lineWriting = null) }
            _state.update { it.copy(aiCost = w.costUsd) }
            updateLine(reveal.sampleId, kind) { l ->
                val kept = listOfNotNull(l.text.takeIf { it.isNotBlank() && it !in w.lines })
                l.copy(options = kept + w.lines).let { if (it.text.isBlank()) it.withText(w.lines.first()) else it }
            }
            previewLine(kind)
        }.onFailure { e -> updateReal { it.copy(lineWriting = null, lineErrors = it.lineErrors + (kind to (e.message ?: "Yazılamadı"))) } }
    }
}

/**
 * Puts [READY_PICKS] of the hand-written closings (see [RealCopy.OUTRO_READY_AD]; the organic cut's are the ones that name no app)
 * on the list to edit, voice and add like the assistant's. The ones shown last time are left out until the list has run through,
 * so the same lines do not keep coming back.
 */
fun StudioViewModel.addReadyLines(kind: RealLine) {
    if (kind != RealLine.Outro) return
    val s = _state.value
    val id = s.real.project?.opening?.sampleId ?: return
    val ad = s.format == StudioFormat.RealLife
    val pool = if (ad) RealCopy.OUTRO_READY_AD else RealCopy.OUTRO_READY_SOFT
    val key = if (ad) "studio_real_ready_seen_ad" else "studio_real_ready_seen_soft"
    val seen = prefs().getStringSet(key, emptySet()).orEmpty().toSet()
    val picks = RealCopy.pickReady(pool, seen, READY_PICKS)
    val run = if (pool.count { it !in seen } >= READY_PICKS) seen + picks else picks.toSet()
    prefs().edit().putStringSet(key, run).apply()
    updateLine(id, kind) { l ->
        val fresh = picks.filter { it !in l.options && it != l.text }
        if (fresh.isEmpty()) l else l.copy(options = fresh + l.options).let { if (it.text.isBlank()) it.withText(fresh.first()) else it }
    }
    previewLine(kind)
}

private const val READY_PICKS = 5

/** Takes one of the ideas as the line in the video, silent until its voice is added, and shows it in the preview. */
fun StudioViewModel.chooseLine(kind: RealLine, text: String) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateLine(id, kind) { it.withText(text) }
    previewLine(kind)
}

/** No hook (the video starts on the clip) or no closing (it ends with the clip). */
fun StudioViewModel.clearLine(kind: RealLine) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateLine(id, kind) { it.withText("") }
}

/**
 * Rewrites one idea by hand; emptied, it leaves the list. When it is the line in the video, the video takes the new
 * words, and its voice goes with the old ones.
 */
fun StudioViewModel.editLineOption(kind: RealLine, old: String, text: String) {
    val new = text.trim().take(RealCopy.maxChars(kind))
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateLine(id, kind) { l ->
        if (old !in l.options || new == old) return@updateLine l
        if (new.isNotEmpty() && new in l.options) return@updateLine l
        val options = if (new.isEmpty()) l.options - old else l.options.map { if (it == old) new else it }
        val next = l.copy(options = options)
        if (l.text == old) next.withText(new) else next
    }
}

/** A line of one's own, put at the top of the list to edit, voice and add like the assistant's. */
fun StudioViewModel.addLineOption(kind: RealLine, text: String) {
    val line = text.trim().take(RealCopy.maxChars(kind))
    val id = _state.value.real.project?.opening?.sampleId ?: return
    if (line.isEmpty()) return
    updateLine(id, kind) { l -> if (line in l.options) l else l.copy(options = listOf(line) + l.options) }
}

/**
 * Voices one line in ElevenLabs with the current voice settings and plays it. Credits are spent only here, on the
 * person's tap, and once per line and settings: the voice is kept on this phone.
 */
fun StudioViewModel.voiceLine(kind: RealLine, text: String) {
    if (_state.value.real.lineVoicing != null || text.isBlank()) return
    val client = elevenClient() ?: run { lineError(kind, "Önce Araçlar › API anahtarları sayfasında ElevenLabs anahtarını gir."); return }
    val spec = _state.value.eleven.spec
    updateReal { it.copy(lineVoicing = kind to text, lineErrors = it.lineErrors - kind) }
    viewModelScope.launch {
        voiceBank.file(client, RealCopy.spoken(kind, text), spec)
            .onSuccess { f ->
                // a closing line is paid for once and kept for good (see VoiceBank.keep)
                if (kind == RealLine.End) withContext(Dispatchers.IO) { voiceBank.keep(RealCopy.spoken(kind, text), spec) }
                play(f)
            }
            .onFailure { e -> lineError(kind, e.message ?: "Seslendirilemedi") }
        updateReal { it.copy(lineVoicing = null) }
        refreshVoicePlan()
        refreshEleven()
    }
}

/** Plays a line's voice: the one in the video for the line in the video, otherwise the one just made. */
fun StudioViewModel.listenLine(kind: RealLine, text: String) {
    val l = _state.value.real.project?.opening?.line(kind)
    val inVideo = l?.takeIf { it.text == text }?.voice?.let { realStore.file(it) }?.takeIf { it.exists() }
    (inVideo ?: voiceBank.cached(RealCopy.spoken(kind, text), _state.value.eleven.spec))?.let { play(it) }
}

/**
 * Puts a line into the video with its voice: the voice is copied into the project (so changing the voice settings
 * later does not take it away), and the opening or the closing lasts until it has been said.
 */
fun StudioViewModel.addLineToVideo(kind: RealLine, text: String) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    val spec = _state.value.eleven.spec
    val voice = voiceBank.cached(RealCopy.spoken(kind, text), spec) ?: run {
        _state.update { it.copy(message = "Önce seslendir") }
        return
    }
    // when each word is said, when ElevenLabs told: the subtitle comes in with the voice (kept with the line, like its voice)
    val words = voiceBank.timing(RealCopy.spoken(kind, text), spec)?.words.orEmpty().map { TimedWord(it.text, it.startMs, it.endMs) }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val ms = ClipAudio.decode(voice, VOICE_MAX_MS)?.durationMs ?: error("Ses çözülemedi")
                if (ms <= 0L) error("Ses boş")
                realStore.copyIn(voice, when (kind) { RealLine.Hook -> "hook_voice"; RealLine.Narration -> "narration_voice"; RealLine.Outro -> "outro_voice"; RealLine.End -> "end_voice" }, "mp3") to ms
            }
        }
        result.onSuccess { (name, ms) ->
            _state.update { it.copy(message = when (kind) { RealLine.Hook -> "Kanca sesi videoya eklendi"; RealLine.Narration -> "Anlatıcı sesi videoya eklendi"; RealLine.Outro -> "Kapanış sesi videoya eklendi"; RealLine.End -> "Kapanış görseli sesi videoya eklendi" }) }
            updateLine(id, kind, saveNow = true) { it.withText(text).copy(voice = name, voiceMs = ms, words = words) }
            pruneRealMedia()
            previewLine(kind)
        }.onFailure { e -> _state.update { it.copy(message = "Ses eklenemedi: ${e.message}") } }
    }
}

/** The app's music under the video of the drawing it is made of; null: none. */
fun StudioViewModel.setMusic(name: String?) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(music = name) }
}

fun StudioViewModel.setMusicVolume(volume: Float) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(musicVolume = volume.coerceIn(0f, RealMix.MAX_VOLUME)) }
}

/** Plays a track on the speaker to choose by; the same one again stops it. */
fun StudioViewModel.listenMusic(name: String) {
    if (_state.value.real.musicPlaying == name) { stopPlaying(); return }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) { runCatching { RealMusic.ensure(context, name) }.getOrNull() }
            ?: run { _state.update { it.copy(message = "Müzik açılamadı") }; return@launch }
        play(file) { updateReal { it.copy(musicPlaying = null) } }
        updateReal { it.copy(musicPlaying = name) }
    }
}

fun StudioViewModel.stopPlaying() {
    player?.release()
    player = null
    updateReal { it.copy(musicPlaying = null) }
}

/** Makes a drawing the one the video is made of (the first with a clip); its own hook and closing come with it. */
fun StudioViewModel.moveRevealFirst(sampleId: String) {
    _state.update { it.copy(previewMs = 0L) }
    updateProject { p ->
        val r = p.reveals.find { it.sampleId == sampleId } ?: return@updateProject p
        p.copy(reveals = listOf(r) + p.reveals.filterNot { it.sampleId == sampleId })
    }
}

/** Draws a chosen drawing large on white for ChatGPT, with the prompt that keeps its oddities. */
fun StudioViewModel.shareDoodle(sampleId: String) {
    val p = _state.value.real.project ?: return
    val d = p.drawing(sampleId) ?: return
    val reveal = p.reveals.find { it.sampleId == sampleId }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "studio_share").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, "karalak_cizim_${System.currentTimeMillis()}.png").apply { writeBytes(StrokeReplay.png(d.strokes, 1f, 1024)) }
            }.getOrNull()
        } ?: run { _state.update { it.copy(message = "Çizim hazırlanamadı") }; return@launch }
        val prompt = RealCopy.imagePrompt(d.word, reveal, curtis = _state.value.format.isCurtis)
        updateReal { it.copy(share = RealShare(file, prompt)) }
    }
}

fun StudioViewModel.clearShare() = updateReal { it.copy(share = null) }

/**
 * Hands the realistic picture to Gemini with the video prompt. The picture has to travel with the
 * prompt: asked in words alone Gemini invents its own creature instead of moving this one.
 */
fun StudioViewModel.shareToGemini(sampleId: String) {
    val p = _state.value.real.project ?: return
    val reveal = p.reveals.find { it.sampleId == sampleId } ?: return
    val image = reveal.image ?: run { _state.update { it.copy(message = "Önce ChatGPT görselini ekle") }; return }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching { copyToShare(realStore.file(image), "karalak_gercek_${System.currentTimeMillis()}", clear = true) }.getOrNull()
        } ?: run { _state.update { it.copy(message = "Görsel hazırlanamadı") }; return@launch }
        updateReal { it.copy(share = RealShare(file, RealCopy.videoPrompt(p.drawing(sampleId)?.word.orEmpty(), reveal, curtis = _state.value.format.isCurtis), ShareTarget.Gemini)) }
    }
}

/** Every drawing that has its picture, each followed by that picture, for one swipe-through post. */
fun StudioViewModel.shareCarousel() {
    val p = _state.value.real.project ?: return
    val made = p.reveals.filter { it.image != null && p.drawing(it.sampleId) != null }
    if (made.isEmpty()) { _state.update { it.copy(message = "Önce görselleri ekle") }; return }
    viewModelScope.launch {
        val files = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "studio_share").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                buildList {
                    made.forEachIndexed { i, r ->
                        add(File(dir, "karalak_${i + 1}a_cizim.png").apply { writeBytes(StrokeReplay.png(p.drawing(r.sampleId)!!.strokes, 1f, 1080)) })
                        add(copyToShare(realStore.file(r.image!!), "karalak_${i + 1}b_gercek", clear = false))
                    }
                }
            }.getOrNull()
        } ?: run { _state.update { it.copy(message = "Görseller hazırlanamadı") }; return@launch }
        updateReal { it.copy(carousel = files) }
    }
}

fun StudioViewModel.clearCarousel() = updateReal { it.copy(carousel = null) }

/** A copy of [source] in the folder the share sheet may read from. */
internal fun StudioViewModel.copyToShare(source: File, name: String, clear: Boolean): File {
    val dir = File(context.cacheDir, "studio_share").apply { mkdirs() }
    if (clear) dir.listFiles()?.forEach { it.delete() }
    return File(dir, name + "." + source.extension.ifBlank { "jpg" }).also { source.copyTo(it, overwrite = true) }
}

fun StudioViewModel.imagePrompt(sampleId: String): String? {
    val p = _state.value.real.project ?: return null
    val d = p.drawing(sampleId) ?: return null
    val reveal = p.reveals.find { it.sampleId == sampleId }
    return RealCopy.imagePrompt(d.word, reveal, curtis = _state.value.format.isCurtis)
}

fun StudioViewModel.videoPrompt(sampleId: String): String? {
    val p = _state.value.real.project ?: return null
    val reveal = p.reveals.find { it.sampleId == sampleId } ?: return null
    return RealCopy.videoPrompt(p.drawing(sampleId)?.word.orEmpty(), reveal, curtis = _state.value.format.isCurtis)
}

fun StudioViewModel.mediaFile(name: String): File = realStore.file(name)

/** Brings the realistic picture made in ChatGPT into the project. */
fun StudioViewModel.importImage(sampleId: String, uri: Uri) {
    if (_state.value.real.busy != null) return
    updateReal { it.copy(busy = sampleId) }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val name = realStore.import(uri, sampleId + "_img", realStore.extensionOf(uri, video = false))
                // opened once to be sure it is a picture, then let go
                RealImages.load(realStore.file(name)) ?: run { realStore.file(name).delete(); error("Görsel açılamadı") }
                name
            }
        }
        updateReal { it.copy(busy = null) }
        result.onSuccess { name ->
            updateProject(saveNow = true) { p -> p.copy(reveals = p.reveals.map { if (it.sampleId == sampleId) it.copy(image = name) else it }) }
            pruneRealMedia()
        }.onFailure { e -> _state.update { it.copy(message = "Görsel eklenemedi: ${e.message}") } }
    }
}

/**
 * Which part of the clip is used, by hand: a video model keeps the odd shape for a few seconds and then drifts back to an
 * ordinary one, and sometimes the first moments are wrong too, so the clip can be cut at both ends. [startSec] and
 * [endSec] are seconds into the file; the part between them (at most [RealTimeline.CLIP_MAX], at least
 * [RealTimeline.CLIP_MIN]) is used. The video's end then holds its last frame.
 */
fun StudioViewModel.setClipRange(sampleId: String, startSec: Double, endSec: Double) {
    val r = _state.value.real.project?.reveals?.firstOrNull { it.sampleId == sampleId } ?: return
    val file = r.clip?.let { realStore.file(it) } ?: return
    viewModelScope.launch {
        val full = r.clipFullMs.takeIf { it > 0 } ?: withContext(Dispatchers.IO) { RealImages.clipMs(file) }
        if (full <= 0L) return@launch
        val start = (startSec * 1000).toLong().coerceIn(0L, maxOf(0L, full - RealTimeline.CLIP_MIN))
        val end = (endSec * 1000).toLong().coerceIn(start + RealTimeline.CLIP_MIN, maxOf(start + RealTimeline.CLIP_MIN, full))
        val ms = (end - start).coerceAtMost(RealTimeline.CLIP_MAX)
        updateProject { p -> p.copy(reveals = p.reveals.map { if (it.sampleId == sampleId) it.copy(clipStartMs = start, clipMs = ms, clipFullMs = full) else it }) }
    }
}

/** Brings the clip made in Gemini into the project; only its first [RealTimeline.CLIP_MAX] ms are used. */
fun StudioViewModel.importClip(sampleId: String, uri: Uri) {
    if (_state.value.real.busy != null) return
    updateReal { it.copy(busy = sampleId) }
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val name = realStore.import(uri, sampleId + "_clip", realStore.extensionOf(uri, video = true))
                val ms = RealImages.clipMs(realStore.file(name))
                if (ms <= 0L) { realStore.file(name).delete(); error("Video okunamadı") }
                name to ms
            }
        }
        updateReal { it.copy(busy = null) }
        result.onSuccess { (name, ms) ->
            updateProject(saveNow = true) { p ->
                p.copy(reveals = p.reveals.map {
                    if (it.sampleId == sampleId) it.copy(clip = name, clipStartMs = 0L, clipMs = ms.coerceAtMost(RealTimeline.CLIP_MAX), clipFullMs = ms) else it
                })
            }
            pruneRealMedia()
        }.onFailure { e -> _state.update { it.copy(message = "Video eklenemedi: ${e.message}") } }
    }
}

fun StudioViewModel.removeImage(sampleId: String) {
    updateProject(saveNow = true) { p -> p.copy(reveals = p.reveals.map { if (it.sampleId == sampleId) it.copy(image = null) else it }) }
    pruneRealMedia()
}

fun StudioViewModel.removeClip(sampleId: String) {
    updateProject(saveNow = true) { p -> p.copy(reveals = p.reveals.map { if (it.sampleId == sampleId) it.copy(clip = null, clipMs = 0L, clipStartMs = 0L, clipFullMs = 0L) else it }) }
    pruneRealMedia()
}

/** Opens the project's clips once for the preview; lets go of the ones it no longer uses. */
internal fun StudioViewModel.loadRealMedia(p: RealProject) {
    val wanted = p.media
    previewClips.keys.filter { it !in wanted }.forEach { k -> previewClips.remove(k)?.close() }
    val missing = p.reveals.mapNotNull { r -> r.clip?.takeIf { !previewClips.containsKey(it) } }
    if (missing.isEmpty()) return
    viewModelScope.launch {
        withContext(Dispatchers.IO) {
            missing.forEach { name ->
                runCatching { ClipFrames(realStore.file(name), exact = false) }.getOrNull()?.let { if (previewClips.putIfAbsent(name, it) != null) it.close() }
            }
        }
        refreshPreview()
    }
}

/** Lets go of imported files nothing uses any more: not the project's, and never the library's. */
internal fun StudioViewModel.pruneRealMedia() {
    val r = _state.value.real
    val keep = (r.project?.media ?: emptySet()) + r.library.flatMap { it.media }
    viewModelScope.launch(Dispatchers.IO) { runCatching { realStore.prune(keep) } }
}

// ---- library

fun StudioViewModel.toggleLibrary() = updateReal { it.copy(libraryShown = !it.libraryShown) }

fun StudioViewModel.openLibraryItem(id: String?) = updateReal { it.copy(libraryView = id) }

/** Ticks a piece to be part of the next video, or unticks it; at most [MAX_REVEALS], and only pieces with a clip. */
fun StudioViewModel.toggleLibrarySelect(id: String) {
    val r = _state.value.real
    val item = r.library.find { it.id == id } ?: return
    if (id in r.librarySelected) { updateReal { it.copy(librarySelected = it.librarySelected - id) }; return }
    if (!item.hasClip) { _state.update { it.copy(message = "Bu kaydın videosu yok; yalnızca videolular birleşir") }; return }
    if (r.librarySelected.size >= MAX_REVEALS) { _state.update { it.copy(message = "En fazla $MAX_REVEALS video seçilir") }; return }
    updateReal { it.copy(librarySelected = it.librarySelected + id) }
}

/** Brings the ticked pieces back as the project, in the order they were ticked, each with its card, lines and voices; the video is the first one's. */
fun StudioViewModel.libraryMakeVideo() {
    val r = _state.value.real
    val items = r.librarySelected.mapNotNull { id -> r.library.find { it.id == id } }.filter { it.hasClip }
    if (items.isEmpty()) { _state.update { it.copy(message = "Önce videosu olan kayıtları seç") }; return }
    val project = RealProject(drawings = items.map { it.drawing }, reveals = items.map { it.reveal })
    updateReal { it.copy(project = project, librarySelected = emptyList(), libraryShown = false, tab = RealTab.Prepare, step = REAL_PREVIEW_STEP) }
    prefs().edit().putString(TAB, RealTab.Prepare.name).putInt(FLOW_STEP, REAL_PREVIEW_STEP).apply()
    setPage(StudioPage.Make)
    _state.update { it.copy(video = null, previewMs = 0L, message = if (items.size == 1) "Hazır; önizleyip videoyu oluştur" else "${items.size} kayıt alındı; video en üsttekiyle yapılır (Başa al ile değiştir)") }
    viewModelScope.launch { withContext(Dispatchers.IO) { runCatching { realStore.save(project) } } }
    loadRealMedia(project)
    refreshPreview()
}

/** Changes one kept piece and keeps the library on disk up to date. */
internal fun StudioViewModel.updateLibraryItem(id: String, change: (LibraryItem) -> LibraryItem) {
    val library = _state.value.real.library.map { if (it.id == id) change(it) else it }
    updateReal { it.copy(library = library) }
    viewModelScope.launch(Dispatchers.IO) { runCatching { realStore.saveLibrary(library) } }
}

/**
 * Notes that the video of the featured drawing is being posted on the chosen platform, with the hook it carries and
 * how it opens, so its numbers can be typed in later (see [VideoPost]). A video shared again to the same place within
 * half an hour is the same posting.
 */
fun StudioViewModel.logPost() {
    val r = _state.value.real
    val f = r.project?.featured ?: return
    val item = r.library.find { it.id == f.sampleId } ?: return
    val now = System.currentTimeMillis()
    if (item.posts.any { it.platform == r.platform.name && now - it.postedAt < POST_SAME_MS }) return
    // "Tom Curtis" says no hook: its line over the top is what the viewer reads first, so it stands for the hook
    val post = VideoPost(java.util.UUID.randomUUID().toString(), r.platform.name, now, f.hook.text.trim().ifBlank { f.topLine.trim() }, f.opening.name)
    updateLibraryItem(item.id) { it.copy(posts = listOf(post) + it.posts) }
}

/** Types in (or corrects) a posting's result. */
fun StudioViewModel.updatePost(itemId: String, postId: String, change: (VideoPost) -> VideoPost) =
    updateLibraryItem(itemId) { item -> item.copy(posts = item.posts.map { if (it.id == postId) change(it) else it }) }

fun StudioViewModel.deletePost(itemId: String, postId: String) =
    updateLibraryItem(itemId) { item -> item.copy(posts = item.posts.filterNot { it.id == postId }) }

/** Takes a piece out of the library and deletes its files, unless the current video still uses them. */
fun StudioViewModel.deleteLibraryItem(id: String) {
    val library = _state.value.real.library.filterNot { it.id == id }
    updateReal { it.copy(library = library, librarySelected = it.librarySelected - id, libraryView = null, libraryBytes = realStore.sizeOf(library.flatMap { i -> i.media })) }
    viewModelScope.launch(Dispatchers.IO) { runCatching { realStore.saveLibrary(library) } }
    pruneRealMedia()
}

fun StudioViewModel.libraryFile(name: String): File = realStore.file(name)

/** What one piece's files take on this phone. */
fun StudioViewModel.libraryBytesOf(item: LibraryItem): Long = realStore.sizeOf(item.media)

// ---- "Tom Curtis": comments read out over the video

private fun StudioViewModel.updateComments(saveNow: Boolean = false, change: (List<RealComment>) -> List<RealComment>) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id, saveNow) { it.copy(comments = change(it.comments).take(CommentTimeline.MAX)) }
}

/** Adds a comment at the end of the list; the next one's fields open under it. */
fun StudioViewModel.addComment(user: String, text: String, likes: String, age: String, pause: Boolean, voiceId: String, startMs: Long) {
    if (text.isBlank()) return
    updateComments(saveNow = true) { it + RealComment(user.trim().take(40), text.trim(), likes.trim().take(12), age.trim().take(12), pause = pause, voiceId = voiceId, startMs = startMs) }
    previewComment(_state.value.real.project?.opening?.comments?.lastIndex ?: 0)
}

/** Puts new comments (suggested ones picked by hand) at the end of the list, after the ones already there. */
internal fun StudioViewModel.appendComments(added: List<RealComment>) {
    if (added.isEmpty()) return
    updateComments(saveNow = true) { it + added }
    previewComment(0)
}

/** The comments of earlier videos (the library's, then the project's other drawings), newest first, one list per video. */
fun StudioViewModel.commentLibrary(): List<LibraryComment> {
    val r = _state.value.real
    val current = r.project?.opening
    val videos = r.library.filter { it.id != current?.sampleId }.map { it.reveal.comments } +
        r.project?.reveals.orEmpty().filter { it.sampleId != current?.sampleId && r.library.none { l -> l.id == it.sampleId } }.map { it.comments }
    return CommentLibrary.collect(videos, current?.comments.orEmpty())
}

/** Puts comments of earlier videos into this one, after the ones already there, with their recorded voices. */
fun StudioViewModel.addLibraryComments(picked: List<RealComment>) {
    if (picked.isEmpty()) return
    updateComments(saveNow = true) { cur -> cur + picked.map { CommentLibrary.forVideo(it) { name -> realStore.file(name).exists() } } }
    previewComment(0)
}

/** Changes one comment; new words drop its voice. */
fun StudioViewModel.editComment(index: Int, saveNow: Boolean = false, change: (RealComment) -> RealComment) =
    updateComments(saveNow) { list -> list.mapIndexed { i, c -> if (i == index) change(c) else c } }

fun StudioViewModel.removeComment(index: Int) {
    updateComments(saveNow = true) { list -> list.filterIndexed { i, _ -> i != index } }
    pruneRealMedia()
}

/** Where the comment card sits on the video (its middle, as a share of the height). */
fun StudioViewModel.setCommentY(y: Float) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(commentY = y.coerceIn(COMMENT_Y_MIN, COMMENT_Y_MAX)) }
}

/** How fast the comments are read, unless one has its own pace. */
fun StudioViewModel.setCommentSpeed(speed: Float) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(commentSpeed = speed.coerceIn(CommentTimeline.SPEED_MIN, CommentTimeline.SPEED_MAX)) }
}

/** Moves the preview to a moment where comment [index] is up. */
fun StudioViewModel.previewComment(index: Int) {
    val f = _state.value.real.project?.opening ?: return
    val span = CommentTimeline.spans(f.comments, f.commentSpeed).firstOrNull { it.index == index } ?: return
    setPreviewTime(span.startMs + minOf(600L, span.durationMs / 2))
}

/**
 * Voices one comment in ElevenLabs with the current voice settings, puts the voice into the project (so it stays with
 * the video whatever the settings are later) and plays it. Credits are spent once per words and settings.
 */
fun StudioViewModel.voiceComment(index: Int) {
    if (_state.value.real.commentVoicing != null) return
    val c = _state.value.real.project?.opening?.comments?.getOrNull(index) ?: return
    if (c.text.isBlank()) return
    val client = elevenClient() ?: run { _state.update { it.copy(message = "Önce Araçlar › API anahtarları sayfasında ElevenLabs anahtarını gir.") }; return }
    // the comment's own voice when one is picked, else the one in the voice settings
    val spec = _state.value.eleven.spec.let { s -> if (c.voiceId.isBlank()) s else s.copy(voiceId = c.voiceId) }
    val line = SpokenLine(c.text.trim(), MascotEmotion.Neutral)
    updateReal { it.copy(commentVoicing = index) }
    viewModelScope.launch {
        voiceBank.file(client, line, spec).mapCatching { f ->
            withContext(Dispatchers.IO) {
                val ms = ClipAudio.decode(f, VOICE_MAX_MS)?.durationMs ?: error("Ses çözülemedi")
                if (ms <= 0L) error("Ses boş")
                Triple(f, realStore.copyIn(f, "comment_voice", "mp3"), ms)
            }
        }.onSuccess { (f, name, ms) ->
            // the words may have been changed while it was being voiced: the voice only goes with the words it says
            editComment(index, saveNow = true) { cur -> if (cur.text.trim() == line.text && cur.voiceId == c.voiceId) cur.copy(voice = name, voiceMs = ms) else cur }
            pruneRealMedia()
            previewComment(index)
            listenComment(index)
        }.onFailure { e -> _state.update { it.copy(message = "Seslendirilemedi: ${e.message}") } }
        updateReal { it.copy(commentVoicing = null) }
        refreshEleven()
    }
}

/** Plays a comment's voice as it is in the video. */
fun StudioViewModel.listenComment(index: Int) {
    val f = _state.value.real.project?.opening ?: return
    val c = f.comments.getOrNull(index) ?: return
    val file = c.voice?.let { realStore.file(it) }?.takeIf { it.exists() } ?: return
    val speed = c.speedOf(f.commentSpeed)
    // sped up the very way the video does it (not by the phone's player), so what is heard here is what the video says
    viewModelScope.launch {
        val wav = withContext(Dispatchers.Default) {
            runCatching {
                val raw = ClipAudio.decode(file, VOICE_MAX_MS) ?: error("Ses çözülemedi")
                val pcm = com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.PcmOps.stretch(raw, speed)
                File(context.cacheDir, "studio_comment_listen.wav").apply { writeBytes(com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.WavWriter.bytes(pcm)) }
            }.getOrNull()
        } ?: run { play(file); return@launch }
        play(wav)
    }
}

internal const val COMMENT_Y_MIN = 0.12f
internal const val COMMENT_Y_MAX = 0.88f

/** "Tom Curtis": how long the video opens on the game's screen (0: off); the preview shows the wipe half way up. */
fun StudioViewModel.setCurtisOpening(ms: Long) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    val n = CurtisOpening.clamp(ms)
    updateReveal(id) { it.copy(openMs = n) }
    _state.update { it.copy(video = null) }
    setPreviewTime(if (n > 0L) n - CurtisOpening.wipeMs(n) / 2 else 0L)
}

/** "Tom Curtis": the message or the app's band on or off the video (the card is always there); for one clip of a joined video with [multiTarget]. */
fun StudioViewModel.setCurtisGroupOn(group: CurtisGroup, on: Boolean, multiTarget: String? = null) {
    val r = _state.value.real
    if (multiTarget != null) setMultiLayout(multiTarget, (r.multiLayouts[multiTarget] ?: r.curtis).withOn(group, on))
    else setCurtisLayout(r.curtis.withOn(group, on))
}

/** "Tom Curtis": the hook's one line over the top of the video (the opening clip's). */
fun StudioViewModel.setCurtisTopLine(text: String) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(topLine = text.replace('\n', ' ')) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** "Tom Curtis": this video's episode in the series (0: none); the number is kept on the phone as the last one given. */
fun StudioViewModel.setCurtisEpisode(n: Int) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    val e = n.coerceIn(0, 9999)
    updateReveal(id, saveNow = true) { it.copy(episode = e) }
    if (e > 0) {
        prefs().edit().putInt(CURTIS_LAST_EPISODE, e).apply()
        updateReal { it.copy(curtisLastEpisode = e) }
    }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** "Tom Curtis": the series' name on the tag (blank: no series); kept on this phone. */
fun StudioViewModel.setCurtisSeries(text: String) {
    val v = text.replace('\n', ' ').take(SERIES_CHARS)
    prefs().edit().putString(CURTIS_SERIES, v).apply()
    updateReal { it.copy(curtisSeries = v) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

/** "Tom Curtis": the word under the card as the video says it (empty: the drawing's own). */
fun StudioViewModel.setCurtisWordLabel(text: String) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id) { it.copy(wordLabel = text.replace('\n', ' ').take(WORD_LABEL_CHARS)) }
    _state.update { it.copy(video = null) }
    refreshPreview()
}

const val SERIES_CHARS = 32
const val WORD_LABEL_CHARS = 24

/** "Tom Curtis": whether the video ends with the game's screen coming back down over it, back to its first frame. */
fun StudioViewModel.setCurtisEnding(on: Boolean) {
    val id = _state.value.real.project?.opening?.sampleId ?: return
    updateReveal(id, saveNow = true) { it.copy(endOn = on) }
    _state.update { it.copy(video = null) }
}
