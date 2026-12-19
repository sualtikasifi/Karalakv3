package com.sualtikasifi.cizimhafiza.presentation.reports.studio.forgot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.EndCardPhone
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.ClipFrames
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealTimeline
import kotlin.math.abs
import kotlin.math.hypot
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Ease
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Lettering
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFiles
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioColors as C
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.TextPainter
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.VoicedVideo
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Reveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.ClipSound
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotEmotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotMotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotSprites
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MouthState
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.blinkMouthFor
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.mouthFor
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws "Çizen Bile Bilemedi" in 1080×2400 on the game-styled template (forgot_template): the title in the banner at the
 * top, one drawing on the big board in the middle, Karalak in the square at the bottom left and, in the speech bubble beside
 * it, his words as subtitles that come in as they are said. The drawing is shown, drawn again while Karalak guesses, a
 * countdown asks the viewer to guess too, Karalak reacts, and the kupon kodu comes up on the board: as empty boxes (the
 * answer itself) or written out. The closing is the game's end card with the phone.
 */
class ForgotRenderer(
    private val assets: StudioAssets,
    private val sprites: MascotSprites,
    private val script: ForgotScript,
    private val drawing: StudioDrawing,
    private val voice: Map<Int, FloatArray>?,
    private val wordTimes: Map<Int, List<LongRange>>? = null,
    /** The video of how the game is played, shown without its sound inside the phone on the end card; [howtoMs] long (0: none). */
    private val howto: ClipFrames? = null,
    private val howtoMs: Long = 0L,
    /** The app's music under the whole video (null: none), at [musicVolume] before it steps back under Karalak's voice. */
    musicFile: java.io.File? = null,
    musicVolume: Float = 0f,
    /** False: the cut for watching, which ends on the code with no closing line and no end card. */
    promo: Boolean = true,
    /** The cut for watching: the last moments fade into the first frame, so the loop's seam is not seen and the video is watched again. */
    private val loop: Boolean = false
) : VoicedVideo {
    val events: List<ForgotEvent> = ForgotTimeline.build(script, howtoMs, promo) { i, l ->
        voice?.get(i)?.let { it.size * 1000L / FPS } ?: StudioCopy.estimateMs(l.text)
    }
    override val width: Int get() = W
    override val height: Int get() = H
    override val totalMs: Long = ForgotTimeline.totalMs(events)
    private val blinks = MascotMotion.Blinks(totalMs)
    override val voiceStarts: List<Pair<Int, Long>> = events.filter { it.line != null }.map { it.lineIndex to it.startMs }

    /** The music, when there is one: under the whole video, stepping back while Karalak is voiced (the same mix as "Gerçek Olsaydı"), fading out at the end. */
    override val sounds: List<ClipSound> = if (musicFile == null || musicVolume <= 0f) emptyList() else {
        val voices = ForgotTimeline.voiceRanges(events) { i -> voice?.get(i)?.let { it.size * 1000L / FPS } }
        listOf(ClipSound(musicFile, 0L, totalMs, musicVolume.coerceAtMost(RealMix.MAX_VOLUME), shape = { ms -> RealMix.gainAt(ms, totalMs, voices, null) }))
    }

    private val text = TextPainter()
    private val revealStarts = HashMap<Int, LongArray>()
    private fun startsOf(index: Int, line: String, spokenMs: Long): LongArray = revealStarts.getOrPut(index) {
        Reveal.charStarts(line, wordTimes?.get(index), if (voice?.get(index) != null) spokenMs else 0L)
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ink = StrokeReplay.inkPaint()
    private val replay = StrokeReplay(drawing.strokes)
    private val src = Rect()
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = C.WHITE }
    private val circle = Path()

    /** The end card with the phone, when there is a how-to video to play in it; otherwise the closing keeps its own plain card. */
    private val phoneCard = if (howto != null && howtoMs > 0) assets.picture(StudioFiles.REAL_END_CARD_PHONE) else null

    /** The template picture, 841 × 1870; the places below are its panels' insides, measured on it and scaled to the video. */
    private val template = assets.picture(StudioFiles.FORGOT_TEMPLATE)
    private val rewardFrame = assets.picture(StudioFiles.REWARD_FRAME)

    /**
     * The title banner's free inside, measured on the template (its pencil and blue line take the right end, so the empty
     * part is centred left of the pill's middle): centre (515.5, 384.5), 633 wide.
     */
    private val bannerText = RectF(199f, 318f, 832f, 451f)

    /** The big board: the drawing, the countdown and the code. */
    private val board = RectF(87f, 629f, 989f, 1490f)

    /** The square Karalak stands in (centre 227.9, 1780.1). */
    private val tile = RectF(65f, 1628f, 390f, 1933f)

    /**
     * The speech bubble's oval, measured on the template without its tail: centre (718.5, 1776.3), 572 × 293. The words keep to
     * the rectangle that fits inside that oval (82% of its width, 57% of its height) and are centred on it.
     */
    private val bubbleText = RectF(484f, 1692f, 953f, 1860f)

    override fun draw(canvas: Canvas, t: Long) {
        drawScene(canvas, t)
        if (!loop || totalMs <= LOOP_FADE_MS * 2) return
        // over the video's last moments the first frame comes in over the last, so when it starts again nothing jumps
        val toEnd = totalMs - t
        if (toEnd >= LOOP_FADE_MS) return
        val a = Ease.inOut(1f - toEnd.toFloat() / LOOP_FADE_MS).coerceIn(0f, 1f)
        canvas.saveLayerAlpha(0f, 0f, W.toFloat(), H.toFloat(), (a * 255).toInt())
        drawScene(canvas, 0L)
        canvas.restore()
    }

    private fun drawScene(canvas: Canvas, t: Long) {
        canvas.drawColor(C.CREAM)
        val e = ForgotTimeline.at(events, t)
        val spoken = e.line?.let { l -> voice?.get(e.lineIndex)?.let { it.size * 1000L / FPS } ?: StudioCopy.estimateMs(l.text) } ?: 0L
        val speaking = e.line != null && t - e.startMs < spoken
        if (e.phase == ForgotPhase.Outro) {
            if (phoneCard != null) {
                drawPhoneEnd(canvas, phoneCard, e, t)
            } else {
                // no how-to video to play: the closing keeps its own plain card, laid out for 1080 × 1920 and centred
                canvas.save()
                canvas.translate(0f, TOP_PAD)
                drawEndCard(canvas, e, t)
                canvas.restore()
            }
            return
        }
        template?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, W.toFloat(), H.toFloat()), fill) }

        drawBanner(canvas)
        drawMascotTile(canvas, e, speaking, t)
        e.line?.let { l ->
            text.reveal(
                canvas, l.text, startsOf(e.lineIndex, l.text, spoken), t - e.startMs, bubbleText.centerX(), bubbleText.centerY(),
                bubbleText.width().toInt(), subtitleSize(l.text), 3, assets.display, Lettering.plain(C.INK), balanced = true, ink = true
            )
        }
        when (e.phase) {
            ForgotPhase.Hook -> drawDrawing(canvas, e.drawFrom + (e.drawTo - e.drawFrom) * Ease.inOut(e.progress(t)), 1f, 0L)
            ForgotPhase.Draw -> drawDrawing(canvas, e.drawFrom + (e.drawTo - e.drawFrom) * Ease.inOut(e.progress(t)), 1f, 0L)
            ForgotPhase.Guess -> drawDrawing(canvas, e.drawTo, 1f, 0L)
            // the question over the finished drawing: nothing but Karalak asking, the blanks and the prize stay
            ForgotPhase.Countdown -> drawDrawing(canvas, 1f, 1f, 0L)
            // the drawing is taken back stroke by stroke (drawn in reverse), and then the code comes up on the clear board
            ForgotPhase.Code -> {
                val local = t - e.startMs
                if (local < ForgotTimeline.ERASE_MS) drawDrawing(canvas, 1f - Ease.inOut(local.toFloat() / ForgotTimeline.ERASE_MS), 1f, 0L)
                else drawCode(canvas, e, t)
            }
            ForgotPhase.Outro -> Unit
        }
        // the prize frame stands on the board's lower edge all through; the word's blanks only while the drawing is shown
        if (e.phase != ForgotPhase.Code || t - e.startMs < ForgotTimeline.ERASE_MS) drawLetterSlots(canvas, board.centerX(), board.width() - 100f)
        drawRewardFrame(canvas)
        fill.color = C.CARD_EDGE
        canvas.drawRect(0f, H - 10f, W.toFloat(), H.toFloat(), fill)
        fill.color = C.ORANGE
        canvas.drawRect(0f, H - 10f, W * (t.toFloat() / totalMs).coerceIn(0f, 1f), H.toFloat(), fill)
    }

    /**
     * The closing on the game's end card: it opens out of the last frame in a growing circle, the how-to video plays in the
     * phone's screen once the card has opened and holds its last frame, and Karalak's closing line is only said (no subtitle,
     * the card has its own words).
     */
    private fun drawPhoneEnd(canvas: Canvas, card: Bitmap, e: ForgotEvent, t: Long) {
        val local = t - e.startMs
        val open = Ease.out((local.toFloat() / END_OPEN).coerceIn(0f, 1f))
        // what the circle opens over: the frame before it
        if (open < 1f && e.startMs > 0) draw(canvas, e.startMs - 1)
        val cx = W / 2f
        val cy = H / 2f
        val r = open * hypot(cx, cy)
        circle.reset()
        circle.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(circle)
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
        canvas.restore()
        edge.strokeWidth = 10f * (1f - open)
        if (edge.strokeWidth > 0.5f) canvas.drawCircle(cx, cy, r, edge)
    }

    /** Fills [dst] with [bmp], cropped to its shape. */
    private fun cover(canvas: Canvas, bmp: Bitmap, dst: RectF) {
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
        canvas.drawBitmap(bmp, src, dst, fill)
    }

    private fun level(e: ForgotEvent, t: Long, speaking: Boolean): Float {
        if (!speaking) return 0f
        val local = t - e.startMs
        val env = voice?.get(e.lineIndex)
        if (env != null) {
            val i = (local * FPS / 1000).toInt()
            return if (i in env.indices) env[i] else 0f
        }
        return (0.55f + 0.45f * sin(local / 55.0).toFloat()).coerceIn(0f, 1f) * if ((local / 260) % 4 == 3L) 0.2f else 1f
    }

    // ---- the banner and Karalak's square

    /**
     * The title, centred in the banner's opening on its letters (their ink, as large as fits [bannerText]'s width, 74 at most).
     * The dots over Ö and Ü are no part of what the eye centres, so the capitals' body is centred vertically and the dots stand above it.
     */
    private fun drawBanner(canvas: Canvas) {
        val (size, cy) = bannerFit
        text.draw(canvas, ForgotCopy.TITLE, bannerText.centerX(), cy, BANNER_MEASURE_W, size, 1, assets.display, C.ORANGE_DARK, ink = true)
    }

    /** The title's size and the centre line it is drawn on, worked out once: the same for every frame. */
    private val bannerFit: Pair<Float, Float> by lazy {
        val title = ForgotCopy.TITLE
        var size = BANNER_SIZE
        while (size > 20f && text.measureInk(title, BANNER_MEASURE_W, size, 1, assets.display, C.ORANGE_DARK).first > bannerText.width()) size -= 0.5f
        val full = text.measureInk(title, BANNER_MEASURE_W, size, 1, assets.display, C.ORANGE_DARK).second
        val body = text.measureInk(ForgotCopy.TITLE_BODY, BANNER_MEASURE_W, size, 1, assets.display, C.ORANGE_DARK).second
        // the ink box is centred by [draw]; moving it up by half the dots' height puts the capitals' body on the centre
        size to (bannerText.centerY() - (full - body) / 2f)
    }

    private fun drawMascotTile(canvas: Canvas, e: ForgotEvent, speaking: Boolean, t: Long) {
        if (speaking) {
            line.color = C.ORANGE
            line.strokeWidth = 9f
            canvas.drawRoundRect(tile, 44f, 44f, line)
        }
        canvas.save()
        canvas.clipRect(tile.left + 4f, tile.top + 4f, tile.right - 4f, tile.bottom - 4f)
        drawMascot(canvas, RectF(tile.left + 14f, tile.top + 14f, tile.right - 14f, tile.bottom - 14f), t, lively = e.phase == ForgotPhase.Hook)
        canvas.restore()
    }

    // ---- Karalak himself: every frame is worked out from the time alone (see MascotMotion)

    private fun spokenAt(e: ForgotEvent, t: Long): Boolean {
        val l = e.line ?: return false
        val spoken = voice?.get(e.lineIndex)?.let { it.size * 1000L / FPS } ?: StudioCopy.estimateMs(l.text)
        return t - e.startMs < spoken
    }

    private fun voiceLevelAt(t: Long): Float {
        if (t < 0L) return 0f
        val e = ForgotTimeline.at(events, t)
        return level(e, t, spokenAt(e, t))
    }

    private fun emotionAt(t: Long): MascotEmotion {
        val e = ForgotTimeline.at(events, t.coerceAtLeast(0L))
        return e.line?.emotion ?: when (e.phase) {
            ForgotPhase.Countdown -> MascotEmotion.Suspicious
            ForgotPhase.Outro -> MascotEmotion.Point
            else -> MascotEmotion.Thinking
        }
    }

    private fun poseAt(t: Long): MascotMotion.Pose {
        val e = ForgotTimeline.at(events, t.coerceAtLeast(0L))
        val blinking = blinks.isBlinking(t)
        val mouth = if (spokenAt(e, t)) {
            val l = MascotMotion.mouthLevel(t, ::voiceLevelAt)
            if (blinking) blinkMouthFor(l) else mouthFor(l)
        } else if (blinking) MouthState.Blink else MouthState.Closed
        return MascotMotion.Pose(emotionAt(t), mouth)
    }

    /**
     * Karalak at [t] in [box]: the picture for his pose, melting from the one before when it just changed; swaying,
     * squashing and stretching with his voice about his feet; a little hop when his mood changes. [lively]: the opening,
     * where he bounces in and hops along with his first words.
     */
    private fun drawMascot(canvas: Canvas, box: RectF, t: Long, lively: Boolean = false) {
        val pose = poseAt(t)
        val bmp = sprites.frame(pose.emotion, pose.mouth) ?: sprites.fallback ?: return
        val usesSprites = sprites.count > 0
        val e = ForgotTimeline.at(events, t.coerceAtLeast(0L))
        val speaking = spokenAt(e, t)
        val level = if (speaking) MascotMotion.mouthLevel(t, ::voiceLevelAt) else 0f

        val change = if (usesSprites) MascotMotion.lastChange(t, MascotMotion.MOOD_FADE_MS, ::poseAt) else null
        val from = change?.let { c ->
            val p = c.sinceMs.toFloat() / MascotMotion.fadeMs(c.from, pose)
            if (p >= 1f) null else sprites.frame(c.from.emotion, c.from.mouth)?.takeIf { it !== bmp }?.let { it to MascotMotion.crossfade(p) }
        }
        val (hopY, hopScale) = MascotMotion.moodHop(MascotMotion.lastMoodChange(t, MascotMotion.MOOD_HOP_MS, ::emotionAt))
        val body = MascotMotion.body(t, level, speaking)

        // opening the video: Karalak hops with his voice, bouncing in from slightly small, so he starts energetic
        val hop = if (lively) abs(sin(t / 190.0)).toFloat() * 14f else 0f
        val bob = level * (if (usesSprites) 5f else 14f) + hop + hopY
        val pop = if (lively && t < POP_MS) 0.82f + 0.18f * Ease.backOut(t.toFloat() / POP_MS) else 1f
        val breathe = (1f + 0.012f * sin(t / 520.0).toFloat()) * pop * hopScale

        val scale = min(box.width() / bmp.width, box.height() / bmp.height)
        val feetX = box.centerX()
        val feetY = box.centerY() + bmp.height * scale / 2f - bob
        canvas.save()
        canvas.rotate(body.tiltDeg, feetX, feetY)
        canvas.scale(breathe * body.scaleX, breathe * body.scaleY, feetX, feetY)
        if (from != null) {
            val (old, alphas) = from
            drawSprite(canvas, old, box, bob, alphas.first)
            drawSprite(canvas, bmp, box, bob, alphas.second)
        } else {
            drawSprite(canvas, bmp, box, bob, 1f)
        }
        canvas.restore()
    }

    /** [bmp] fitted and centred in [box] (it is the square's middle that is Karalak's, not its floor), raised by [bob]. */
    private fun drawSprite(canvas: Canvas, bmp: android.graphics.Bitmap, box: RectF, bob: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val scale = min(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val dst = RectF(box.centerX() - w / 2f, box.centerY() - h / 2f - bob, box.centerX() + w / 2f, box.centerY() + h / 2f - bob)
        fill.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawBitmap(bmp, null, dst, fill)
        fill.alpha = 255
    }

    /**
     * One line per letter of the drawing's word, as many as it has (words apart by a wider gap): the viewer sees how long the
     * answer is from the first frame. Centred on [cx] in [width]; the lines shrink together when the word is too long for it.
     */
    private fun drawLetterSlots(canvas: Canvas, cx: Float, width: Float) {
        val letters = script.word.trim()
        if (letters.none { !it.isWhitespace() }) return
        val gap = 12f
        val wordGap = 40f
        val n = letters.count { !it.isWhitespace() }
        val gaps = letters.zipWithNext().count { (a, b) -> !a.isWhitespace() && !b.isWhitespace() } * gap + letters.count { it.isWhitespace() } * wordGap
        val w = ((width - gaps) / n).coerceIn(14f, 56f)
        val total = n * w + gaps
        val y = board.top + SLOT_Y
        var x = cx - total / 2f
        val slotLetters = script.slotLetters
        var slot = 0
        letters.forEachIndexed { i, ch ->
            if (ch.isWhitespace()) { x += wordGap; return@forEachIndexed }
            line.color = C.MUTED
            line.strokeWidth = 9f
            line.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(x, y, x + w, y, line)
            // a line the maker picked has its letter on it
            if (slot in script.revealed) {
                val size = (w * 1.5f).coerceIn(34f, 74f)
                text.draw(canvas, slotLetters[slot].toString(), x + w / 2f, y - size * 0.55f, (w * 1.6f).toInt(), size, 1, assets.display, C.INK, ink = true)
            }
            slot++
            x += w
            if (i + 1 < letters.length && !letters[i + 1].isWhitespace()) x += gap
        }
        line.strokeCap = Paint.Cap.BUTT
    }

    /**
     * "Ödül: 500 altın" in the painted gold frame (reward_frame), at the board's bottom: the frame is [REWARD_W] wide and sits
     * on the board's lower edge; the words are centred on the middle of its purple field, the dots over the Ö not counted.
     * Nothing is drawn when the code gives nothing.
     */
    private fun drawRewardFrame(canvas: Canvas) {
        val frame = rewardFrame ?: return
        val reward = script.reward.takeIf { it.isNotBlank() } ?: return
        val w = REWARD_W
        val h = w * frame.height / frame.width
        val left = board.centerX() - w / 2f
        // it straddles the board's lower edge (the purple field a little below it), so it takes next to nothing of the drawing's room
        val top = board.bottom + REWARD_DROP - h * (FIELD_T + FIELD_B) / 2f
        canvas.drawBitmap(frame, null, RectF(left, top, left + w, top + h), fill)
        // the purple field, as shares of the picture (measured on it)
        val field = RectF(left + w * FIELD_L, top + h * FIELD_T, left + w * FIELD_R, top + h * FIELD_B)
        val label = "${ForgotCopy.REWARD_LABEL} $reward"
        val room = (field.width() - 56f).toInt()
        // one line while it stays readable (34 or more); a long prize (chest + XP + gold) goes on two lines instead of shrinking
        var size = 46f
        while (size > 34f && text.measureInk(label, 1000, size, 1, assets.display, C.WHITE).first > room) size -= 1f
        val two = text.measureInk(label, 1000, size, 1, assets.display, C.WHITE).first > room
        val lines = if (two) 2 else 1
        val width = if (two) room else 1000
        if (two) {
            size = 38f
            while (size > 22f && text.measureInk(label, width, size, 2, assets.display, C.WHITE, balanced = true).let { it.first > room || it.second > field.height() - 18f }) size -= 1f
        }
        val full = text.measureInk(label, width, size, lines, assets.display, C.WHITE, balanced = two).second
        val body = text.measureInk(label.replace('Ö', 'O'), width, size, lines, assets.display, C.WHITE, balanced = two).second
        text.draw(canvas, label, field.centerX(), field.centerY() - (full - body) / 2f, width, size, lines, assets.display, C.WHITE, balanced = two, ink = true)
    }

    // ---- the board in the middle

    /** The drawing on the board, [fraction] of it drawn; [bobMs] > 0 gives a slow push-in while it stands. */
    private fun drawDrawing(canvas: Canvas, fraction: Float, alpha: Float, bobMs: Long) {
        val box = RectF(board.left + 30f, board.top + DRAWING_TOP, board.right - 30f, board.bottom - 130f)
        val zoom = 1f + 0.02f * min(1f, bobMs / 3_000f)
        canvas.save()
        canvas.scale(zoom, zoom, box.centerX(), box.centerY())
        ink.alpha = (alpha * 255).toInt()
        replay.draw(canvas, box, fraction, ink)
        ink.alpha = 255
        canvas.restore()
    }

    /** The letters' height of [text] as it is drawn with ink centering (see [TextPainter.measureInk]). */
    private fun inkHeight(line: String, width: Int, size: Float, maxLines: Int, face: android.graphics.Typeface) =
        text.measureInk(line, width, size, maxLines, face, C.INK).second

    /** The biggest subtitle size (50 down to 30) whose letters fit the oval's rectangle, [SUBTITLE_LINES] lines at most. */
    private fun subtitleSize(line: String): Float = subtitleSizes.getOrPut(line) {
        var size = 50f
        while (size > 30f) {
            val (w, h) = text.measureInk(line, bubbleText.width().toInt(), size, SUBTITLE_LINES, assets.display, C.INK, balanced = true)
            if (w <= bubbleText.width() && h <= bubbleText.height()) break
            size -= 2f
        }
        size
    }
    private val subtitleSizes = HashMap<String, Float>()

    /**
     * The code screen on the board, top to bottom: what it is (the title and the line under it), the code (empty boxes, one
     * per letter, when the answer is the code, the first one showing its letter when that is wanted; the letters dropping in
     * when it is written out), how many may win it as one chip, where to type it ("Karalak uygulamasında" and three numbered
     * steps), and two closing lines that ask for the comment, the like and the share. No date: the video is watched for days.
     * The prize is the gold frame on the board's lower edge, drawn with every scene. Everything is stacked and the stack is
     * centred in the room the frame leaves; it shrinks as a whole when it would not fit.
     */
    private fun drawCode(canvas: Canvas, e: ForgotEvent, t: Long) {
        // the code comes up once the drawing has been taken back (ForgotTimeline.ERASE_MS from the scene's start)
        val local = t - e.startMs - ForgotTimeline.ERASE_MS
        val a = Ease.out(min(1f, local.coerceAtLeast(0L) / CODE_FADE_MS))
        val word = script.mode == ForgotMode.Word
        val cx = board.centerX()
        val code = script.code
        val style = script.style
        val title = style.codeTitle(word)
        val explain = style.explain(word)
        val chips = ForgotCopy.limitChips(script.uses)
        val cta = style.cta
        val appLine = ForgotCopy.APP_LINE

        val per = ForgotCopy.rowSize(code.length)
        val rows = if (code.isEmpty()) 0 else (code.length + per - 1) / per
        val cell0 = min(CELL_MAX, (board.width() - 100f) / per - 8f).coerceAtLeast(40f)
        val boxes0 = if (code.isEmpty()) 0f else rows * cell0 * 1.2f + (rows - 1) * BOX_ROW_GAP
        // every line is shrunk to its width first, so one long wording never breaks into two lines
        val sTitle = fitSize(title, LINE_W, 76f, assets.display)
        val sExplain = fitSize(explain, LINE_W, 46f, assets.body)
        val sApp = fitSize(appLine, LINE_W, 36f, assets.body)
        val sCta1 = cta.getOrNull(0)?.let { fitSize(it, LINE_W, 48f, assets.display) } ?: 0f
        val sCta2 = cta.getOrNull(1)?.let { fitSize(it, LINE_W, 40f, assets.body) } ?: 0f
        val hTitle = inkHeight(title, LINE_W, sTitle, 1, assets.display)
        val hExplain = inkHeight(explain, LINE_W, sExplain, 1, assets.body)
        val hChips = if (chips.isEmpty()) 0f else CHIP_H
        val hApp = inkHeight(appLine, LINE_W, sApp, 1, assets.body)
        val hCta1 = cta.getOrNull(0)?.let { inkHeight(it, LINE_W, sCta1, 1, assets.display) } ?: 0f
        val hCta2 = cta.getOrNull(1)?.let { inkHeight(it, LINE_W, sCta2, 1, assets.body) } ?: 0f
        val gTitle = 20f
        val gExplain = 40f
        val gBoxes = 44f
        val gChips = if (chips.isNotEmpty()) 34f else 0f
        val gApp = 14f
        val gSteps = if (hCta1 > 0f) 44f else 0f
        val gCta = if (hCta2 > 0f) 12f else 0f
        val total = hTitle + gTitle + hExplain + gExplain + boxes0 + gBoxes + hChips + gChips + hApp + gApp + STEP_D + gSteps + hCta1 + gCta + hCta2
        // the whole stack shrinks together when it is taller than the room the prize frame leaves it (it stands on the lower edge)
        val roomTop = board.top + 30f
        val roomBottom = board.bottom - CODE_FRAME_ROOM
        val k = min(1f, (roomBottom - roomTop) / total)

        var y = (roomTop + roomBottom) / 2f - total * k / 2f
        fun put(txt: String, h: Float, size: Float, face: android.graphics.Typeface, color: Int) {
            text.draw(canvas, txt, cx, y + h * k / 2f, LINE_W, size * k, 1, face, color, alpha = a, ink = true)
            y += h * k
        }
        put(title, hTitle, sTitle, assets.display, C.ORANGE_DARK)
        y += gTitle * k
        put(explain, hExplain, sExplain, assets.body, C.MUTED)
        y += gExplain * k
        val shown = if (word) 0 else (code.length * Ease.out(min(1f, (local - 250f).coerceAtLeast(0f) / 900f))).toInt().coerceAtMost(code.length)
        drawBoxes(canvas, code, shown, word, script.showFirstLetter, script.revealed, y, cell0 * k, BOX_ROW_GAP * k, a)
        y += (boxes0 + gBoxes) * k
        if (chips.isNotEmpty()) {
            drawLimitChips(canvas, chips, y, k, a)
            y += (hChips + gChips) * k
        }
        put(appLine, hApp, sApp, assets.body, C.MUTED)
        y += gApp * k
        drawSteps(canvas, style.steps, y, k, a)
        y += (STEP_D + gSteps) * k
        cta.getOrNull(0)?.let { put(it, hCta1, sCta1, assets.display, C.ORANGE_DARK) }
        y += gCta * k
        cta.getOrNull(1)?.let { put(it, hCta2, sCta2, assets.body, C.INK) }
    }

    /** The biggest size up to [size] at which [text] fits [width] on one line (not under 60% of [size]); remembered. */
    private fun fitSize(line: String, width: Int, size: Float, face: android.graphics.Typeface): Float = fitSizes.getOrPut("$line|$width|$size|${face.hashCode()}") {
        var s = size
        while (s > size * 0.6f && text.measureInk(line, 4000, s, 1, face, C.INK).first > width) s -= 2f
        s
    }
    private val fitSizes = HashMap<String, Float>()

    /**
     * "İlk 100 kişi kazanır!" as a chip with a small picture of a person, centred as a row; the row shrinks to the board's width when the words are long. [top] is where the row starts, [k] the
     * code screen's own shrink.
     */
    private fun drawLimitChips(canvas: Canvas, chips: List<ForgotCopy.LimitChip>, top: Float, k: Float, alpha: Float) {
        val avail = board.width() - 60f
        fun textW(c: ForgotCopy.LimitChip, sc: Float) = text.measureInk(c.text, 1000, CHIP_TEXT * sc, 1, assets.display, C.INK).first
        fun width(c: ForgotCopy.LimitChip, sc: Float) = (22f + 30f + 12f + 26f) * sc + textW(c, sc)
        var sc = k
        val gap = 16f
        val total = chips.sumOf { width(it, sc).toDouble() }.toFloat() + gap * sc * (chips.size - 1)
        if (total > avail) sc *= avail / total
        val row = chips.sumOf { width(it, sc).toDouble() }.toFloat() + gap * sc * (chips.size - 1)
        val h = CHIP_H * sc
        val cy = top + CHIP_H * k / 2f
        var x = board.centerX() - row / 2f
        chips.forEach { c ->
            val w = width(c, sc)
            fill.color = C.CREAM_DEEP
            fill.alpha = (255 * alpha).toInt()
            canvas.drawRoundRect(RectF(x, cy - h / 2f, x + w, cy + h / 2f), h / 2f, h / 2f, fill)
            val ix = x + (22f + 15f) * sc
            drawPerson(canvas, ix, cy, sc, alpha)
            val tw = textW(c, sc)
            text.draw(canvas, c.text, x + (22f + 30f + 12f) * sc + tw / 2f, cy, (tw + 40f).toInt(), CHIP_TEXT * sc, 1, assets.display, C.INK, alpha = alpha, ink = true)
            x += w + gap * sc
        }
        fill.alpha = 255
    }

    /** A head and shoulders, [sc] times its natural size, centred on ([cx], [cy]). */
    private fun drawPerson(canvas: Canvas, cx: Float, cy: Float, sc: Float, alpha: Float) {
        fill.color = C.ORANGE_DARK
        fill.alpha = (255 * alpha).toInt()
        canvas.drawCircle(cx, cy - 8f * sc, 7.5f * sc, fill)
        canvas.drawArc(RectF(cx - 13f * sc, cy + 1f * sc, cx + 13f * sc, cy + 27f * sc), 180f, 180f, true, fill)
        fill.alpha = 255
    }

    /**
     * The steps for typing the code as a row: a numbered orange circle and its words, a "›" between them, centred; the row
     * shrinks to the board's width when the words are long. [top] is where the row starts.
     */
    private fun drawSteps(canvas: Canvas, steps: List<String>, top: Float, k: Float, alpha: Float) {
        if (steps.isEmpty()) return
        val avail = board.width() - 60f
        val sep = 40f
        fun labelW(s: String, sc: Float) = text.measureInk(s, 1000, STEP_TEXT * sc, 1, assets.body, C.INK).first
        fun width(s: String, sc: Float) = (STEP_D + 12f) * sc + labelW(s, sc)
        var sc = k
        val total = steps.sumOf { width(it, sc).toDouble() }.toFloat() + sep * sc * (steps.size - 1)
        if (total > avail) sc *= avail / total
        val row = steps.sumOf { width(it, sc).toDouble() }.toFloat() + sep * sc * (steps.size - 1)
        val cy = top + STEP_D * k / 2f
        var x = board.centerX() - row / 2f
        steps.forEachIndexed { i, label ->
            val d = STEP_D * sc
            fill.color = C.ORANGE
            fill.alpha = (255 * alpha).toInt()
            canvas.drawCircle(x + d / 2f, cy, d / 2f, fill)
            fill.alpha = 255
            text.draw(canvas, "${i + 1}", x + d / 2f, cy, d.toInt(), 32f * sc, 1, assets.display, C.WHITE, alpha = alpha, ink = true)
            val lw = labelW(label, sc)
            text.draw(canvas, label, x + d + 12f * sc + lw / 2f, cy, (lw + 40f).toInt(), STEP_TEXT * sc, 1, assets.body, C.INK, alpha = alpha, ink = true)
            x += width(label, sc)
            if (i < steps.lastIndex) {
                text.draw(canvas, "›", x + sep * sc / 2f, cy - 2f * sc, (sep * sc).toInt(), 44f * sc, 1, assets.display, C.MUTED, alpha = alpha, ink = true)
                x += sep * sc
            }
        }
    }

    /** The code as one box a character, in rows of [ForgotCopy.rowSize] boxes, the block starting at [top]; each letter centred in its box. */
    private fun drawBoxes(canvas: Canvas, code: String, shown: Int, hidden: Boolean, firstLetter: Boolean, revealed: Set<Int>, top: Float, cell: Float, rowGap: Float, alpha: Float) {
        if (code.isEmpty()) return
        val gap = 8f
        var index = 0
        code.chunked(ForgotCopy.rowSize(code.length)).forEachIndexed { r, row ->
            val rowW = row.length * (cell + gap) - gap
            val boxTop = top + r * (cell * 1.2f + rowGap)
            row.forEachIndexed { i, ch ->
                val x = board.centerX() - rowW / 2f + i * (cell + gap)
                val box = RectF(x, boxTop, x + cell, boxTop + cell * 1.2f)
                // in the answer-is-the-code mode a box may show its letter, as a hint: the first one when that is wanted, and the ones picked among the letter lines
                val hint = hidden && ((firstLetter && index == 0) || index in revealed)
                val on = index < shown || hint
                fill.color = if (on) 0xFFFFE8CC.toInt() else C.CREAM_DEEP
                fill.alpha = (255 * alpha).toInt()
                canvas.drawRoundRect(box, 16f, 16f, fill)
                fill.alpha = 255
                line.color = if (on) C.ORANGE else C.CARD_EDGE
                line.strokeWidth = if (on) 5f else 3f
                canvas.drawRoundRect(box, 16f, 16f, line)
                if (on && (!hidden || hint)) text.draw(canvas, ch.toString(), box.centerX(), box.centerY(), cell.toInt(), cell * 0.8f, 1, assets.display, C.INK, ink = true)
                index++
            }
        }
    }

    // ---- the closing card

    private fun drawEndCard(canvas: Canvas, e: ForgotEvent, t: Long) {
        val a = Ease.out(min(1f, e.progress(t) * 4f))
        fill.color = C.CREAM
        fill.alpha = (a * 255).toInt()
        canvas.drawRect(0f, 0f, W.toFloat(), H.toFloat(), fill)
        fill.alpha = 255
        if (a < 0.6f) return
        canvas.save()
        canvas.translate(0f, (1f - a) * 60f)
        drawMascot(canvas, RectF(240f, 170f, 840f, 820f), t)
        text.draw(canvas, "Sen de katıl!", 540f, 900f, 960, 76f, 1, assets.display, C.INK)
        e.line?.let { l ->
            val spoken = voice?.get(e.lineIndex)?.let { it.size * 1000L / FPS } ?: StudioCopy.estimateMs(l.text)
            text.reveal(canvas, l.text, startsOf(e.lineIndex, l.text, spoken), t - e.startMs, 540f, 1040f, 960, 48f, 2, assets.display, Lettering.plain(C.ORANGE_DARK))
        }
        fill.color = C.ORANGE
        val cta = RectF(140f, 1170f, 940f, 1300f)
        canvas.drawRoundRect(cta, 65f, 65f, fill)
        text.draw(canvas, "Google Play'de Karalak'ı indir", cta.centerX(), cta.centerY(), 760, 46f, 1, assets.display, C.WHITE)
        text.draw(canvas, "Kodu uygulamada Ayarlar → Kupon kodu'na yaz", 540f, 1380f, 900, 36f, 1, assets.body, C.INK)
        canvas.restore()
    }

    companion object {
        /** Karalak pops in over the first [POP_MS] of an energetic opening. */
        private const val POP_MS = 380L
        /** How long the end of the cut for watching takes to fade into its first frame. */
        private const val LOOP_FADE_MS = 600L
        const val W = 1080
        /** 9:20, the proportions of a phone's full screen, like "Gerçek Olsaydı". */
        const val H = 2400
        /** What everything but the end card is laid out on: 1080 × 1920, centred in the frame. */
        private const val CONTENT_H = 1920
        private const val TOP_PAD = (H - CONTENT_H) / 2f
        private const val END_OPEN = 560L
        const val FPS = 30
        private const val BOX_ROW_GAP = 24f
        /** The word's letter lines lie this far below the board's top (room above them for a letter), and the drawing starts below them. */
        private const val SLOT_Y = 150f
        private const val DRAWING_TOP = 175f
        private const val BANNER_SIZE = 74f
        /** The prize frame: its width, and how far below the board's lower edge the middle of its purple field lies. */
        private const val REWARD_W = 580f
        private const val REWARD_DROP = 10f
        /** The code screen's chips (height, text size) and numbered steps (circle, text size). */
        private const val CELL_MAX = 112f
        /** How long the code screen takes to fade in once the drawing is gone. */
        private const val CODE_FADE_MS = 400f
        /** The width every line of the code screen is fitted to. */
        private const val LINE_W = 840
        private const val CHIP_H = 84f
        private const val CHIP_TEXT = 44f
        private const val STEP_D = 52f
        private const val STEP_TEXT = 40f
        /** What the code screen keeps free above the board's lower edge for the prize frame's coins. */
        private const val CODE_FRAME_ROOM = 150f
        /** The frame's purple field as shares of the picture (left, top, right, bottom), measured on the picture. */
        private const val FIELD_L = 0.1231f
        private const val FIELD_T = 0.4457f
        private const val FIELD_R = 0.8748f
        private const val FIELD_B = 0.8403f
        /** A layout width wider than the title ever is, so the title is measured and drawn on one line at the size chosen. */
        private const val BANNER_MEASURE_W = 1000
        private const val SUBTITLE_LINES = 3
    }
}
