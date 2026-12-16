package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.ClipSound
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Ease
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.EndCardPhone
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Lettering
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioColors as C
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.TextPainter
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.VoicedVideo
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Reveal
import java.io.File
import kotlin.math.hypot
import kotlin.math.min

/**
 * Draws a "Gerçek Olsaydı" video in 1080×2400 ("Tom Curtis": 1080×1920, see [CURTIS_H]), the proportions of a phone's full screen (bg_draw is 1080×2401, so the
 * game's drawing screen fits it one to one): one drawing's, the project's featured one. It opens on that screen as the
 * game has it: the match clock and progress, the sound button, the countdown ring, its word on the notepad, the
 * canvas with the "+10 Saniye" joker and the tray with the drawing tools and the "+10 sn" ad button; the drawing is
 * drawn again on its canvas while the timer runs down and Karalak says the hook; then the clip opens out of the drawing. The clip plays
 * full frame with its own sound and, in the top left, the Karalak card (the game's wooden frame with its logo): the
 * player's drawing in the middle of it, the player's frame with the default picture in the round slot at the bottom
 * and their name (or "anonymous") beside it, in a soft dark vignette that lifts it off a bright clip. Its size and place
 * are the [layout] set in the panel. A closing line comes in over the clip's last seconds while it keeps playing, as a
 * subtitle and, when voiced, in Karalak's voice, the clip's own sound stepping back under it. The app's music, when
 * chosen, plays under it all. Last comes the app's own [promo] video, with its own sound, when there is one. The video is
 * shown whole at the frame's width: a 9:16 clip gets soft bands of itself above and below instead of being cropped.
 */
