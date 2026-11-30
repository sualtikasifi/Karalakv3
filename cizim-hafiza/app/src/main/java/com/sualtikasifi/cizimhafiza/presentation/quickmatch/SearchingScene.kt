package com.sualtikasifi.cizimhafiza.presentation.quickmatch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.FitText
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.a11yButton
import com.sualtikasifi.cizimhafiza.presentation.common.cachedPainterResource
import com.sualtikasifi.cizimhafiza.presentation.common.glint
import com.sualtikasifi.cizimhafiza.presentation.common.pressable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// qm_search_bg is this size: the workshop with the "Karalak" sign under the lamp, the shelves, and the paint pots and
// pencils on the table; the middle of the wall is left empty for the live scene. It is scaled to fill the screen (a phone
// is a little narrower than the picture, so its sides are trimmed) and everything live is laid over it by the picture's
// own coordinates.
private const val ArtW = 841f
private const val ArtH = 1870f

/** The centre of the searching ring and its radius, in the picture's units. */
private const val RingX = 420f
private const val RingY = 822f
private const val RingR = 286f

/** The magnifier (qm_magnifier): its width in the picture's units, and where its glass sits in its own picture. */
private const val MagW = 380f
private const val MagAspect = 632f / 516f
private const val GlassCx = 237f / 516f
private const val GlassCy = 235.5f / 632f
private const val GlassR = 176f / 516f

private val Ink = Color(0xFF3B2314)

/** Faces the search flips through: the five drawn for this screen first, then the gallery's. */
private val Faces = listOf(
    R.drawable.qm_av_dog, R.drawable.qm_av_panda, R.drawable.qm_av_owl, R.drawable.qm_av_elephant, R.drawable.qm_av_wolf,
    R.drawable.avatar_gallery_fox, R.drawable.avatar_gallery_cat_artist, R.drawable.avatar_gallery_lion,
    R.drawable.avatar_gallery_penguin, R.drawable.avatar_gallery_unicorn, R.drawable.avatar_gallery_tiger,
    R.drawable.avatar_gallery_koala, R.drawable.avatar_gallery_robot, R.drawable.avatar_gallery_frog
)

/** The four bubbles round the ring: their glow, and the face each starts on. */
private val BubbleGlow = listOf(Color(0xFFFF9A1F), Color(0xFF2BD96B), Color(0xFF2E8BFF), Color(0xFF1ED3C8))

/**
 * "Rakip aranıyor…": a magnifier drifts over the middle of a glowing ring, the face in its glass changing as it looks,
 * while four glowing bubbles of other players' faces float slowly round the ring, each now and then turning into
 * someone else. The ring's bright arcs turn, small stars twinkle and the lamp breathes. Under the ring the title and a
 * note say what is happening, with three dots that light up in turn.
 *
 * Everything moves off one frame clock (not animators), so it keeps going with the phone's animation scale turned off,
 * and stops still while the search is being cancelled.
 */
