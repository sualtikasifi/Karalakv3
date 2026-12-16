package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.serialization.Serializable
import kotlin.math.max

/** A drawing's frame id for "no frame" on the "Tom Curtis" card: the picture in a plain white ring instead of the game's frame. */
const val CURTIS_NO_FRAME = "none"

/**
 * How a "Tom Curtis" video opens: the drawing alone, big, for [DEFAULT_MS] (set from 0, off, up to [MAX_MS]); it is
 * drawn again over the first [DRAW_SHARE] of it, then slides up off the frame over the last [SLIDE_MS] as the real thing
 * comes in under it. The clip starts after it, so the joke's first half (what was drawn) reads before its second.
 */
object CurtisOpening {
    const val DEFAULT_MS = 1000L
    const val MIN_MS = 500L
    const val MAX_MS = 2500L
    const val SLIDE_MS = 250L
    const val DRAW_SHARE = 0.6f

    /** 0 stays off; anything else is kept between [MIN_MS] and [MAX_MS]. */
    fun clamp(ms: Long): Long = if (ms <= 0L) 0L else ms.coerceIn(MIN_MS, MAX_MS)

    /** The slide never takes more than half a short opening. */
    fun slideMs(openMs: Long): Long = minOf(SLIDE_MS, openMs / 2)
}

/**
 * How a "Tom Curtis" video ends, over the last clip's last [MS]: the paper with the drawing slides down over the top
 * half ([IN_MS]) so the drawing and the real thing stand one over the other, then over the last [EXPAND_MS] the paper
 * fills the frame, the drawing goes to its place in the opening, the opening's words come in and the ink fades: the
 * last frame is the video's first, so it replays without a seam (with no opening, it fades into the clip's first frame).
 */
object CurtisEnding {
    const val MS = 1300L
    const val IN_MS = 250L
    const val EXPAND_MS = 450L
}

/** The three groups laid over a "Tom Curtis" video, each moved and sized on its own in the panel. */
enum class CurtisGroup(val title: String) { Card("Çizim kartı"), Message("Mesaj"), Band("Uygulama bandı") }

/**
 * Where the three groups of a "Tom Curtis" video sit and how big they are. Like [CardLayout], a place is a share of
 * the room the group has to move in (0: against the left or top edge, 1: against the right or bottom one), so a group
 * never leaves the frame whatever its size. The defaults are the design's: the card top left, the message beside it,
 * the app's band under both, all of it above the platforms' own buttons and captions, the real thing below.
 */
@Serializable
data class CurtisLayout(
    val cardX: Float = CARD_X, val cardY: Float = CARD_Y, val cardScale: Float = 1f,
    val msgX: Float = MSG_X, val msgY: Float = MSG_Y, val msgScale: Float = 1f,
    val bandX: Float = BAND_X, val bandY: Float = BAND_Y, val bandScale: Float = 1f,
    /**
     * Whether the message (the time with the challenge) and the app's band are on the video at all. Off by default: with
     * them the frame read as an ad in its first second and was swiped away; the card alone says whose drawing it is.
     */
    val msgOn: Boolean = false,
    val bandOn: Boolean = false
) {
    fun clamped() = copy(
        cardX = cardX.coerceIn(0f, 1f), cardY = cardY.coerceIn(0f, 1f), cardScale = cardScale.coerceIn(MIN_SCALE, MAX_SCALE),
        msgX = msgX.coerceIn(0f, 1f), msgY = msgY.coerceIn(0f, 1f), msgScale = msgScale.coerceIn(MIN_SCALE, MAX_SCALE),
        bandX = bandX.coerceIn(0f, 1f), bandY = bandY.coerceIn(0f, 1f), bandScale = bandScale.coerceIn(MIN_SCALE, MAX_SCALE)
    )

    /** Whether a group is drawn: the card always is. */
    fun on(g: CurtisGroup) = when (g) { CurtisGroup.Card -> true; CurtisGroup.Message -> msgOn; CurtisGroup.Band -> bandOn }

    fun withOn(g: CurtisGroup, on: Boolean) = when (g) {
        CurtisGroup.Card -> this
        CurtisGroup.Message -> copy(msgOn = on)
        CurtisGroup.Band -> copy(bandOn = on)
    }

    /** The card and the message swap sides, for a real thing that leans the other way; the band stays clear of the buttons on the right. */
    fun mirrored() = copy(cardX = 1f - cardX, msgX = 1f - msgX)

    fun x(g: CurtisGroup) = when (g) { CurtisGroup.Card -> cardX; CurtisGroup.Message -> msgX; CurtisGroup.Band -> bandX }
    fun y(g: CurtisGroup) = when (g) { CurtisGroup.Card -> cardY; CurtisGroup.Message -> msgY; CurtisGroup.Band -> bandY }
    fun scale(g: CurtisGroup) = when (g) { CurtisGroup.Card -> cardScale; CurtisGroup.Message -> msgScale; CurtisGroup.Band -> bandScale }

    fun with(g: CurtisGroup, x: Float = this.x(g), y: Float = this.y(g), scale: Float = this.scale(g)) = when (g) {
        CurtisGroup.Card -> copy(cardX = x, cardY = y, cardScale = scale)
        CurtisGroup.Message -> copy(msgX = x, msgY = y, msgScale = scale)
        CurtisGroup.Band -> copy(bandX = x, bandY = y, bandScale = scale)
    }.clamped()

    companion object {
        const val MIN_SCALE = 0.6f
        const val MAX_SCALE = 1.4f
        // the design on a 1080 × 2400 frame: the card at (60, 440), the message at (510, 470), the band (960 wide) at (60, 1080)
        const val CARD_X = 0.088f
        const val CARD_Y = 0.229f
        const val MSG_X = 0.91f
        const val MSG_Y = 0.226f
        /** Centred, so the band keeps the same gap (60 of the 1080) at both sides. */
        const val BAND_X = 0.5f
        /** The previous default: a band saved at it is moved to the new one. */
        const val OLD_BAND_X = 0.23f
        const val BAND_Y = 0.48f
    }
}

