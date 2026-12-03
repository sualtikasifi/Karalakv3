package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.presentation.theme.PenColor

/** Which tool [DrawableCanvas] is currently interpreting drag gestures as. */
enum class DrawTool { PEN, ERASER }

private const val ERASE_TOUCH_RADIUS_PX = 28f

/** True if [point] comes within [ERASE_TOUCH_RADIUS_PX] of any segment in [stroke]. */
private fun strokeHitBy(stroke: DrawingStroke, point: Offset): Boolean {
    if (stroke.isEmpty()) return false
    if (stroke.size == 1) {
        val only = Offset(stroke.first().x, stroke.first().y)
        return kotlin.math.hypot(point.x - only.x, point.y - only.y) <= ERASE_TOUCH_RADIUS_PX
    }
    for (i in 0 until stroke.size - 1) {
        val ax = stroke[i].x; val ay = stroke[i].y
        val abx = stroke[i + 1].x - ax; val aby = stroke[i + 1].y - ay
        val lengthSq = abx * abx + aby * aby
        val t = if (lengthSq <= 0f) 0f else (((point.x - ax) * abx + (point.y - ay) * aby) / lengthSq).coerceIn(0f, 1f)
        val dx = point.x - (ax + t * abx); val dy = point.y - (ay + t * aby)
        if (dx * dx + dy * dy <= ERASE_TOUCH_RADIUS_PX * ERASE_TOUCH_RADIUS_PX) return true
    }
    return false
}

/**
 * Read-only re-render of stored vector strokes — used on the Guess screen and
 * result thumbnails. Points are stored in the pixel coordinates of whatever
 * canvas they were originally drawn on (the full-size Drawing screen), so
 * this scales+centers the strokes' bounding box to fit whatever (possibly
 * much smaller, e.g. a Result-screen grid thumbnail) canvas they're re-drawn
 * into here — otherwise only the top-left sliver of a differently-sized
 * canvas would overlap the original drawing's coordinate range.
 */
@Composable
fun StrokeCanvas(
    strokes: List<DrawingStroke>,
    modifier: Modifier = Modifier,
    strokeColor: Color = PenColor,
    strokeWidthPx: Float = 9f,
    // A cosmetic pen (see domain.model.PenSkin). Null keeps the plain
    // strokeColor above, which is what thumbnails and the tutorial want —
    // a Rainbow gradient at 40dp is just mud.
    penSkin: PenSkin? = null,
    // A premium pen's effects keep moving when this is true (a drawing shown on its own); thumbnails stay still.
    animated: Boolean = false,
    // How thin a line may get when the drawing is shrunk; a thumbnail that wants its pen's colour to read passes more.
    minStrokeWidthPx: Float = 1.6f
) {
    val penTime = rememberPenTime(animated && penSkin?.effect?.isPremium == true)
    Canvas(modifier = modifier) {
        val fit = strokeFitFor(strokes) ?: return@Canvas
        val time = penTime.value
        clipRect {
            var distance = 0f
            strokes.forEach { stroke -> distance = drawFittedStroke(stroke, fit, penSkin, strokeColor, strokeWidthPx, distance, time, minStrokeWidthPx) }
        }
    }
}

/**
 * How one drawing's own pixel coordinates map into the canvas it is being
 * re-drawn into — see [strokeFitFor].
 *
 * Shared rather than recomputed per renderer because the mapping has to be
 * IDENTICAL everywhere the same drawing appears: [ReplayStrokeCanvas] draws
 * a growing prefix of the very strokes [StrokeCanvas] draws whole, and if the
 * two fitted them differently the drawing would visibly jump at the moment
 * the replay handed over to the static render.
 */
internal class StrokeFit(
    private val minX: Float,
    private val minY: Float,
    val scale: Float,
    private val offsetX: Float,
    private val offsetY: Float
) {
    fun map(point: DrawingPoint): Offset = Offset(
        x = offsetX + (point.x - minX) * scale,
        y = offsetY + (point.y - minY) * scale
    )
}

/**
 * Scales and centres [strokes]' bounding box into this draw scope, or null
 * when there is nothing to draw.
 *
 * Points are stored in the pixel coordinates of whatever canvas they were
 * originally drawn on (the full-size Drawing screen), so without this only
 * the top-left sliver of a differently-sized canvas would overlap the
 * original drawing's coordinate range.
 *
 * Note the fit is computed from ALL the strokes even when only some are
 * about to be drawn. A replay that re-fitted itself to the strokes drawn so
 * far would rescale the picture on every frame, so the first stroke would
 * fill the canvas and then shrink as the rest arrived.
 */
