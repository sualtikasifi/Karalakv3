package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Ease
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioAssets
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.serialization.Serializable

/**
 * A comment read out over a "Tom Curtis" video, drawn like one cropped from a social app: the name, the comment, and
 * under it its age, "Yanıtla" and the likes. [voice] is its ElevenLabs reading (a file in the project's media folder,
 * [voiceMs] long); with [pause] the video stands still while it is read.
 */
@Serializable
data class RealComment(
    val user: String = "",
    val text: String = "",
    val likes: String = "",
    val age: String = "",
    val voice: String? = null,
    val voiceMs: Long = 0L,
    val pause: Boolean = false,
    /** The ElevenLabs voice that reads it (empty: the one chosen in the voice settings): one comment a young man's, the next a girl's. */
    val voiceId: String = "",
    /** When its card comes in, in ms of the finished video; [AUTO]: right after the one before it. */
    val startMs: Long = AUTO,
    /** How fast it is read, pitch kept (1 = as recorded); 0: the video's [RealReveal.commentSpeed]. */
    val speed: Float = 0f,
    /** Where its card sits (its middle, as a share of the video's height); below 0: the video's [RealReveal.commentY]. */
    val y: Float = -1f
) {
    /** The comment with new words; its voice goes unless the words stay the same. */
    fun withText(words: String): RealComment = if (words == text) this else copy(text = words, voice = null, voiceMs = 0L)

    /** The comment read by another voice; the old reading goes with the old voice. */
    fun withVoiceId(id: String): RealComment = if (id == voiceId) this else copy(voiceId = id, voice = null, voiceMs = 0L)

    val voiced: Boolean get() = voice != null && voiceMs > 0L

    /** How long the reading takes as played, at [global] speed unless it has its own. */
    fun readMs(global: Float): Long = if (voiceMs <= 0L) 0L else (voiceMs / speedOf(global)).toLong()

    fun speedOf(global: Float): Float = (if (speed > 0f) speed else global).coerceIn(CommentTimeline.SPEED_MIN, CommentTimeline.SPEED_MAX)

    companion object {
        const val AUTO = -1L
    }
}

/** Where one comment is on the finished video: its card from [startMs] to [endMs], its voice from [voiceAt]. */
data class CommentSpan(val index: Int, val startMs: Long, val endMs: Long, val voiceAt: Long, val voiceMs: Long, val pause: Boolean, val speed: Float = 1f) {
    val durationMs: Long get() = endMs - startMs
}

/**
 * When the comments come: each at the second it was given (without one, right after the one before it; the first at
 * [FIRST_AT]), its card up for as long as its reading takes (a silent one for as long as it takes to read). Only the
 * automatic places keep clear of the card before and of [FIRST_AT]; a second given by hand is kept as given. A comment that pauses the video stretches it:
 * the clip stands still on its frame for that long, and carries on where it stopped.
 */
object CommentTimeline {
    const val MAX = 8
    const val DEFAULT_Y = 0.5f
    /** A comment is read this much faster than ElevenLabs says it unless asked otherwise: its pace is slow for a short video. */
    const val DEFAULT_SPEED = 1.25f
    const val SPEED_MIN = 0.8f
    const val SPEED_MAX = 1.8f
    /** The first comment never comes in before this: the first second and a half belong to the real thing and its sound. */
    const val FIRST_AT = 2_000L
    /** The card comes in over this long, and its voice a beat after it. */
    const val POP_MS = 220L
    const val VOICE_LEAD = 300L
    const val TAIL_MS = 600L
    const val OUT_MS = 180L
    const val GAP_MS = 250L

    /** How long a comment's card stays up. */
    fun showMs(c: RealComment, speed: Float = 1f): Long =
        if (c.voiced) VOICE_LEAD + c.readMs(speed) + TAIL_MS else (1_200L + c.text.trim().length * 45L).coerceIn(1_800L, 5_000L)

    /** The comments that are shown: those with words. */
    fun shown(comments: List<RealComment>): List<IndexedValue<RealComment>> = comments.withIndex().filter { it.value.text.isNotBlank() }.take(MAX)

    /** The comments' places on the finished video. */
    fun spans(comments: List<RealComment>, speed: Float = 1f): List<CommentSpan> {
        var free = FIRST_AT
                return shown(comments).map { (i, c) ->
            // a second given by hand is kept exactly (even over the hook or the card before it); only the automatic place keeps clear of them
            val start = if (c.startMs >= 0L) c.startMs else free
            val ms = showMs(c, speed)
            CommentSpan(i, start, start + ms, start + VOICE_LEAD, if (c.voiced) c.readMs(speed) else 0L, c.pause, c.speedOf(speed)).also { free = start + ms + GAP_MS }
        }
    }