/** The words of a "Tom Curtis" video, in the video's language. */
object CurtisCopy {
    /** The challenges the message can end on, as the panel lists them (Turkish); the video says them in its own language. */
    val ASKS = listOf("Sen daha iyisini çizebilir misin?", "Sen kaç saniyede çizerdin?", "Bundan kötüsünü çizemezsin.")

    fun ask(index: Int, lang: StudioLang): String = when (index.mod(ASKS.size)) {
        0 -> when (lang) {
            StudioLang.Tr -> "Sen daha iyisini çizebilir misin?"
            StudioLang.En -> "Can you draw it better?"
            StudioLang.Pt -> "Você consegue desenhar melhor?"
            StudioLang.Es -> "¿Puedes dibujarlo mejor?"
        }
        1 -> when (lang) {
            StudioLang.Tr -> "Sen kaç saniyede çizerdin?"
            StudioLang.En -> "How fast could you draw it?"
            StudioLang.Pt -> "Em quantos segundos você desenharia?"
            StudioLang.Es -> "¿En cuántos segundos lo dibujarías?"
        }
        else -> when (lang) {
            StudioLang.Tr -> "Bundan kötüsünü çizemezsin."
            StudioLang.En -> "Bet you can't draw it worse."
            StudioLang.Pt -> "Duvido você desenhar pior."
            StudioLang.Es -> "A que no lo dibujas peor."
        }
    }

    /**
     * The small line over the time. With the big number, [unit] and [tail] it reads as one sentence:
     * "KARALAK'TA · 5 · saniyede / çizildi!" (Karalak'ta 5 saniyede çizildi!).
     */
    fun kicker(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "KARALAK'TA"
        StudioLang.En -> "DRAWN ON KARALAK IN"
        StudioLang.Pt -> "DESENHADO NO KARALAK EM"
        StudioLang.Es -> "¡DIBUJADO EN KARALAK EN"
    }

    /** The word after the big number of seconds. */
    fun unit(seconds: Int, lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "saniyede"
        StudioLang.En -> if (seconds == 1) "second" else "seconds"
        StudioLang.Pt, StudioLang.Es -> if (seconds == 1) "segundo" else "segundos"
    }

    /** The sentence's last word, under [unit] beside the big number. */
    fun tail(seconds: Int, lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "çizildi!"
        StudioLang.En -> "flat!"
        StudioLang.Pt -> if (seconds == 1) "cravado!" else "cravados!"
        StudioLang.Es -> if (seconds == 1) "justo!" else "justos!"
    }

