package com.sualtikasifi.cizimhafiza.presentation.reports.studio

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
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.ClipFrames
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.LibraryItem
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDirector
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealEnding
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealOpening
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.SocialPlatform
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.TimedWord
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VideoPost
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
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

/** The studio's video formats. */
enum class StudioFormat(val title: String, val blurb: String) {
    /**
     * "Hafıza Testi": the game played in the feed. Drawings shown with their words, a break, then the same drawings asked
     * in another order with a 3-2-1 clock, each answer revealed, and the score ladder asking how many the viewer got.
     */
    Memory("Hafıza Testi", "Ezberle, mola, hatırla, skor: yorum toplar, başa sarar"),
    Forgot("Ödüllü Karalak Düellosu-Ad", "Reklam için: kupon kodu ve oyunu tanıtan bitiş kartı"),
    /** The same Düello cut for watching, not selling: it ends on the code, with no closing and no end card. */
    ForgotOrganic("Ödüllü Karalak Düellosu", "İzlenip kaydırılan video: reklamsız, kodla biter"),
    RealLife("Gerçek Olsaydı-Ad", "Reklam için: çizim ekranıyla açılır, tanıtımla biter"),
    /** The same project cut for watching, not selling: it opens on the clip and ends on Karalak's closing, with no app promo. */
    RealOrganic("Gerçek Olsaydı", "İzlenip kaydırılan video: reklamsız, döngü"),
    /** A picture for an Instagram story with a drawing in it; the poll is made in Instagram from the question and four answers written here. */
    Riddle("Bil Bakalım Story", "Çizim, soru ve 4 şık: story için"),
    /**
     * The drawing made real in the spirit of Tom Curtis's photographs: the same project and pictures as "Gerçek Olsaydı",
     * a more photographic prompt, no voice at all, the clip's own sound (and music if chosen) under a still layer of
     * the drawing on a paper card, the time it took with a challenge, and the app's band with its Google Play badge. It loops.
     */
    TomCurtis("Tom Curtis", "Çizim gerçeğe dönüşür: seslendirme yok, müzikli, başa sarar")
}

/** "Bil Bakalım Story": the drawing, the question and the four answers (one of them right), and the picture made from them. */
data class RiddleUi(
    val source: ForgotSource = ForgotSource.Phone,
    val drawingId: Long? = null,
    val shown: Int = 12,
    val question: String = "",
    val options: List<String> = emptyList(),
    /** Which of the four ([options] index 0..3) is right; -1 before it is written. */
    val correct: Int = -1,
    val writing: Boolean = false,
    val error: String? = null,
    /** The finished story picture (a file in the cache) and a counter that changes when it is made again. */
    val image: java.io.File? = null,
    val imageVersion: Int = 0
)

/**
 * "Hafıza Testi": where the drawings come from and how many, the deal (the drawings in the order they are shown and the
 * order they are asked in), the pace, the lines, the episode, and the sound. The settings are kept on this phone; the
 * deal is made again from them (the same episode and "Karıştır" count deal the same cards from the same drawings).
 */
data class MemoryUi(
    val source: com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemorySource = com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemorySource.Mixed,
    val count: Int = com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline.DEFAULT_COUNT,
    val pace: com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPace = com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryPace.Normal,
    /** Each answer's first letter shown in its box while it is asked: an easier test. */
    val firstLetter: Boolean = false,
    val items: List<com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryItem> = emptyList(),
    val order: List<Int> = emptyList(),
    /** How many times "Karıştır" was pressed for this episode: part of the deal's seed. */
    val roll: Int = 0,
    /** How many times a single card was swapped: part of the seed that finds its replacement. */
    val swaps: Int = 0,
    /** The opening line picked by hand (null: the ready ones take turns by episode), or one's own (wins when written). */
    val hook: com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryHook? = null,
    val customHook: String = "",
    /** The distraction picked (-1: they take turns by episode), or one's own (wins when written). */
    val distract: Int = -1,
    val customDistract: String = "",
    /** This video's episode, and the last one made on this phone. */
    val episode: Int = 1,
    val lastEpisode: Int = 0,
    val music: String? = null,
    val musicVolume: Float = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.DEFAULT_VOLUME,
    /** How loud the sound effects are (0: none). */
    val sfx: Float = 0.8f,
    /** The post text written for this video, to tell it from one typed by hand (which is never overwritten). */
    val autoCaption: String = "",
    val wordsLoaded: Boolean = false,
    val error: String? = null,
    /** Which of the [MEMORY_STEPS] screens is open; kept on this phone. */
    val step: Int = 1
)

