package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.R
import androidx.compose.ui.Alignment.Companion.CenterVertically

// streak_rescue_card is 1032 x 1454 (the board with its title banner; both buttons are drawn here in code);
// the rectangles are x0, y0, x1, y1 in the picture's own pixels.
private const val ArtW = 1032f
private const val ArtH = 1454f
private val TitleRect = floatArrayOf(215f, 312f, 815f, 456f)
private val MessageRect = floatArrayOf(190f, 712f, 842f, 892f)
private val AdButtonRect = floatArrayOf(115f, 948f, 917f, 1112f)
private val DismissButtonRect = floatArrayOf(175f, 1150f, 857f, 1266f)

/** How far the title arches (hundredths of its size). */
private const val TitleBend = 56

/** How far a button's face sits above its lip, in the picture's pixels: the distance it caves in under the finger. */
private const val LipDepth = 14f

private val RescueInk = Color(0xFF5A3518)
private val RescueMessageInk = Color(0xFF5B3A1E)
private val RescueTitleOutline = Color(0xFF6A2E08)

/** One button's paint: its face, the darker lip under it, the thin edge, the gloss and the shadow it casts. */
private class RescueButtonPaint(val face: Brush, val lip: Color, val rim: Color, val gloss: Float, val shadow: Color)

private val AdPaint = RescueButtonPaint(
    face = Brush.verticalGradient(0f to Color(0xFFFFBE55), 0.55f to Color(0xFFFF9214), 1f to Color(0xFFF07205)),
    lip = Color(0xFFBF540A),
    rim = Color(0xFFDB6A0A),
    gloss = 0.42f,
    shadow = Color(0xFF5A2A00)
)
private val DismissPaint = RescueButtonPaint(
    face = Brush.verticalGradient(0f to Color(0xFFFFFDF6), 1f to Color(0xFFF9E6C2)),
    lip = Color(0xFFDDB173),
    rim = Color(0xFFE6C189),
    gloss = 0.75f,
    shadow = Color(0xFF6B4122)
)

/**
 * The "your streak is about to break" window: the crowned dog peeking over a wooden board with a pencil and a paint
 * pot, the title banner, the broken flame, and two buttons. The picture carries the board and the banner;
 * the title, the line under the flame and both buttons are drawn here (so they follow the language). Each button has
 * depth: its face caves in onto its lip under the finger and springs back. [onRescue] opens a rewarded ad — wrap it
 * with adOnly().
 */