    /** The soonest comment [index] may come in: when the one before it has gone (0 for the first). */
    fun earliestAt(comments: List<RealComment>, index: Int, speed: Float = 1f): Long =
        spans(comments.mapIndexed { i, c -> if (i == index) c.copy(startMs = RealComment.AUTO) else c }, speed).lastOrNull { it.index < index }?.endMs ?: FIRST_AT

    /** How long the video stands still in all. */
    fun pausedMs(spans: List<CommentSpan>): Long = spans.filter { it.pause }.sumOf { it.durationMs }

    /** The moment of the video itself (its clip's time) at [t] of the finished video: it stands still through every paused comment. */
    fun sourceAt(t: Long, spans: List<CommentSpan>): Long {
        var shift = 0L
        for (s in spans) {
            if (!s.pause) continue
            if (t < s.startMs) break
            if (t < s.endMs) return s.startMs - shift
            shift += s.durationMs
        }
        return t - shift
    }

    /**
     * Stretch [from] until [to] of the video itself as it plays on the finished video: the parts between the pauses,
     * each as (its start on the finished video, its start in the video itself, its length).
     */
    fun pieces(from: Long, to: Long, spans: List<CommentSpan>): List<Triple<Long, Long, Long>> {
        val out = mutableListOf<Triple<Long, Long, Long>>()
        var shift = 0L
        var at = from
        for (s in spans) {
            if (!s.pause) continue
            val cut = s.startMs - shift
            if (cut > at && at < to) {
                val end = minOf(cut, to)
                out += Triple(at + shift, at, end - at)
                at = end
            }
            shift += s.durationMs
        }
        if (at < to) out += Triple(at + shift, at, to - at)
        return out
    }
}

/** Draws the comment card: white, rounded, like a comment cropped out of the app it was written in. */
/** The comment card's white, at about 85%. */
private const val CARD_FILL = 0xD9FFFFFF.toInt()
/** The comment's letters, and the smallest a very long comment is set at to fit the frame. */
private const val BODY_SIZE = 44f
private const val BODY_MIN = 26f