/** Who gives Karalak its voice: the phone's own text-to-speech, or ElevenLabs. */
enum class VoiceEngine { Phone, ElevenLabs }

/** ElevenLabs settings as the panel shows them; the key itself never leaves SharedPreferences. */
data class ElevenUi(
    val keySet: Boolean = false,
    /** The key's last characters, so the panel can show which one is in. */
    val keyHint: String = "",
    val voiceId: String = ElevenLabs.PRESETS.first().id,
    val model: VoiceModel = VoiceModel.V3,
    /** 0 creative · 0.5 natural · 1 robust. */
    val stability: Float = 0.5f,
    /** v3 only: say each line the way Karalak's face says it ("[laughs]", "[surprised]"…). */
    val tags: Boolean = true,
    /** The language of the videos: what the assistant writes in and what the voice speaks. */
    val lang: StudioLang = StudioLang.Tr,
    /** The account's own voices, when the key may list them. */
    val voices: List<ElevenLabs.Voice> = emptyList(),
    val status: String? = null,
    val busy: Boolean = false,
    /** The current script's lines already voiced with these settings, the ones still to voice, and what those would cost. */
    val ready: Int = 0,
    val missing: Int = 0,
    val missingCredits: Int = 0,
    /** "Seslendiriliyor 3/14" while voicing. */
    val progress: String? = null,
    /** A line not yet voiced that the person wants to hear: asks before spending credits on it. */
    val confirm: SpokenLine? = null
) {
    val spec: VoiceSpec get() = VoiceSpec(voiceId, model, stability.toDouble(), tags, lang)
}

/** Which spoken line of the script an edit is about. */
sealed interface LineRef {
    data object ForgotHook : LineRef
    data class ForgotGuess(val index: Int) : LineRef
    data object ForgotAsk : LineRef
    data object ForgotCode : LineRef
    data object ForgotOutro : LineRef
}

/** "Çizen Bile Bilemedi": the chosen drawing, what its drawer wrote, how the code is given, what it gives, and the script. */
data class ForgotUi(
    val drawingId: Long? = null,
    /** Where the drawing is picked from: this phone's own, or the pool of the players' (the same one "Gerçek Olsaydı" reads). */
    val source: ForgotSource = ForgotSource.Phone,
    val script: ForgotScript? = null,
    val mode: ForgotMode = ForgotMode.Word,
    /** What the code gives, all set by hand: gold, XP and one chest (or none). */
    val chest: ForgotChest = ForgotChest.Gold,
    val gold: Int = 0,
    val xp: Int = 0,
    /** How many accounts may use the code, and the date and time it stops working (device time zone). */
    val maxUses: Int = 100,
    val expiresAtMillis: Long = ForgotCopy.defaultExpiry(),
    /** The code written out on the end card in [ForgotMode.Shown]; a fresh one on demand. */
    val shownCode: String = CouponCodes.generate(),
    val writing: Boolean = false,
    val writeError: String? = null,
    /** The draft this work is saved as (see ForgotDraft), the drawing it holds (kept whole, so it is found even when the lists have changed), and whether it is "Tamamlandı". */
    val draftId: Long? = null,
    val draftDrawing: StudioDrawing? = null,
    val done: Boolean = false,
    /** The finished video kept with the draft, and the script it was made from. */
    val draftVideo: String? = null,
    val draftVideoFingerprint: Int = 0,
    /** How many finished videos' lines the assistant is shown as examples. */
    val learned: Int = 0,
    /** The app's music under the video (a [RealMusic] track's name; null: none) and how loud it is before it steps back under Karalak's voice. Kept on this phone. */
    val music: String? = null,
    val musicVolume: Float = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.DEFAULT_VOLUME,
    /** The opening line alone being rewritten ("yenile"), why it failed, how many were asked for (they take turns between kinds), and the ones already tried. */
    val hookWriting: Boolean = false,
    val hookError: String? = null,
    val hookTurn: Int = 0,
    val hookTried: List<String> = emptyList(),
    val couponBusy: Boolean = false,
    val couponStatus: String? = null,
    /** How many of the phone's drawings the list shows: [FORGOT_PAGE] at first, that many more each time "Daha fazla" is pressed. */
    val shown: Int = FORGOT_PAGE,
    /** The wording of the on-screen texts: one picked by hand, or null to let the three take turns from video to video. */
    val styleChoice: ForgotStyle? = null,
    /** Which of the nine screens of the Düello is open (1..[FORGOT_STEPS]); kept on this phone. */
    val step: Int = 1
)

