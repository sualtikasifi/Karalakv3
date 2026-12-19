package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioColors
import java.lang.ref.SoftReference
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The test's colours: a dark warm stage, the game's cream paper and orange, and one colour per part of the test. */
object MemoryColors {
    const val BG_TOP = 0xFF241619.toInt()
    const val BG_MID = 0xFF1B1017.toInt()
    const val BG_BOTTOM = 0xFF0E090D.toInt()
    const val ORANGE = StudioColors.ORANGE
    /** The orange of words over the dark stage: a step lighter, so it holds its own against white. */
    const val ORANGE_LIGHT = 0xFFFF9547.toInt()
    const val PURPLE = 0xFFA855F7.toInt()
    const val YELLOW = 0xFFFACC15.toInt()
    const val GREEN = 0xFF22C55E.toInt()
    const val RED = 0xFFEF4444.toInt()
    const val GOLD = 0xFFFBBF24.toInt()
    const val CREAM = StudioColors.CREAM
    const val INK = StudioColors.INK
    const val WHITE = 0xFFFFFFFF.toInt()
    /** The dark edge around white words. */
    const val OUTLINE = 0xFF1A0F0C.toInt()

    /** [a] to [b], [p] of the way. */
    fun mix(a: Int, b: Int, p: Float): Int {
        val q = p.coerceIn(0f, 1f)
        fun ch(shift: Int) = (((a ushr shift) and 0xFF) + (((b ushr shift) and 0xFF) - ((a ushr shift) and 0xFF)) * q).toInt().coerceIn(0, 255)
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun withAlpha(color: Int, alpha: Float): Int = (((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt() shl 24) or (color and 0xFFFFFF)
}

/**
 * The pictures every frame of the test reuses, drawn once: the stage behind everything, the doodles drifting over it, the
 * paper face and the orange back of a card, and a card's soft shadow. Kept while memory allows (the preview makes a new
 * renderer on every change; the export draws hundreds of frames), at the video's own size.
 */
class MemoryArt private constructor(
    val background: Bitmap,
    /** Half-size, drawn at twice its size: soft lines need no more, and it is a sixth of the memory. */
    val doodles: Bitmap,
    val paper: Bitmap,
    val back: Bitmap,
    val shadow: Bitmap
) {
    companion object {
        const val W = 1080
        const val H = 1920
        const val CARD = 760
        const val CARD_RADIUS = 46f
        const val SHADOW_PAD = 90
        const val DOODLE_TILE_H = 800

        @Volatile private var cached: SoftReference<MemoryArt>? = null

        fun get(assets: StudioAssets): MemoryArt =
            cached?.get() ?: synchronized(this) { cached?.get() ?: build(assets).also { cached = SoftReference(it) } }

        private fun build(assets: StudioAssets): MemoryArt =
            MemoryArt(background(), doodles(assets.display), paper(), back(assets), shadow())

        private fun background(): Bitmap {
            val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
            p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(MemoryColors.BG_TOP, MemoryColors.BG_MID, MemoryColors.BG_BOTTOM), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            // a soft spotlight from above onto the card: a stage, not a wall
            val cone = Path().apply {
                moveTo(W * 0.36f, 0f); lineTo(W * 0.64f, 0f); lineTo(W * 0.98f, H * 0.78f); lineTo(W * 0.02f, H * 0.78f); close()
            }
            p.shader = LinearGradient(0f, 0f, 0f, H * 0.78f, 0x16FFF1E0, 0x00FFF1E0, Shader.TileMode.CLAMP)
            c.drawPath(cone, p)
            // the edges fall away into the dark
            p.shader = RadialGradient(W / 2f, H * 0.47f, H * 0.68f, intArrayOf(0x00000000, 0x00000000, 0xA0000000.toInt()), floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            return bmp
        }

        /** Faint chalk doodles (stars, spirals, squiggles, pencils, question marks) in a tile that repeats top to bottom. */
        private fun doodles(display: Typeface): Bitmap {
            val w = W / 2
            val h = DOODLE_TILE_H / 2
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val r = Random(2024)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                color = 0x1EFFFFFF
            }
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = display; color = 0x1CFFFFFF; textAlign = Paint.Align.CENTER }
            repeat(22) { k ->
                val x = r.nextFloat() * w
                val y = r.nextFloat() * h
                val size = 16f + r.nextFloat() * 20f
                val angle = r.nextFloat() * 360f
                // drawn again a tile above or below when it crosses an edge, so the tile repeats without a seam
                for (dy in listOf(-h.toFloat(), 0f, h.toFloat())) {
                    if (y + dy < -size * 2 || y + dy > h + size * 2) continue
                    c.save()
                    c.translate(x, y + dy)
                    c.rotate(angle)
                    doodle(c, k % 8, size, p, text)
                    c.restore()
                }
            }
            return bmp
        }

        private fun doodle(c: Canvas, kind: Int, s: Float, p: Paint, text: Paint) {
            when (kind) {
                0 -> { // star
                    val path = Path()
                    for (i in 0 until 10) {
                        val a = Math.PI * i / 5 - Math.PI / 2
                        val rr = if (i % 2 == 0) s else s * 0.45f
                        val px = (cos(a) * rr).toFloat()
                        val py = (sin(a) * rr).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    c.drawPath(path, p)
                }
                1 -> { // spiral
                    val path = Path()
                    var a = 0.0
                    path.moveTo(0f, 0f)
                    while (a < Math.PI * 5) {
                        val rr = s * (a / (Math.PI * 5)).toFloat()
                        path.lineTo((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
                        a += 0.25
                    }
                    c.drawPath(path, p)
                }
                2 -> { // squiggle
                    val path = Path()
                    path.moveTo(-s * 1.4f, 0f)
                    var x = -s * 1.4f
                    var up = true
                    while (x < s * 1.4f) {
                        path.quadTo(x + s * 0.35f, if (up) -s * 0.6f else s * 0.6f, x + s * 0.7f, 0f)
                        x += s * 0.7f
                        up = !up
                    }
                    c.drawPath(path, p)
                }
                3 -> c.drawCircle(0f, 0f, s * 0.7f, p)
                4 -> { // pencil
                    c.drawRect(-s * 1.2f, -s * 0.25f, s * 0.6f, s * 0.25f, p)
                    val tip = Path().apply { moveTo(s * 0.6f, -s * 0.25f); lineTo(s * 1.15f, 0f); lineTo(s * 0.6f, s * 0.25f) }
                    c.drawPath(tip, p)
                    c.drawLine(-s * 0.85f, -s * 0.25f, -s * 0.85f, s * 0.25f, p)
                }
                5 -> { text.textSize = s * 2.2f; c.drawText("?", 0f, s * 0.75f, text) }
                6 -> { // zigzag
                    val path = Path()
                    path.moveTo(-s, s * 0.3f)
                    for (i in 0..4) path.lineTo(-s + (i + 0.5f) * s * 0.4f, if (i % 2 == 0) -s * 0.3f else s * 0.3f)
                    c.drawPath(path, p)
                }
                else -> { // heart
                    val path = Path().apply {
                        moveTo(0f, s * 0.7f)
                        cubicTo(-s * 1.3f, -s * 0.1f, -s * 0.5f, -s * 1.0f, 0f, -s * 0.35f)
                        cubicTo(s * 0.5f, -s * 1.0f, s * 1.3f, -s * 0.1f, 0f, s * 0.7f)
                    }
                    c.drawPath(path, p)
                }
            }
        }

        /** The card's face: cream paper with a light grain, a faint dot grid, a warm edge, lighter at the top. */
        private fun paper(): Bitmap {
            val bmp = Bitmap.createBitmap(CARD, CARD, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val box = RectF(0f, 0f, CARD.toFloat(), CARD.toFloat())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
            p.shader = LinearGradient(0f, 0f, 0f, CARD.toFloat(), 0xFFFFFBF3.toInt(), StudioColors.CREAM_DEEP, Shader.TileMode.CLAMP)
            c.drawRoundRect(box, CARD_RADIUS, CARD_RADIUS, p)
            p.shader = null
            c.save()
            val clip = Path().apply { addRoundRect(box, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW) }
            c.clipPath(clip)
            // the dot grid of a notebook page
            p.color = 0x16221E1A
            var gy = 38f
            while (gy < CARD) {
                var gx = 38f
                while (gx < CARD) { c.drawCircle(gx, gy, 2.2f, p); gx += 38f }
                gy += 38f
            }
            // grain: tiny specks, darker and lighter
            val r = Random(7)
            repeat(7_000) {
                p.color = if (r.nextBoolean()) 0x0D3A2416 else 0x10FFFFFF
                c.drawCircle(r.nextFloat() * CARD, r.nextFloat() * CARD, 0.6f + r.nextFloat() * 1.1f, p)
            }
            c.restore()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f
            p.color = StudioColors.CARD_EDGE
            c.drawRoundRect(RectF(2f, 2f, CARD - 2f, CARD - 2f), CARD_RADIUS - 2f, CARD_RADIUS - 2f, p)
            return bmp
        }

        /** The card's back: the game's orange, striped, framed, with the logo in a white disc. */
        private fun back(assets: StudioAssets): Bitmap {
            val bmp = Bitmap.createBitmap(CARD, CARD, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val box = RectF(0f, 0f, CARD.toFloat(), CARD.toFloat())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
            p.shader = LinearGradient(0f, 0f, CARD.toFloat(), CARD.toFloat(), 0xFFFF9A45.toInt(), 0xFFE2540A.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(box, CARD_RADIUS, CARD_RADIUS, p)
            p.shader = null
            c.save()
            c.clipPath(Path().apply { addRoundRect(box, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW) })
            p.color = 0x16FFFFFF
            p.strokeWidth = 26f
            p.style = Paint.Style.STROKE
            var x = -CARD.toFloat()
            while (x < CARD * 2f) { c.drawLine(x, 0f, x + CARD, CARD.toFloat(), p); x += 58f }
            c.restore()
            p.color = 0x8CFFFFFF.toInt()
            p.strokeWidth = 7f
            c.drawRoundRect(RectF(24f, 24f, CARD - 24f, CARD - 24f), CARD_RADIUS - 18f, CARD_RADIUS - 18f, p)
            p.style = Paint.Style.FILL
            p.color = 0xFFFFFFFF.toInt()
            val cx = CARD / 2f
            p.setShadowLayer(26f, 0f, 8f, 0x55000000)
            c.drawCircle(cx, cx, 170f, p)
            p.clearShadowLayer()
            val logo = assets.logo
            if (logo != null) {
                val s = 290f
                c.drawBitmap(logo, null, RectF(cx - s / 2, cx - s / 2, cx + s / 2, cx + s / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            } else {
                val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = assets.display; textSize = 260f; color = MemoryColors.ORANGE; textAlign = Paint.Align.CENTER }
                c.drawText("?", cx, cx + 95f, t)
            }
            return bmp
        }

        private fun shadow(): Bitmap {
            val size = CARD + SHADOW_PAD * 2
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB0000000.toInt(); maskFilter = BlurMaskFilter(40f, BlurMaskFilter.Blur.NORMAL) }
            c.drawRoundRect(RectF(SHADOW_PAD + 10f, SHADOW_PAD + 10f, SHADOW_PAD + CARD - 10f, SHADOW_PAD + CARD - 10f), CARD_RADIUS, CARD_RADIUS, p)
            return bmp
        }
    }
}

/**
 * Lettering with some words standing out ("*5 çizim* ezberle": those two in orange), white over a dark edge and a soft
 * shadow, shrunk until it fits its lines. Layouts are kept by content: a hook on screen for the whole video is laid out once.
 */
class AccentText {
    private class Built(val plain: StaticLayout, val colored: StaticLayout)

    private val cache = HashMap<String, Built>()

    @android.annotation.SuppressLint("WrongConstant")
    private fun layout(text: CharSequence, width: Int, size: Float, face: Typeface, color: Int, spacing: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color }, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setLineSpacing(0f, spacing)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
            .build()

    private fun build(marked: String, width: Int, size: Float, maxLines: Int, face: Typeface, fill: Int, accent: Int, spacing: Float): Built {
        val runs = MemoryCopy.spans(marked)
        val plain = runs.joinToString("") { it.first }
        val span = SpannableString(plain)
        var at = 0
        runs.forEach { (run, on) ->
            if (on && run.isNotEmpty()) span.setSpan(ForegroundColorSpan(accent), at, at + run.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            at += run.length
        }
        var s = size
        while (true) {
            val p = layout(plain, width, s, face, fill, spacing)
            if (p.lineCount <= maxLines || s <= size * 0.5f) return Built(p, layout(span, width, s, face, fill, spacing))
            s *= 0.93f
        }
    }

    /** Draws [marked] centred on ([cx], [cy]); returns how tall it is. [outline] 0 draws no edge. */
    fun draw(
        canvas: Canvas, marked: String, cx: Float, cy: Float, width: Int, size: Float, maxLines: Int, face: Typeface,
        fill: Int = MemoryColors.WHITE, accent: Int = MemoryColors.ORANGE_LIGHT, outline: Float = size * 0.16f,
        outlineColor: Int = MemoryColors.OUTLINE, shadow: Boolean = true, spacing: Float = 0.98f
    ): Float {
        if (marked.isBlank()) return 0f
        val key = "$marked|$width|$size|$maxLines|${face.hashCode()}|$fill|$accent|$spacing"
        val b = cache.getOrPut(key) { build(marked, width, size, maxLines, face, fill, accent, spacing) }
        val h = b.plain.height.toFloat()
        canvas.save()
        canvas.translate(cx - width / 2f, cy - h / 2f)
        val p = b.plain.paint
        p.strokeJoin = Paint.Join.ROUND
        if (shadow) {
            p.style = Paint.Style.FILL_AND_STROKE
            p.strokeWidth = outline
            p.color = 0x99000000.toInt()
            p.maskFilter = BlurMaskFilter(size * 0.2f, BlurMaskFilter.Blur.NORMAL)
            canvas.translate(0f, size * 0.07f)
            b.plain.draw(canvas)
            canvas.translate(0f, -size * 0.07f)
            p.maskFilter = null
        }
        if (outline > 0f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = outline
            p.color = outlineColor
            b.plain.draw(canvas)
        }
        p.style = Paint.Style.FILL
        b.colored.paint.style = Paint.Style.FILL
        b.colored.draw(canvas)
        canvas.restore()
        return h
    }

    /** How wide the widest line and how tall [marked] is laid out with these settings. */
    fun measure(marked: String, width: Int, size: Float, maxLines: Int, face: Typeface, spacing: Float = 0.98f): Pair<Float, Float> {
        if (marked.isBlank()) return 0f to 0f
        val key = "$marked|$width|$size|$maxLines|${face.hashCode()}|${MemoryColors.WHITE}|${MemoryColors.ORANGE_LIGHT}|$spacing"
        val b = cache.getOrPut(key) { build(marked, width, size, maxLines, face, MemoryColors.WHITE, MemoryColors.ORANGE_LIGHT, spacing) }
        val w = (0 until b.plain.lineCount).maxOf { b.plain.getLineWidth(it) }
        return min(w, width.toFloat()) to b.plain.height.toFloat()
    }
}