internal fun DrawScope.strokeFitFor(strokes: List<DrawingStroke>): StrokeFit? = strokeFitFor(strokes, size.width, size.height)

/** [strokeFitFor] for a canvas of a known pixel size, so a screen can ask where the drawing will land without drawing it. */
internal fun strokeFitFor(strokes: List<DrawingStroke>, width: Float, height: Float): StrokeFit? {
    val allPoints = strokes.asSequence().flatten()
    val minX = allPoints.minOfOrNull { it.x } ?: return null
    val maxX = allPoints.maxOf { it.x }
    val minY = allPoints.minOfOrNull { it.y } ?: return null
    val maxY = allPoints.maxOf { it.y }
    val contentWidth = (maxX - minX).coerceAtLeast(1f)
    val contentHeight = (maxY - minY).coerceAtLeast(1f)

    val paddingPx = minOf(width, height) * 0.08f
    val availableWidth = (width - paddingPx * 2).coerceAtLeast(1f)
    val availableHeight = (height - paddingPx * 2).coerceAtLeast(1f)
    val scale = minOf(availableWidth / contentWidth, availableHeight / contentHeight)

    return StrokeFit(
        minX = minX,
        minY = minY,
        scale = scale,
        offsetX = (width - contentWidth * scale) / 2f,
        offsetY = (height - contentHeight * scale) / 2f
    )
}

/**
 * Whether any stroke, once fitted through [fit], runs through [rect] (the lines between the sampled points count too: a fast
 * stroke has few samples, so it can cross a small rectangle without a single sample landing in it).
 */
internal fun strokesCross(strokes: List<DrawingStroke>, fit: StrokeFit, rect: androidx.compose.ui.geometry.Rect): Boolean {
    val step = (minOf(rect.width, rect.height) / 4f).coerceAtLeast(2f)
    for (stroke in strokes) {
        var prev: Offset? = null
        for (point in stroke) {
            val cur = fit.map(point)
            val from = prev
            if (from == null) {
                if (rect.contains(cur)) return true
            } else {
                val dx = cur.x - from.x
                val dy = cur.y - from.y
                val n = kotlin.math.ceil(kotlin.math.hypot(dx, dy) / step).toInt().coerceAtLeast(1)
                for (i in 1..n) {
                    val t = i / n.toFloat()
                    if (rect.contains(Offset(from.x + dx * t, from.y + dy * t))) return true
                }
            }
            prev = cur
        }
    }
    return false
}

/**
 * Draws one stroke (or a prefix of one) through [fit]. Empty strokes draw
 * nothing. Returns the drawn distance so far ([startDistance] plus this
 * stroke's own length) — see [drawPenStroke], which this delegates to so a
 * gradient pen's colour keeps tracking usage across re-renders too.
 */
internal fun DrawScope.drawFittedStroke(
    stroke: List<DrawingPoint>,
    fit: StrokeFit,
    penSkin: PenSkin?,
    strokeColor: Color,
    strokeWidthPx: Float,
    startDistance: Float,
    timeSec: Float = 0f,
    minWidthPx: Float = 1.6f
): Float = drawPenStroke(stroke.map(fit::map), penSkin, strokeColor, fittedStrokeWidth(strokeWidthPx, fit.scale, minWidthPx), startDistance, timeSec)

/**
 * The pen width scaled along with the drawing. A fixed width turned a drawing shrunk into a small thumbnail into a
 * black blob (a calendar's grid lines, nine pixels thick at a tenth of the size, simply merged); capped so a small
 * drawing blown up to fill a large canvas does not turn into a marker either.
 */
private fun fittedStrokeWidth(widthPx: Float, scale: Float, minPx: Float = 1.6f): Float = (widthPx * scale).coerceIn(minPx.coerceAtMost(widthPx * 1.5f), widthPx * 1.5f)

/**
 * Interactive drawing surface. Points are captured as raw [Offset]s while
 * dragging and only converted/emitted as a finished [DrawingStroke] on
 * drag-end, so the ViewModel only ever sees complete strokes.
 *
 * [onStrokeProgress] additionally reports the in-progress stroke on every
 * move, not just at drag-end — so if the drawing timer runs out mid-stroke
 * (finger still down), the ViewModel already has the latest partial points
 * and can save them as part of that word's drawing instead of losing them
 * or letting them bleed into the next word's canvas.
 *
 * Callers should wrap this composable in `key(wordId) { ... }` per turn so
 * its remembered drag state (and any gesture still in flight) is fully
 * discarded when a new word starts — otherwise a drag that's still active
 * when the timer flips to the next word keeps writing into the new canvas.
 */