/** "Gerçek Olsaydı": the pool's latest drawings, and the project (the chosen drawings of different words) on this phone. */
data class RealUi(
    /** The drawing whose player profile is being made up by the assistant, and the names already made up (so the next differs). */
    val profileBusy: String? = null,
    /** The developer's own idea for the video scene, typed on the scene screen; empty: the assistant's own ideas as ever. */
    val sceneIdea: String = "",
    /** "Tom Curtis" hook line: being written by the assistant, the developer's own steering text for it, and the lines already made (so the next differs). */
    val topBusy: Boolean = false,
    val topIdea: String = "",
    val topTried: List<String> = emptyList(),
    /** "Tom Curtis": the comment suggestions of the "Yorumlar" screen (see [CommentIdeasUi]). */
    val ideas: CommentIdeasUi = CommentIdeasUi(),
    val profileTried: List<String> = emptyList(),
    /** Finished pieces kept on this phone (picture, clip, card details), newest first. */
    val library: List<LibraryItem> = emptyList(),
    /** Library pieces ticked to be made into a video, in the order they were ticked. */
    val librarySelected: List<String> = emptyList(),
    /** The library piece open in the viewer. */
    val libraryView: String? = null,
    val libraryShown: Boolean = false,
    val libraryBytes: Long = 0L,
    val recent: List<RecentDrawing> = emptyList(),
    /** Step 1 of "Gerçek Olsaydı" lists Sude's hand-drawn set ("Çizimlerim") instead of the pool. */
    val ownTab: Boolean = false,
    /** "Çizimlerim": the word searched for, and the category picked (null: all of them). */
    val ownQuery: String = "",
    val ownCategory: String? = null,
    /** …or the third tab, "Yeni çizim": a drawing made on the spot. */
    val drawTab: Boolean = false,
    /** …or the fourth tab, "Arkadaşlarım": drawings friends sent from the friend link, and the word the link asks for. */
    val friendTab: Boolean = false,
    /** …or the "Üret" tab: amateur absurd animal doodles drawn by rules ([com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals]). */
    val doodleTab: Boolean = false,
    /** "Üret": the animal typed (empty: a mixed pool), how absurd (0..1), the kind of animal asked for, the round (each press of "Yenile" is another), the ★ favourites and the ones ticked. */
    val doodleWord: String = "",
    val doodleAbsurd: Float = .5f,
    val doodleKind: com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals.Kind = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals.Kind.All,
    val doodleRound: Int = 0,
    val doodleFavs: List<String> = emptyList(),
    val doodleFavTab: Boolean = false,
    val doodlePicked: List<String> = emptyList(),
    /** Doodles the assistant drew for [doodleWord] (the word's own lines, for a word with no recipe), newest first. */
    val doodleAi: List<com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals.Doodle> = emptyList(),
    val doodleAiBusy: Boolean = false,
    val doodleAiError: String? = null,
    val friendWord: String = "",
    val friends: List<FriendDrawing> = emptyList(),
    val friendsBusy: Boolean = false,
    val friendsError: String? = null,
    val loadingRecent: Boolean = false,
    /** True once the pool has been read in THIS session: the list kept on the phone from last time is old until then. */
    val recentSynced: Boolean = false,
    val recentError: String? = null,
    val project: RealProject? = null,
    val writing: Boolean = false,
    val writeError: String? = null,
    /** The drawing whose video scene ideas are being written, and why the last try failed. */
    val pitching: String? = null,
    val pitchError: String? = null,
    /** Which of Karalak's lines the assistant is writing ideas for. */
    val lineWriting: RealLine? = null,
    val lineErrors: Map<RealLine, String> = emptyMap(),
    /** The line being voiced in ElevenLabs right now. */
    val lineVoicing: Pair<RealLine, String>? = null,
    /** "Tom Curtis": the comment being voiced in ElevenLabs, by its place on the list. */
    val commentVoicing: Int? = null,
    /** The video drawing's ideas already voiced with the current voice settings (paid for, kept on this phone), per line. */
    val lineVoiced: Map<RealLine, Set<String>> = emptyMap(),
    /** The music track playing on the speaker to choose from, if any. */
    val musicPlaying: String? = null,
    /** The drawing whose picture, clip or reaction is being worked on. */
    val busy: String? = null,
    /** Starting over while the project has pictures in it: asks before throwing them away. */
    val confirmReset: Boolean = false,
    /** Where the Karalak card sits on the video and how big it is, kept on this phone. */
    val card: CardLayout = CardLayout(),
    /** Where the subtitles sit on the video (see [CaptionPlace]), kept on this phone. */
    val captionY: Float = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CaptionPlace.DEFAULT,
    /** The app's promo video (one, kept on this phone) and its length; whether it closes the videos is [ending]'s. */
    val promo: File? = null,
    val promoMs: Long = 0L,
    val promoBusy: Boolean = false,
    /** What closes every video: a short end card (the default), the promo video, or nothing after Karalak's closing. */
    val ending: RealEnding = RealEnding.Card,
    /** The video that shows how the game is played (shipped in the app, no sound) and its length; shown before the end card while [howtoOn]. */
    val howto: File? = null,
    val howtoMs: Long = 0L,
    val howtoOn: Boolean = true,
    /** Whether the app's music is mixed into the video; off, it is left out so a trending sound can be added in the app it is posted to. */
    val musicOn: Boolean = true,
    /** The organic cut's small "Karalak" in the corner, and its last moment fading into the first frame so it loops. */
    val watermark: Boolean = true,
    val loop: Boolean = true,
    /** The music the person added from their own files (names, see RealMusic), after the app's own tracks. */
    val customMusic: List<String> = emptyList(),
    /** How many of the ready-made closing lines are voiced with the current settings, and how many voices are kept for good. */
    val endVoiced: Int = 0,
    val endKept: Int = 0,
    /** Where the video is going to be posted: what its post text ends with. */
    val platform: SocialPlatform = SocialPlatform.TikTok,
    /** A picture ready to hand to ChatGPT or Gemini, with the prompt to paste. */
    val share: RealShare? = null,
    /** The swipe-through post: each drawing followed by what it became, ready for the share sheet. */
    val carousel: List<File>? = null,
    /** Which part of "Gerçek Olsaydı" is open, which of its seven steps, and which of the voices' five; kept on this phone. */
    val tab: RealTab = RealTab.Prepare,
    val step: Int = 1,
    val voiceStep: Int = 1,
    /** "Tom Curtis": which of its [CURTIS_STEPS] screens is open, where its three groups sit on the video, and which challenge it asks; kept on this phone. */
    val curtisStep: Int = 1,
    val curtis: com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout(),
    val curtisAsk: Int = 0,
    /** "Tom Curtis": the series' name on the tag over the hook, and the last episode number given; kept on this phone. */
    val curtisSeries: String = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy.SERIES_DEFAULT,
    val curtisLastEpisode: Int = 0,
    /** "Çoklu video": the clips of several drawings joined into one video with quick fades ([MULTI_STEPS] screens, open on [multiStep]); [multiOff] are the drawings left out. */
    val curtisMulti: Boolean = false,
    val multiStep: Int = 1,
    val multiOff: Set<String> = emptySet(),
    /** "Çoklu video": a drawing's own place for its card, message and band, by drawing id; one without is placed like the shared layout ([curtis]). Not kept: it belongs to this project. */
    val multiLayouts: Map<String, com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout> = emptyMap(),
    /** The drawing whose place is being set on the layout screen. */
    val multiPick: String? = null
)

