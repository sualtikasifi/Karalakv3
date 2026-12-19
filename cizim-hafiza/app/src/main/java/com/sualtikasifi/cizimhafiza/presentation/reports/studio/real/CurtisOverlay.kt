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
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFiles
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.serialization.Serializable
import kotlin.math.max

/** A drawing's frame id for "no frame" on the "Tom Curtis" card: the picture in a plain white ring instead of the game's frame. */
const val CURTIS_NO_FRAME = "none"

/**
 * How a "Tom Curtis" video can open (off by default: the video opens on the real thing moving, see [RealReveal.openMs]):
 * on the game's own drawing screen, the drawing done on its canvas, for [DEFAULT_MS] once turned on (up to [MAX_MS]). Over its last [WIPE_MS] a bright line wipes up from the bottom of the frame and
 * the real thing (the first clip's first frame) is there under it, the drawing staying only on the screen above the
 * line. Once the screen is gone the clip plays with its card in the corner.
 */
object CurtisOpening {
    const val DEFAULT_MS = 1000L
    const val MIN_MS = 500L
    const val MAX_MS = 2500L
    const val WIPE_MS = 900L

    /** 0 stays off; anything else is kept between [MIN_MS] and [MAX_MS]. */
    fun clamp(ms: Long): Long = if (ms <= 0L) 0L else ms.coerceIn(MIN_MS, MAX_MS)

    /** The wipe takes the opening's end; a short opening is all wipe. */
    fun wipeMs(openMs: Long): Long = minOf(WIPE_MS, openMs)

    /** Where the wipe's line is ([progress] 0 to 1 of the wipe), from the frame's bottom ([h]) up to its top, easing in and out. */
    fun lineY(progress: Float, h: Int): Float {
        val p = progress.coerceIn(0f, 1f)
        return h * (1f - p * p * (3f - 2f * p))
    }
}

/**
 * How a "Tom Curtis" video ends, over the last clip's last [MS]: the game's drawing screen comes back down over it from
 * the top, the opening's wipe played backwards, so the last frame is the video's first and it replays without a seam
 * (with no opening, the clip fades into its own first frame instead).
 */
object CurtisEnding {
    const val MS = 900L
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
    val bandOn: Boolean = false,
    /** Whether the word the player was drawing stands under the card ("Kelime: Kelebek"), so the gap reads at a glance. */
    val wordOn: Boolean = true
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

    /** The series' name a new phone starts with, on the tag over the hook. */
    const val SERIES_DEFAULT = "Gerçek Olsaydı"

    /** The tag over the hook: the series and the episode ("Gerçek Olsaydı • Bölüm 4"); empty when there is neither. */
    fun seriesTag(series: String, episode: Int, lang: StudioLang): String {
        val part = if (episode > 0) "${episodeWord(lang)} $episode" else ""
        return listOf(series.trim(), part).filter { it.isNotEmpty() }.joinToString(" • ")
    }

    /** The language's own capitals ("i" → "İ" in Turkish). */
    fun locale(lang: StudioLang): java.util.Locale = when (lang) {
        StudioLang.Tr -> java.util.Locale("tr")
        StudioLang.En -> java.util.Locale.ENGLISH
        StudioLang.Pt -> java.util.Locale("pt")
        StudioLang.Es -> java.util.Locale("es")
    }

    fun episodeWord(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Bölüm"
        StudioLang.En -> "Episode"
        StudioLang.Pt -> "Episódio"
        StudioLang.Es -> "Episodio"
    }