@Composable
internal fun SearchingScene(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    cancelling: Boolean = false,
    /** The player's own avatar: it is what the magnifier holds while the search runs. */
    myPhoto: com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto = com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto.Dino,
    /** The opponent's face once one is found: the magnifier settles on it, the bubbles fly off and the ring flashes. */
    found: com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto? = null
) {
    val clock = remember { mutableLongStateOf(0L) }
    val stopped = rememberUpdatedState(cancelling)
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (true) withFrameMillis { now ->
            if (!stopped.value) clock.longValue += now - last
            last = now
        }
    }
    val t = remember { derivedStateOf { clock.longValue / 1000f } }
    // A new order of faces each time the screen opens, so the search never plays back the same way.
    val faces = remember { Faces.shuffled() }
    // 0 while searching, rising to 1 over a moment once the opponent is found (on the same frame clock).
    val foundAt = remember { mutableLongStateOf(-1L) }
    LaunchedEffect(found != null) { foundAt.longValue = if (found != null) clock.longValue else -1L }
    val lock = remember { derivedStateOf { if (foundAt.longValue < 0) 0f else ((clock.longValue - foundAt.longValue) / LOCK_MS.toFloat()).coerceIn(0f, 1f) } }
    // which face the glass shows, and which each bubble shows: stepped, so only these few values recompose
    val bubbleSteps = remember { derivedStateOf { List(4) { i -> ((clock.longValue + i * BUBBLE_MS / 4) / BUBBLE_MS).toInt() } } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val unit = maxOf(maxWidth / ArtW, maxHeight / ArtH)
        val offX = (maxWidth - unit * ArtW) / 2
        val offY = (maxHeight - unit * ArtH) / 2
        val us = unit.value
        val fontScale0 = LocalDensity.current.fontScale
        fun fs(art: Float) = (art * us / fontScale0).sp
        fun a(v: Float): Dp = unit * v
        fun box(x0: Float, y0: Float, x1: Float, y1: Float): Modifier =
            Modifier.offset(offX + unit * x0, offY + unit * y0)
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(unit * (x1 - x0), unit * (y1 - y0))

        Image(
            painter = cachedPainterResource(R.drawable.qm_search_bg),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = box(0f, 0f, ArtW, ArtH)
        )

        // ---- The lamp breathes: a warm halo under it that swells and settles ----------------------------------------
        Box(
            box(170f, 0f, 670f, 420f).drawBehind {
                val k = 0.5f + 0.5f * sin(t.value * 1.6f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFFFE6A0).copy(alpha = 0.20f + 0.14f * k), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.22f), radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f, center = Offset(size.width / 2f, size.height * 0.22f)
                )
            }
        )
        // A glint now and then over the "Karalak" sign.
        Box(box(110f, 240f, 730f, 430f).glint(periodMs = 4200, strength = 0.32f, corner = a(60f)))

        // ---- The ring: a soft glowing halo, a thin bright line and four bright arcs turning round it ------------------
        Canvas(box(RingX - RingR - 40f, RingY - RingR - 40f, RingX + RingR + 40f, RingY + RingR + 40f)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.width / 2f - a(40f).toPx()
            val time = t.value
            val breathe = 0.5f + 0.5f * sin(time * 2.2f)
            val flash = lock.value.let { if (it <= 0f) 0f else sin(it * PI.toFloat()) }
            if (flash > 0f) {
                // a burst of light from the middle as the opponent is found
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFF2B0).copy(alpha = 0.75f * flash), Color.Transparent), center = c, radius = r * (0.7f + 0.6f * lock.value)),
                    radius = r * (0.7f + 0.6f * lock.value), center = c
                )
                rotate(degrees = time * 25f, pivot = c) {
                    for (k in 0 until 12) {
                        val ang = k * 30f * PI.toFloat() / 180f
                        val len = r * (0.6f + 0.7f * lock.value)
                        drawLine(
                            Color(0xFFFFF5C8).copy(alpha = 0.55f * flash),
                            start = Offset(c.x + cos(ang) * r * 0.35f, c.y + sin(ang) * r * 0.35f),
                            end = Offset(c.x + cos(ang) * len, c.y + sin(ang) * len),
                            strokeWidth = a(14f).toPx(), cap = StrokeCap.Round
                        )
                    }
                }
            }
            // the halo behind the line
            drawCircle(
                Brush.radialGradient(
                    0.80f to Color.Transparent, 0.93f to Color(0xFFFFC94D).copy(alpha = 0.18f + 0.10f * breathe), 1f to Color.Transparent,
                    center = c, radius = r + a(40f).toPx()
                ),
                radius = r + a(40f).toPx(), center = c
            )
            drawCircle(Color(0xFFFFE9A8).copy(alpha = 0.55f), radius = r, center = c, style = Stroke(width = a(5f).toPx()))
            rotate(degrees = time * 40f, pivot = c) {
                for (i in 0 until 4) {
                    val start = i * 90f + 20f
                    // a wide soft stroke under a narrow bright one: a glowing arc
                    drawArc(
                        Color(0xFFFFD25A).copy(alpha = 0.35f), start, 46f, useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r),
                        style = Stroke(width = a(26f).toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        Color(0xFFFFFBEA), start, 46f, useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r),
                        style = Stroke(width = a(10f).toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }

        // ---- The middle of the ring: a slow fan of light behind the magnifier, a warm glow, and glitter drifting round it -----
        Canvas(box(RingX - RingR, RingY - RingR, RingX + RingR, RingY + RingR)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.width / 2f
            val time = t.value
            val glow = 0.5f + 0.5f * sin(time * 1.8f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFE7A0).copy(alpha = 0.50f + 0.20f * glow), Color(0xFFFFC94D).copy(alpha = 0.10f), Color.Transparent),
                    center = c, radius = r * 0.95f
                ),
                radius = r * 0.95f, center = c
            )
            // twelve soft rays, turning slowly the other way to the ring's arcs
            rotate(degrees = -time * 12f, pivot = c) {
                for (k in 0 until 12) {
                    val a0 = k * 30f * PI.toFloat() / 180f
                    val w = 7f * PI.toFloat() / 180f
                    val ray = Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + cos(a0 - w) * r * 0.92f, c.y + sin(a0 - w) * r * 0.92f)
                        lineTo(c.x + cos(a0 + w) * r * 0.92f, c.y + sin(a0 + w) * r * 0.92f)
                        close()
                    }
                    drawPath(
                        ray,
                        Brush.radialGradient(listOf(Color(0xFFFFF4C8).copy(alpha = 0.48f), Color.Transparent), center = c, radius = r * 0.98f)
                    )
                }
            }
            // glitter: small specks on three rings, each speck fading in and out on its own beat
            Glitter.forEach { g ->
                val ang = g.start + time * g.speed
                val p = Offset(c.x + cos(ang) * r * g.radius, c.y + sin(ang) * r * g.radius)
                val tw = (sin(time * g.beat + g.start * 3f) * 0.5f + 0.5f)
                val sz = a(g.size).toPx() * (0.5f + 0.5f * tw)
                if (g.star) drawSpark(p, sz * 1.6f, Color.White.copy(alpha = 0.35f + 0.6f * tw))
                else drawCircle(Color(0xFFFFF6D6).copy(alpha = 0.3f + 0.6f * tw), radius = sz * 0.55f, center = p)
            }
        }

        // ---- Twinkling stars round the ring --------------------------------------------------------------------------
        Canvas(box(0f, 0f, ArtW, ArtH)) {
            val k = size.width / ArtW
            Twinkles.forEachIndexed { i, (x, y, s) ->
                val phase = (t.value / 1.9f + i * 0.37f) % 1f
                val v = sin(phase * PI.toFloat()).coerceAtLeast(0f)
                if (v > 0.02f) drawSpark(Offset(x * k, y * k), s * k * (0.45f + 0.55f * v), Color.White.copy(alpha = v))
            }
        }

        // ---- Four bubbles of other players' faces, floating slowly round the ring ------------------------------------
        val bubble = 152f
        for (i in 0 until 4) {
            val face = faces[(i + 4 * bubbleSteps.value[i]) % faces.size]
            val glow = BubbleGlow[i]
            Box(
                box(RingX - bubble / 2f, RingY - bubble / 2f, RingX + bubble / 2f, RingY + bubble / 2f)
                    .graphicsLayer {
                        val time = t.value
                        val ang = (-135f + i * 90f) * PI.toFloat() / 180f + time * 0.16f
                        val bob = sin(time * 1.7f + i * 1.3f) * a(10f).toPx()
                        val l = easeOut(lock.value)
                        val reach = a(RingR).toPx() * (1f + 0.55f * l)
                        translationX = cos(ang) * reach
                        translationY = sin(ang) * reach + bob
                        alpha = 1f - l
                        // a little pop each time the face changes
                        val local = ((clock.longValue + i * BUBBLE_MS / 4) % BUBBLE_MS) / BUBBLE_MS.toFloat()
                        val pop = if (local < 0.12f) 1f + 0.12f * sin(local / 0.12f * PI.toFloat()) else 1f
                        scaleX = pop; scaleY = pop
                    }
                    .drawBehind {
                        val pulse = 0.5f + 0.5f * sin(t.value * 2.4f + i)
                        drawCircle(
                            Brush.radialGradient(
                                0.55f to glow.copy(alpha = 0.55f + 0.25f * pulse), 1f to Color.Transparent,
                                center = center, radius = size.minDimension * 0.78f
                            ),
                            radius = size.minDimension * 0.78f
                        )
                    }
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(a(7f), Brush.verticalGradient(listOf(Color.White, glow)), CircleShape)
            ) {
                androidx.compose.animation.Crossfade(targetState = face, animationSpec = androidx.compose.animation.core.tween(380), label = "bubble$i") { res ->
                    Image(painterResource(res), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }

        // ---- The magnifier, drifting over the middle of the ring; its glass shows the face it is looking at ------------
        val magH = MagW * MagAspect
        val gR = MagW * GlassR
        Box(
            box(RingX - MagW * GlassCx, RingY - magH * GlassCy, RingX - MagW * GlassCx + MagW, RingY - magH * GlassCy + magH)
                .graphicsLayer {
                    val time = t.value
                    val calm = 1f - easeOut(lock.value)
                    translationX = (sin(time * 0.9f) * 34f + sin(time * 2.1f) * 8f) * a(1f).toPx() * calm
                    translationY = (sin(time * 1.3f + 1f) * 26f) * a(1f).toPx() * calm
                    rotationZ = sin(time * 0.8f) * 6f * calm
                    // a pop as it locks on, settling a little larger
                    val l = lock.value
                    val pop = 1f + 0.12f * easeOut(l) + 0.10f * sin(l * PI.toFloat())
                    scaleX = pop; scaleY = pop
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(GlassCx, GlassCy)
                }
        ) {
            // the glass: the face, then a light sweeping across it
            Box(
                Modifier
                    .offset(a(MagW * GlassCx - gR), a(magH * GlassCy - gR))
                    .size(a(2 * gR))
                    .clip(CircleShape)
                    .background(Color(0xFFFFF3D6))
            ) {
                androidx.compose.animation.Crossfade(
                    targetState = found ?: myPhoto,
                    animationSpec = androidx.compose.animation.core.tween(320), label = "glass"
                ) { photo ->
                    com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhotoFace(photo, Modifier.fillMaxSize())
                }
                Canvas(Modifier.fillMaxSize()) {
                    val p = (t.value / 2.6f) % 1f
                    val x = -size.width * 0.6f + p * size.width * 2.2f
                    rotate(-28f) {
                        drawRect(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
                                startX = x, endX = x + size.width * 0.35f
                            ),
                            topLeft = Offset(x, -size.height), size = Size(size.width * 0.35f, size.height * 3f)
                        )
                    }
                    // a fixed soft highlight in the glass's upper left
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), center = Offset(size.width * 0.3f, size.height * 0.25f), radius = size.width * 0.25f),
                        radius = size.width * 0.25f, center = Offset(size.width * 0.3f, size.height * 0.25f)
                    )
                }
            }
            Image(painterResource(R.drawable.qm_magnifier), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }

        // ---- Back --------------------------------------------------------------------------------------------------
        Image(
            painter = painterResource(R.drawable.join_back),
            contentDescription = stringResource(R.string.cd_back),
            modifier = box(26f, 70f, 136f, 180f)
                .pressable(enabled = !cancelling, pressedScale = 0.88f, onClick = onBack)
                .a11yButton(stringResource(R.string.cd_back))
        )

        // ---- What is happening: the title, and a cream strip with the note and the dots ---------------------------
        val title = when {
            cancelling -> stringResource(R.string.quick_match_cancelling_title) + " " + stringResource(R.string.quick_match_cancelling_title2)
            found != null -> stringResource(R.string.quick_match_found_title1) + " " + stringResource(R.string.quick_match_found_title2)
            else -> stringResource(R.string.quick_match_searching_title) + " " + stringResource(R.string.quick_match_searching_title2)
        }
        LetteredText(
            text = title,
            size = fs(66f),
            fill = Color.White,
            outline = Color(0xFF5A2815),
            modifier = box(110f, 1200f, 731f, 1282f),
            minScale = 0.45f,
            title = true
        )
        Box(
            box(150f, 1290f, 691f, 1438f)
                .background(Brush.verticalGradient(listOf(Color(0xF2FFF8E6), Color(0xF2FCE9C2))), RoundedCornerShape(a(36f)))
                .border(a(4f), Color(0xFFE2A93B), RoundedCornerShape(a(36f)))
        )
        FitText(
            text = when {
                cancelling -> stringResource(R.string.quick_match_cancelling_sub)
                found != null -> stringResource(R.string.quick_match_found_tagline).replace('\n', ' ')
                else -> stringResource(R.string.quick_match_searching_sub)
            },
            style = PaintedStyle(color = Ink, fontSize = fs(30f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
            maxLines = 1,
            minScale = 0.55f,
            modifier = box(176f, 1302f, 665f, 1346f)
        )
        FitText(
            text = stringResource(
                if (com.sualtikasifi.cizimhafiza.presentation.common.LocalChildMode.current) R.string.quick_match_opponent_note_child
                else R.string.quick_match_opponent_note
            ),
            style = PaintedStyle(color = Color(0xFF7A5A3A), fontSize = fs(21f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = fs(25f)),
            maxLines = 2,
            minScale = 0.6f,
            modifier = box(176f, 1348f, 665f, 1404f)
        )
        Row(
            modifier = box(320f, 1408f, 521f, 1430f),
            horizontalArrangement = Arrangement.spacedBy(a(14f), Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { i ->
                Box(
                    Modifier
                        .size(a(16f))
                        .graphicsLayer {
                            val d = (((clock.longValue % PULSE_MS) / PULSE_MS.toFloat()) * 3f - i + 3f) % 3f
                            alpha = if (found != null) 1f else if (d < 1f) 1f - 0.7f * d else 0.3f
                            val s = if (d < 1f) 1.25f - 0.25f * d else 1f
                            scaleX = s; scaleY = s
                        }
                        .background(Color(0xFFF2A100), CircleShape)
                )
            }
        }
    }
}

private const val LOCK_MS = 900L

private fun easeOut(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)
private const val BUBBLE_MS = 3200L
private const val PULSE_MS = 1800L

/** One speck of glitter inside the ring: its ring (a share of the ring's radius), start angle, speed, twinkle beat and size. */
private class Speck(val radius: Float, val start: Float, val speed: Float, val beat: Float, val size: Float, val star: Boolean)

private val Glitter: List<Speck> = List(34) { i ->
    val ring = i % 3
    Speck(
        radius = 0.66f + 0.13f * ring,
        start = i * 2.39996f,
        speed = (if (ring == 1) -1f else 1f) * (0.22f + 0.07f * ring),
        beat = 2.2f + (i % 5) * 0.55f,
        size = 10f + (i % 4) * 4f,
        star = i % 3 == 0
    )
}

/** Where the stars twinkle: x, y and size, in the picture's units. */
private val Twinkles = listOf(
    Triple(150f, 820f, 26f), Triple(690f, 820f, 26f), Triple(420f, 480f, 22f),
    Triple(250f, 560f, 16f), Triple(610f, 1110f, 18f), Triple(230f, 1120f, 16f),
    Triple(735f, 600f, 14f), Triple(105f, 1020f, 14f)
)

/** A four-pointed sparkle. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSpark(c: Offset, r: Float, color: Color) {
    val w = r * 0.22f
    val p = Path().apply {
        moveTo(c.x, c.y - r); quadraticBezierTo(c.x + w, c.y - w, c.x + r, c.y)
        quadraticBezierTo(c.x + w, c.y + w, c.x, c.y + r); quadraticBezierTo(c.x - w, c.y + w, c.x - r, c.y)
        quadraticBezierTo(c.x - w, c.y - w, c.x, c.y - r); close()
    }
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = color.alpha * 0.45f), Color.Transparent), center = c, radius = r * 1.4f), radius = r * 1.4f, center = c)
    drawPath(p, color)
}