enum class RealTab { Prepare, Library, Settings }

/**
 * The "Hazır" page: the packs kept on this phone, and the one batch being written. [auto] writes a batch by itself when
 * the page is opened with few waiting; [confirmOpen] is a pack waiting for a yes before it replaces the open project.
 */
data class PacksUi(
    val list: List<com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.ContentPack> = emptyList(),
    val loaded: Boolean = false,
    val busy: Boolean = false,
    /** What is being done while [busy], in a few words. */
    val stage: String = "",
    val error: String? = null,
    val choice: com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackChoice = com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackChoice.Mixed,
    val auto: Boolean = true,
    val confirmOpen: String? = null,
    /** What the last batch cost (US dollars) and which model wrote it. */
    val lastCost: Double? = null,
    val lastModel: String? = null,
    /** Whether the OpenRouter key is in: the packs made of a drawing are written with it ("Hafıza Testi" needs none). */
    val keySet: Boolean = true
)

/** What the studio shows: the video being made, step by step, or one of the pages beside it. */
enum class StudioPage { Make, Library, Saved, Log, Settings, Packs }

/** Both "Gerçek Olsaydı" tabs (the ad and the organic cut) work on the same project and steps. */
val StudioFormat.isForgot: Boolean get() = this == StudioFormat.Forgot || this == StudioFormat.ForgotOrganic
val StudioFormat.isReal: Boolean get() = this == StudioFormat.RealLife || this == StudioFormat.RealOrganic || this == StudioFormat.TomCurtis
/** "Tom Curtis" works on the "Gerçek Olsaydı" project too, with its own prompts, steps and video. */
val StudioFormat.isCurtis: Boolean get() = this == StudioFormat.TomCurtis