class RealRenderer(
    private val assets: StudioAssets,
    private val project: RealProject,
    /** Clips by drawing id. */
    private val clips: Map<String, ClipFrames>,
    private val clipFiles: Map<String, File>,
    /** How loud the clips' own sound is. */
    private val clipGain: Float,
    layout: CardLayout = CardLayout(),
    /** Where the subtitles sit: the top edge of their lines as a share of the frame's height (see [CaptionPlace]). */
    private val captionY: Float = CaptionPlace.DEFAULT,
    /** Pictures picked by hand for the round slot, by drawing id; any drawing without one gets the default picture. */
    private val photoFiles: Map<String, File> = emptyMap(),
    /** The featured reveal's lines said aloud: the hook's voice, laid at the start of the opening, and the closing's, at its start. */
    hookVoiceFile: File? = null,
    /** What Karalak says over the clip as a deadpan narrator ([RealReveal.narration]), laid a beat into the clip. */
    narrationVoiceFile: File? = null,
    outroVoiceFile: File? = null,
    /** Its background music ([RealReveal.music]), under the whole video. */
    musicFile: File? = null,
    /** The app's promo video, played after the drawing's own video with its own sound; [promoMs] long (0: none). */
    private val promo: ClipFrames? = null,
    promoFile: File? = null,
    promoMs: Long = 0L,
    /** The video of how the game is played, shown without its sound inside the phone on the end card; [howtoMs] long (0: none). */
    private val howto: ClipFrames? = null,
    private val howtoMs: Long = 0L,
    /** The end card after the closing, [endCardMs] long (0: none; the promo, when there is one, takes its place). */
    endCardMs: Long = 0L,
    /** What Karalak says over the end card, when it is voiced. */
    endVoiceFile: File? = null,
    /**
     * The organic cut ("Gerçek Olsaydı", as opposed to the ad): no drawing-screen opening, no promo or end card. The video
     * starts on the clip with the hook as a subtitle over it, and ends on the closing; [loop] fades its last moment into
     * its first frame so it replays seamlessly, [watermark] puts a small "Karalak" in the corner.
     */
    private val organic: Boolean = false,
    private val loop: Boolean = false,
    private val watermark: Boolean = false,
    /**
     * The "Tom Curtis" cut: no voice, no subtitles, no drawing-screen opening, no promo or end card. The clip's own first
     * frame is held a moment (so the video opens on the real thing standing still), the clip plays with its own sound,
     * and its last moment fades back into that first frame so the video replays seamlessly. This layer (the drawing
     * on its card, the time it took with the challenge, and the app's band) lies still over all of it.
     */
    private val curtis: CurtisOverlay? = null,
    /** "Çoklu video": the drawings whose clips the "Tom Curtis" cut joins, in order, each fading into the next; empty: the featured one alone. */
    curtisIds: List<String> = emptyList(),
    /** "Çoklu video": a clip's own place for its card, message and band, by drawing; a clip not in it uses the overlay's shared one. */
    private val curtisLayouts: Map<String, CurtisLayout> = emptyMap(),
    /** "Tom Curtis": the featured drawing's comments' voices, by the comment's place in [RealReveal.comments] (null: not voiced). */
    private val commentVoiceFiles: List<File?> = emptyList(),
    /** The language of the comment card's own words ("Yanıtla"). */
    commentLang: com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang = com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang.Tr,
    /** "Tom Curtis": the whoosh under the opening's wipe and the ending's (see [RealWhoosh]). */
    private val whooshFile: File? = null
) : VoicedVideo {
    /** The frame's height: 9:16 for "Tom Curtis" (it never shows the game's screen), the phone's 9:20 otherwise. */
    private val H: Int = if (curtis != null) CURTIS_H else FULL_H
    /** The video is one drawing's: the project's featured one. */
    private val featured = project.featured
    private val shown = listOfNotNull(featured)
    /** The clips of a "Tom Curtis" video, one or several; each carries its own drawing, player and time on the still layer. */
    private val curtisShown: List<RealReveal> =
        if (curtis == null) emptyList() else curtisIds.mapNotNull { id -> project.shown.find { it.sampleId == id } }.ifEmpty { listOfNotNull(featured) }
    /** "Tom Curtis": how long it opens on the first clip's drawing alone (0: on that clip's still first frame instead). */
    private val openMs: Long = if (curtis != null) CurtisOpening.clamp(curtisShown.firstOrNull()?.openMs ?: 0L) else 0L
    val events: List<RealEvent> = when {
        curtis != null && curtisShown.isNotEmpty() -> RealTimeline.build(
            curtisShown, if (openMs > 0L) openMs else CURTIS_STILL_MS,
            outroMs = if (curtisShown.first().endOn) CurtisEnding.MS else 0L
        )
        organic && featured != null -> RealTimeline.build(listOf(featured), ORGANIC_STILL_MS, featured.outroMs)
        else -> RealTimeline.build(featured, promoMs, endCardMs, howtoMs)
    }
    /** "Tom Curtis": when each comment is up on the finished video; a paused one stretches it (see [CommentTimeline]). */
    private val commentSpans: List<CommentSpan> = featured?.takeIf { curtis != null }?.let { f ->
        CommentTimeline.spans(f.comments, f.commentSpeed)
    }.orEmpty()
    private val commentCard: CommentCard? = if (curtis != null && commentSpans.isNotEmpty()) CommentCard(assets, commentLang) else null
    /** How long the hook subtitle (and its voice) takes over the clip's start in the organic cut; the narration comes in after it. */
    private val hookSpanMs: Long = featured?.takeIf { organic && it.hook.text.isNotBlank() }?.let { f ->
        val voiced = f.hook.voice != null && f.hook.voiceMs > 0L
        val starts = Reveal.charStarts(f.hook.text.trim(), if (voiced) f.hook.wordRanges() else null, if (voiced) f.hook.voiceMs else 0L)
        if (voiced) RealTimeline.VOICE_AT + maxOf(f.hook.voiceMs, Reveal.doneAt(starts)) else CAPTION_SILENT_AT + Reveal.doneAt(starts) + CAPTION_HOLD
    } ?: 0L
    /** The hook's voice may run on past the one-second opening: the narration waits for it (a time into the clip). */
    private val narrationAt: Long = if (organic && hookSpanMs > 0L) maxOf(RealTimeline.NARRATION_AT, hookSpanMs - ORGANIC_STILL_MS + 250L) else RealTimeline.NARRATION_AT
    override val totalMs: Long = RealTimeline.totalMs(events).let { base ->
        if (commentSpans.isEmpty()) base else maxOf(base + CommentTimeline.pausedMs(commentSpans), commentSpans.last().endMs + COMMENT_AFTER_MS)
    }
    override val width: Int get() = W
    override val height: Int get() = H
    override val voiceStarts: List<Pair<Int, Long>> = emptyList()
    override val sounds: List<ClipSound> = buildList {
        val f = featured ?: return@buildList
        // "Tom Curtis": each comment read out while its card is up; the clip's sound and the music step back for it
        val commentVoices = commentSpans.mapNotNull { sp -> commentVoiceFiles.getOrNull(sp.index)?.takeIf { sp.voiceMs > 0L }?.let { sp to it } }
        commentVoices.forEach { (sp, file) -> add(ClipSound(file, sp.voiceAt, sp.voiceMs, 1f, voice = true, speed = sp.speed)) }
        // "Tom Curtis": a whoosh as the game's screen wipes away into the real thing, and as it comes back down at the end
        if (curtis != null && openMs > 0L && whooshFile != null) {
            add(ClipSound(whooshFile, openMs - CurtisOpening.wipeMs(openMs), RealWhoosh.MS, RealWhoosh.GAIN))
            events.firstOrNull { it.phase == RealPhase.Outro }?.let { add(ClipSound(whooshFile, it.startMs, minOf(RealWhoosh.MS, it.durationMs), RealWhoosh.GAIN)) }
        }
        // where Karalak speaks, for the clip's sound and the music to step back
        val voices = commentVoices.map { (sp, _) -> sp.voiceAt..sp.voiceAt + sp.voiceMs } + events.mapNotNull { e ->
            val line = when (e.phase) {
                RealPhase.Hook -> f.hook.takeIf { hookVoiceFile != null }
                RealPhase.Outro -> f.outro.takeIf { outroVoiceFile != null }
                RealPhase.Clip -> f.narration.takeIf { narrationVoiceFile != null }
                RealPhase.EndCard -> f.endLine.takeIf { endVoiceFile != null }
                else -> null
            }
            line?.takeIf { it.voice != null }?.let { ((if (e.phase == RealPhase.Clip) e.clipAtMs + narrationAt else e.startMs + RealTimeline.VOICE_AT)).let { at -> at..at + it.voiceMs } }
        }
        var clipRange: LongRange? = null
        events.forEach { e ->
            when (e.phase) {
                RealPhase.Hook -> if (hookVoiceFile != null && f.hook.voice != null) {
                    add(ClipSound(hookVoiceFile, e.startMs + RealTimeline.VOICE_AT, f.hook.voiceMs, 1f, voice = true))
                }
                RealPhase.Clip -> {
                    clipRange = (clipRange?.first ?: e.clipAtMs) until e.clipAtMs + e.clipMs
                    val at = e.clipAtMs
                    if (narrationVoiceFile != null && f.narration.voice != null) {
                        add(ClipSound(narrationVoiceFile, at + narrationAt, f.narration.voiceMs, 1f, voice = true))
                    }
                    // a joined video's clip, when another follows, fades out with its picture as that one fades in
                    val own = if (curtis != null) curtisShown.getOrNull(e.index) ?: f else f
                    val fadesOut = curtis != null && e.index < curtisShown.lastIndex
                    val clipMs = e.clipMs
                    // a comment that pauses the video cuts its sound too: it carries on from where it stopped, softly at each cut
                    if (clipGain > 0f) clipFiles[own.sampleId]?.let { file ->
                        val pieces = if (curtis != null) CommentTimeline.pieces(at, at + clipMs, commentSpans) else listOf(Triple(at, at, clipMs))
                        pieces.forEach { (outAt, srcAt, len) ->
                            val into = srcAt - at
                            add(ClipSound(file, outAt, len, clipGain, fromMs = own.clipStartMs + into, shape = { ms ->
                                val local = into + ms
                                val tail = if (fadesOut) ((clipMs - local).toFloat() / CURTIS_FADE_MS).coerceIn(0f, 1f) else 1f
                                val edgeIn = if (into > 0L) (ms.toFloat() / PAUSE_FADE_MS).coerceIn(0f, 1f) else 1f
                                val edgeOut = if (into + len < clipMs) ((len - ms).toFloat() / PAUSE_FADE_MS).coerceIn(0f, 1f) else 1f
                                RealMix.clipGainAt(outAt + ms, outAt + ms - local, voices) * tail * minOf(edgeIn, edgeOut)
                            }))
                        }
                    }
                }
                RealPhase.Outro -> if (outroVoiceFile != null && f.outro.voice != null) {
                    add(ClipSound(outroVoiceFile, e.startMs + RealTimeline.VOICE_AT, f.outro.voiceMs, 1f, voice = true))
                }
                RealPhase.Promo -> promoFile?.let { add(ClipSound(it, e.startMs, e.durationMs, 1f, shape = RealMix::clipGainAt)) }
                // the music runs through the end card and fades out at its end; Karalak's line over it, when voiced
                RealPhase.EndCard -> if (endVoiceFile != null && f.endLine.voice != null) {
                    add(ClipSound(endVoiceFile, e.startMs + RealTimeline.VOICE_AT, f.endLine.voiceMs, 1f, voice = true))
                }
            }
        }
        // the music is the drawing's video's: it has faded out by the time the promo starts
        if (musicFile != null && f.music != null && f.musicVolume > 0f) {
            val main = if (curtis != null) totalMs else RealTimeline.mainMs(events)
            val clip = if (curtis != null) clipRange?.let { it.first until totalMs } else clipRange
            add(ClipSound(musicFile, 0L, main, f.musicVolume.coerceAtMost(RealMix.MAX_VOLUME), shape = { ms -> RealMix.gainAt(ms, main, voices, clip) }))
        }
    }

    private val text = TextPainter()
    /** For pictures only: its colour is never set, so a picture is always drawn at full strength. */
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ink = StrokeReplay.inkPaint(0xFF1B1B22.toInt())
    private val replays = HashMap<String, StrokeReplay>()
    private val src = Rect()
    private val card = assets.picture(R.drawable.real_card)
    private val dino = assets.picture(R.drawable.avatar_dino)
    private val scene: Bitmap? =
        if ((curtis == null && events.firstOrNull()?.phase == RealPhase.Hook) || (curtis != null && openMs > 0L)) assets.picture(R.drawable.bg_draw) else null
    private val sceneInk = StrokeReplay.inkPaint(0xFF1B1B22.toInt())
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = C.WHITE }
    private val circle = Path()
    private val fade = Paint()
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    /** For the vignette's alpha mask (drawn in its colour) and the promo fading in. */
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // the card is 941 x 1672 (real_card): everything below is placed in its own pixels, then scaled
    private val lay = layout.clamped()
    private val cardW = CARD_W * lay.scale
    private val cardH = cardW * 1672f / 941f
    private val cardBox = RectF(
        lay.x * (W - cardW), lay.y * (H - cardH),
        lay.x * (W - cardW) + cardW, lay.y * (H - cardH) + cardH
    )
    private val k = cardW / 941f
    /** The parchment in the middle of the card, where the drawing goes. */
    private val parchment = RectF(122f, 435f, 816f, 1322f).let { r -> RectF(x(r.left), y(r.top), x(r.right), y(r.bottom)) }
    /** The round slot at the bottom left (centre and diameter), for the frame and picture. */
    private val slotCx = x(199f)
    private val slotCy = y(1421f)
    private val slotD = 168f * k
    /** The dark plate beside it, for the name. */
    private val plate = RectF(305f, 1359f, 834f, 1488f).let { r -> RectF(x(r.left), y(r.top), x(r.right), y(r.bottom)) }

    private fun x(tx: Float) = cardBox.left + tx * k
    private fun y(ty: Float) = cardBox.top + ty * k

    /**
     * The card's own outline (its wooden frame and the logo on top), blurred: the soft dark vignette drawn under it,
     * made once at the card's size on the video. Null without the card's picture.
     */
    private val vignette: Pair<Bitmap, android.graphics.PointF>? by lazy {
        val bmp = card ?: return@lazy null
        runCatching {
            val small = Bitmap.createScaledBitmap(bmp, cardBox.width().toInt().coerceAtLeast(1), cardBox.height().toInt().coerceAtLeast(1), true)
            val offset = IntArray(2)
            val mask = small.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(VIGNETTE_BLUR * lay.scale, BlurMaskFilter.Blur.NORMAL) }, offset)
            if (small !== bmp) small.recycle()
            mask to android.graphics.PointF(offset[0].toFloat(), offset[1].toFloat())
        }.getOrNull()
    }

    /** The frame picked by hand (any frame, whatever the level); none picked: the one the player's level gives. */
    private fun frameOf(d: RealDrawing): AvatarFrame =
        AvatarFrame.entries.find { it.name == d.frameId } ?: AvatarFrame.resolve(d.frameId, d.level.coerceAtLeast(1))

    private val handPhotos = HashMap<String, Bitmap?>()

    /** The picture picked by hand, read once; otherwise the default one. */
    private fun photoOf(d: RealDrawing): Bitmap? = (d.photo?.let { photoFiles[d.id] }?.let { f -> handPhotos.getOrPut(d.id) { RealImages.load(f, maxSide = 512) } }) ?: galleryOf(d) ?: dino

    /** The game's own profile picture picked for this drawing, or null (the mascot). */
    private fun galleryOf(d: RealDrawing): Bitmap? = com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.find(d.avatar.ifBlank { null })?.let { assets.picture(it.res) }

    private fun replay(id: String): StrokeReplay? = project.drawing(id)?.let { d -> replays.getOrPut(id) { StrokeReplay(d.strokes) } }

    override fun draw(canvas: Canvas, t: Long) {
        curtis?.let {
            drawCurtis(canvas, if (commentSpans.isEmpty()) t else CommentTimeline.sourceAt(t, commentSpans), it)
            drawComments(canvas, t)
            return
        }
        val e = RealTimeline.at(events, t)
        if (e.phase == RealPhase.Promo) { drawPromo(canvas, e, t); return }
        if (e.phase == RealPhase.EndCard) { drawEndCard(canvas, e, t); return }
        val reveal = shown.getOrNull(e.index) ?: return
        when (e.phase) {
            RealPhase.Hook -> if (organic) drawHook(canvas, e, reveal, t, fixedDrawn = ((t - e.startMs).toFloat() / ORGANIC_DRAW_MS).coerceIn(0f, 1f)) else drawHook(canvas, e, reveal, t)
            RealPhase.Outro -> drawOutro(canvas, e, reveal, t)
            else -> drawClip(canvas, e, reveal, t)
        }
        drawCaptions(canvas, t)
        if (organic) {
            // the opening's drawing screen (the drawing done) fades out over the clip's first moment; looping, the screen
            // with its canvas still empty fades back in over the last, so the end lands on the very frame the video starts on
            val intro = events.firstOrNull { it.phase == RealPhase.Hook }
            val sinceClip = if (intro != null) t - intro.endMs else -1L
            val toEnd = totalMs - t
            val a = when {
                intro != null && sinceClip in 0 until ORGANIC_FADE_MS -> 1f - Ease.inOut(sinceClip.toFloat() / ORGANIC_FADE_MS)
                loop && intro != null && toEnd < ORGANIC_FADE_MS -> Ease.inOut(1f - toEnd.toFloat() / ORGANIC_FADE_MS)
                else -> 0f
            }
            if (a > 0f && intro != null) {
                canvas.saveLayerAlpha(null, (255 * a.coerceIn(0f, 1f)).toInt())
                drawHook(canvas, intro, reveal, intro.startMs, fixedDrawn = if (sinceClip in 0 until ORGANIC_FADE_MS) 1f else 0f)
                canvas.restore()
            }
            if (watermark) drawWatermark(canvas)
        }
    }

    /**
     * A clip's first frame, copied (a render's frames are recycled as it moves on): held at the start of a "Tom Curtis"
     * video, and what the next clip of a joined video shows while the one before it fades into it.
     */
    private val curtisFirsts = HashMap<String, Bitmap?>()

    private fun curtisFirst(r: RealReveal): Bitmap? = curtisFirsts.getOrPut(r.sampleId) {
        clips[r.sampleId]?.frameAt(r.clipStartMs)?.takeIf { !it.isRecycled }?.let { runCatching { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }.getOrNull() }
    }

    /**
     * A "Tom Curtis" frame: the still first frame, then the clip, and the still layer of that drawing over it. A joined
     * video's clip ends by fading into the next one's first frame (with the next one's own layer) over [CURTIS_FADE_MS].
     */
    private fun drawCurtis(canvas: Canvas, t: Long, overlay: CurtisOverlay) {
        canvas.drawColor(C.INK)
        if (curtisShown.isEmpty()) return
        val e = RealTimeline.at(events, t)
        if (e.phase == RealPhase.Hook && openMs > 0L) { drawOpening(canvas, overlay, t - e.startMs); return }
        if (e.phase == RealPhase.Outro) { drawEnding(canvas, overlay, e, t); return }
        val i = e.index.coerceIn(0, curtisShown.lastIndex)
        val at = if (e.phase == RealPhase.Clip) (t - e.clipAtMs).coerceIn(0L, e.clipMs) else -1L
        // just after the opening's wipe, the drawing shrinks from the game's canvas into its card
        val sinceOpen = t - openMs
        if (openMs > 0L && i == 0 && e.phase == RealPhase.Clip && sinceOpen in 0 until CurtisOpening.ARRIVE_MS) {
            drawArrival(canvas, overlay, at, sinceOpen.toFloat() / CurtisOpening.ARRIVE_MS)
            return
        }
        curtisScene(canvas, overlay, i, at)
        if (e.phase == RealPhase.Clip && i < curtisShown.lastIndex) {
            val toEnd = e.endMs - t
            if (toEnd < CURTIS_FADE_MS) {
                val a = Ease.inOut(1f - toEnd.toFloat() / CURTIS_FADE_MS).coerceIn(0f, 1f)
                canvas.saveLayerAlpha(null, (255 * a).toInt())
                curtisScene(canvas, overlay, i + 1, -1L)
                canvas.restore()
            }
        }
    }

    /**
     * The opening, [local] ms into it: the game's drawing screen with the drawing done on its canvas; over its last
     * [CurtisOpening.wipeMs] a bright line wipes up from the bottom and the first clip's first frame is there under it,
     * with no drawing on it (the drawing stays on the screen above the line, its card comes in after, see [drawArrival]).
     */
    private fun drawOpening(canvas: Canvas, overlay: CurtisOverlay, local: Long) {
        val r = curtisShown.firstOrNull() ?: return
        val wipe = CurtisOpening.wipeMs(openMs)
        val from = openMs - wipe
        val y = if (local < from) H.toFloat() else CurtisOpening.lineY((local - from).toFloat() / wipe, H)
        drawCurtain(canvas, r, y, screenAbove = true)
    }

    /**
     * The first clip's first frame under the game's screen, the two split by a bright line at [y]: the screen above it
     * ([screenAbove]) as the opening wipes up, or the screen coming down over the clip (the ending, which draws the clip
     * itself under it: [r] null).
     */
    private fun drawCurtain(canvas: Canvas, r: RealReveal?, y: Float, screenAbove: Boolean) {
        if (r != null && y < H) {
            canvas.save()
            canvas.clipRect(0f, y, W.toFloat(), H.toFloat())
            canvas.drawColor(C.INK)
            curtisFirst(r)?.let { clipFrame(canvas, it) }
            canvas.restore()
        }
        val d = curtisShown.firstOrNull()?.let { project.drawing(it.sampleId) } ?: return
        if (y > 0f && screenAbove) {
            canvas.save()
            canvas.clipRect(0f, 0f, W.toFloat(), y)
            drawGameScreen(canvas, d)
            canvas.restore()
        }
        if (y > 0f && y < H) drawWipeLine(canvas, y)
    }

    /**
     * The game's drawing screen (bg_draw's whole screen, laid out for a 1080 × 2400 phone) on the 9:16 frame, from
     * [SCREEN_TOP] down: the header, the word on its sign, the timer, the dotted canvas with the drawing done on it,
     * the "+10 Saniye" joker and the tray, as the player saw it when they finished.
     */
    private fun drawGameScreen(canvas: Canvas, d: RealDrawing) {
        canvas.save()
        canvas.translate(0f, -SCREEN_TOP)
        plain.color = C.CREAM
        canvas.drawRect(0f, 0f, W.toFloat(), FULL_H.toFloat(), plain)
        scene?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, W.toFloat(), FULL_H.toFloat()), fill) }
        drawHeader(canvas, MATCH_EXTRA_SECONDS)
        if (d.seconds > 0) drawTimer(canvas, d.seconds, 1f)
        drawWordSign(canvas, d.word.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale("tr")) else it.toString() })
        drawCanvasPaper(canvas)
        canvas.save()
        circle.reset()
        circle.addRoundRect(canvasRect, art(26f), art(26f), Path.Direction.CW)
        canvas.clipPath(circle)
        replay(d.id)?.draw(canvas, hookBox, 1f, sceneInk, 0.02f)
        canvas.restore()
        drawTimeJoker(canvas)
        drawTray(canvas, true)
        canvas.restore()
    }

    private val wipeGlow = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The wipe's edge: a white line with a soft glow either side of it. */
    private fun drawWipeLine(canvas: Canvas, y: Float) {
        wipeGlow.shader = android.graphics.LinearGradient(
            0f, y - WIPE_GLOW, 0f, y + WIPE_GLOW,
            intArrayOf(0x00FFFFFF, 0x8CFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, y - WIPE_GLOW, W.toFloat(), y + WIPE_GLOW, wipeGlow)
        plain.color = C.WHITE
        canvas.drawRect(0f, y - WIPE_LINE / 2f, W.toFloat(), y + WIPE_LINE / 2f, plain)
    }

    /**
     * Just after the opening ([p] 0 to 1 of [CurtisOpening.ARRIVE_MS]): the clip plays, the drawing shrinks and tilts
     * from where it was on the game's canvas into its card, and the card (with the rest of the layer) fades in under it,
     * so the card's own drawing takes over where the flying one lands.
     */
    private fun drawArrival(canvas: Canvas, overlay: CurtisOverlay, at: Long, p: Float) {
        val r = curtisShown.firstOrNull() ?: return
        val d = project.drawing(r.sampleId) ?: return
        val q = Ease.inOut(p.coerceIn(0f, 1f))
        val card = ((q - ARRIVE_CARD_FROM) / (1f - ARRIVE_CARD_FROM)).coerceIn(0f, 1f)
        curtisScene(canvas, overlay, 0, at, layer = card)
        val from = RectF(hookBox).apply { offset(0f, -SCREEN_TOP) }
        val to = overlay.cardDrawingBox(W, H, curtisLayouts[r.sampleId])
        val box = RectF(lerp(from.left, to.left, q), lerp(from.top, to.top, q), lerp(from.right, to.right, q), lerp(from.bottom, to.bottom, q))
        val inkAlpha = 1f - card
        if (inkAlpha <= 0f) return
        canvas.save()
        canvas.rotate(overlay.cardTilt * q, box.centerX(), box.centerY())
        sceneInk.alpha = (255 * inkAlpha).toInt()
        replay(d.id)?.draw(canvas, box, 1f, sceneInk, 0.02f)
        sceneInk.alpha = 255
        canvas.restore()
    }

    /**
     * The ending ([CurtisEnding]), over the last clip's last moment: the game's drawing screen comes back down over it
     * from the top, the opening's wipe backwards, so the last frame is the opening's first and the video loops. With no
     * opening, the clip fades into its own first frame, where the video starts.
     */
    private fun drawEnding(canvas: Canvas, overlay: CurtisOverlay, e: RealEvent, t: Long) {
        val i = e.index.coerceIn(0, curtisShown.lastIndex)
        val p = ((t - e.startMs).toFloat() / e.durationMs).coerceIn(0f, 1f)
        canvas.drawColor(C.INK)
        curtisScene(canvas, overlay, i, (t - e.clipAtMs).coerceIn(0L, e.clipMs))
        if (openMs <= 0L) {
            canvas.saveLayerAlpha(null, (255 * Ease.inOut(p)).toInt())
            curtisScene(canvas, overlay, 0, -1L)
            canvas.restore()
            return
        }
        drawCurtain(canvas, null, H - CurtisOpening.lineY(p, H), screenAbove = true)
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    /** The comment up at [t] of the finished video, if any, as a card cropped from a social app. */
    private fun drawComments(canvas: Canvas, t: Long) {
        val painter = commentCard ?: return
        val f = featured ?: return
        val sp = commentSpans.firstOrNull { t >= it.startMs && t < it.endMs } ?: return
        val c = f.comments.getOrNull(sp.index) ?: return
        painter.draw(canvas, c, (t - sp.startMs).toFloat() / sp.durationMs, sp.durationMs, W, H, if (c.y >= 0f) c.y else f.commentY)
    }

    /** One clip's picture ([at] ms into it; below 0 its still first frame) with its drawing's layer over it. */
    private fun curtisScene(canvas: Canvas, overlay: CurtisOverlay, index: Int, at: Long, layer: Float = 1f) {
        val r = curtisShown.getOrNull(index) ?: return
        val frame = if (at >= 0L) clips[r.sampleId]?.frameAt(r.clipStartMs + at) else null
        (frame ?: curtisFirst(r))?.let { clipFrame(canvas, it) }
        val d = project.drawing(r.sampleId) ?: return
        if (layer <= 0f) return
        if (layer < 1f) canvas.saveLayerAlpha(null, (255 * layer).toInt())
        overlay.draw(canvas, d, replay(d.id), d.photo?.let { photoFiles[d.id] }?.let { file -> handPhotos.getOrPut(d.id) { RealImages.load(file, maxSide = 512) } } ?: galleryOf(d), W, H, curtisLayouts[r.sampleId])
        if (layer < 1f) canvas.restore()
    }

    /** A small, soft "Karalak" in the top right corner, under where a platform's own status and name sit. */
    private fun drawWatermark(canvas: Canvas) {
        text.draw(canvas, "Karalak", W - 190f, 170f, 300, 46f, 1, assets.display, C.WHITE, alpha = WATERMARK_ALPHA)
    }

    private fun drawClip(canvas: Canvas, e: RealEvent, reveal: RealReveal, t: Long) {
        canvas.drawColor(C.INK)
        val frame = clips[reveal.sampleId]?.frameAt(reveal.clipStartMs + (t - e.clipAtMs).coerceIn(0L, e.clipMs))
        if (frame != null) clipFrame(canvas, frame)
        val drawing = project.drawing(reveal.sampleId) ?: return
        val local = t - e.startMs
        drawCard(canvas, drawing, Ease.backOut(min(1f, local / 450f)))
    }

    /** One of Karalak's lines as a subtitle: what it says, when each letter comes in, and from when to when it is up. */
    private class Caption(val text: String, val starts: LongArray, val fromMs: Long, val untilMs: Long)

    /**
     * The hook and the closing as subtitles, coming in with Karalak's voice: by its words when ElevenLabs timed them,
     * spread over the voice otherwise, and read in at a reading pace when the line is not voiced. The hook stays up
     * through the opening (and on over the clip while a long voice is still going), the closing through the closing.
     */
    private val captions: List<Caption> = buildList {
        val f = featured ?: return@buildList
        fun line(l: VoicedLine, e: RealEvent?, keepTo: (Long, LongArray) -> Long) {
            val words = l.text.trim()
            if (words.isEmpty() || e == null) return
            val voiced = l.voice != null && l.voiceMs > 0L
            val starts = Reveal.charStarts(words, if (voiced) l.wordRanges() else null, if (voiced) l.voiceMs else 0L)
            val from = e.startMs + if (voiced) RealTimeline.VOICE_AT else CAPTION_SILENT_AT
            add(Caption(words, starts, from, keepTo(from, starts)))
        }
        val hook = events.firstOrNull { it.phase == RealPhase.Hook }
        if (hook != null) line(f.hook, hook) { from, starts -> maxOf(hook.endMs, from + Reveal.doneAt(starts) + CAPTION_HOLD) }
        // the narration: a beat into the clip, up until the closing takes over
        val clip = events.firstOrNull { it.phase == RealPhase.Clip }
        val outroAt = events.firstOrNull { it.phase == RealPhase.Outro }?.startMs
        clip?.let { c ->
            val words = f.narration.text.trim()
            if (words.isNotEmpty()) {
                val voiced = f.narration.voice != null && f.narration.voiceMs > 0L
                val starts = Reveal.charStarts(words, if (voiced) f.narration.wordRanges() else null, if (voiced) f.narration.voiceMs else 0L)
                val from = c.clipAtMs + narrationAt
                val until = minOf(from + Reveal.doneAt(starts) + CAPTION_HOLD, outroAt ?: c.endMs)
                add(Caption(words, starts, from, maxOf(until, from + 500L)))
            }
        }
        val outro = events.firstOrNull { it.phase == RealPhase.Outro }
        line(f.outro, outro) { _, _ -> outro!!.endMs }
    }

    private val captionLettering = Lettering.onPicture(CAPTION_SIZE)

    /** The subtitles up at [t], in the game's lettering right under the joker board (where the closing sits too). */
    private fun drawCaptions(canvas: Canvas, t: Long) {
        captions.forEach { c ->
            if (t < c.fromMs || t > c.untilMs + CAPTION_FADE) return@forEach
            val alpha = if (t <= c.untilMs) 1f else 1f - (t - c.untilMs).toFloat() / CAPTION_FADE
            val (_, h) = text.measure(c.text, CAPTION_W, CAPTION_SIZE, 2, assets.display, C.WHITE, spacing = CAPTION_SPACING, balanced = true)
            // the chosen top, kept inside the frame: the lines never run off the bottom whatever is asked
            val top = minOf(CaptionPlace.clamp(captionY) * H, H - h - CAPTION_EDGE)
            text.reveal(
                canvas, c.text, c.starts, t - c.fromMs, W / 2f, top + h / 2f, CAPTION_W, CAPTION_SIZE, 2,
                assets.display, captionLettering, alpha, CAPTION_SPACING, balanced = true
            )
        }
    }

    /** The Karalak card with the player's drawing, frame, picture and name on it; it pops in from its top left corner. */
    private fun drawCard(canvas: Canvas, d: RealDrawing, a: Float) {
        val bmp = card ?: return
        canvas.save()
        canvas.scale(a, a, cardBox.left, cardBox.top)
        vignette?.let { (mask, off) ->
            shade.color = VIGNETTE
            canvas.drawBitmap(mask, cardBox.left + off.x, cardBox.top + off.y + VIGNETTE_DROP * lay.scale, shade)
        }
        canvas.drawBitmap(bmp, null, cardBox, fill)
        val m = 8f * lay.scale
        replay(d.id)?.draw(canvas, RectF(parchment.left + m, parchment.top + m, parchment.right - m, parchment.bottom - m), 1f, ink, 0.03f)
        drawAvatar(canvas, d)
        val name = if (d.named) "@${d.nickname}" else "Anonim oyuncu"
        text.draw(canvas, name, plate.centerX(), plate.centerY(), (plate.width() - 28f * lay.scale).toInt(), 38f * lay.scale, 1, assets.display, C.WHITE)
        canvas.restore()
    }

    /** The player's frame with the default picture in it, in the card's round slot: never their own photo. */
    private fun drawAvatar(canvas: Canvas, d: RealDrawing) {
        val frame = frameOf(d)
        val frameBmp = assets.picture(frame.drawableRes)
        val faceD = slotD * 0.94f
        val size = (faceD / (frame.faceDiameterFraction * 1.06f)).coerceAtMost(slotD * 1.5f)
        val fx = slotCx + size * frame.faceOffsetXFraction
        val fy = slotCy + size * frame.faceOffsetYFraction
        val photo = photoOf(d)
        if (photo != null) {
            val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val s = faceD / min(photo.width, photo.height)
            shader.setLocalMatrix(Matrix().apply {
                setScale(s, s)
                postTranslate(fx - photo.width * s / 2f, fy - photo.height * s / 2f)
            })
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
            canvas.drawCircle(fx, fy, faceD / 2f, paint)
        }
        frameBmp?.let { canvas.drawBitmap(it, null, RectF(slotCx - size / 2f, slotCy - size / 2f, slotCx + size / 2f, slotCy + size / 2f), fill) }
    }

    /**
     * The opening: the game's drawing screen as the game has it (bg_draw one to one, then the header's match clock and
     * progress, the sound button and the countdown ring, the word on the notepad, the canvas with its "+10 Saniye" joker
     * and the tray's drawing tools with the "+10 sn" ad button), the timer running down while the drawing is drawn
     * again on the canvas. It is all there from the very first frame, which is also the video's cover. At the end the
     * clip opens out of the drawing in a growing circle.
     */
    private fun drawHook(canvas: Canvas, e: RealEvent, reveal: RealReveal, t: Long, fixedDrawn: Float? = null) {
        val finished = fixedDrawn != null
        val d = project.drawing(reveal.sampleId) ?: return
        val local = t - e.startMs
        canvas.drawColor(C.CREAM)
        // the clip's first frame, once it opens: the screen zooms into the drawing as it fades into it (see below);
        // with [fixedDrawn] (the organic cut's opening): the drawing is drawn that far, sped up, and the fade to the clip is drawn by [draw]
        val openFrom = e.durationMs - RealTimeline.HOOK_REVEAL
        val morph = if (finished) 0f else if (local >= openFrom) ((local - openFrom).toFloat() / RealTimeline.HOOK_REVEAL).coerceIn(0f, 1f) else 0f
        val m = Ease.inOut(morph)
        canvas.save()
        if (morph > 0f) {
            // the drawing's outline now, and where the same drawing sits in the picture the clip starts from (a square sheet
            // across the frame's width, centred): the screen is scaled and slid so the one lands on the other
            val replayOf = replay(d.id)
            val from = replayOf?.bounds(hookBox) ?: RectF(hookBox)
            val to = replayOf?.bounds(RectF(0f, (H - W) / 2f, W.toFloat(), (H + W) / 2f)) ?: RectF(0f, (H - W) / 2f, W.toFloat(), (H + W) / 2f)
            val s = ((to.width() + to.height()) / (from.width() + from.height()).coerceAtLeast(1f)).coerceIn(1f, MORPH_MAX_ZOOM)
            val scale = 1f + (s - 1f) * m
            canvas.translate(from.centerX() + (to.centerX() - from.centerX()) * m, from.centerY() + (to.centerY() - from.centerY()) * m)
            canvas.scale(scale, scale)
            canvas.translate(-from.centerX(), -from.centerY())
        }
        scene?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, W.toFloat(), H.toFloat()), fill) }

        // the drawing, drawn again in the time the opening leaves before the clip (after the glimpse of the real thing, when it opens with one)
        val teaser = !finished && reveal.opening == RealOpening.Teaser
        val tease = if (teaser) RealTimeline.TEASE_MS else 0L
        val box = hookBox
        val drawEnd = (e.durationMs - tease - RealTimeline.HOOK_REVEAL - RealTimeline.HOOK_HOLD).coerceAtLeast(1L)
        val drawn = fixedDrawn ?: ((local - tease).toFloat() / drawEnd).coerceIn(0f, 1f)
        val secondsLeft = if (d.seconds > 0) kotlin.math.ceil(d.seconds * (1f - drawn) - 0.001f).toInt().coerceAtLeast(0) else 0

        // header: the match clock and which word it is, the sound button, the countdown ring
        drawHeader(canvas, secondsLeft + MATCH_EXTRA_SECONDS)
        if (d.seconds > 0) drawTimer(canvas, d.seconds, drawn)

        // the word on the notepad sign, laid out the way the game's drawing screen does it (no underline)
        drawWordSign(canvas, d.word.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale("tr")) else it.toString() })

        // the canvas: white dotted paper over the picture's painted one, the drawing on it, the "+10 Saniye" joker on top
        drawCanvasPaper(canvas)
        canvas.save()
        circle.reset()
        circle.addRoundRect(canvasRect, art(26f), art(26f), Path.Direction.CW)
        canvas.clipPath(circle)
        replay(d.id)?.draw(canvas, box, drawn, sceneInk, 0.02f)
        canvas.restore()
        drawTimeJoker(canvas)

        // the tray: pen (picked), eraser, undo and clear (dim until there is something drawn), and the ad button
        drawTray(canvas, drawn > 0f)

        canvas.restore()

        // a glimpse of the real thing shrinks away into the canvas, then the drawing is drawn
        if (teaser && local < tease) drawTease(canvas, reveal, local, box)

        // the first clip comes in over the zooming screen, settling from a slight push-in, so the drawing turns into it where it stands
        if (morph > 0f) {
            val frame = clips[reveal.sampleId]?.frameAt(reveal.clipStartMs) ?: return
            val a = Ease.inOut(((morph - MORPH_IN) / (MORPH_FULL - MORPH_IN)).coerceIn(0f, 1f))
            val zoom = 1f + MORPH_SETTLE * (1f - m)
            canvas.save()
            canvas.scale(zoom, zoom, W / 2f, H / 2f)
            clipFrame(canvas, frame, a)
            canvas.restore()
        }
    }

    private val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = assets.display; color = SCENE_INK }

    /**
     * The word on the sign, as the game's drawing screen sets it (DrawingScreen's word box, 421 × 152.3 art units from (139.8, 250.5),
     * and CenteredInkText): one line at 34, 30 or 26 (by its longest line), a phrase over 11 letters broken at the space nearest its
     * middle, then shrunk to fit; the block is centred by its own ink on the box, the descenders of the last line counting for
     * [DESCENDER_WEIGHT] since the eye centres a word on its letter bodies.
     */
    private fun drawWordSign(canvas: Canvas, word: String) {
        if (word.isBlank()) return
        val box = RectF(art(WORD_BOX_X), art(WORD_BOX_Y), art(WORD_BOX_X + WORD_BOX_W), art(WORD_BOX_Y + WORD_BOX_H))
        var lines = word.split('\n')
        if (word.length > 11 && lines.size == 1) {
            val mid = word.length / 2
            val cut = word.indices.filter { word[it] == ' ' }.minByOrNull { kotlin.math.abs(it - mid) }
            if (cut != null) lines = listOf(word.substring(0, cut), word.substring(cut + 1))
        }
        val longest = lines.maxOf { it.length }
        // the game's sizes are in sp on a 411-dp-wide phone; the frame is as wide as that phone, so one dp is W / 411 pixels
        var px = (if (longest <= 9) 34f else if (longest <= 13) 30f else 26f) * W / 411f
        val maxLines = if (word.length > 24) 3 else 2
        val p = wordPaint
        while (lines.size < maxLines) {
            p.textSize = px * WORD_MIN_SCALE
            val widest = lines.maxByOrNull { p.measureText(it) } ?: break
            if (p.measureText(widest) <= box.width() * 0.96f || !widest.contains(' ')) break
            val mid = widest.length / 2
            val cut = widest.indices.filter { widest[it] == ' ' }.minBy { kotlin.math.abs(it - mid) }
            val at = lines.indexOf(widest)
            lines = lines.take(at) + listOf(widest.substring(0, cut), widest.substring(cut + 1)) + lines.drop(at + 1)
        }
        fun ink(size: Float): Triple<List<Rect>, Float, Float> {
            p.textSize = size
            val rects = lines.map { l -> Rect().also { p.getTextBounds(l, 0, l.length, it) } }
            val gap = size * WORD_LINE_SPACING
            return Triple(rects, gap * (lines.size - 1) + rects.last().bottom - rects.first().top, rects.maxOf { it.width() }.toFloat())
        }
        var (rects, blockH, blockW) = ink(px)
        val fit = minOf(box.width() * 0.98f / blockW.coerceAtLeast(1f), box.height() * 0.98f / blockH.coerceAtLeast(1f), 1f).coerceAtLeast(WORD_MIN_SCALE)
        if (fit < 1f) { px *= fit; rects = ink(px).first }
        p.textSize = px
        val gap = px * WORD_LINE_SPACING
        // the first baseline that puts the middle of the block's ink on the middle of the box
        val base0 = box.height() / 2f - (rects.first().top + gap * (lines.size - 1) + rects.last().bottom.coerceAtLeast(0) * DESCENDER_WEIGHT) / 2f
        lines.forEachIndexed { i, line ->
            val r = rects[i]
            canvas.drawText(line, box.centerX() - (r.left + r.right) / 2f, box.top + base0 + gap * i, p)
        }
    }

    /**
     * What the opening starts with when it is a [RealOpening.Teaser]: the clip, already playing, full frame, so the very
     * first frame (the video's cover) shows what the doodle became; it holds for [RealTimeline.TEASE_HOLD], then
     * shrinks into the middle of the canvas, the way the clip later opens out of it, and the drawing starts.
     */
    private fun drawTease(canvas: Canvas, reveal: RealReveal, local: Long, box: RectF) {
        val clip = clips[reveal.sampleId] ?: return
        val frame = clip.frameAt(reveal.clipStartMs + (reveal.clipMs * TEASE_AT).toLong() + local) ?: return
        val shrink = ((local - RealTimeline.TEASE_HOLD).toFloat() / (RealTimeline.TEASE_MS - RealTimeline.TEASE_HOLD)).coerceIn(0f, 1f)
        val cx = box.centerX()
        val cy = box.centerY()
        val full = hypot(maxOf(cx, W - cx), maxOf(cy, H - cy))
        val r = full * (1f - Ease.out(shrink))
        if (r < 1f) return
        // a slow push in while it is still full frame
        val zoom = 1.07f - 0.07f * (local.toFloat() / RealTimeline.TEASE_MS).coerceIn(0f, 1f)
        circle.reset()
        circle.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(circle)
        canvas.scale(zoom, zoom, W / 2f, H / 2f)
        clipFrame(canvas, frame)
        canvas.restore()
        if (shrink > 0f) {
            edge.strokeWidth = 10f * shrink.coerceAtMost(1f)
            canvas.drawCircle(cx, cy, r, edge)
        }
    }

    /**
     * The end card, after Karalak's closing: the game's own picture (what the game is, in three steps, and where to get
     * it), the same in every video. It opens out of the middle of the clip's last frame in a growing circle, the way the
     * clip opens out of the drawing at the start, and settles in from a slight zoom so it is not a still; it stays for as
     * long as Karalak's line over it takes (see [RealReveal.endCardMs]).
     */
    private fun drawEndCard(canvas: Canvas, e: RealEvent, t: Long) {
        val local = t - e.startMs
        val open = Ease.out((local.toFloat() / END_OPEN).coerceIn(0f, 1f))
        // what the circle opens over: the clip's last frame, with the closing
        if (open < 1f && e.startMs > 0) draw(canvas, e.startMs - 1) else canvas.drawColor(C.CREAM)
        // with the how-to video: the card whose phone screen is cut out, over the video; without it, the plain card
        val phoneCard = if (howto != null && howtoMs > 0) assets.picture(R.drawable.real_end_card_phone) else null
        val picture = (phoneCard ?: assets.picture(R.drawable.real_end_card)) ?: return
        val cx = W / 2f
        val cy = H / 2f
        val r = open * hypot(cx, cy)
        circle.reset()
        circle.addCircle(cx, cy, r, Path.Direction.CW)
        val settle = Ease.out((local.toFloat() / END_SETTLE).coerceIn(0f, 1f))
        val zoom = 1f + END_ZOOM * (1f - settle)
        canvas.save()
        canvas.clipPath(circle)
        canvas.scale(zoom, zoom, cx, cy)
        if (phoneCard != null) {
            drawPhoneCard(canvas, phoneCard, local)
        } else if (kotlin.math.abs(picture.width.toFloat() / picture.height / (W.toFloat() / H) - 1f) <= END_COVER_SLACK) {
            // a picture near the frame's shape fills it (its sides trimmed a little); one far from it is shown whole over a soft backdrop
            cover(canvas, picture, RectF(0f, 0f, W.toFloat(), H.toFloat()))
        } else {
            fitOnBackdrop(canvas, picture, 1f)
        }
        canvas.restore()
        edge.strokeWidth = 10f * (1f - open)
        if (edge.strokeWidth > 0.5f) canvas.drawCircle(cx, cy, r, edge)
    }

    /**
     * The end card with its phone: the how-to video fills the phone's screen (a little past its edges, which the card's
     * bezel covers) and the card, whose screen is transparent, goes over it. The video starts once the card has opened
     * and holds its last frame if the card stays longer.
     */
    private fun drawPhoneCard(canvas: Canvas, card: Bitmap, local: Long) {
        canvas.drawColor(C.CREAM)
        val screen = EndCardPhone.screen()
        val at = (local - RealTimeline.END_VIDEO_LEAD).coerceIn(0L, (howtoMs - 1L).coerceAtLeast(0L))
        val frame = howto?.frameAt(at)
        plain.color = C.INK
        canvas.drawRect(screen, plain)
        if (frame != null && !frame.isRecycled) {
            canvas.save()
            canvas.clipRect(screen)
            cover(canvas, frame, screen)
            canvas.restore()
        }
        canvas.drawBitmap(card, null, RectF(0f, 0f, W.toFloat(), H.toFloat()), fill)
    }

    /**
     * The closing: the clip keeps playing under it, the card still on it, and Karalak's reaction as a subtitle (see
     * [drawCaptions]). Only a closing longer than what is left of the clip holds its last frame, drifting slowly closer
     * so it does not look stuck.
     */
    private fun drawOutro(canvas: Canvas, e: RealEvent, reveal: RealReveal, t: Long) {
        canvas.drawColor(C.INK)
        val held = (e.clipMs - LAST_FRAME_BACK).coerceAtLeast(0L)
        val at = (t - e.clipAtMs).coerceIn(0L, held)
        val frame = clips[reveal.sampleId]?.frameAt(reveal.clipStartMs + at)
        if (frame != null) {
            // past the clip's end: how far into the hold, 0 to 1
            val clipEnd = e.clipAtMs + held
            val hold = if (t <= clipEnd || e.endMs <= clipEnd) 0f else ((t - clipEnd).toFloat() / (e.endMs - clipEnd)).coerceIn(0f, 1f)
            val z = 1f + 0.04f * Ease.out(hold)
            canvas.save()
            canvas.scale(z, z, W / 2f, H / 2f)
            clipFrame(canvas, frame)
            canvas.restore()
        }
        project.drawing(reveal.sampleId)?.let { drawCard(canvas, it, 1f) }
    }

    /**
     * The app's promo video, full frame with its own sound, fading in over the drawing's video's last moment. A promo
     * that is not 9:16 is shown whole over a blurred, darkened copy of itself rather than cropped.
     */
    private fun drawPromo(canvas: Canvas, e: RealEvent, t: Long) {
        val local = t - e.startMs
        val fade = (local.toFloat() / PROMO_FADE).coerceIn(0f, 1f)
        if (fade < 1f && e.startMs > 0) draw(canvas, e.startMs - 1) else canvas.drawColor(C.INK)
        val frame = promo?.frameAt(local) ?: return
        if (frame.isRecycled) return
        val full = RectF(0f, 0f, W.toFloat(), H.toFloat())
        val aspect = frame.width.toFloat() / frame.height
        if (kotlin.math.abs(aspect / (W.toFloat() / H) - 1f) <= PROMO_COVER_SLACK) {
            shade.color = C.WHITE
            shade.alpha = (255 * fade).toInt()
            cover(canvas, frame, full, shade)
            shade.alpha = 255
        } else {
            fitOnBackdrop(canvas, frame, fade)
        }
    }

    /**
     * A clip's frame on the video. A 9:20 video is taller than the 9:16 clips, so a clip is shown whole, as wide as
     * the frame, its top and bottom bands filled by a soft darkened copy of itself (see [fitOnBackdrop]) instead of being
     * zoomed in and losing its sides. One already near the frame's shape just fills it.
     */
    private fun clipFrame(canvas: Canvas, frame: Bitmap, alpha: Float = 1f) {
        if (frame.isRecycled) return
        val aspect = frame.width.toFloat() / frame.height
        if (kotlin.math.abs(aspect / (W.toFloat() / H) - 1f) <= PROMO_COVER_SLACK) {
            shade.color = C.WHITE
            shade.alpha = (255 * alpha).toInt()
            cover(canvas, frame, RectF(0f, 0f, W.toFloat(), H.toFloat()), shade)
            shade.alpha = 255
        } else {
            fitWithMirroredBands(canvas, frame, alpha)
        }
    }

    /**
     * [bmp] shown whole at the frame's width, its top and bottom bands (when it is not as tall as the frame) made of its own
     * edge: the strip next to the band, mirrored across the seam, blurred, and darkening gently away from the clip, so the
     * colours and the light run on past the clip's edge without a visible line. A picture narrower than the frame
     * (bars at its sides instead) gets [fitOnBackdrop].
     */
    private fun fitWithMirroredBands(canvas: Canvas, bmp: Bitmap, alpha: Float) {
        val s = W.toFloat() / bmp.width
        val h = bmp.height * s
        val band = (H - h) / 2f
        if (band < 1f) { fitOnBackdrop(canvas, bmp, alpha); return }
        if (h > H) { fitOnBackdrop(canvas, bmp, alpha); return }
        shade.color = C.WHITE
        shade.alpha = (255 * alpha).toInt()
        // the strip of the clip as tall as a band (in the clip's pixels), blurred by shrinking it to a few pixels
        val stripPx = (band / s).toInt().coerceIn(1, bmp.height)
        for (top in booleanArrayOf(true, false)) {
            val strip = Bitmap.createBitmap(bmp, 0, if (top) 0 else bmp.height - stripPx, bmp.width, stripPx)
            val soft = Bitmap.createScaledBitmap(strip, BAND_BLUR_W, (BAND_BLUR_W * band / W).toInt().coerceAtLeast(2), true)
            val y0 = if (top) 0f else H - band
            canvas.save()
            // mirrored across the seam: the top band flipped over its own bottom edge, the bottom one over its top
            canvas.scale(1f, -1f, 0f, y0 + band / 2f)
            canvas.drawBitmap(soft, null, RectF(0f, y0, W.toFloat(), y0 + band), shade)
            canvas.restore()
            if (soft !== strip) soft.recycle()
            if (strip !== bmp) strip.recycle()
            // darker away from the clip, none at the seam
            val seam = if (top) y0 + band else y0
            val far = if (top) y0 else y0 + band
            fade.shader = LinearGradient(0f, seam, 0f, far, 0x00000000, ((BAND_DARK * alpha * 255).toInt() shl 24), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, y0, W.toFloat(), y0 + band, fade)
        }
        canvas.drawBitmap(bmp, null, RectF(0f, band, W.toFloat(), band + h), shade)
        shade.alpha = 255
    }

    /** [bmp] shown whole, as wide as the frame allows, over a soft darkened backdrop made of itself, at [alpha] strength. */
    private fun fitOnBackdrop(canvas: Canvas, bmp: Bitmap, alpha: Float) {
        if (bmp.isRecycled) return
        val full = RectF(0f, 0f, W.toFloat(), H.toFloat())
        shade.color = C.WHITE
        shade.alpha = (255 * alpha).toInt()
        // a soft backdrop: the frame shrunk to a few pixels and spread over the screen, darkened
        val tiny = Bitmap.createScaledBitmap(bmp, 18, 32, true)
        cover(canvas, tiny, full, shade)
        if (tiny !== bmp) tiny.recycle()
        plain.color = 0x000000
        plain.alpha = (110 * alpha).toInt()
        canvas.drawRect(full, plain)
        plain.alpha = 255
        val s = min(W.toFloat() / bmp.width, H.toFloat() / bmp.height)
        val w = bmp.width * s
        val h = bmp.height * s
        canvas.drawBitmap(bmp, null, RectF((W - w) / 2f, (H - h) / 2f, (W + w) / 2f, (H + h) / 2f), shade)
        shade.alpha = 255
    }

    /** One of the game's dp on the video (the game lays its screen out on a 411 dp wide phone). */
    private val dp = W / 411f

    /** The game's canvas on the video: from below the notepad to above the tray. */
    private val canvasRect = RectF(art(34f), art(454f), art(808f), FULL_H - art(ART_H - 1384f))

    /** Where the drawing goes: the canvas. */
    private val hookBox = canvasRect

    private fun fromBottom(artY: Float) = FULL_H - art(ART_H - artY)

    private val icons = HashMap<String, Path>()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A Material icon from its path data (24 x 24), [size] big, centred on ([cx], [cy]). */
    private fun drawIcon(canvas: Canvas, pathData: String, cx: Float, cy: Float, size: Float, color: Int) {
        val path = icons.getOrPut(pathData) { androidx.core.graphics.PathParser.createPathFromPathData(pathData) ?: Path() }
        canvas.save()
        canvas.translate(cx - size / 2f, cy - size / 2f)
        canvas.scale(size / 24f, size / 24f)
        plain.color = color
        canvas.drawPath(path, plain)
        canvas.restore()
    }

    /** The header as DrawingScreen lays it: the match clock and which word it is in the painted pill, the sound button beside it. */
    private fun drawHeader(canvas: Canvas, clockSeconds: Int) {
        val clock = "%d:%02d".format(clockSeconds / 60, clockSeconds % 60)
        val line = "$clock  ·  1 / $PROGRESS_OF"
        label.typeface = assets.display
        label.style = Paint.Style.FILL
        label.textAlign = Paint.Align.LEFT
        label.textSize = 17f * dp
        label.color = SCENE_INK
        val icon = 18f * dp
        val gap = 5f * dp
        val tw = label.measureText(line)
        val cx = art(152f + 148f)
        val cy = art(133f)
        val left = cx - (icon + gap + tw) / 2f
        drawIcon(canvas, ICON_TIMER, left + icon / 2f, cy, icon, UNDERLINE_ICON)
        val fm = label.fontMetrics
        canvas.drawText(line, left + icon + gap, cy - (fm.ascent + fm.descent) / 2f, label)
        drawIcon(canvas, ICON_VOLUME, art(634.5f), art(134f), 26f * dp, SCENE_INK)
    }

    /** The canvas's own white dotted paper, laid over the picture's painted one (which has its "+ Süre" pill printed on it). */
    private fun drawCanvasPaper(canvas: Canvas) {
        circle.reset()
        circle.addRoundRect(canvasRect, art(26f), art(26f), Path.Direction.CW)
        canvas.save()
        canvas.clipPath(circle)
        plain.color = C.WHITE
        canvas.drawRect(canvasRect, plain)
        dotPaint.color = CANVAS_GRID
        val spacing = 22f * dp
        var y = canvasRect.top + spacing / 2f
        while (y < canvasRect.bottom) {
            var x = canvasRect.left + spacing / 2f
            while (x < canvasRect.right) {
                canvas.drawCircle(x, y, 1.2f * dp, dotPaint)
                x += spacing
            }
            y += spacing
        }
        canvas.restore()
    }

    /** A picture drawn as a nine-patch: [slice] source pixels kept from each side, its corners drawn [edge] wide. */
    private fun ninePatch(canvas: Canvas, bmp: Bitmap, dst: RectF, slice: Int, edge: Float) {
        val e = min(edge, min(dst.width(), dst.height()) / 2f)
        val sx = intArrayOf(0, slice, bmp.width - slice, bmp.width)
        val sy = intArrayOf(0, slice, bmp.height - slice, bmp.height)
        val dx = floatArrayOf(dst.left, dst.left + e, dst.right - e, dst.right)
        val dy = floatArrayOf(dst.top, dst.top + e, dst.bottom - e, dst.bottom)
        for (r in 0..2) for (c in 0..2) {
            src.set(sx[c], sy[r], sx[c + 1], sy[r + 1])
            canvas.drawBitmap(bmp, src, RectF(dx[c], dy[r], dx[c + 1], dy[r + 1]), fill)
        }
    }

    /** DrawingScreen's "+10 Saniye" joker at the canvas's top right: the orange pill with its picture and lettering, the count on its corner. */
    private fun drawTimeJoker(canvas: Canvas) {
        val outerW = (7f + 28f + 6f + 84f + 16f + 8f) * dp
        val left = canvasRect.right - art(10f) - outerW
        val top = canvasRect.top + art(8f)
        val pill = RectF(left, top + 7f * dp, left + outerW - 8f * dp, top + 47f * dp)
        assets.picture(R.drawable.st_pill_orange)?.let { ninePatch(canvas, it, pill, 72, 20f * dp) }
        val side = 28f * dp
        val artBox = RectF(pill.left + 7f * dp, pill.centerY() - side / 2f, pill.left + 7f * dp + side, pill.centerY() + side / 2f)
        assets.picture(R.drawable.joker_extra_time)?.let { bmp ->
            circle.reset()
            circle.addRoundRect(artBox, side * 0.24f, side * 0.24f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(circle)
            val grow = side * 0.11f
            canvas.drawBitmap(bmp, null, RectF(artBox.left - grow, artBox.top - grow, artBox.right + grow, artBox.bottom + grow), fill)
            canvas.restore()
        }
        lettered(canvas, "+10 Saniye", pill.left + (7f + 28f + 6f + 42f) * dp, pill.centerY(), 16f * dp, C.WHITE, 0xFF8A3A00.toInt(), 84f * dp, dp)
        // the count, on the corner
        val d = 22f * dp
        val bx = left + outerW - d / 2f
        val by = top + d / 2f
        plain.color = 0x33000000
        canvas.drawCircle(bx, by + 1.5f * dp, d / 2f, plain)
        plain.color = 0xFF3A2112.toInt()
        canvas.drawCircle(bx, by, d / 2f, plain)
        ring.strokeWidth = 1.5f * dp
        ring.color = 0xFFFFC94D.toInt()
        canvas.drawCircle(bx, by, d / 2f - ring.strokeWidth / 2f, ring)
        text.draw(canvas, TIME_JOKERS.toString(), bx, by, d.toInt(), 12f * dp, 1, assets.display, C.WHITE)
    }

    /** The tray as DrawingScreen has it: the four paper-cream tools (pen picked) and the painted "+10 sn" ad button. */
    private fun drawTray(canvas: Canvas, drawnAny: Boolean) {
        val size = art(98f)
        val top = fromBottom(1432f)
        drawTool(canvas, art(47f), top, size, true, true, ICON_PEN)
        drawTool(canvas, art(169f), top, size, false, true, null)
        drawTool(canvas, art(293f), top, size, false, drawnAny, ICON_UNDO)
        drawTool(canvas, art(418f), top, size, false, drawnAny, ICON_DELETE)
        // the ad button: right-aligned in its slot, 2.74 : 1
        val w = art(270f)
        val h = w / 2.736f
        val slotTop = fromBottom(1428f)
        val x = art(520f) + art(278f) - w
        assets.picture(R.drawable.btn_ad_extra_time)?.let { canvas.drawBitmap(it, null, RectF(x, slotTop + (art(104f) - h) / 2f, x + w, slotTop + (art(104f) - h) / 2f + h), fill) }
    }

    private fun drawTool(canvas: Canvas, left: Float, top: Float, size: Float, selected: Boolean, enabled: Boolean, icon: String?) {
        val box = RectF(left, top, left + size, top + size)
        val r = size * 0.24f
        if (!enabled) canvas.saveLayerAlpha(RectF(left - 12f, top - 12f, left + size + 12f, top + size + 16f), 102)
        // its shadow, then the paper (or orange) face and its border
        shade.shader = null
        shade.color = if (selected) 0xFFF58A1F.toInt() else 0xFFF3EDE2.toInt()
        shade.setShadowLayer(3f * dp, 0f, 1.5f * dp, 0x55000000)
        canvas.drawRoundRect(box, r, r, shade)
        shade.clearShadowLayer()
        shade.shader = LinearGradient(
            0f, top, 0f, top + size,
            if (selected) 0xFFFFA24A.toInt() else 0xFFFFFDF8.toInt(), if (selected) 0xFFF58A1F.toInt() else 0xFFF3EDE2.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(box, r, r, shade)
        shade.shader = null
        ring.strokeWidth = 1.5f * dp
        ring.color = if (selected) 0xFFE5701A.toInt() else 0xFFB9AFA3.toInt()
        val half = ring.strokeWidth / 2f
        canvas.drawRoundRect(RectF(box.left + half, box.top + half, box.right - half, box.bottom - half), r, r, ring)
        val tint = if (selected) 0xFF4A2A10.toInt() else SCENE_INK
        if (icon != null) drawIcon(canvas, icon, box.centerX(), box.centerY(), size * 0.5f, tint) else drawEraser(canvas, box.centerX(), box.centerY(), size * 0.5f, tint)
        if (!enabled) canvas.restore()
    }

    /** EraserGlyph: a tilted rounded block with a stripe cut across it. */
    private fun drawEraser(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val bodyW = s * 0.52f
        val bodyH = s * 0.92f
        val left = (s - bodyW) / 2f
        val top = (s - bodyH) / 2f
        val corner = bodyW * 0.3f
        canvas.save()
        canvas.translate(cx - s / 2f, cy - s / 2f)
        canvas.saveLayer(0f, 0f, s, s, null)
        canvas.rotate(38f, s / 2f, s / 2f)
        plain.color = color
        canvas.drawRoundRect(RectF(left, top, left + bodyW, top + bodyH), corner, corner, plain)
        clear.strokeWidth = bodyW * 0.16f
        canvas.drawLine(left - corner, top + bodyH * 0.66f, left + bodyW + corner, top + bodyH * 0.66f, clear)
        canvas.restore()
        canvas.restore()
    }

    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    }

    /**
     * A label as the game letters it, centred on ([cx], [cy]): with an [outline], white over that edge with a soft
     * shadow (LetteredText); without, plain in [color]. It shrinks to fit [maxW].
     */
    private fun lettered(canvas: Canvas, line: String, cx: Float, cy: Float, size: Float, color: Int, outline: Int?, maxW: Float, dp: Float) {
        label.typeface = assets.display
        label.textAlign = Paint.Align.CENTER
        label.textSize = size
        while (label.measureText(line) > maxW && label.textSize > size * 0.55f) label.textSize *= 0.94f
        val fm = label.fontMetrics
        val y = cy - (fm.ascent + fm.descent) / 2f
        if (outline != null) {
            label.style = Paint.Style.STROKE
            label.strokeWidth = (size / dp * 0.11f).coerceIn(1.3f, 4.2f) * dp * (label.textSize / size)
            label.color = outline
            label.setShadowLayer(3f * dp, 0f, 2f * dp, 0x66000000)
            canvas.drawText(line, cx, y, label)
            label.clearShadowLayer()
            label.style = Paint.Style.FILL
            label.color = C.WHITE
        } else {
            label.style = Paint.Style.FILL
            label.color = color
        }
        canvas.drawText(line, cx, y, label)
    }

    /** The game's countdown ring in the top right: the seconds left and the ring emptying as the drawing is drawn. */
    private fun drawTimer(canvas: Canvas, seconds: Int, drawn: Float) {
        val size = art(98f)
        val cx = art(712f) + size / 2f
        val cy = art(82f) + size / 2f
        plain.color = C.WHITE
        canvas.drawCircle(cx, cy, size / 2f, plain)
        ring.strokeWidth = 2f
        ring.color = 0x33000000
        canvas.drawCircle(cx, cy, size / 2f, ring)
        val left = 1f - drawn
        val shown = kotlin.math.ceil(seconds * left - 0.001f).toInt().coerceAtLeast(0)
        val color = if (shown <= 1) TIMER_WARNING else TIMER
        val inset = 9f
        val arc = RectF(cx - size / 2f + inset, cy - size / 2f + inset, cx + size / 2f - inset, cy + size / 2f - inset)
        ring.strokeWidth = 11f
        ring.color = TIMER_TRACK
        canvas.drawArc(arc, -90f, 360f, false, ring)
        ring.color = color
        if (left > 0f) canvas.drawArc(arc, -90f, 360f * left, false, ring)
        text.draw(canvas, shown.toString(), cx, cy, size.toInt(), 58f, 1, assets.display, color)
    }

    /** A place on bg_draw, in the game's art units (the picture is 841 of them wide), as video pixels. */
    private fun art(v: Float) = v * W / ART_W

    /** Fills [dst] with [bmp], cropped to its shape. */
    private fun cover(canvas: Canvas, bmp: Bitmap, dst: RectF, paint: Paint = fill) {
        if (bmp.isRecycled) return
        val aspect = dst.width() / dst.height()
        var sw = bmp.width.toFloat()
        var sh = sw / aspect
        if (sh > bmp.height) {
            sh = bmp.height.toFloat()
            sw = sh * aspect
        }
        val sx = (bmp.width - sw) / 2f
        val sy = (bmp.height - sh) / 2f
        src.set(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt())
        canvas.drawBitmap(bmp, src, dst, paint)
    }

    companion object {
        const val W = 1080
        /** "Gerçek Olsaydı": a phone's whole screen (9:20), so the game's own drawing screen fits it one to one. */
        const val FULL_H = 2400
        /** "Tom Curtis": 9:16, the shape Shorts, TikTok and Reels show full screen (a taller video gets black bands or is cut). */
        const val CURTIS_H = 1920
        /** "Tom Curtis": the game's 1080 × 2400 drawing screen is shown on the 9:16 frame from this far down (its status bar cut off, its tray kept). */
        private const val SCREEN_TOP = 100f
        /** The opening's wipe: its white line's thickness, and how far its glow reaches either side. */
        private const val WIPE_LINE = 6f
        private const val WIPE_GLOW = 22f
        /** The card fades in over the last part of the drawing's flight into it, from this share of the flight. */
        private const val ARRIVE_CARD_FROM = 0.55f
        const val FPS = 30
        /** The card's width on the frame; its height follows its own shape. */
        private const val CARD_W = 450f
        /** The vignette around the card: how far it spreads and how dark it is (at the default size), a little lower than the card. */
        private const val VIGNETTE_BLUR = 54f
        private const val VIGNETTE = 0x8C000000.toInt()
        private const val VIGNETTE_DROP = 10f
        /** The promo fades in over this long; one whose shape is within this share of 9:16 fills the frame. */
        private const val PROMO_FADE = 300L
        private const val PROMO_COVER_SLACK = 0.06f
        /** The clip's mirrored bands: how many pixels wide the blurred strip is, and how dark the band's far edge gets (0 to 1). */
        private const val BAND_BLUR_W = 48
        private const val BAND_DARK = 0.35f

        /** bg_draw in the game's art units (the picture is 841 of them wide). */
        private const val ART_W = 841f

        private const val ART_H = 1870f

        /** The drawing turns into the clip's first frame: the screen zooms at most this much, and the frame fades in between these shares of the move, settling from a slight push-in. */
        private const val MORPH_MAX_ZOOM = 8f
        private const val MORPH_IN = 0.3f
        private const val MORPH_FULL = 0.8f
        private const val MORPH_SETTLE = 0.05f

        /** The header's match clock runs this many seconds ahead of the drawing's own, and the progress reads "1 / 10"; the "+10 Saniye" joker shows this many left. */
        private const val MATCH_EXTRA_SECONDS = 30
        private const val PROGRESS_OF = 10
        private const val TIME_JOKERS = 12

        /**
         * The subtitles (the hook and the closing): their top, right under the board, their size and width, how close
         * their two lines sit, and their timing: a silent line starts a beat in, the hook stays a moment once said, and
         * a subtitle fades out over [CAPTION_FADE].
         */
        private const val CAPTION_EDGE = 36f
        private const val CAPTION_SIZE = 66f
        private const val CAPTION_W = 880
        private const val CAPTION_SPACING = 0.86f
        /** The organic cut opens on the drawing being drawn (sped up) for this long, then fades into the clip over [ORGANIC_FADE_MS]; looping, it fades back in over the end. */
        const val ORGANIC_STILL_MS = 1_400L
        /** A "Tom Curtis" video holds the clip's first frame this long before it moves, then plays the clip to its end (no fade back to the start). */
        const val CURTIS_STILL_MS = 500L
        /** In a joined "Tom Curtis" video a clip fades into the next one over its last moment (picture and sound). */
        const val CURTIS_FADE_MS = 350L
        /** A clip's sound fades this quickly where a paused comment stops it and where it carries on. */
        const val PAUSE_FADE_MS = 60L
        /** The video runs on this long after the last comment has gone. */
        const val COMMENT_AFTER_MS = 400L
        /** In the organic opening the drawing is drawn, sped up, in this long, and held done for the rest of it. */
        private const val ORGANIC_DRAW_MS = 1_190L
        private const val ORGANIC_FADE_MS = 500L
        private const val WATERMARK_ALPHA = 0.6f
        private const val CAPTION_SILENT_AT = 250L
        private const val CAPTION_HOLD = 700L
        private const val CAPTION_FADE = 220L
        private const val CANVAS_GRID = 0xFFEDE2D0.toInt()
        private const val UNDERLINE_ICON = 0xFFF26A1B.toInt()

        // Material icon paths (24 x 24)
        private const val ICON_PEN = "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z"
        private const val ICON_UNDO = "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z"
        private const val ICON_DELETE = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z"
        private const val ICON_VOLUME = "M3,9v6h4l5,5V4L7,9H3zM16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02zM14,3.23v2.06c2.89,0.86 5,3.54 5,6.71s-2.11,5.85 -5,6.71v2.06c4.01,-0.91 7,-4.49 7,-8.77s-2.99,-7.86 -7,-8.77z"
        private const val ICON_TIMER = "M15,1H9v2h6V1zM11,14h2V8h-2v6zM19.03,7.39l1.42,-1.42c-0.43,-0.51 -0.9,-0.99 -1.41,-1.41l-1.42,1.42C16.07,4.74 14.12,4 12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9 9,-4.03 9,-9c0,-2.12 -0.74,-4.07 -1.97,-5.61zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z"

        /** Where the glimpse of the real thing is taken from the clip (a share of its length), for a teaser opening. */
        private const val TEASE_AT = 0.4f

        /** The end card picture: how long the circle takes to open over the clip, and how long the picture settles from a slight zoom. */
        private const val END_OPEN = 560L
        private const val END_SETTLE = 800L
        private const val END_ZOOM = 0.03f
        /** An end card picture within this share of the frame's shape fills the frame. */
        private const val END_COVER_SLACK = 0.25f

        /** How far before its end the clip's held frame is taken, clear of a last frame that may come out black. */
        private const val LAST_FRAME_BACK = 60L
        /** The game's 24 sp and 34 sp for the word, on a 411 dp phone, in video pixels. */
        private const val WORD_BOX_X = 139.8f
        private const val WORD_BOX_Y = 250.5f
        private const val WORD_BOX_W = 421f
        private const val WORD_BOX_H = 152.3f
        private const val WORD_MIN_SCALE = 0.55f
        private const val WORD_LINE_SPACING = 1.02f
        private const val DESCENDER_WEIGHT = 0.4f

        private const val SCENE_INK = 0xFF3A2A22.toInt()
        private const val TIMER = 0xFFF97316.toInt()
        private const val TIMER_WARNING = 0xFFE23A2C.toInt()
        private const val TIMER_TRACK = 0xFFFFE3CC.toInt()
    }
}