class CommentCard(private val assets: StudioAssets, private val lang: StudioLang) {
    /** A little see-through, so the real thing shows behind it; no shadow, which would grey it through the white. */
    private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_FILL }
    private val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = assets.modernHeavy; textSize = 40f; color = 0xFF121212.toInt() }
    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = assets.modernText; textSize = BODY_SIZE; color = 0xFF161616.toInt() }
    private val meta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = assets.modernBold; textSize = 33f; color = 0xFF8A8A8A.toInt() }
    private val heart = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.2f; color = 0xFF8A8A8A.toInt(); strokeJoin = Paint.Join.ROUND }
    private val heartPath = Path()
    private val layouts = HashMap<String, StaticLayout>()

    /** The comment's whole text at [size] (no line limit: a long comment is set smaller, see [draw]). */
    private fun layout(text: String, width: Int, size: Float): StaticLayout = layouts.getOrPut("$size|$width|$text") {
        val paint = TextPaint(body).apply { textSize = size }
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setIncludePad(false).setLineSpacing(8f * size / BODY_SIZE, 1f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
    }

    /** [c] at [p] (0..1) of its time on screen, its middle at [centerY] of a [w] × [h] frame. */
    fun draw(canvas: Canvas, c: RealComment, p: Float, spanMs: Long, w: Int, h: Int, centerY: Float) {
        val inA = (p * spanMs / CommentTimeline.POP_MS).coerceIn(0f, 1f)
        val outA = ((1f - p) * spanMs / CommentTimeline.OUT_MS).coerceIn(0f, 1f)
        val a = minOf(Ease.inOut(inA), outA)
        if (a <= 0f) return
        val scale = 0.92f + 0.08f * Ease.backOut(inA)
        val margin = 64f
        val pad = 40f
        val cw = w - 2 * margin
        val textW = (cw - 2 * pad).toInt().coerceAtLeast(1)
        val user = c.user.trim().ifBlank { "kullanici" }
        // the whole comment is shown: a long one is set smaller until the card fits the frame
        val chrome = pad + 44f + 14f + 26f + 38f + pad * 0.8f
        var size = BODY_SIZE
        var text = layout(c.text.trim(), textW, size)
        while (chrome + text.height > h - 160f && size > BODY_MIN) {
            size = maxOf(BODY_MIN, size - 2f)
            text = layout(c.text.trim(), textW, size)
        }
        val ch = chrome + text.height
        val top = (centerY * h - ch / 2).coerceIn(80f, maxOf(80f, h - ch - 80f))
        val box = RectF(margin, top, margin + cw, top + ch)
        canvas.save()
        canvas.scale(scale, scale, box.centerX(), box.centerY())
        canvas.saveLayerAlpha(null, (255 * a).toInt())
        canvas.drawRoundRect(box, 22f, 22f, card)
        var y = box.top + pad
        canvas.drawText(TextUtils.ellipsize(user, name, textW.toFloat(), TextUtils.TruncateAt.END).toString(), box.left + pad, y + 36f, name)
        y += 44f + 14f
        canvas.save(); canvas.translate(box.left + pad, y); text.draw(canvas); canvas.restore()
        y += text.height + 26f
        val base = y + 30f
        var x = box.left + pad
        c.age.trim().takeIf { it.isNotEmpty() }?.let { canvas.drawText(it, x, base, meta); x += meta.measureText(it) + 48f }
        canvas.drawText(reply(), x, base, meta)
        // the likes on the right, after an outlined heart
        val likes = c.likes.trim()
        val likesW = if (likes.isEmpty()) 0f else meta.measureText(likes)
        val hx = box.right - pad - likesW - (if (likes.isEmpty()) 0f else 14f) - 40f
        drawHeart(canvas, hx, base - 30f, 40f)
        if (likes.isNotEmpty()) canvas.drawText(likes, box.right - pad - likesW, base, meta)
        canvas.restore()
        canvas.restore()
    }

    private fun drawHeart(canvas: Canvas, left: Float, top: Float, size: Float) {
        val s = size
        heartPath.reset()
        heartPath.moveTo(left + s / 2, top + s * 0.92f)
        heartPath.cubicTo(left - s * 0.1f, top + s * 0.5f, left + s * 0.05f, top - s * 0.02f, left + s / 2, top + s * 0.25f)
        heartPath.cubicTo(left + s * 0.95f, top - s * 0.02f, left + s * 1.1f, top + s * 0.5f, left + s / 2, top + s * 0.92f)
        heartPath.close()
        canvas.drawPath(heartPath, heart)
    }

    private fun reply(): String = when (lang) {
        StudioLang.Tr -> "Yanıtla"
        StudioLang.En -> "Reply"
        StudioLang.Pt -> "Responder"
        StudioLang.Es -> "Responder"
    }
}

/** A comment kept from an earlier video, with how many videos it has been in. */
data class LibraryComment(val comment: RealComment, val uses: Int) {
    val key: String get() = CommentLibrary.key(comment)
}

/**
 * The comments of the videos already made, gathered so that a new video can take them without typing or voicing again:
 * the voice file of an earlier reading is kept with the video, so it plays as it is. The least used come first.
 */
object CommentLibrary {
    fun key(c: RealComment): String = StudioCopy.normalize(c.user) + "|" + StudioCopy.normalize(c.text)

    /**
     * Every different comment in [videos] (each video's comment list), but those [exclude]d (the ones already in the
     * video being made). A comment read by voice wins over the same one without; [videos] is newest first.
     */
    fun collect(videos: List<List<RealComment>>, exclude: List<RealComment>): List<LibraryComment> {
        val skip = exclude.map { key(it) }.toSet()
        val best = LinkedHashMap<String, RealComment>()
        val uses = HashMap<String, Int>()
        videos.forEach { list ->
            list.filter { it.text.isNotBlank() }.map { key(it) to it }.distinctBy { it.first }.forEach { (k, c) ->
                if (k in skip) return@forEach
                uses[k] = (uses[k] ?: 0) + 1
                val old = best[k]
                if (old == null || (!old.voiced && c.voiced)) best[k] = c
            }
        }
        return best.entries.map { (k, c) -> LibraryComment(c, uses.getValue(k)) }
            .sortedWith(compareBy<LibraryComment> { it.uses }.thenByDescending { it.comment.voiced })
    }

    /** The comment as it goes into a new video: its own place and time are not carried over; the voice only if its file is still there. */
    fun forVideo(c: RealComment, voiceExists: (String) -> Boolean): RealComment {
        val keep = c.voice != null && c.voiced && voiceExists(c.voice)
        return c.copy(startMs = RealComment.AUTO, voice = if (keep) c.voice else null, voiceMs = if (keep) c.voiceMs else 0L)
    }
}