/** "Hafıza Testi": 1 drawings · 2 hook · 3 pace · 4 sound · 5 preview · 6 make and share. */
const val MEMORY_STEPS = 6
const val MEMORY_PREVIEW_STEP = 5

/** The number of screens of the Düello and of "Gerçek Olsaydı" (see StudioPanel). */
const val FORGOT_STEPS = 9
const val REAL_STEPS = 16
/** The screens of "Gerçek Olsaydı" with the lines to voice (hook, narrator, closing, music, end line), and its preview. */
const val REAL_FIRST_VOICE_STEP = 10
const val REAL_PREVIEW_STEP = 15
/** "Tom Curtis": 1 drawing · 2 recipe · 3 ChatGPT · 4 player · 5 picture · 6 scene · 7 Gemini · 8 clip · 9 layout · 10 music · 11 preview · 12 make. */
const val CURTIS_STEPS = 13
const val CURTIS_LAYOUT_STEP = 9
const val CURTIS_PREVIEW_STEP = 12
/** While the layer is placed, the preview shows the clip this far in (past the still opening). */
const val CURTIS_LAYOUT_PREVIEW_MS = 1_500L
/** "Çoklu video" screens: 1 videos · 2 layout · 3 music · 4 preview · 5 make and share. */
const val MULTI_STEPS = 5
const val MULTI_LAYOUT_STEP = 2
const val MULTI_PREVIEW_STEP = 4

enum class ShareTarget { ChatGpt, Gemini }

class RealShare(val file: File, val prompt: String, val target: ShareTarget = ShareTarget.ChatGpt)