    /** The app in one short line under its name on the band. */
    fun intro(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Çiz, tahmin et, yarış!"
        StudioLang.En -> "Draw, guess, compete!"
        StudioLang.Pt -> "Desenhe, adivinhe, dispute!"
        StudioLang.Es -> "¡Dibuja, adivina, compite!"
    }

    /** The opening's line over the drawing when none is written: how fast it was drawn. */
    fun opening(seconds: Int, lang: StudioLang): String {
        val n = seconds.coerceAtLeast(1)
        return when (lang) {
            StudioLang.Tr -> "$n saniyede çizdi"
            StudioLang.En -> "Drawn in $n ${unit(n, lang)}"
            StudioLang.Pt -> "Desenhado em $n ${unit(n, lang)}"
            StudioLang.Es -> "Dibujado en $n ${unit(n, lang)}"
        }
    }

    /** The opening's line under the drawing, leading into the real thing. */
    fun ifReal(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Gerçek olsaydı…"
        StudioLang.En -> "If it were real…"
        StudioLang.Pt -> "Se fosse de verdade…"
        StudioLang.Es -> "Si fuera real…"
    }

    /** On the card when the drawing has no name. */
    fun anonymous(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Karalak oyuncusu"
        StudioLang.En -> "Karalak player"
        StudioLang.Pt -> "Jogador do Karalak"
        StudioLang.Es -> "Jugador de Karalak"
    }

    /**
     * A ready post text: the drawing and its time, what it would be for real, and the challenge. The game's words are
     * Turkish, so the word itself is only named in Turkish.
     */
    fun caption(word: String, seconds: Int, ask: Int, lang: StudioLang): String {
        val secs = seconds.coerceAtLeast(1)
        val w = word.trim()
        val challenge = ask(ask, lang)
        return when (lang) {
            StudioLang.Tr -> (if (w.isNotEmpty()) "$secs saniyede “$w” çizdim. " else "Bunu $secs saniyede çizdim. ") + "Gerçek olsaydı böyle olurdu. $challenge 👇"
            StudioLang.En -> "Drew this in $secs ${unit(secs, lang)}. This is what it would look like for real. $challenge 👇"
            StudioLang.Pt -> "Desenhei isso em $secs ${unit(secs, lang)}. Se fosse de verdade, seria assim. $challenge 👇"
            StudioLang.Es -> "Dibujé esto en $secs ${unit(secs, lang)}. Si fuera real, sería así. $challenge 👇"
        }
    }

    fun hashtags(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "#karalak #çizimoyunu #gerçekolsaydı #çizim #yapayzeka"
        StudioLang.En -> "#karalak #drawinggame #ifitwasreal #drawing #ai"
        StudioLang.Pt -> "#karalak #jogodedesenho #sefossereal #desenho #ia"
        StudioLang.Es -> "#karalak #juegodedibujo #sifuerareal #dibujo #ia"
    }
}

/**
 * The still layer of a "Tom Curtis" video, drawn over every frame the same (so its cover shows the challenge and the
 * loop never flickers): a soft shade at the top for the words to read on, the drawing on a paper card with the
 * player's picture in their game frame and their name, the time it took with the challenge in the style of the
 * platforms' own captions, and the app's band: its icon, name, one short line on what it is, and the Google Play badge
 * in the video's language.
 * Sizes are the design's on a 1080-wide frame, times each group's scale.
 */
