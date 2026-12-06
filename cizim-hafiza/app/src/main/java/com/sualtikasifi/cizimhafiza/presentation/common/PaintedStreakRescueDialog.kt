package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sinkWith
import com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont

// streak_rescue_card is 1032 x 1454 (the board only: both buttons are drawn here in code); the rectangles are x0, y0, x1, y1 in the picture's own pixels.
private const val ArtW = 1032f
private const val ArtH = 1454f
private val TitleRect = floatArrayOf(225f, 292f, 805f, 432f)
private val MessageRect = floatArrayOf(195f, 715f, 837f, 890f)
private val AdButtonRect = floatArrayOf(115f, 950f, 917f, 1110f)
private val DismissButtonRect = floatArrayOf(170f, 1150f, 862f, 1262f)

private val RescueInk = Color(0xFF3A2416)
private val RescueSoftInk = Color(0xFF6B4122)
private val RescueTitleOutline = Color(0xFF6A2E08)
private val RescueAdOutline = Color(0xFF8A3A00)

/**
 * The "your streak is about to break" window: the crowned dog peeking over a wooden board with a pencil and a paint
 * pot, the broken flame, and two painted buttons. The picture carries all of that; the title, the line under the
 * flame and both button words are written over it (so they follow the language), and each button caves in under
 * the finger like the game's other painted buttons. [onRescue] opens a rewarded ad — wrap it with adOnly().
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
            val context = LocalContext.current
            val adShape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)

            @Composable
            fun PaintedButton(r: FloatArray, onClick: () -> Unit, brush: androidx.compose.ui.graphics.Brush, border: Color, label: @Composable BoxScope.() -> Unit) {
                val (x0, y0, x1, y1) = r
                // Drawn here, so the whole button (face and rim) shrinks together when pressed.
                val sink = rememberSink(0.94f)
                Box(
                    modifier = Modifier
                        .offset(u * x0, u * y0)
                        .size(u * (x1 - x0), u * (y1 - y0))
                        .sinkWith(sink, 0.5f, 0.5f)
                        .shadow(u * 8f, adShape)
                        .clip(adShape)
                        .background(brush)
                        .border(u * 7f, border, adShape)
                        .clickable(interactionSource = sink.source, indication = null, onClick = onClick),
                    contentAlignment = Alignment.CenterStart,
                    content = label
                )
            }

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
                    size = fs(84f),
                    outline = RescueTitleOutline,
                    maxLines = 2,
                    minScale = 0.5f,
                    // a title like the others: curved along the board, and found by the title tuning (the day count changes, the tuning does not)
                    title = true,
                    tuneKey = stringResource(R.string.streak_rescue_title, 0).replaceFirst("0", "…"),
                    modifier = Modifier
                        .offset(u * TitleRect[0], u * TitleRect[1])
                        .size(u * (TitleRect[2] - TitleRect[0]), u * (TitleRect[3] - TitleRect[1]))
                )
                FitText(
                    text = message,
                    style = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = fs(50f), color = RescueSoftInk, textAlign = TextAlign.Center),
                    maxLines = 3, minScale = 0.5f,
                    modifier = Modifier
                        .offset(u * MessageRect[0], u * MessageRect[1])
                        .size(u * (MessageRect[2] - MessageRect[0]), u * (MessageRect[3] - MessageRect[1]))
                )
                val adH = AdButtonRect[3] - AdButtonRect[1]
                PaintedButton(
                    AdButtonRect, onRescue,
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFC04A), Color(0xFFFF8A00), Color(0xFFE56A00))),
                    RescueAdOutline
                ) {
                    // Play badge, then the label.
                    androidx.compose.foundation.Canvas(Modifier.padding(start = u * 30f).size(u * (adH * 0.62f))) {
                        drawCircle(Color.White)
                        drawCircle(RescueAdOutline, style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.07f))
                        val t = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.40f, size.height * 0.27f)
                            lineTo(size.width * 0.74f, size.height * 0.5f)
                            lineTo(size.width * 0.40f, size.height * 0.73f)
                            close()
                        }
                        drawPath(t, Color(0xFFE56A00))
                    }
                    Box(
                        Modifier.padding(start = u * (30f + adH * 0.62f + 14f), end = u * 34f).fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        LetteredText(text = rescueText, size = fs(66f), outline = RescueAdOutline, maxLines = 1, modifier = Modifier.fillMaxWidth())
                    }
                }
                PaintedButton(
                    DismissButtonRect, onDismiss,
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFF8E6), Color(0xFFFBE3B0))),
                    Color(0xFFD08A2C)
                ) {
                    FitText(
                        text = dismissText,
                        style = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(60f), color = RescueInk, textAlign = TextAlign.Center),
                        maxLines = 1, minScale = 0.55f,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = u * 40f)
                    )
                }
            }
        }
    }
}