data class StudioState(
    val format: StudioFormat = StudioFormat.Memory,
    /** Which page is open: the steps of the video, the library, the log of made videos, or the settings. */
    val page: StudioPage = StudioPage.Make,
    val loading: Boolean = true,
    /** This phone's own drawings. */
    val drawings: List<StudioDrawing> = emptyList(),
    /** Why "Çizimlerim" could not be read, or null. */
    val drawingsError: String? = null,
    val mascotPoses: Int = 0,
    val mascotLoading: Boolean = true,
    val aiCost: Double? = null,
    /** The model that wrote the last one (a fallback may have stepped in for the chosen one). */
    val aiModel: String? = null,
    /** The model that reads the drawings in "Gerçek Olsaydı" (an OpenRouter id), kept on this phone. */
    val analysisModel: String = OpenRouterClient.ANALYSIS_MODEL,
    val caption: String = "",
    val hashtags: String = DEFAULT_TAGS,
    val voiceOn: Boolean = true,
    val voiceEngine: VoiceEngine = VoiceEngine.Phone,
    val eleven: ElevenUi = ElevenUi(),
    val voicePitch: Float = 1.2f,
    val voiceRate: Float = 1.05f,
    val voiceError: String? = null,
    val preview: ImageBitmap? = null,
    val previewMs: Long = 0L,
    val totalMs: Long = 0L,
    val previewPlaying: Boolean = false,
    val rendering: Boolean = false,
    val renderStage: String = "",
    val progress: Float = 0f,
    val video: File? = null,
    val renderError: String? = null,
    val message: String? = null,
    val forgot: ForgotUi = ForgotUi(),
    val real: RealUi = RealUi(),
    val riddle: RiddleUi = RiddleUi(),
    val memory: MemoryUi = MemoryUi(),
    /** The log of videos made on this phone, newest first (see [PublishLog]). */
    val publishLog: List<PublishEntry> = emptyList(),
    /** How many times each code of the log was used (read on the button: one document read per code), and whether that read is running. */
    val codeUses: Map<String, Int> = emptyMap(),
    val codeUsesLoading: Boolean = false,
    /** Finished videos and story pictures kept for posting (the "Kayıtlar" page). */
    val saved: List<SavedMedia> = emptyList(),
    /** What making videos costs, as OpenRouter and ElevenLabs report it. */
    val spend: SpendUi = SpendUi(),
    /** Counts up each time a draft is opened from the log, so the panel scrolls back to the top. */
    val openedDraft: Int = 0,
    /** The "Hazır" page: videos written out ahead in the style of the earlier ones (see packs.ContentPack). */
    val packs: PacksUi = PacksUi()
) {
    /** The language the videos are written and spoken in. */
    val lang: StudioLang get() = eleven.lang

    val ready: Boolean get() = !rendering && when (format) {
        StudioFormat.Forgot, StudioFormat.ForgotOrganic -> forgot.script != null
        StudioFormat.RealLife, StudioFormat.RealOrganic, StudioFormat.TomCurtis -> real.project?.shown?.isNotEmpty() == true
        StudioFormat.Riddle -> false
        StudioFormat.Memory -> memory.items.size >= com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline.MIN_COUNT
    }

    /**
     * The drawing a Düello script was made from: one of this phone's own (a row number), or one of the pool's (a negative id,
     * see [RecentDrawing.studioId]); null when it is in neither any more.
     */
    fun forgotDrawing(id: Long?): StudioDrawing? =
        if (id == null) null
        else drawings.find { it.id == id } ?: real.recent.firstOrNull { it.studioId == id }?.toStudio() ?: forgot.draftDrawing?.takeIf { it.id == id }
}

/** The most accounts one code may be given to. */
internal const val MAX_COUPON_USES = 1_000_000

/** The drawing list of "Çizen Bile Bilemedi" grows by this many at a time (three rows of three). */
const val FORGOT_PAGE = 9

internal const val DEFAULT_TAGS = "#çizimoyunu #karalak #yapayzeka #oyunönerisi #çizim"