@Composable
fun PaintedStreakRescueDialog(
    title: String,
    message: String,
    rescueText: String,
    dismissText: String,
    onRescue: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            val frameW = minOf(maxWidth - 24.dp, (maxHeight - 24.dp) * (ArtW / ArtH), 440.dp)
            val u = frameW / ArtW
            val fontScale0 = LocalDensity.current.fontScale
            val fs: (Float) -> TextUnit = { px -> (px * u.value / fontScale0).sp }

            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
            Box(
                Modifier
                    .size(frameW, frameW * (ArtH / ArtW))
                    .graphicsLayer {
                        val e = enter.value
                        scaleX = 0.82f + 0.18f * e
                        scaleY = 0.82f + 0.18f * e
                        alpha = (e * 3f).coerceIn(0f, 1f)
                    }
                    // A tap on the card itself must not count as a tap outside.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
                Image(
                    painter = painterResource(R.drawable.streak_rescue_card),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                LetteredText(
                    text = title,
                    size = fs(98f),
                    outline = RescueTitleOutline,
                    maxLines = 2,
                    minScale = 0.5f,
                    // a title like the others, placed by the title tuning (the day count changes, the tuning does not), but
                    // arched more than a tuned curve would
                    title = true,
                    tuneKey = stringResource(R.string.streak_rescue_title, 0).replaceFirst("0", "…"),
                    fixedBend = TitleBend,
                    modifier = Modifier
                        .offset(u * TitleRect[0], u * TitleRect[1])
                        .size(u * (TitleRect[2] - TitleRect[0]), u * (TitleRect[3] - TitleRect[1]))
                )
                FitText(
                    text = message,
                    style = PaintedStyle(
                        color = RescueMessageInk, fontSize = fs(47f), fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, lineHeight = fs(47f * 1.32f)
                    ),
                    maxLines = 3, minScale = 0.5f,
                    modifier = Modifier
                        .offset(u * MessageRect[0], u * MessageRect[1])
                        .size(u * (MessageRect[2] - MessageRect[0]), u * (MessageRect[3] - MessageRect[1]))
                )
                val labelShadow = with(LocalDensity.current) { Shadow(Color(0xA69A3C00), Offset(0f, (u * 3f).toPx()), (u * 4f).toPx()) }
                val darkLabelShadow = with(LocalDensity.current) { Shadow(Color(0x4D6B4122), Offset(0f, (u * 2.5f).toPx()), (u * 3.5f).toPx()) }
                RescueButton(AdButtonRect, u, AdPaint, onRescue) { faceH ->
                    Row(
                        Modifier.fillMaxSize().padding(start = u * 30f, end = u * 40f),
                        verticalAlignment = CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        PlayBadge(Modifier.size(faceH * 0.6f))
                        Spacer(Modifier.width(u * 16f))
                        FitText(
                            text = rescueText,
                            style = PaintedStyle(
                                color = Color.White, fontSize = fs(62f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                                shadow = labelShadow
                            ),
                            maxLines = 1, minScale = 0.5f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                RescueButton(DismissButtonRect, u, DismissPaint, onDismiss) {
                    FitText(
                        text = dismissText,
                        style = PaintedStyle(color = RescueInk, fontSize = fs(54f), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = darkLabelShadow),
                        maxLines = 1, minScale = 0.55f,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = u * 44f)
                    )
                }
            }
        }
    }
}

/**
 * A button with depth, laid at [rect] (picture pixels, [u] per pixel): a face over a darker lip [LipDepth] below it,
 * casting a soft shadow on the paper. Under the finger the face drops onto the lip (the button caves in) and its shadow
 * tightens; let go and it springs back up with a small bounce. [content] gets the face's height.
 */
@Composable
private fun RescueButton(
    rect: FloatArray,
    u: Dp,
    paint: RescueButtonPaint,
    onClick: () -> Unit,
    content: @Composable BoxScope.(faceH: Dp) -> Unit
) {
    val (x0, y0, x1, y1) = rect
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) tween(durationMillis = 70) else spring(dampingRatio = 0.42f, stiffness = 650f),
        label = "rescuePress"
    )
    val w = u * (x1 - x0)
    val h = u * (y1 - y0)
    val depth = u * LipDepth
    val faceH = h - depth
    val pill = RoundedCornerShape(percent = 50)
    Box(
        Modifier
            .offset(u * x0, u * y0)
            .size(w, h)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
    ) {
        // The lip, and the soft shadow it casts on the paper (wider while the button is up).
        Box(
            Modifier
                .offset(y = depth)
                .size(w, faceH)
                .shadow(u * (18f - 12f * press.coerceIn(0f, 1f)), pill, ambientColor = paint.shadow, spotColor = paint.shadow)
                .background(paint.lip, pill)
        )
        // The face: it drops by the lip's depth while pressed, and shrinks a hair so it reads as pushed in.
        Box(
            Modifier
                .offset { IntOffset(0, (depth * press).roundToPx()) }
                .size(w, faceH)
                .graphicsLayer {
                    val k = 1f - 0.015f * press
                    scaleX = k
                    scaleY = k
                }
                .clip(pill)
                .background(paint.face)
                .drawBehind {
                    // Gloss: the upper part of a slightly smaller pill, white fading down.
                    val top = size.height * 0.09f
                    val glossH = size.height * 0.46f
                    val side = size.height * 0.32f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = paint.gloss), Color.White.copy(alpha = 0f)),
                            startY = top, endY = top + glossH
                        ),
                        topLeft = Offset(side, top),
                        size = Size(size.width - 2f * side, glossH),
                        cornerRadius = CornerRadius(glossH / 2f)
                    )
                }
                .border(u * 3f, paint.rim, pill),
            contentAlignment = Alignment.Center
        ) { content(faceH) }
    }
}

/** The play mark on the ad button: a white disc with a rounded orange triangle, a little to the right of centre. */
@Composable
private fun PlayBadge(modifier: Modifier) {
    Canvas(modifier) {
        drawCircle(Color(0x33000000), radius = size.minDimension / 2f, center = center + Offset(0f, size.minDimension * 0.04f))
        drawCircle(Color.White, radius = size.minDimension / 2f)
        val tri = Path().apply {
            moveTo(size.width * 0.41f, size.height * 0.29f)
            lineTo(size.width * 0.73f, size.height * 0.5f)
            lineTo(size.width * 0.41f, size.height * 0.71f)
            close()
        }
        val ink = Color(0xFFF07A05)
        drawPath(tri, ink)
        drawPath(tri, ink, style = Stroke(width = size.minDimension * 0.07f, join = StrokeJoin.Round))
    }
}
