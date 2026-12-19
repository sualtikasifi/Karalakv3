package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.ClipSound
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Ease
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Lettering
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.STUDIO_FPS
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.TextPainter
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.VoicedVideo
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Pcm
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Placed
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotEmotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotMotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotSprites
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MouthState
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.mouthFor
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Hafıza Testi": the game played in the feed. Under a hook that stays on top from the first frame, a deck is dealt and
 * each drawing turns over with its word stamped under it; after a break in which Karalak tries to make the viewer forget,
 * the same drawings come back in another order with only the letter boxes of their words and a 3-2-1 clock, and each
 * answer lands with a bell; the score ladder asks how many the viewer got, in the comments, and the end runs into the
 * start. Every frame is a function of the time alone (see [MemoryTimeline]).
 *
 * The picture is 1080×1920; everything that must be read stays between y 200 and 1560 and clear of the right edge, where
 * the apps put their own buttons and caption.
 */
class MemoryRenderer(
    private val assets: StudioAssets,
    private val sprites: MascotSprites?,
    private val plan: MemoryPlan,
    /** The voice level of each spoken line, one value per frame (see PcmOps.envelope), when the lines are voiced. */
    private val voice: Map<Int, FloatArray>? = null,
    private val musicFile: File? = null,
    private val musicVolume: Float = RealMix.DEFAULT_VOLUME,
    /** How loud the effects are, 0 (none) to 1. */
    private val sfxVolume: Float = 1f,
    /** Karalak's stand-in when his poses are not on the phone. */
    private val fallbackMascot: Bitmap? = null
) : VoicedVideo {
    private val lines = plan.lines()
    private fun spokenMs(i: Int): Long = voice?.get(i)?.let { it.size * 1000L / STUDIO_FPS } ?: StudioCopy.estimateMs(lines[i].text)

    val timeline = MemoryTimeline(
        plan.count, plan.pace,
        distractMs = spokenMs(MemoryTimeline.LINE_DISTRACT),
        ctaMs = spokenMs(MemoryTimeline.LINE_CTA)
    )
    private val tl = timeline
    private val n = plan.count

    override val width: Int get() = W
    override val height: Int get() = H
    override val totalMs: Long = tl.totalMs
    override val voiceStarts: List<Pair<Int, Long>> = listOf(
        MemoryTimeline.LINE_HOOK to tl.hookAt,
        MemoryTimeline.LINE_DISTRACT to tl.distractAt,
        MemoryTimeline.LINE_CTA to tl.ctaAt
    )

    /** Where each voiced line sounds, for the music to step back under. */
    private val voiceRanges: List<LongRange> = voice?.let { v ->
        voiceStarts.mapNotNull { (i, at) -> v[i]?.let { at..(at + it.size * 1000L / STUDIO_FPS) } }
    }.orEmpty()

    /** The music under the whole video; it loops with the picture, so it keeps up at both ends. */
    override val sounds: List<ClipSound> = if (musicFile == null || musicVolume <= 0f) emptyList() else listOf(
        ClipSound(musicFile, 0L, totalMs, musicVolume.coerceAtMost(RealMix.MAX_VOLUME), shape = { ms -> RealMix.gainAt(ms, totalMs, voiceRanges, null, looped = true) })
    )

    override val synth: List<Placed> by lazy { effects() }

    private val art = MemoryArt.get(assets)
    private val text = AccentText()

    // ---- the score screen's layout: everything under the recap, whose rows depend on the count
    private val recapPerRow = if (n <= 4) n else (n + 1) / 2
    private val recapRows = (n + recapPerRow - 1) / recapPerRow
    private val recapSize = if (recapRows == 1) 200f else 164f
    private val recapStep = recapSize + 64f
    /** The centre of the recap's first row. */
    private val recapTop = if (recapRows == 1) RECAP_Y + 130f else RECAP_Y
    private val ladderTop = recapTop + (recapRows - 1) * recapStep + recapSize / 2 + 84f
    private val ladderBottom = ladderTop + 3 * ROW_H + 36f
    private val benchY = ladderBottom + 50f
    /** The call's centre: under the players' rate when it is shown, under the score otherwise. */
    private val ctaY: Float by lazy {
        val h = text.measure(plan.cta, CTA_W, CTA_SIZE, 2, assets.display, CTA_SPACING).second
        (if (plan.rate != null) benchY + 30f else ladderBottom + 40f) + h / 2
    }
    private val painter = TextPainter()
    private val replays = plan.cards.map { StrokeReplay(it.strokes) }
    private val blinks = MascotMotion.Blinks(totalMs, seed = plan.seed.toInt())
    private val locale = plan.lang.locale

    // ---- paints, made once

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val ink = StrokeReplay.inkPaint()
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val cardRect = RectF(-CARD_HALF, -CARD_HALF, CARD_HALF, CARD_HALF)
    /** A card turned about its upright axis, in perspective (see [perspective]). */
    private val turn = android.graphics.Matrix()
    private val flat = floatArrayOf(-CARD_HALF, -CARD_HALF, CARD_HALF, -CARD_HALF, CARD_HALF, CARD_HALF, -CARD_HALF, CARD_HALF)
    private val turned = FloatArray(8)

    // ---- the whole frame

    override fun draw(canvas: Canvas, t: Long) {
        frame(canvas, t)
        // the end runs into the start: a replay begins without a cut
        val from = totalMs - MemoryTimeline.LOOP_MS
        if (t > from) {
            val a = Ease.inOut(((t - from).toFloat() / MemoryTimeline.LOOP_MS).coerceIn(0f, 1f))
            canvas.saveLayerAlpha(0f, 0f, W.toFloat(), H.toFloat(), (a * 255).toInt())
            frame(canvas, 0L)
            canvas.restore()
        }
    }

    private fun frame(c: Canvas, t: Long) {
        val m = tl.at(t)
        val accent = accentAt(t)
        stage(c, t, accent)
        c.save()
        shake(c, t)
        if (t < tl.encodeStart + 260L) introDeck(c, t)
        if (m.phase == MemoryPhase.Break) breakScene(c, t)
        encodeCards(c, t)
        recallCards(c, t)
        if (m.phase == MemoryPhase.Finale) finale(c, m.localMs)
        recallStamp(c, t)
        c.restore()
        header(c, t, m, accent)
        flash(c, t)
    }

    // ---- the stage: background, coloured glow, drifting doodles

    private fun stage(c: Canvas, t: Long, accent: Int) {
        c.drawBitmap(art.background, 0f, 0f, null)
        val beat = beat(t)
        val r = 760f * (1f + 0.035f * sin(t / 650.0).toFloat() + 0.05f * beat)
        fill.shader = RadialGradient(
            CX, CY, r,
            intArrayOf(MemoryColors.withAlpha(accent, 0.34f + 0.22f * beat), MemoryColors.withAlpha(accent, 0.10f), 0x00000000),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(CX, CY, r, fill)
        fill.shader = null
        // the doodles drift up, slowly, one tile after another
        val tile = MemoryArt.DOODLE_TILE_H.toFloat()
        val offset = -((t * 0.022f) % tile)
        var y = offset
        while (y < H) {
            c.drawBitmap(art.doodles, null, RectF(0f, y, W.toFloat(), y + tile), bitmapPaint.apply { alpha = 255 })
            y += tile
        }
    }

    /** The colour of the part of the test at [t], melting into the next over a quarter second. */
    private fun accentAt(t: Long): Int {
        var prev = MemoryColors.ORANGE
        var cur = MemoryColors.ORANGE
        var since = t
        for ((at, color) in accentChanges) {
            if (at > t) break
            prev = cur; cur = color; since = t - at
        }
        return if (since >= ACCENT_FADE) cur else MemoryColors.mix(prev, cur, since.toFloat() / ACCENT_FADE)
    }

    private val accentChanges: List<Pair<Long, Int>> = buildList {
        add(0L to MemoryColors.ORANGE)
        add(tl.breakStart to MemoryColors.PURPLE)
        for (k in 0 until n) {
            add(tl.askAt(k) to MemoryColors.YELLOW)
            add(tl.answerAt(k) to MemoryColors.GREEN)
        }
        add(tl.finaleStart to MemoryColors.ORANGE)
    }

    /** A swell on every hit (a word landing, an answer, a stamp), fading over a fifth of a second. */
    private fun beat(t: Long): Float {
        var b = 0f
        for (e in hits) {
            val dt = t - e
            if (dt in 0L..600L) b = max(b, exp(-dt / 200f))
        }
        return b
    }

    private val hits: List<Long> = buildList {
        for (i in 0 until n) add(tl.encodeAt(i) + WORD_AT)
        add(tl.recallStart - STAMP_LEAD)
        for (k in 0 until n) add(tl.answerAt(k))
        add(tl.finaleStart)
    }

    /** The whole picture jolts when something heavy lands, and settles at once. */
    private fun shake(c: Canvas, t: Long) {
        var dx = 0f
        var dy = 0f
        for ((at, amp) in jolts) {
            val dt = t - at
            if (dt !in 0L..280L) continue
            val fall = exp(-dt / 70f) * amp
            dx += (sin(dt / 9.0) * fall).toFloat()
            dy += (cos(dt / 13.0) * fall * 0.6f).toFloat()
        }
        if (dx != 0f || dy != 0f) c.translate(dx, dy)
    }

    private val jolts: List<Pair<Long, Float>> = buildList {
        for (i in 0 until n) add(tl.encodeAt(i) + WORD_AT to 7f)
        add(tl.recallStart - STAMP_LEAD to 18f)
        for (k in 0 until n) add(tl.answerAt(k) to 6f)
        add(tl.finaleStart to 10f)
    }

    private fun flash(c: Canvas, t: Long) {
        for ((at, strength) in listOf(tl.recallStart - STAMP_LEAD to 0.5f, tl.finaleStart to 0.32f)) {
            val dt = t - at
            if (dt !in 0L..150L) continue
            fill.color = MemoryColors.withAlpha(MemoryColors.WHITE, strength * (1f - dt / 150f))
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), fill)
        }
    }

    // ---- the header: series tag, hook, phase

    private fun header(c: Canvas, t: Long, m: MemoryMoment, accent: Int) {
        seriesTag(c, t)
        // the hook breathes, barely: alive, never hard to read
        val breathe = 1f + 0.012f * sin(t / 620.0).toFloat()
        c.save()
        c.scale(breathe, breathe, CX, HOOK_Y)
        text.draw(c, plan.hook, CX, HOOK_Y, 960, 76f, 2, assets.display, spacing = 0.84f)
        c.restore()
        phasePill(c, t, m, accent)
    }

    private fun seriesTag(c: Canvas, t: Long) {
        val tag = MemoryCopy.seriesTag(plan.lang, plan.episode)
        label.typeface = assets.display
        label.textSize = 36f
        val tw = label.measureText(tag)
        val logo = assets.logo
        val logoSize = 48f
        val w = tw + 56f + (if (logo != null) logoSize + 12f else 0f)
        val box = RectF(CX - w / 2, TAG_Y - 33f, CX + w / 2, TAG_Y + 33f)
        fill.color = MemoryColors.ORANGE
        fill.setShadowLayer(18f, 0f, 6f, 0x66000000)
        c.drawRoundRect(box, 33f, 33f, fill)
        fill.clearShadowLayer()
        var x = box.left + 28f
        if (logo != null) {
            fill.color = MemoryColors.WHITE
            c.drawCircle(x + logoSize / 2, TAG_Y, logoSize / 2 + 3f, fill)
            c.drawBitmap(logo, null, RectF(x, TAG_Y - logoSize / 2, x + logoSize, TAG_Y + logoSize / 2), bitmapPaint.apply { alpha = 255 })
            x += logoSize + 12f
        }
        label.color = MemoryColors.WHITE
        label.textAlign = Paint.Align.LEFT
        c.drawText(tag, x, TAG_Y + 13f, label)
        label.textAlign = Paint.Align.CENTER
        // a glint runs over the tag now and then
        val cycle = (t % 3_400L) / 3_400f
        if (cycle < 0.22f) sheen(c, box, 33f, cycle / 0.22f)
    }

    /** A band of light sweeping across [box] ([p] 0 → 1). */
    private fun sheen(c: Canvas, box: RectF, radius: Float, p: Float) {
        c.save()
        c.clipPath(Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) })
        val x = box.left - 140f + (box.width() + 280f) * p
        fill.shader = LinearGradient(x - 70f, box.top, x + 70f, box.bottom, intArrayOf(0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawRect(box, fill)
        fill.shader = null
        c.restore()
    }

    private fun phasePill(c: Canvas, t: Long, m: MemoryMoment, accent: Int) {
        val name = MemoryCopy.phase(m.phase, plan.lang)
        label.typeface = assets.display
        label.textSize = 40f
        val tw = label.measureText(name)
        val dot = 9f
        val gap = 10f
        val dotsW = n * dot * 2 + (n - 1) * gap
        val w = tw + 44f + 26f + dotsW + 30f
        // pops a little each time the part changes
        val since = t - phaseStart(m)
        val pop = if (since in 0L..300L) 1.14f - 0.14f * Ease.backOut(since / 300f) else 1f
        c.save()
        c.scale(pop, pop, CX, PHASE_Y)
        val box = RectF(CX - w / 2, PHASE_Y - 31f, CX + w / 2, PHASE_Y + 31f)
        fill.color = accent
        fill.setShadowLayer(16f, 0f, 5f, 0x55000000)
        c.drawRoundRect(box, 31f, 31f, fill)
        fill.clearShadowLayer()
        // dark letters on the light colours, white on the others
        val onLight = luminance(accent) > 0.55f
        val fg = if (onLight) MemoryColors.INK else MemoryColors.WHITE
        label.color = fg
        label.textAlign = Paint.Align.LEFT
        c.drawText(name, box.left + 26f, PHASE_Y + 14f, label)
        label.textAlign = Paint.Align.CENTER
        var x = box.left + 26f + tw + 26f + dot
        for (i in 0 until n) {
            val state = dotState(i, m)
            when (state) {
                DotState.Done -> { fill.color = fg; c.drawCircle(x, PHASE_Y, dot, fill) }
                DotState.Now -> {
                    fill.color = fg
                    val pulse = 1f + 0.25f * (0.5f + 0.5f * sin(t / 110.0).toFloat())
                    c.drawCircle(x, PHASE_Y, dot * pulse, fill)
                }
                DotState.Open -> {
                    stroke.color = MemoryColors.withAlpha(fg, 0.75f)
                    stroke.strokeWidth = 3f
                    c.drawCircle(x, PHASE_Y, dot - 1.5f, stroke)
                }
            }
            x += dot * 2 + gap
        }
        c.restore()
    }

    private enum class DotState { Done, Now, Open }

    private fun dotState(i: Int, m: MemoryMoment): DotState = when (m.phase) {
        MemoryPhase.Intro -> DotState.Open
        MemoryPhase.Encode -> when { i < m.index -> DotState.Done; i == m.index -> DotState.Now; else -> DotState.Open }
        MemoryPhase.Break -> DotState.Done
        MemoryPhase.Recall -> when {
            i < m.index -> DotState.Done
            i == m.index -> if (m.answering) DotState.Done else DotState.Now
            else -> DotState.Open
        }
        MemoryPhase.Finale -> DotState.Done
    }

    private fun phaseStart(m: MemoryMoment): Long = when (m.phase) {
        MemoryPhase.Intro -> -1_000L
        MemoryPhase.Encode -> tl.encodeStart
        MemoryPhase.Break -> tl.breakStart
        MemoryPhase.Recall -> tl.recallStart
        MemoryPhase.Finale -> tl.finaleStart
    }

    // ---- cards

    /** Where a card is: its centre, size, tilt, how far it has turned face up (0 its back, 1 its face) and how solid it is. */
    private class Pose(val x: Float, val y: Float, val scale: Float = 1f, val rot: Float = 0f, val flip: Float = 1f, val alpha: Float = 1f)

    /**
     * Draws a card at [pose]: its shadow on the table, its back or its face (drawn by [face] in the card's own box,
     * ±[CARD_HALF]), turned about its upright axis in perspective, the side turning away a little darker.
     */
    private fun drawCard(c: Canvas, pose: Pose, ghost: Boolean = false, sheenAt: Float = -1f, face: ((Canvas, Float) -> Unit)? = null) {
        val angle = (1f - pose.flip.coerceIn(0f, 1f)) * 180f
        val rad = Math.toRadians(angle.toDouble())
        val sx = abs(cos(rad)).toFloat().coerceAtLeast(0.004f)
        val lift = sin(rad).toFloat()
        val up = angle < 90f
        val a = (pose.alpha.coerceIn(0f, 1f) * 255).toInt()
        c.save()
        c.translate(pose.x, pose.y)
        c.rotate(pose.rot)
        c.scale(pose.scale, pose.scale)
        if (!ghost) {
            // the shadow stays on the table: it narrows with the card and falls away as the card lifts to turn
            c.save()
            c.scale(sx, 1f)
            shadowPaint.alpha = (a * (0.9f - 0.35f * lift)).toInt()
            val pad = MemoryArt.SHADOW_PAD.toFloat()
            c.drawBitmap(art.shadow, -CARD_HALF - pad, -CARD_HALF - pad + 26f + 60f * lift, shadowPaint)
            c.restore()
        }
        if (lift > 0.004f) {
            // edge-on there is nothing to see
            if (!perspective(if (up) rad else rad - PI)) { c.restore(); return }
            c.concat(turn)
        }
        bitmapPaint.alpha = a
        if (up) {
            c.drawBitmap(art.paper, -CARD_HALF, -CARD_HALF, bitmapPaint)
            face?.invoke(c, pose.alpha)
        } else {
            c.drawBitmap(art.back, -CARD_HALF, -CARD_HALF, bitmapPaint)
            if (sheenAt in 0f..1f) sheen(c, cardRect, MemoryArt.CARD_RADIUS, sheenAt)
        }
        if (lift > 0.02f) {
            // light from the front: the edge turning away darkens, the near edge catches a little light
            val dark = MemoryColors.withAlpha(0xFF000000.toInt(), 0.26f * lift * pose.alpha)
            val light = MemoryColors.withAlpha(0xFFFFFFFF.toInt(), 0.10f * lift * pose.alpha)
            val away = if (up) 1f else -1f
            fill.shader = LinearGradient(-CARD_HALF * away, 0f, CARD_HALF * away, 0f, intArrayOf(light, 0x00000000, dark), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(cardRect, MemoryArt.CARD_RADIUS, MemoryArt.CARD_RADIUS, fill)
            fill.shader = null
        }
        bitmapPaint.alpha = 255
        c.restore()
    }

    /**
     * Sets [turn] to the card turned by [rad] about its upright axis and seen from [EYE] away: the side turning away
     * shrinks towards the middle, the near side grows. False when the card is edge-on.
     */
    private fun perspective(rad: Double): Boolean {
        val cos = cos(rad).toFloat()
        if (abs(cos) < 0.01f) return false
        val sin = sin(rad).toFloat()
        val near = EYE / (EYE - CARD_HALF * sin)
        val far = EYE / (EYE + CARD_HALF * sin)
        // left edge (x = -h) comes towards the eye when the card turns this way, the right edge goes away
        turned[0] = -CARD_HALF * cos * near; turned[1] = -CARD_HALF * near
        turned[2] = CARD_HALF * cos * far; turned[3] = -CARD_HALF * far
        turned[4] = CARD_HALF * cos * far; turned[5] = CARD_HALF * far
        turned[6] = -CARD_HALF * cos * near; turned[7] = CARD_HALF * near
        return turn.setPolyToPoly(flat, 0, turned, 0, 4)
    }

    /** A card's face: its category on a tab, the drawing replayed as far as [replay] with a glow at the pen. */
    private fun cardFace(c: Canvas, alpha: Float, index: Int, replay: Float, category: Boolean, glow: Boolean) {
        val card = plan.cards[index]
        if (category && card.category.isNotBlank()) {
            val cat = card.category.uppercase(locale)
            label.typeface = assets.body
            label.textSize = 30f
            val w = label.measureText(cat) + 44f
            val box = RectF(-w / 2, -CARD_HALF + 26f, w / 2, -CARD_HALF + 80f)
            fill.color = MemoryColors.withAlpha(MemoryColors.ORANGE, 0.16f * alpha)
            c.drawRoundRect(box, 27f, 27f, fill)
            label.color = MemoryColors.withAlpha(0xFFB4530C.toInt(), alpha)
            c.drawText(cat, 0f, box.centerY() + 10.5f, label)
        }
        val area = RectF(-CARD_HALF + 46f, -CARD_HALF + 96f, CARD_HALF - 46f, CARD_HALF - 46f)
        ink.color = MemoryColors.INK
        ink.alpha = (alpha * 255).toInt()
        replays[index].draw(c, area, replay, ink, 0.026f)
        if (glow && replay > 0f && replay < 1f) {
            replays[index].tip(area, replay)?.let { p -> penGlow(c, p, alpha) }
        }
    }

    private fun penGlow(c: Canvas, p: PointF, alpha: Float) {
        fill.shader = RadialGradient(p.x, p.y, 34f, intArrayOf(MemoryColors.withAlpha(MemoryColors.ORANGE, 0.85f * alpha), 0x00F97316), null, Shader.TileMode.CLAMP)
        c.drawCircle(p.x, p.y, 34f, fill)
        fill.shader = null
        fill.color = MemoryColors.withAlpha(MemoryColors.WHITE, alpha)
        c.drawCircle(p.x, p.y, 6.5f, fill)
    }

    // ---- the deal (intro)

    /** The deck, face down, fanned under the hook from the first frame; it closes up and the top card turns over. */
    private fun introDeck(c: Canvas, t: Long) {
        val fan = when {
            t < 420L -> 0.55f + 0.45f * Ease.out(t / 420f)
            t < 600L -> 1f
            else -> 1f - Ease.inOut(((t - 600L) / 250f).coerceIn(0f, 1f))
        }
        // once the top card is turning, the rest of the deck drops away behind it
        val gone = ((t - tl.encodeStart) / 220f).coerceIn(0f, 1f)
        val glint = ((t - 220L) / 520f).takeIf { it in 0f..1f } ?: -1f
        for (k in 0 until n) {
            val top = k == n - 1
            if (top && t >= tl.encodeStart) continue
            val d = k - (n - 1) / 2f
            // the deck fans out as wide whatever the count: a long test packs its cards closer
            val step = 4f / max(4, n - 1)
            val pose = Pose(
                x = CX + d * 36f * fan * step,
                y = CY + abs(d) * 12f * fan * step + 110f * Ease.inOut(gone),
                rot = d * 7f * fan * step,
                flip = 0f,
                alpha = 1f - gone
            )
            drawCard(c, pose, sheenAt = if (top) glint else -1f)
        }
    }

    // ---- memorising

    private fun encodeCards(c: Canvas, t: Long) {
        for (i in 0 until n) {
            val u = t - tl.encodeAt(i)
            val pose = encodePose(i, u) ?: continue
            val replay = ((u - REPLAY_FROM).toFloat() / (tl.pace.encodeMs * REPLAY_SHARE)).coerceIn(0f, 1f)
            ghosts(c, pose, encodePose(i, u - 22L), encodePose(i, u - 44L))
            drawCard(c, pose) { cc, a -> cardFace(cc, a, i, replay, category = true, glow = true) }
            if (pose.flip >= 1f && u in 0L until tl.pace.encodeMs) timeBar(c, pose, u)
            wordStamp(c, i, u, pose)
        }
    }

    private fun encodePose(i: Int, u: Long): Pose? {
        val e = tl.pace.encodeMs
        val float = 6f * sin((tl.encodeAt(i) + u) / 420.0).toFloat()
        val tilt = 0.9f * sin((tl.encodeAt(i) + u) / 530.0).toFloat()
        // the first card turns over where the deck was
        if (i == 0) {
            if (u < 0L) return null
        } else if (u < -IN_LEAD) return null
        if (i == n - 1 && u > e) {
            // the last one turns face down and joins the deck for the break
            val q = ((u - e) / 300f)
            if (q > 1f) return null
            val p = Ease.inOut(q)
            return Pose(CX, CY + (DECK_Y - CY) * p, 1f - (1f - DECK_SCALE) * p, tilt * (1 - p), flip = 1f - p)
        }
        if (i < n - 1 && u > e) return null
        // leaving: a whip to the left as the next one comes in
        if (i < n - 1 && u > e - OUT_MS) {
            val q = Ease.out(((u - (e - OUT_MS)).toFloat() / OUT_MS).coerceIn(0f, 1f)) // fast start
            val p = q * q
            return Pose(CX - 1_250f * p, CY + float - 40f * p, 1f, tilt - 14f * p, 1f)
        }
        if (i == 0) {
            val p = (u / 240f).coerceIn(0f, 1f)
            val pop = 1f + 0.06f * sin(PI * p).toFloat()
            return Pose(CX, CY + float * p, pop, tilt * p, flip = Ease.inOut(p))
        }
        // arriving from the right, face down, turning over as it lands
        val p = ((u + IN_LEAD).toFloat() / (IN_LEAD + IN_MS)).coerceIn(0f, 1f)
        val x = CX + 1_150f * (1f - Ease.backOut(p))
        val flip = Ease.inOut(((u - 60L) / 200f).coerceIn(0f, 1f))
        return Pose(x, CY + float, 1f, tilt + 10f * (1f - p), flip)
    }

    /** Copies of a fast card a frame or two behind it, fading: the eye reads a whip, not a jump. */
    private fun ghosts(c: Canvas, now: Pose, a: Pose?, b: Pose?) {
        if (a == null || abs(a.x - now.x) < 30f) return
        b?.let { drawCard(c, Pose(it.x, it.y, it.scale, it.rot, it.flip, 0.14f), ghost = true) }
        drawCard(c, Pose(a.x, a.y, a.scale, a.rot, a.flip, 0.28f), ghost = true)
    }

    /** The time left to look at a card: a bar along its foot, running out. */
    private fun timeBar(c: Canvas, pose: Pose, u: Long) {
        val left = 1f - (u.toFloat() / tl.pace.encodeMs).coerceIn(0f, 1f)
        c.save()
        c.translate(pose.x, pose.y)
        c.rotate(pose.rot)
        val y = CARD_HALF - 26f
        fill.color = 0x1A221E1A
        c.drawRoundRect(RectF(-CARD_HALF + 60f, y - 5f, CARD_HALF - 60f, y + 5f), 5f, 5f, fill)
        fill.color = MemoryColors.ORANGE
        c.drawRoundRect(RectF(-CARD_HALF + 60f, y - 5f, -CARD_HALF + 60f + (CARD - 120f) * left, y + 5f), 5f, 5f, fill)
        c.restore()
    }

    /** The word under a card being memorised: stamped in big with a marker swipe behind it, leaving with the card. */
    private fun wordStamp(c: Canvas, i: Int, u: Long, pose: Pose) {
        if (u < WORD_AT) return
        val word = plan.cards[i].word.uppercase(locale)
        val s = ((u - WORD_AT) / 170f).coerceIn(0f, 1f)
        val scale = 1.7f - 0.7f * Ease.backOut(s)
        val alpha = (s * 1.8f).coerceIn(0f, 1f) * pose.alpha * (if (pose.flip < 1f && u > tl.pace.encodeMs) pose.flip else 1f)
        if (alpha <= 0f) return
        val dx = pose.x - CX
        val size = 116f
        val (tw, th) = text.measure(word, 900, size, 1, assets.display)
        c.save()
        c.translate(CX + dx, WORD_Y)
        c.rotate(-2.5f)
        c.scale(scale, scale)
        // the marker swipe, left to right, under the letters
        val swipe = Ease.out(((u - WORD_AT - 60L) / 150f).coerceIn(0f, 1f))
        if (swipe > 0f) {
            val w = tw + 70f
            fill.color = MemoryColors.withAlpha(MemoryColors.ORANGE, 0.92f * alpha)
            c.drawRoundRect(RectF(-w / 2, -th * 0.30f, -w / 2 + w * swipe, th * 0.36f), 18f, 18f, fill)
        }
        if (alpha < 1f) c.saveLayerAlpha(-600f, -200f, 600f, 200f, (alpha * 255).toInt())
        text.draw(c, word, 0f, 0f, 900, size, 1, assets.display)
        if (alpha < 1f) c.restore()
        c.restore()
    }

    // ---- the break

    private fun breakScene(c: Canvas, t: Long) {
        val u = t - tl.breakStart
        val b = tl.breakMs
        // the deck: the cards seen so far, face down, shuffled round in a ring and gathered again
        val appear = ((u - 180L) / 220f).coerceIn(0f, 1f)
        val leave = ((u - (b - 260L)) / 260f).coerceIn(0f, 1f)
        if (appear > 0f && leave < 1f) {
            val spinFrom = 320L
            val spinTo = b - STAMP_LEAD - 260L
            val s = ((u - spinFrom).toFloat() / (spinTo - spinFrom).coerceAtLeast(1L)).coerceIn(0f, 1f)
            val radius = 230f * sin(PI * s).toFloat()
            val turn = 2.2 * PI * Ease.inOut(s)
            // the clock of the break: a ring around the deck running down
            ring(c, CX, DECK_Y, 330f, 10f, 1f - (u.toFloat() / b).coerceIn(0f, 1f), MemoryColors.PURPLE, appear * (1f - leave))
            for (k in 0 until n) {
                val a = 2 * PI * k / n + turn
                val pose = Pose(
                    x = CX + (cos(a) * radius).toFloat(),
                    y = DECK_Y + (sin(a) * radius * 0.55f).toFloat() - k * 3f,
                    scale = DECK_SCALE * (1f - 0.35f * leave),
                    rot = (a * 180 / PI * 0.18).toFloat() + (k - n / 2f) * 3f,
                    flip = 0f,
                    alpha = appear * (1f - leave)
                )
                drawCard(c, pose)
            }
        }
        // Karalak pops up with a question to get in the way
        val enter = Ease.backOut(((u - 120L) / 380f).coerceIn(0f, 1f))
        val exit = Ease.inOut(((u - (b - STAMP_LEAD - 420L)) / 300f).coerceIn(0f, 1f))
        val shown = (enter * (1f - exit)).coerceIn(0f, 1.2f)
        if (u >= 120L && exit < 1f) {
            val level = voiceLevel(MemoryTimeline.LINE_DISTRACT, t)
            val speaking = level > 0.02f
            mascot(c, t, MASCOT_X, MASCOT_BOTTOM + 700f * (1f - shown), 470f, MascotEmotion.Suspicious, level, speaking)
            val bubbleIn = Ease.backOut(((u - 330L) / 260f).coerceIn(0f, 1f)) * (1f - exit)
            if (bubbleIn > 0f) bubble(c, t, bubbleIn)
        }
    }

    private fun ring(c: Canvas, cx: Float, cy: Float, r: Float, width: Float, left: Float, color: Int, alpha: Float) {
        if (alpha <= 0f) return
        stroke.strokeWidth = width
        stroke.color = MemoryColors.withAlpha(MemoryColors.WHITE, 0.14f * alpha)
        c.drawCircle(cx, cy, r, stroke)
        stroke.color = MemoryColors.withAlpha(color, alpha)
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 360f * left.coerceIn(0f, 1f), false, stroke)
    }

    private fun voiceLevel(line: Int, t: Long): Float {
        val env = voice?.get(line) ?: return 0f
        val start = voiceStarts.first { it.first == line }.second
        fun at(ms: Long): Float {
            val f = ((ms - start) * STUDIO_FPS / 1000L).toInt()
            return if (f in env.indices) env[f] else 0f
        }
        return MascotMotion.mouthLevel(t) { at(it) }
    }

    private fun mascot(c: Canvas, t: Long, cx: Float, bottom: Float, height: Float, emotion: MascotEmotion, level: Float, speaking: Boolean) {
        val mouth = when {
            speaking -> mouthFor(level)
            blinks.isBlinking(t) -> MouthState.Blink
            else -> MouthState.Closed
        }
        val bmp = sprites?.frame(emotion, mouth) ?: sprites?.fallback ?: fallbackMascot ?: return
        val body = MascotMotion.body(t, level, speaking)
        // without his poses the stand-in bobs as he "talks"
        val bob = if (sprites?.ready == true) 0f else 10f * sin(t / 140.0).toFloat() * (if (speaking) 1f else 0.3f)
        val w = height * bmp.width / bmp.height
        c.save()
        c.translate(cx, bottom + bob)
        c.rotate(body.tiltDeg)
        c.scale(body.scaleX, body.scaleY)
        c.drawBitmap(bmp, null, RectF(-w / 2, -height, w / 2, 0f), bitmapPaint.apply { alpha = 255 })
        c.restore()
    }

    /** The speech bubble of the distraction, its words coming in as they are said. */
    private fun bubble(c: Canvas, t: Long, appear: Float) {
        val line = lines[MemoryTimeline.LINE_DISTRACT].text
        val box = RectF(400f, 1_180f, 930f, 1_400f)
        c.save()
        c.scale(appear, appear, box.left, box.bottom)
        fill.color = MemoryColors.WHITE
        fill.setShadowLayer(26f, 0f, 10f, 0x66000000)
        c.drawRoundRect(box, 44f, 44f, fill)
        val tail = Path().apply {
            moveTo(box.left + 60f, box.bottom - 40f)
            lineTo(box.left - 46f, box.bottom + 46f)
            lineTo(box.left + 130f, box.bottom - 6f)
            close()
        }
        c.drawPath(tail, fill)
        fill.clearShadowLayer()
        val spoken = spokenMs(MemoryTimeline.LINE_DISTRACT)
        val per = (spoken / line.length.coerceAtLeast(1)).coerceIn(18L, 70L)
        val starts = LongArray(line.length) { it * per }
        painter.reveal(c, line, starts, t - tl.distractAt, box.centerX(), box.centerY(), (box.width() - 70f).toInt(), 50f, 3, assets.display, Lettering.plain(MemoryColors.INK), spacing = 0.95f)
        c.restore()
    }

    /** "HATIRLA!" slammed down as the break ends, then shrinking away as the first question comes in. */
    private fun recallStamp(c: Canvas, t: Long) {
        val land = tl.recallStart - STAMP_LEAD
        val u = t - (land - 180L)
        if (u < 0L || t > tl.recallStart + 260L) return
        val inP = (u / 180f).coerceIn(0f, 1f)
        val outP = ((t - (tl.recallStart + 60L)) / 200f).coerceIn(0f, 1f)
        val scale = (2.6f - 1.6f * Ease.out(inP)) * (1f - 0.5f * outP)
        val alpha = inP.coerceAtMost(1f) * (1f - outP)
        if (alpha <= 0f) return
        c.save()
        c.translate(CX, DECK_Y)
        c.rotate(-4f)
        c.scale(scale, scale)
        if (alpha < 1f) c.saveLayerAlpha(-700f, -300f, 700f, 300f, (alpha * 255).toInt())
        text.draw(c, "*" + MemoryCopy.recallStamp(plan.lang).uppercase(locale) + "*", 0f, 0f, 1_000, 150f, 1, assets.display, accent = MemoryColors.YELLOW, outline = 26f)
        if (alpha < 1f) c.restore()
        c.restore()
    }

    // ---- remembering

    private fun recallCards(c: Canvas, t: Long) {
        for (k in 0 until n) {
            val u = t - tl.askAt(k)
            val pose = recallPose(k, u) ?: continue
            val i = plan.order[k]
            val answer = u - tl.pace.askMs
            val replay = ((u - 200L) / 320f).coerceIn(0f, 1f)
            ghosts(c, pose, recallPose(k, u - 22L), recallPose(k, u - 44L))
            // the last moments of the question: the card trembles
            val left = tl.pace.askMs - u
            val tremble = if (left in 0L..380L) 1.8f * sin(u / 18.0).toFloat() * (1f - left / 380f) else 0f
            val shown = Pose(pose.x, pose.y, pose.scale, pose.rot + tremble, pose.flip, pose.alpha)
            drawCard(c, shown) { cc, a -> cardFace(cc, a, i, replay, category = false, glow = false) }
            val corner = PointF(pose.x + CARD_HALF - 34f, pose.y - CARD_HALF + 34f)
            if (answer < 0L) {
                if (pose.flip >= 0.9f) clock(c, corner, u)
                question(c, u, pose)
            } else {
                check(c, corner, answer, pose.alpha)
                if (plan.cards[i].drawerForgot) forgotSticker(c, pose, answer)
            }
            letterBoxes(c, plan.cards[i].word, u, answer, pose)
        }
    }

    private fun recallPose(k: Int, u: Long): Pose? {
        val item = tl.recallItemMs
        if (u < -IN_LEAD || u > item) return null
        val float = 5f * sin((tl.askAt(k) + u) / 450.0).toFloat()
        if (u > item - OUT_MS) {
            val q = Ease.out(((u - (item - OUT_MS)).toFloat() / OUT_MS).coerceIn(0f, 1f))
            val p = q * q
            return Pose(CX - 1_250f * p, CY + float - 40f * p, 1f, -14f * p, 1f)
        }
        val p = ((u + IN_LEAD).toFloat() / (IN_LEAD + IN_MS)).coerceIn(0f, 1f)
        val x = CX + 1_150f * (1f - Ease.backOut(p))
        val flip = Ease.inOut(((u - 60L) / 200f).coerceIn(0f, 1f))
        return Pose(x, CY + float, 1f, 10f * (1f - p), flip)
    }

    /** The question over the boxes. */
    private fun question(c: Canvas, u: Long, pose: Pose) {
        val a = ((u - 140L) / 200f).coerceIn(0f, 1f) * pose.alpha
        if (a <= 0f) return
        label.typeface = assets.display
        label.textSize = 42f
        label.color = MemoryColors.withAlpha(MemoryColors.WHITE, 0.88f * a)
        c.drawText(MemoryCopy.question(plan.lang), CX + (pose.x - CX), QUESTION_Y, label)
    }

    /** The 3-2-1 clock on the card's corner: a ring running out, yellow turning red, the number popping on each tick. */
    private fun clock(c: Canvas, at: PointF, u: Long) {
        val inP = Ease.backOut(((u - 120L) / 220f).coerceIn(0f, 1f))
        if (inP <= 0f) return
        val ask = tl.pace.askMs
        val left = 1f - (u.toFloat() / ask).coerceIn(0f, 1f)
        val color = MemoryColors.mix(MemoryColors.YELLOW, MemoryColors.RED, ((0.66f - left) / 0.36f).coerceIn(0f, 1f))
        val step = ask / MemoryTimeline.CLOCK_STEPS
        val sinceTick = u % step
        val pop = 1f + 0.22f * exp(-sinceTick / 90f)
        c.save()
        c.translate(at.x, at.y)
        c.scale(inP, inP)
        fill.color = 0xF2201417.toInt()
        fill.setShadowLayer(14f, 0f, 5f, 0x80000000.toInt())
        c.drawCircle(0f, 0f, 66f, fill)
        fill.clearShadowLayer()
        ring(c, 0f, 0f, 54f, 12f, left, color, 1f)
        label.typeface = assets.display
        label.textSize = 66f * pop
        label.color = MemoryColors.WHITE
        c.drawText(tl.clockAt(u).toString(), 0f, 23f * pop, label)
        c.restore()
    }

    /** The answer's tick on the card's corner, with a burst. */
    private fun check(c: Canvas, at: PointF, u: Long, alpha: Float) {
        val p = Ease.backOut((u / 220f).coerceIn(0f, 1f))
        c.save()
        c.translate(at.x, at.y)
        // the burst
        val b = (u / 460f).coerceIn(0f, 1f)
        if (b < 1f) {
            for (k in 0 until 12) {
                val a = 2 * PI * k / 12 + 0.3
                val d = 70f + 110f * Ease.out(b)
                fill.color = MemoryColors.withAlpha(if (k % 3 == 0) MemoryColors.YELLOW else if (k % 3 == 1) MemoryColors.GREEN else MemoryColors.WHITE, (1f - b) * alpha)
                c.drawCircle((cos(a) * d).toFloat(), (sin(a) * d).toFloat(), 9f * (1f - b * 0.5f), fill)
            }
        }
        c.scale(p, p)
        fill.color = MemoryColors.withAlpha(MemoryColors.GREEN, alpha)
        fill.setShadowLayer(14f, 0f, 5f, 0x80000000.toInt())
        c.drawCircle(0f, 0f, 66f, fill)
        fill.clearShadowLayer()
        stroke.color = MemoryColors.withAlpha(MemoryColors.WHITE, alpha)
        stroke.strokeWidth = 14f
        val tick = Path().apply { moveTo(-27f, 2f); lineTo(-8f, 22f); lineTo(29f, -20f) }
        c.drawPath(tick, stroke)
        c.restore()
    }

    /** The sticker on a drawing its own drawer could not remember: proof the test is hard. */
    private fun forgotSticker(c: Canvas, pose: Pose, u: Long) {
        val p = Ease.backOut(((u - 120L) / 240f).coerceIn(0f, 1f))
        if (p <= 0f) return
        val msg = MemoryCopy.forgot(plan.lang)
        label.typeface = assets.display
        label.textSize = 38f
        val w = min(label.measureText(msg) + 56f, 700f)
        c.save()
        c.translate(pose.x - CARD_HALF + w / 2 + 10f, pose.y + CARD_HALF - 18f)
        c.rotate(-5f)
        c.scale(p, p)
        val box = RectF(-w / 2, -38f, w / 2, 38f)
        fill.color = MemoryColors.withAlpha(MemoryColors.RED, pose.alpha)
        fill.setShadowLayer(16f, 0f, 6f, 0x88000000.toInt())
        c.drawRoundRect(box, 20f, 20f, fill)
        fill.clearShadowLayer()
        stroke.color = MemoryColors.withAlpha(MemoryColors.WHITE, pose.alpha)
        stroke.strokeWidth = 5f
        c.drawRoundRect(box, 20f, 20f, stroke)
        label.color = MemoryColors.withAlpha(MemoryColors.WHITE, pose.alpha)
        c.drawText(msg, 0f, 13f, label)
        c.restore()
    }

    /**
     * The word's letter boxes under the card: empty while it is asked (its first letter given when the plan says so),
     * filling with the letters one by one, green, when the answer comes.
     */
    private fun letterBoxes(c: Canvas, word: String, u: Long, answer: Long, pose: Pose) {
        val letters = word.trim().uppercase(locale)
        val count = letters.count { !it.isWhitespace() }
        if (count == 0) return
        val spaces = letters.count { it == ' ' }
        val maxW = 900f
        val box = min(98f, maxW / (count * 1.14f + spaces * 0.5f))
        val gap = box * 0.14f
        val spaceW = box * 0.5f
        val total = count * box + (count - 1) * gap + spaces * spaceW
        var x = CX + (pose.x - CX) - total / 2
        label.typeface = assets.display
        var k = 0
        for (ch in letters) {
            if (ch == ' ') { x += spaceW; continue }
            val appear = Ease.backOut(((u - 180L - 26L * k) / 170f).coerceIn(0f, 1f))
            if (appear > 0f) {
                val filled = answer >= 34L * k
                val pop = if (filled) Ease.backOut(((answer - 34L * k) / 160f).coerceIn(0f, 1f)) else 1f
                val r = RectF(x, BOX_Y - box / 2, x + box, BOX_Y + box / 2)
                c.save()
                c.scale(appear * (if (filled) 0.75f + 0.25f * pop else 1f), appear * (if (filled) 0.75f + 0.25f * pop else 1f), r.centerX(), r.centerY())
                if (filled) {
                    fill.color = MemoryColors.withAlpha(MemoryColors.GREEN, pose.alpha)
                    c.drawRoundRect(r, box * 0.22f, box * 0.22f, fill)
                } else {
                    fill.color = MemoryColors.withAlpha(MemoryColors.WHITE, 0.10f * pose.alpha)
                    c.drawRoundRect(r, box * 0.22f, box * 0.22f, fill)
                    stroke.strokeWidth = 4f
                    stroke.color = MemoryColors.withAlpha(MemoryColors.WHITE, 0.75f * pose.alpha)
                    c.drawRoundRect(r, box * 0.22f, box * 0.22f, stroke)
                }
                val show = filled || (plan.firstLetter && k == 0)
                if (show) {
                    label.textSize = box * 0.66f
                    label.color = MemoryColors.withAlpha(MemoryColors.WHITE, pose.alpha)
                    c.drawText(ch.toString(), r.centerX(), r.centerY() + box * 0.23f, label)
                }
                c.restore()
            }
            x += box + gap
            k++
        }
    }

    // ---- the score

    private fun finale(c: Canvas, u: Long) {
        recap(c, u)
        ladder(c, u)
        plan.rate?.let { rate ->
            val a = ((u - 900L) / 300f).coerceIn(0f, 1f)
            if (a > 0f) {
                label.typeface = assets.body
                label.textSize = 34f
                label.color = MemoryColors.withAlpha(MemoryColors.WHITE, 0.82f * a)
                c.drawText(MemoryCopy.benchmark(plan.lang, rate), CX, benchY, label)
            }
        }
        val ctaIn = ((u - 520L) / 260f).coerceIn(0f, 1f)
        if (ctaIn > 0f) {
            val s = Ease.backOut(ctaIn)
            val bounce = 1f + 0.03f * sin(u / 160.0).toFloat() * (if (ctaIn >= 1f) 1f else 0f)
            c.save()
            c.scale(s * bounce, s * bounce, CX, ctaY)
            text.draw(c, plan.cta, CX, ctaY, CTA_W, CTA_SIZE, 2, assets.display, spacing = CTA_SPACING)
            c.restore()
        }
        confetti(c, u)
    }

    /** The cards again, small, with their words: the viewer counts their score against them. */
    private fun recap(c: Canvas, u: Long) {
        val perRow = recapPerRow
        val rows = recapRows
        val size = recapSize
        val gap = RECAP_GAP
        for (i in 0 until n) {
            val row = i / perRow
            val inRow = if (row == rows - 1) n - row * perRow else perRow
            val col = i % perRow
            val rowW = inRow * size + (inRow - 1) * gap
            val x = CX - rowW / 2 + col * (size + gap) + size / 2
            val y = recapTop + row * recapStep
            val p = Ease.backOut(((u - 120L - 60L * i) / 260f).coerceIn(0f, 1f))
            if (p <= 0f) continue
            c.save()
            c.translate(x, y + 60f * (1f - p))
            c.scale(p, p)
            c.rotate(if (i % 2 == 0) -3f else 3f)
            val box = RectF(-size / 2, -size / 2, size / 2, size / 2)
            fill.color = 0x66000000
            c.drawRoundRect(RectF(box.left + 4f, box.top + 10f, box.right + 4f, box.bottom + 10f), 22f, 22f, fill)
            c.drawBitmap(art.paper, null, box, bitmapPaint.apply { alpha = 255 })
            ink.color = MemoryColors.INK
            ink.alpha = 255
            replays[i].draw(c, RectF(box.left + 10f, box.top + 10f, box.right - 10f, box.bottom - 10f), 1f, ink, 0.03f)
            c.rotate(if (i % 2 == 0) 3f else -3f)
            label.typeface = assets.display
            label.textSize = 34f
            label.color = MemoryColors.WHITE
            val word = plan.cards[i].word.uppercase(locale)
            // a long word shrinks to its own column: the next card's word stays clear of it
            val room = size + gap - 12f
            val tw = label.measureText(word)
            if (tw > room) label.textSize = 34f * room / tw
            c.drawText(word, 0f, size / 2 + 46f, label)
            c.restore()
        }
    }

    /** The three steps of the score, sliding in one after another. */
    private fun ladder(c: Canvas, u: Long) {
        val steps = MemoryCopy.ladder(n, plan.lang)
        val colors = intArrayOf(MemoryColors.GOLD, MemoryColors.ORANGE, 0xFFE9DFD3.toInt())
        val panelIn = Ease.out(((u - 260L) / 240f).coerceIn(0f, 1f))
        if (panelIn <= 0f) return
        val panel = RectF(120f, ladderTop, 960f, ladderBottom)
        fill.color = MemoryColors.withAlpha(0x14FFFFFF, panelIn)
        c.drawRoundRect(panel, 36f, 36f, fill)
        stroke.strokeWidth = 3f
        stroke.color = MemoryColors.withAlpha(0x38FFFFFF, panelIn)
        c.drawRoundRect(panel, 36f, 36f, stroke)
        steps.forEachIndexed { r, (range, name) ->
            val p = Ease.backOut(((u - 340L - 110L * r) / 260f).coerceIn(0f, 1f))
            if (p <= 0f) return@forEachIndexed
            val y = panel.top + 18f + ROW_H * r + ROW_H / 2
            val dx = 500f * (1f - p)
            val badge = RectF(panel.left + 26f + dx, y - 34f, panel.left + 226f + dx, y + 34f)
            fill.color = colors[r]
            c.drawRoundRect(badge, 34f, 34f, fill)
            label.typeface = assets.display
            label.textSize = 44f
            label.color = MemoryColors.INK
            c.drawText(range, badge.centerX(), y + 15f, label)
            label.textAlign = Paint.Align.LEFT
            label.textSize = 46f
            label.color = MemoryColors.WHITE
            c.drawText(name, badge.right + 26f, y + 16f, label)
            label.textAlign = Paint.Align.CENTER
        }
    }

    /** Paper confetti falling over the score: the same scatter every time for the same plan. */
    private fun confetti(c: Canvas, u: Long) {
        if (u > 3_200L) return
        val r = Random(plan.seed)
        val palette = intArrayOf(MemoryColors.ORANGE, MemoryColors.GOLD, MemoryColors.GREEN, 0xFFF472B6.toInt(), MemoryColors.CREAM, 0xFF38BDF8.toInt())
        repeat(120) {
            val x0 = r.nextFloat() * W
            val y0 = -60f - r.nextFloat() * 520f
            val vy = 0.55f + r.nextFloat() * 0.55f
            val sway = 20f + r.nextFloat() * 40f
            val phase = r.nextFloat() * 6.28f
            val spin = (r.nextFloat() - 0.5f) * 0.9f
            val size = 13f + r.nextFloat() * 13f
            val color = palette[r.nextInt(palette.size)]
            val round = r.nextFloat() < 0.3f
            val y = y0 + vy * u + 0.00009f * u * u
            if (y > H + 40f) return@repeat
            val x = x0 + sway * sin(u / 280.0 + phase).toFloat()
            fill.color = color
            c.save()
            c.translate(x, y)
            c.rotate(spin * u)
            // a flat scrap turns in the air: its width swings
            val turn = 0.35f + 0.65f * abs(sin(u / 190.0 + phase).toFloat())
            if (round) c.drawCircle(0f, 0f, size * 0.45f, fill)
            else c.drawRect(-size / 2 * turn, -size * 0.3f, size / 2 * turn, size * 0.3f, fill)
            c.restore()
        }
    }

    // ---- sound

    /** The effects, each on its beat: the deal, every flight, every word, the shuffle, the clock, every answer, the score. */
    private fun effects(): List<Placed> {
        if (sfxVolume <= 0f) return emptyList()
        val v = sfxVolume.coerceIn(0f, 1f)
        val out = ArrayList<Placed>()
        fun add(pcm: Pcm, at: Long, gain: Float) { if (at < totalMs) out += Placed(pcm, at.coerceAtLeast(0L), gain * v) }
        val whoosh = MemorySfx.whoosh(240, 3)
        val pop = MemorySfx.pop()
        val tick = MemorySfx.tick()
        val tickLast = MemorySfx.tick(last = true)
        add(MemorySfx.stamp(), 0L, 0.42f)
        add(MemorySfx.riffle(520, 5), 40L, 0.36f)
        for (i in 0 until n) {
            val at = tl.encodeAt(i)
            if (i > 0) add(whoosh, at - IN_LEAD, 0.30f)
            add(pop, at + WORD_AT, 0.5f)
            val replayMs = (tl.pace.encodeMs * REPLAY_SHARE).toInt()
            add(MemorySfx.scribble(replayMs, 17 + i), at + REPLAY_FROM, 0.16f)
        }
        add(whoosh, tl.breakStart, 0.26f)
        add(MemorySfx.riffle(900, 21), tl.breakStart + 320L, 0.34f)
        add(pop, tl.breakStart + 140L, 0.3f)
        val riser = (tl.breakMs - STAMP_LEAD - 500L).coerceIn(500L, 1_200L).toInt()
        add(MemorySfx.riser(riser), tl.recallStart - STAMP_LEAD - riser, 0.3f)
        add(MemorySfx.stamp(), tl.recallStart - STAMP_LEAD, 0.62f)
        for (k in 0 until n) {
            add(whoosh, tl.askAt(k) - IN_LEAD, 0.26f)
            tl.ticks(k).forEachIndexed { j, at -> add(if (j == MemoryTimeline.CLOCK_STEPS - 1) tickLast else tick, at + 120L, 0.36f) }
            add(MemorySfx.ding(MemorySfx.answerNote(k)), tl.answerAt(k), 0.42f)
            add(MemorySfx.sparkle(420, 31 + k), tl.answerAt(k) + 40L, 0.16f)
        }
        add(whoosh, tl.finaleStart, 0.26f)
        add(MemorySfx.arpeggio(), tl.finaleStart + 60L, 0.45f)
        add(MemorySfx.sparkle(700, 77), tl.finaleStart + 260L, 0.22f)
        for (r in 0 until 3) add(pop, tl.finaleStart + 340L + 110L * r, 0.24f)
        return out
    }

    private fun luminance(color: Int): Float {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    companion object {
        const val W = MemoryArt.W
        const val H = MemoryArt.H
        private const val CARD = MemoryArt.CARD.toFloat()
        private const val CARD_HALF = CARD / 2f
        /** How far the eye is from a card being turned: a gentle perspective, a full-size card stays inside the frame. */
        private const val EYE = 1_800f
        const val CX = 540f
        const val CY = 985f

        private const val TAG_Y = 236f
        private const val HOOK_Y = 372f
        private const val PHASE_Y = 522f
        private const val WORD_Y = 1_480f
        private const val QUESTION_Y = 1_418f
        private const val BOX_Y = 1_492f
        private const val DECK_Y = 930f
        private const val DECK_SCALE = 0.5f
        private const val MASCOT_X = 230f
        private const val MASCOT_BOTTOM = 1_590f
        /** The first row of the recap; the score, the players' rate and the call follow under its last row. */
        private const val RECAP_Y = 668f
        private const val RECAP_GAP = 26f
        private const val ROW_H = 80f
        private const val CTA_W = 840
        private const val CTA_SIZE = 56f
        private const val CTA_SPACING = 0.86f

        /** A card comes in this long before its time (its whip overlaps the last one's) and takes this long to land. */
        private const val IN_LEAD = 120L
        private const val IN_MS = 220L
        private const val OUT_MS = 200L
        /** The word lands this far into its card; the drawing replays from here, over this share of the card's time. */
        private const val WORD_AT = 190L
        private const val REPLAY_FROM = 280L
        private const val REPLAY_SHARE = 0.5f
        /** The test's stamp lands this long before the first question. */
        private const val STAMP_LEAD = 380L
        private const val ACCENT_FADE = 260L
    }
}