    /** Before the word under the card. */
    fun wordLabel(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Kelime:"
        StudioLang.En -> "Word:"
        StudioLang.Pt -> "Palavra:"
        StudioLang.Es -> "Palabra:"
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
    ask: Int,
    /** The series' name on the tag over the hook ("Gerçek Olsaydı"); blank: no series. */
    private val series: String = ""
) {
    private val base = layout.clamped()
    /** The layout of the picture being drawn: a joined video gives each clip its own ([draw]'s `layout`), the shared one otherwise. */
    private var lay = base
    private val askText = CurtisCopy.ask(ask, lang)
    private val paper: Bitmap? = assets.picture(StudioFiles.CURTIS_PAPER)
    private val icon: Bitmap? = assets.picture(StudioFiles.CURTIS_APP_ICON)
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

    /** The layer over one clip; [word] is the word under the card as the video says it (null: the drawing's own word). */
    fun draw(canvas: Canvas, d: RealDrawing, replay: StrokeReplay?, photo: Bitmap?, w: Int, h: Int, layout: CurtisLayout? = null, word: String? = null) {
        lay = layout?.clamped() ?: base
        val card = cardBox(w, h)
        val message = if (lay.msgOn) messageBox(d, w, h) else null
        val shown = (word ?: d.word).trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale("tr")) else it.toString() }
        val wordBox = if (lay.wordOn && shown.isNotEmpty()) wordBox(card, shown, w) else null
        drawShade(canvas, w, maxOf(card.bottom, message?.bottom ?: 0f, wordBox?.bottom ?: 0f))
        drawCard(canvas, card, d, replay, photo)
        wordBox?.let { drawWord(canvas, card, it, shown) }
        message?.let { drawMessage(canvas, it, d) }
        if (lay.bandOn) drawBand(canvas, bandBox(w, h))
    }

    /**
     * The hook as a headline beside the card, there from the first frame to the last: over it the series tag (a white
     * label: "BÖLÜM #4" small over "GERÇEK OLSAYDI"), under it [line] in big tall white capitals that break onto as many
     * lines as they need and shrink only when they would run far past the card. It takes the side of the card with more
     * room; when neither side has enough (a card moved to the middle) it goes over the frame's top. Either part may be
     * missing: a blank line, or no series and no [episode]. [layout] is the clip's, so it stays beside its card.
     */
    fun drawHead(canvas: Canvas, w: Int, h: Int, line: String, episode: Int, layout: CurtisLayout? = null) {
        val locale = CurtisCopy.locale(lang)
        val name = series.trim().uppercase(locale)
        val kicker = if (episode > 0) "${CurtisCopy.episodeWord(lang).uppercase(locale)} #$episode" else ""
        val words = line.trim().uppercase(locale)
        if (name.isEmpty() && kicker.isEmpty() && words.isEmpty()) return
        val saved = lay
        lay = layout?.clamped() ?: base
        val card = cardBox(w, h)
        lay = saved
        val rightRoom = w - HEAD_PAD - (card.right + HEAD_GAP)
        val leftRoom = card.left - HEAD_GAP - HEAD_PAD
        val left: Float
        val room: Float
        var y: Float
        val floor: Float
        when {
            rightRoom >= SIDE_MIN && rightRoom >= leftRoom -> { left = card.right + HEAD_GAP; room = rightRoom; y = card.top + HEAD_DROP; floor = card.bottom + WORD_BELOW + WORD_H }
            leftRoom >= SIDE_MIN -> { left = HEAD_PAD; room = leftRoom; y = card.top + HEAD_DROP; floor = card.bottom + WORD_BELOW + WORD_H }
            else -> { left = HEAD_PAD; room = w - 2 * HEAD_PAD; y = HEAD_TOP; floor = HEAD_TOP + 3 * HEAD_SIZE * HEAD_LEADING + TAG_H }
        }
        if (name.isNotEmpty() || kicker.isNotEmpty()) y = drawTag(canvas, left, y, room, name, kicker) + TAG_GAP
        if (words.isEmpty()) return
        val face = text(assets.headline, HEAD_SIZE, 0xFFFFFFFF.toInt(), 0.005f)
        var lines = wrap(words, face, room)
        while (face.textSize > HEAD_MIN && (y + lines.size * face.textSize * HEAD_LEADING > floor || lines.any { face.measureText(it) > room })) {
            face.textSize = maxOf(HEAD_MIN, face.textSize - 2f)
            lines = wrap(words, face, room)
        }
        // a single word wider than the room even at the smallest size shrinks on its own
        val widest = lines.maxOf { face.measureText(it) }
        if (widest > room) face.textSize = face.textSize * room / widest
        val step = face.textSize * HEAD_LEADING
        val drop = TextPaint(face).apply { color = HEAD_DROP_INK }
        face.setShadowLayer(face.textSize * 0.35f, 0f, face.textSize * 0.08f, HEAD_SHADOW)
        var base = y - face.fontMetrics.ascent * 0.92f
        for (l in lines) {
            canvas.drawText(l, left, base + face.textSize * 0.06f, drop)
            canvas.drawText(l, left, base, face)
            base += step
        }
    }

    /** The series tag: a white label, the small "BÖLÜM #4" over the series' name; returns its bottom. */
    private fun drawTag(canvas: Canvas, left: Float, top: Float, room: Float, name: String, kicker: String): Float {
        val big = text(assets.headline, TAG_SIZE, TAG_INK, 0.04f)
        val small = text(assets.modernHeavy, TAG_KICKER_SIZE, TAG_KICKER_INK, 0.12f)
        val inner = room - 2 * TAG_PAD
        val wide = maxOf(if (name.isEmpty()) 0f else big.measureText(name), if (kicker.isEmpty()) 0f else small.measureText(kicker))
        if (wide > inner) { big.textSize *= inner / wide; small.textSize *= inner / wide }
        val bigH = if (name.isEmpty()) 0f else big.textSize * 1.08f
        val smallH = if (kicker.isEmpty()) 0f else small.textSize * 1.3f
        val boxW = maxOf(if (name.isEmpty()) 0f else big.measureText(name), if (kicker.isEmpty()) 0f else small.measureText(kicker)) + 2 * TAG_PAD
        val box = RectF(left, top, left + boxW, top + TAG_PAD_V * 2 + smallH + bigH)
        shape.style = Paint.Style.FILL
        shape.color = 0xFFFFFFFF.toInt()
        shape.setShadowLayer(18f, 0f, 6f, 0x55000000)
        canvas.drawRect(box, shape)
        shape.clearShadowLayer()
        var y = box.top + TAG_PAD_V
        if (kicker.isNotEmpty()) {
            val fm = small.fontMetrics
            canvas.drawText(kicker, box.left + TAG_PAD, y - fm.ascent, small)
            y += smallH
        }
        if (name.isNotEmpty()) {
            val fm = big.fontMetrics
            canvas.drawText(name, box.left + TAG_PAD, y + (bigH - (fm.descent - fm.ascent)) / 2f - fm.ascent, big)
        }
        return box.bottom
    }

    /** [words] broken into lines no wider than [room] (a word wider than it gets a line of its own). */
    private fun wrap(words: String, p: TextPaint, room: Float): List<String> {
        val out = ArrayList<String>()
        var cur = ""
        for (word in words.split(Regex("\\s+"))) {
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (cur.isEmpty() || p.measureText(next) <= room) cur = next else { out += cur; cur = word }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    /** Where the word stands: a white pill centred under the card, as wide as its words (shrunk to the frame if long). */
    private fun wordBox(card: RectF, word: String, w: Int): RectF {
        val s = lay.cardScale
        val (label, value) = wordPaints(s)
        val pad = WORD_PAD * s
        var tw = label.measureText(CurtisCopy.wordLabel(lang)) + WORD_GAP_IN * s + value.measureText(word)
        val most = w - 2 * 24f - 2 * pad
        if (tw > most) tw = most
        val top = card.bottom + WORD_BELOW * s
        return RectF(card.centerX() - tw / 2f - pad, top, card.centerX() + tw / 2f + pad, top + WORD_H * s)
            .let { b -> if (b.left < 24f) RectF(24f, b.top, 24f + b.width(), b.bottom) else if (b.right > w - 24f) RectF(w - 24f - b.width(), b.top, w - 24f, b.bottom) else b }
    }

    private fun wordPaints(s: Float) = text(assets.modernBold, WORD_LABEL_SIZE * s, WORD_LABEL_INK) to text(assets.modernHeavy, WORD_SIZE * s, ASK_INK, -0.01f)

    /** "Kelime: Kelebek" on its pill under the card, tilted with the card as if pinned to it. */
    private fun drawWord(canvas: Canvas, card: RectF, box: RectF, word: String) {
        val s = lay.cardScale
        val (label, value) = wordPaints(s)
        val head = CurtisCopy.wordLabel(lang)
        val pad = WORD_PAD * s
        val gap = WORD_GAP_IN * s
        val need = label.measureText(head) + gap + value.measureText(word)
        val room = box.width() - 2 * pad
        if (need > room) { val k = room / need; label.textSize *= k; value.textSize *= k }
        canvas.save()
        canvas.rotate(CARD_TILT, card.centerX(), card.centerY())
        shape.style = Paint.Style.FILL
        shape.color = PAPER
        shape.setShadowLayer(22f * s, 0f, 8f * s, 0x4D000000)
        canvas.drawRoundRect(box, box.height() / 2f, box.height() / 2f, shape)
        shape.clearShadowLayer()
        val x = box.centerX() - (label.measureText(head) + gap + value.measureText(word)) / 2f
        val fm = value.fontMetrics
        val base = box.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(head, x, base, label)
        canvas.drawText(word, x + label.measureText(head) + gap, base, value)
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
        /** The hook: its top on the frame when it is not beside the card (under the platforms' own top bar), its letters' size and the smallest they shrink to, line height (a share of the size), the room kept at the frame's sides and from the card, how far under the card's top it starts, the least room beside the card it needs, and its shadow's inks. */
        const val HEAD_TOP = 170f
        const val HEAD_SIZE = 66f
        const val HEAD_MIN = 40f
        const val HEAD_LEADING = 1.12f
        const val HEAD_PAD = 44f
        const val HEAD_GAP = 36f
        const val HEAD_DROP = 6f
        const val SIDE_MIN = 300f
        const val HEAD_DROP_INK = 0x59000000
        const val HEAD_SHADOW = 0x66000000
        /** The series tag over the hook: the white label's side and top room, its name's size and ink, the small "BÖLÜM #4" over it, and the gap to the hook. */
        const val TAG_PAD = 16f
        const val TAG_PAD_V = 10f
        const val TAG_H = 72f
        const val TAG_SIZE = 38f
        const val TAG_INK = 0xFF111111.toInt()
        const val TAG_KICKER_SIZE = 27f
        const val TAG_KICKER_INK = 0xFF111111.toInt()
        const val TAG_GAP = 22f
        /** The word under the card: how far below it, the pill's height and side room, the gap between "Kelime:" and the word, and their sizes. */
        const val WORD_BELOW = 18f
        const val WORD_H = 76f
        const val WORD_PAD = 26f
        const val WORD_GAP_IN = 12f
        const val WORD_LABEL_SIZE = 32f
        const val WORD_SIZE = 44f
        const val WORD_LABEL_INK = 0xFF7A7A7A.toInt()
        const val BAND = 0xA6121216.toInt()
    }
}