class CurtisOverlay(
    private val assets: StudioAssets,
    val lang: StudioLang,
    layout: CurtisLayout,
    ask: Int
) {
    private val base = layout.clamped()
    /** The layout of the picture being drawn: a joined video gives each clip its own ([draw]'s `layout`), the shared one otherwise. */
    private var lay = base
    private val askText = CurtisCopy.ask(ask, lang)
    private val paper: Bitmap? = assets.picture(R.drawable.curtis_paper)
    private val icon: Bitmap? = assets.picture(R.drawable.curtis_app_icon)
    private val badge: Bitmap? = assets.picture(R.drawable.share_play_badge, lang.locale)
    /** The game's own default picture, for a player without one picked by hand (as the game shows them). */
    private val dino: Bitmap? = assets.picture(R.drawable.avatar_dino)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    /** The drawing's ink multiplied into the paper, so the paper's grain shows through it like a pen's. */
    private val ink = StrokeReplay.inkPaint(INK).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }

    private fun text(face: Typeface, size: Float, color: Int, spacing: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; textSize = size; this.color = color; letterSpacing = spacing
    }

    fun draw(canvas: Canvas, d: RealDrawing, replay: StrokeReplay?, photo: Bitmap?, w: Int, h: Int, layout: CurtisLayout? = null) {
        lay = layout?.clamped() ?: base
        val card = cardBox(w, h)
        val message = if (lay.msgOn) messageBox(d, w, h) else null
        drawShade(canvas, w, max(card.bottom, message?.bottom ?: 0f))
        drawCard(canvas, card, d, replay, photo)
        message?.let { drawMessage(canvas, it, d) }
        if (lay.bandOn) drawBand(canvas, bandBox(w, h))
    }

    /**
     * The opening: the drawing big on paper, drawn again stroke by stroke ([drawn] of it, 0 to 1) while it slowly comes
     * closer ([progress] of the opening, 0 to 1), [line] over it and "Gerçek olsaydı…" under it. So the joke's first half
     * reads in the first second, before the real thing comes in. The ending draws the same frame on its way back
     * ([box] for the drawing, [textAlpha] and [inkAlpha] fading the words in and the ink out, [area] the paper's part of
     * the frame), so its last frame is the opening's first and the video loops without a seam.
     */
    fun drawOpening(
        canvas: Canvas, replay: StrokeReplay?, w: Int, h: Int, line: String, drawn: Float, progress: Float,
        box: RectF = openingBox(w, h, progress), textAlpha: Float = 1f, inkAlpha: Float = 1f,
        area: RectF = RectF(0f, 0f, w.toFloat(), h.toFloat())
    ) {
        drawPaper(canvas, area, w, h)
        canvas.save()
        canvas.clipRect(area)
        ink.alpha = (255 * inkAlpha.coerceIn(0f, 1f)).toInt()
        replay?.draw(canvas, box, drawn.coerceIn(0f, 1f), ink, 0.02f)
        ink.alpha = 255
        val a = (255 * textAlpha.coerceIn(0f, 1f)).toInt()
        if (a > 0) {
            val pad = 56f
            val title = text(assets.modernHeavy, OPEN_TITLE, ASK_INK, -0.02f).apply { textAlign = Paint.Align.CENTER; alpha = a }
            val under = text(assets.modernHeavy, OPEN_UNDER, FRAME_ORANGE, -0.015f).apply { textAlign = Paint.Align.CENTER; alpha = a }
            // a long line shrinks to the width instead of running off it
            fun fit(p: TextPaint, words: String) { val wide = p.measureText(words); if (wide > w - 2 * pad) p.textSize = p.textSize * (w - 2 * pad) / wide }
            val top = line.trim()
            fit(title, top)
            val below = CurtisCopy.ifReal(lang)
            fit(under, below)
            if (top.isNotEmpty()) canvas.drawText(top, w / 2f, h * 0.2f, title)
            canvas.drawText(below, w / 2f, h * 0.84f, under)
        }
        canvas.restore()
    }

    /** Where the opening's drawing sits, [progress] into the opening (it comes a little closer). */
    fun openingBox(w: Int, h: Int, progress: Float): RectF {
        val side = (w - 2 * 56f) * (1f + OPEN_ZOOM * progress.coerceIn(0f, 1f))
        val cy = h * 0.5f
        return RectF(w / 2f - side / 2f, cy - side / 2f, w / 2f + side / 2f, cy + side / 2f)
    }

    /**
     * The ending's comparison: the paper with the whole drawing over the top half of the frame ([area]), the real thing
     * still playing under it, a thin orange edge between them.
     */
    fun drawCompare(canvas: Canvas, replay: StrokeReplay?, w: Int, h: Int, area: RectF) {
        drawPaper(canvas, area, w, h)
        canvas.save()
        canvas.clipRect(area)
        replay?.draw(canvas, compareBox(w, h, area), 1f, ink, 0.02f)
        canvas.restore()
        shape.style = Paint.Style.FILL
        shape.color = FRAME_ORANGE
        shape.setShadowLayer(18f, 0f, 6f, 0x55000000)
        canvas.drawRect(area.left, area.bottom - 6f, area.right, area.bottom + 6f, shape)
        shape.clearShadowLayer()
    }

    /** The drawing in the comparison's paper ([area]): as big as the top half allows, in its middle. */
    fun compareBox(w: Int, h: Int, area: RectF): RectF {
        val side = minOf(w - 2 * 80f, h / 2f - 2 * 60f)
        val cy = area.bottom - h / 4f
        return RectF(w / 2f - side / 2f, cy - side / 2f, w / 2f + side / 2f, cy + side / 2f)
    }

    /** The paper over [area] of the frame, its grain laid as it is on the whole frame, so a growing sheet never shifts. */
    private fun drawPaper(canvas: Canvas, area: RectF, w: Int, h: Int) {
        canvas.save()
        canvas.clipRect(area)
        canvas.drawColor(PAPER)
        paper?.let { roundBitmap(canvas, it, RectF(0f, 0f, w.toFloat(), h.toFloat()), 0f, cover = true) }
        canvas.restore()
    }

    // ---- where each group goes

    private fun cardBox(w: Int, h: Int): RectF {
        val s = lay.cardScale
        val cw = CARD_W * s
        val ch = CARD_H * s
        val left = lay.cardX * (w - cw)
        val top = lay.cardY * (h - ch)
        return RectF(left, top, left + cw, top + ch)
    }

    private fun bandBox(w: Int, h: Int): RectF {
        val s = lay.bandScale
        val bw = BAND_W * s
        val bh = BAND_H * s
        val left = lay.bandX * (w - bw)
        val top = lay.bandY * (h - bh)
        return RectF(left, top, left + bw, top + bh)
    }

    /**
     * The message's parts, measured once per size: the small line, the big time with the sentence's two last words
     * stacked beside it, and the challenge broken into lines.
     */
    private inner class Message(val s: Float, seconds: Int) {
        val width: Float = MSG_W * s
        val kickerText: String = CurtisCopy.kicker(lang)
        val kicker: TextPaint = text(assets.modernBold, 30f * s, 0xD9FFFFFF.toInt(), 0.01f).also { p ->
            p.setShadowLayer(10f * s, 0f, 2f * s, 0x73000000)
            // a long language's line shrinks to the message's width instead of running off it
            val wide = p.measureText(kickerText)
            if (wide > width) p.textSize = p.textSize * width / wide
        }
        val number = text(assets.modernHeavy, 118f * s, 0xFFFFFFFF.toInt(), -0.025f).apply { setShadowLayer(24f * s, 0f, 4f * s, 0x73000000) }
        val unit = text(assets.modernBold, STACK * s, 0xFFFFFFFF.toInt(), -0.018f).apply { setShadowLayer(24f * s, 0f, 4f * s, 0x73000000) }
        val ask = text(assets.modernHeavy, 50f * s, ASK_INK, -0.016f)
        val padX = 14f * s
        val padY = 4f * s
        val askLayout: StaticLayout = StaticLayout.Builder.obtain(askText, 0, askText.length, ask, (width - 2 * padX).toInt().coerceAtLeast(1))
            .setIncludePad(false)
            .setLineSpacing(0.42f * 50f * s, 1f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        val numberText = seconds.coerceAtLeast(1).toString()
        val unitText = CurtisCopy.unit(seconds.coerceAtLeast(1), lang)
        val tailText = CurtisCopy.tail(seconds.coerceAtLeast(1), lang)
        /** The two stacked words: the lower one on the number's baseline, the upper one a line above, its top about level with the number's. */
        val stackLine = STACK * s
        val kickerH = 30f * s * 1.2f
        val bigH = 118f * s * 0.95f
        val gapSmall = 6f * s
        val gapBig = 28f * s
        val height = kickerH + gapSmall + bigH + gapBig + askLayout.height + padY * 2
    }

    private var message: Message? = null

    private fun messageOf(d: RealDrawing): Message {
        val m = message
        if (m != null && m.numberText == d.seconds.coerceAtLeast(1).toString() && m.s == lay.msgScale) return m
        return Message(lay.msgScale, d.seconds).also { message = it }
    }

    private fun messageBox(d: RealDrawing, w: Int, h: Int): RectF {
        val m = messageOf(d)
        val left = lay.msgX * (w - m.width)
        val top = lay.msgY * (h - m.height)
        return RectF(left, top, left + m.width, top + m.height)
    }

    // ---- drawing

    /** A soft dark shade from the top down past the card and the message, so white words read on any picture. */
    private fun drawShade(canvas: Canvas, w: Int, groupsBottom: Float) {
        val bottom = (groupsBottom + 300f).coerceAtLeast(900f)
        shape.shader = LinearGradient(0f, 0f, 0f, bottom, intArrayOf(0x6B000000, 0x2E000000, 0x00000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), bottom, shape)
        shape.shader = null
    }

    /** The drawing on a paper print, tilted a little, with the player's picture and name under it. */
    private fun drawCard(canvas: Canvas, box: RectF, d: RealDrawing, replay: StrokeReplay?, photo: Bitmap?) {
        val s = lay.cardScale
        canvas.save()
        canvas.rotate(CARD_TILT, box.centerX(), box.centerY())
        // the card is the game's orange, with its shadow; the drawing sits on a white sheet of paper laid on it, and the player's row below is on the orange
        shape.style = Paint.Style.FILL
        shape.color = FRAME_ORANGE
        shape.setShadowLayer(36f * s, 0f, 14f * s, 0x4D000000)
        canvas.drawRoundRect(box, CARD_CORNER * s, CARD_CORNER * s, shape)
        shape.clearShadowLayer()
        val inset = INSET * s
        val inner = RectF(box.left + inset, box.top + inset, box.right - inset, box.top + inset + INNER * s)
        val edge = FRAME_EDGE * s
        val sheet = RectF(box.left + edge, box.top + edge, box.right - edge, inner.bottom)
        shape.color = PAPER
        // a soft shadow round the sheet, so it lies on the orange like a real print instead of being painted on it
        shape.setShadowLayer(SHEET_SHADOW * s, 0f, 2f * s, 0x47000000)
        canvas.drawRoundRect(sheet, SHEET_CORNER * s, SHEET_CORNER * s, shape)
        shape.clearShadowLayer()
        paper?.let { roundBitmap(canvas, it, sheet, SHEET_CORNER * s, cover = true) }
        val m = 10f * s
        replay?.draw(canvas, RectF(inner.left + m, inner.top + m, inner.right - m, inner.bottom - m), 1f, ink, 0.022f)
        // the player: their picture in their game frame (or in a white ring, with no frame), and the name
        val name = if (d.named) "@${d.nickname}" else CurtisCopy.anonymous(lang)
        val cy = inner.bottom + (box.bottom - inner.bottom) / 2f
        val faceD = FACE * s
        val frame = frameOf(d)
        val frameBmp = frame?.let { assets.picture(it.drawableRes) }
        val nx: Float
        // the gap the picture keeps from the card's edge, above and below, is also the gap to the name and from the name to the right edge
        var gapAll = 0f
        if (frame != null && frameBmp != null) {
            // the frame always as big as the row allows; the face fills its hole, as on the game's profile (see AvatarFrame's fractions)
            val size = FRAME * s
            val holeD = size * frame.faceDiameterFraction * 1.06f
            // the same gap above, below and at the card's left edge, in the orange row
            val gap = (box.bottom - inner.bottom - size) / 2f
            val fcx = box.left + gap + size / 2f
            val faceCx = fcx + size * frame.faceOffsetXFraction
            val faceCy = cy + size * frame.faceOffsetYFraction
            (photo ?: dino)?.let { roundBitmap(canvas, it, RectF(faceCx - holeD / 2f, faceCy - holeD / 2f, faceCx + holeD / 2f, faceCy + holeD / 2f), holeD / 2f, cover = true) }
            canvas.drawBitmap(frameBmp, null, RectF(fcx - size / 2f, cy - size / 2f, fcx + size / 2f, cy + size / 2f), fill)
            gapAll = gap
            nx = fcx + size / 2f + gap
        } else {
            val r = faceD / 2f
            val gap = (box.bottom - inner.bottom - 2f * (r + 5f * s)) / 2f
            val cx = box.left + gap + r + 5f * s
            shape.color = 0x1F000000
            canvas.drawCircle(cx, cy, r + 5f * s, shape)
            shape.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(cx, cy, r + 3f * s, shape)
            if (photo != null) {
                roundBitmap(canvas, photo, RectF(cx - r, cy - r, cx + r, cy + r), r, cover = true)
            } else {
                shape.color = 0xFF2B2B33.toInt()
                canvas.drawCircle(cx, cy, r, shape)
                val initial = name.trimStart('@').firstOrNull()?.uppercase(lang.locale) ?: "K"
                val p = text(assets.modernBold, 21f * s, 0xFFFFFFFF.toInt())
                p.textAlign = Paint.Align.CENTER
                canvas.drawText(initial, cx, cy - (p.ascent() + p.descent()) / 2f, p)
            }
            gapAll = gap
            nx = cx + r + 5f * s + gap
        }
        val np = text(assets.modernBold, NAME_SIZE * s, NAME_INK, -0.008f).apply { setShadowLayer(4f * s, 0f, 1f * s, 0x33000000) }
        val room = box.right - gapAll - nx
        // a long name shrinks (down to half) before it is cut with dots
        val wide = np.measureText(name)
        if (wide > room) np.textSize = np.textSize * max(room / wide, 0.5f)
        val shown = TextUtils.ellipsize(name, np, room, TextUtils.TruncateAt.END).toString()
        canvas.drawText(shown, nx, cy - (np.ascent() + np.descent()) / 2f, np)
        canvas.restore()
    }

    /** The frame picked by hand (any frame, whatever the level), none picked: the one the player's level gives; null for [CURTIS_NO_FRAME]. */
    private fun frameOf(d: RealDrawing): AvatarFrame? =
        if (d.frameId == CURTIS_NO_FRAME) null
        else AvatarFrame.entries.find { it.name == d.frameId } ?: AvatarFrame.resolve(d.frameId, d.level.coerceAtLeast(1))

    /** Where and how fast it was drawn, the number large, and the challenge in white strips, one per line, like the platforms' own captions. */
    private fun drawMessage(canvas: Canvas, box: RectF, d: RealDrawing) {
        val m = messageOf(d)
        var y = box.top
        // the small line
        canvas.drawText(m.kickerText, box.left, y + (m.kickerH - (m.kicker.ascent() + m.kicker.descent())) / 2f, m.kicker)
        y += m.kickerH + m.gapSmall
        // the number, and the sentence's two last words stacked beside it ("saniyede" over "çizildi!")
        val baseline = y + (m.bigH - (m.number.descent() - m.number.ascent())) / 2f - m.number.ascent()
        canvas.drawText(m.numberText, box.left, baseline, m.number)
        val stackX = box.left + m.number.measureText(m.numberText) + 18f * m.s
        canvas.drawText(m.unitText, stackX, baseline - m.stackLine, m.unit)
        canvas.drawText(m.tailText, stackX, baseline, m.unit)
        y += m.bigH + m.gapBig
        // the challenge: a white strip behind each line, then the words
        val layout = m.askLayout
        val x0 = box.left + m.padX
        val y0 = y + m.padY
        shape.style = Paint.Style.FILL
        shape.color = 0xFFFFFFFF.toInt()
        shape.setShadowLayer(14f * m.s, 0f, 4f * m.s, 0x40000000)
        for (i in 0 until layout.lineCount) {
            val base = y0 + layout.getLineBaseline(i)
            val strip = RectF(
                x0 + layout.getLineLeft(i) - m.padX, base + m.ask.ascent() - m.padY,
                x0 + layout.getLineRight(i) + m.padX, base + m.ask.descent() + m.padY
            )
            canvas.drawRoundRect(strip, 12f * m.s, 12f * m.s, shape)
        }
        shape.clearShadowLayer()
        canvas.save()
        canvas.translate(x0, y0)
        layout.draw(canvas)
        canvas.restore()
    }

    /** The app's band: a dark glass strip with the icon, the name, one short line on what it is, and the Play badge. */
    private fun drawBand(canvas: Canvas, box: RectF) {
        val s = lay.bandScale
        shape.style = Paint.Style.FILL
        shape.color = BAND
        shape.setShadowLayer(30f * s, 0f, 10f * s, 0x40000000)
        canvas.drawRoundRect(box, 32f * s, 32f * s, shape)
        shape.clearShadowLayer()
        shape.style = Paint.Style.STROKE
        shape.strokeWidth = 1.5f * s
        shape.color = 0x24FFFFFF
        canvas.drawRoundRect(box, 32f * s, 32f * s, shape)
        shape.style = Paint.Style.FILL
        val pad = 22f * s
        val iconSize = 104f * s
        val iconBox = RectF(box.left + pad, box.centerY() - iconSize / 2f, box.left + pad + iconSize, box.centerY() + iconSize / 2f)
        icon?.let { roundBitmap(canvas, it, iconBox, 24f * s, cover = true) }
        var right = box.right - pad
        badge?.let { b ->
            val bh = 80f * s
            val bw = bh * b.width / b.height
            val bb = RectF(right - bw, box.centerY() - bh / 2f, right, box.centerY() + bh / 2f)
            canvas.drawBitmap(b, null, bb, fill)
            right = bb.left
        }
        val x = iconBox.right + 18f * s
        val room = right - 18f * s - x
        if (room <= 0f) return
        val title = text(assets.modernHeavy, 36f * s, 0xFFFFFFFF.toInt(), -0.014f)
        val small = text(assets.modernBold, 26f * s, 0xCCFFFFFF.toInt(), 0.005f)
        val titleH = 36f * s * 1.2f
        val smallH = 26f * s * 1.3f
        var y = box.centerY() - (titleH + smallH) / 2f
        fun line(words: String, p: TextPaint, lineH: Float) {
            val shown = TextUtils.ellipsize(words, p, room, TextUtils.TruncateAt.END).toString()
            canvas.drawText(shown, x, y + (lineH - (p.ascent() + p.descent())) / 2f, p)
            y += lineH
        }
        line("Karalak", title, titleH)
        line(CurtisCopy.intro(lang), small, smallH)
    }

    /** [bmp] in [box] with round corners: cropped to fill it ([cover]) or stretched over it (a texture). */
    private fun roundBitmap(canvas: Canvas, bmp: Bitmap, box: RectF, radius: Float, cover: Boolean) {
        val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val sx = box.width() / bmp.width
        val sy = box.height() / bmp.height
        val matrix = Matrix()
        if (cover) {
            val k = max(sx, sy)
            matrix.setScale(k, k)
            matrix.postTranslate(box.centerX() - bmp.width * k / 2f, box.centerY() - bmp.height * k / 2f)
        } else {
            matrix.setScale(sx, sy)
            matrix.postTranslate(box.left, box.top)
        }
        shader.setLocalMatrix(matrix)
        fill.shader = shader
        canvas.drawRoundRect(box, radius, radius, fill)
        fill.shader = null
    }

    companion object {
        /**
         * The card: 400 wide, the drawing's square (364) on it, and a slim row of [ROW] for the player (their picture,
         * [FACE] across in a ring or in a [FRAME] game frame, and the name at [NAME_SIZE]). Kept slim: a thick orange block
         * and a big name looked like a sticker and drew the eye away from the drawing.
         */
        const val CARD_W = 400f
        const val INNER = 364f
        /** How far the drawing's square sits in from the card's edge. */
        const val INSET = 12f
        const val ROW = 80f
        const val CARD_H = INSET + INNER + ROW
        const val FACE = 48f
        /** The game frame around the picture, when there is one: its whole badge, ornaments and all. */
        const val FRAME = 68f
        const val NAME_SIZE = 32f
        const val CARD_CORNER = 16f
        const val SHEET_CORNER = 11f
        /** How soft the shadow round the drawing's white sheet is. */
        const val SHEET_SHADOW = 7f
        /** The picture (and the name after it) sits this far in from the drawing square's left edge, so a frame's ornaments stay clear of the card's edge. */
        const val AVATAR_IN = 4f
        const val CARD_TILT = -2.5f
        const val MSG_W = 520f
        /** The size of the two words stacked beside the big number, and their line height. */
        const val STACK = 48f
        const val BAND_W = 960f
        const val BAND_H = 150f
        const val PAPER = 0xFFFBFAF7.toInt()
        /** The card's orange: how wide its border around the drawing's white sheet is (design pixels), and which orange. */
        const val FRAME_EDGE = 5f
        const val FRAME_ORANGE = 0xFFE8700C.toInt()
        const val INK = 0xFF1B1B22.toInt()
        const val NAME_INK = 0xFFFFFFFF.toInt()
        const val ASK_INK = 0xFF111111.toInt()
        const val BAND = 0xA6121216.toInt()
        /** The opening's two lines, and how much closer the drawing comes over it. */
        const val OPEN_TITLE = 92f
        const val OPEN_UNDER = 84f
        const val OPEN_ZOOM = 0.05f
    }
}