@Composable
fun DrawableCanvas(
    liveStrokes: List<DrawingStroke>,
    onStrokeFinished: (DrawingStroke) -> Unit,
    modifier: Modifier = Modifier,
    onStrokeProgress: (DrawingStroke) -> Unit = {},
    tool: DrawTool = DrawTool.PEN,
    onEraseStroke: (DrawingStroke) -> Unit = {},
    strokeColor: Color = PenColor,
    strokeWidthPx: Float = 9f,
    /** The player's chosen cosmetic pen — see domain.model.PenSkin. */
    penSkin: PenSkin? = null
) {
    // A SnapshotStateList so a fast drag's onDrag callbacks (many per frame)
    // append in place instead of `inProgress = inProgress + point` copying
    // the whole growing list on every single point.
    val inProgress = remember { mutableStateListOf<Offset>() }

    // The pointerInput block below is keyed only on `tool`, so its lambda is
    // NOT restarted when the stroke list changes — capturing `liveStrokes`
    // directly would freeze the eraser's hit-test against whatever strokes
    // existed when the tool was last switched, making every stroke drawn
    // since then un-erasable. These keep the gesture handler reading current
    // values without re-attaching the detector mid-drag.
    val currentStrokes by rememberUpdatedState(liveStrokes)
    val currentOnErase by rememberUpdatedState(onEraseStroke)

    // Committed strokes rebuilt into ready-to-draw Path/dot objects only when
    // the stroke LIST itself changes (a whole stroke finishes, is erased, or
    // undone) — not on every pointer-move event. Previously every stroke's
    // full point history was re-walked with moveTo/lineTo on every single
    // onDrag callback (because it lived in the same draw scope as the
    // in-progress stroke), so drawing got visibly less smooth the more
    // strokes had already accumulated in a turn. Now the per-frame draw
    // scope only ever rebuilds the one small in-progress stroke.
    //
    // Only used for a flat pen (or none): a gradient pen's colour depends on
    // how far into the drawing each point falls (see drawPenStroke), which a
    // pre-baked Path/dot has already thrown away — that path draws committed
    // strokes point-by-point every frame instead, same as the in-progress one.
    val committed = remember(liveStrokes, strokeWidthPx) {
        liveStrokes.mapNotNull { stroke -> stroke.toRenderable() }
    }
    val isGradientPen = penSkin?.isGradient == true
    // A gradient pen walks its committed strokes point by point on every frame of a drag: their points are turned into
    // Offsets once per change of the stroke list, not again on every pointer move.
    val committedOffsets = remember(liveStrokes, isGradientPen) {
        if (!isGradientPen) emptyList() else liveStrokes.map { stroke -> stroke.map { Offset(it.x, it.y) } }
    }
    // A premium pen (see PenEffect) is built once per finished stroke and only re-coloured each frame — the clock
    // is read in the draw scope below, so nothing recomposes.
    val isPremiumPen = penSkin?.effect?.isPremium == true
    val penTime = rememberPenTime(isPremiumPen)
    val committedGeometry = remember(liveStrokes, isPremiumPen) {
        if (!isPremiumPen) emptyList() else {
            var distance = 0f
            liveStrokes.mapNotNull { stroke ->
                buildPenGeometry(stroke.map { Offset(it.x, it.y) }, distance)?.also { distance = it.endDistance }
            }
        }
    }

    Canvas(
        modifier = modifier
            // Keyed on `tool` so switching between pen/eraser tears down and
            // re-attaches gesture detection cleanly instead of a drag begun
            // under one tool being interpreted under the other mid-gesture.
            .pointerInput(tool) {
                // Compose keeps delivering onDrag callbacks for a gesture
                // that started inside this Modifier even once the finger
                // has moved past its edges — nothing about pointer input
                // clips positions to the composable's own bounds. Left
                // unclamped, a single fast drag off the paper recorded a
                // point far outside the canvas: it drew a line running off
                // the frame on THIS screen, and on every other screen that
                // re-fits the same stroke to its own bounding box (the
                // opponent's gallery, the result thumbnails) that one wild
                // point inflated the box enough to shrink the whole drawing
                // down to a sliver. Clamping at capture time is the single
                // fix for both.
                fun Offset.clampToCanvas() = Offset(
                    x.coerceIn(0f, size.width.toFloat()),
                    y.coerceIn(0f, size.height.toFloat())
                )
                if (tool == DrawTool.ERASER) {
                    detectDragGestures(
                        onDrag = { change, _ ->
                            val point = change.position.clampToCanvas()
                            currentStrokes.firstOrNull { strokeHitBy(it, point) }
                                ?.let(currentOnErase)
                        }
                    )
                } else {
                    // The stroke under the finger is handed over ONCE, as a list that keeps growing in place: copying every
                    // point so far on each move made a long stroke quadratic (a 500-point line built ~125 000 points of
                    // garbage), which a slow phone feels as the pen stuttering. The ViewModels copy it when they keep it.
                    var live = ArrayList<DrawingPoint>()
                    detectDragGestures(
                        onDragStart = { offset ->
                            val p = offset.clampToCanvas()
                            inProgress.clear()
                            inProgress.add(p)
                            live = ArrayList<DrawingPoint>(256).apply { add(DrawingPoint(p.x, p.y)) }
                            onStrokeProgress(live)
                        },
                        onDrag = { change, _ ->
                            val p = change.position.clampToCanvas()
                            inProgress.add(p)
                            live.add(DrawingPoint(p.x, p.y))
                        },
                        onDragEnd = {
                            if (live.size >= 2) onStrokeFinished(live.toList())
                            inProgress.clear()
                            live = ArrayList()
                            onStrokeProgress(emptyList())
                        }
                    )
                }
            }
            // A stationary tap never moves past detectDragGestures' touch
            // slop, so it wouldn't reach onDragStart/onDragEnd at all —
            // without this, a quick "reminder dot" tap would be silently
            // lost instead of saved as a single-point stroke. Eraser mode
            // has no equivalent single-tap behavior — a tap alone doesn't
            // erase anything, only a drag that actually crosses a stroke.
            .pointerInput(tool) {
                if (tool == DrawTool.PEN) {
                    detectTapGestures(
                        onTap = { offset -> onStrokeFinished(listOf(DrawingPoint(offset.x, offset.y))) }
                    )
                }
            }
    ) {
        // Belt-and-suspenders against the same overflow the pointer input
        // above now prevents at the source: a stroke saved before that fix
        // (or replayed from an opponent's older client) can still carry an
        // out-of-bounds point, and this keeps it from drawing past the frame.
        clipRect {
            if (isPremiumPen && penSkin != null) {
                val time = penTime.value
                val width = strokeWidthPx * PREMIUM_PEN_WIDTH
                committedGeometry.forEach { drawPenGeometry(it, penSkin, width, time) }
                if (inProgress.isNotEmpty()) {
                    buildPenGeometry(inProgress.toList(), committedGeometry.lastOrNull()?.endDistance ?: 0f)
                        ?.let { drawPenGeometry(it, penSkin, width, time) }
                }
            } else if (isGradientPen) {
                // Walked point-by-point in drawing order so the colour keeps
                // tracking total ink used across every committed stroke, then
                // continues into the one still being drawn.
                var distance = 0f
                committedOffsets.forEach { stroke ->
                    distance = drawPenStroke(stroke, penSkin, strokeColor, strokeWidthPx, distance)
                }
                drawPenStroke(inProgress.toList(), penSkin, strokeColor, strokeWidthPx, distance)
            } else {
                val strokeStyle = Stroke(width = strokeWidthPx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val paint: Brush = SolidColor(penSkin?.let { Color(it.colors.first()) } ?: strokeColor)
                committed.forEach { it.draw(this, paint, strokeWidthPx, strokeStyle) }
                when {
                    inProgress.size == 1 ->
                        drawCircle(brush = paint, radius = strokeWidthPx / 2f, center = inProgress[0])
                    inProgress.size >= 2 -> {
                        val path = Path().apply {
                            moveTo(inProgress[0].x, inProgress[0].y)
                            for (i in 1 until inProgress.size) lineTo(inProgress[i].x, inProgress[i].y)
                        }
                        drawPath(path = path, brush = paint, style = strokeStyle)
                    }
                }
            }
        }
    }
}

/** A stroke pre-baked into whatever's cheapest to redraw every frame: a dot, or a built [Path]. */
private sealed interface RenderableStroke {
    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, brush: Brush, dotRadiusBasisPx: Float, style: Stroke)

    data class Dot(val center: Offset) : RenderableStroke {
        override fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, brush: Brush, dotRadiusBasisPx: Float, style: Stroke) {
            scope.drawCircle(brush = brush, radius = dotRadiusBasisPx / 2f, center = center)
        }
    }

    data class Line(val path: Path) : RenderableStroke {
        override fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, brush: Brush, dotRadiusBasisPx: Float, style: Stroke) {
            scope.drawPath(path = path, brush = brush, style = style)
        }
    }
}

private fun DrawingStroke.toRenderable(): RenderableStroke? = when {
    isEmpty() -> null
    size == 1 -> RenderableStroke.Dot(Offset(first().x, first().y))
    else -> RenderableStroke.Line(
        Path().apply {
            moveTo(first().x, first().y)
            for (i in 1 until size) lineTo(this@toRenderable[i].x, this@toRenderable[i].y)
        }
    )
}
