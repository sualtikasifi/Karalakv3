package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sinkWith
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sunkenFace

// The picture's own pixels (966 x 1595): parchment text area, and the painted orange button under it.
private const val FrameW = 966f
private const val FrameH = 1595f
private val TitleRect = floatArrayOf(150f, 205f, 820f, 305f)
private val BodyRect = floatArrayOf(140f, 315f, 830f, 1290f)
private val ButtonRect = floatArrayOf(170f, 1362f, 800f, 1520f)
/**
 * The painted button's rim, which stays put while the face inside it sinks: thin at the sides and on top, a thick lower lip.
 * (Measured on the picture: the orange face runs x 178..788, y 1364..1507 inside [ButtonRect].)
 */
private const val ButtonRimSide = 8f
private const val ButtonRimTop = 2f
private const val ButtonRimBottom = 13f

/**
 * A window in the painted vine-and-parchment frame that has its button built in: a title and a scrolling body are
 * written on the parchment (so they follow the language, the body shrinking to show whole) and [buttonText] on the painted button, which caves in
 * under the finger.
 */
@Composable
fun PaintedFrameDialog(
    title: String,
    body: String,
    buttonText: String,
    onClick: () -> Unit,
    onDismiss: () -> Unit = onClick,
    /** A bold heading written on the parchment above [body] (an announcement's own title), for when [title] is the window's fixed name. */
    heading: String? = null,
    /** Picture pixels taken off the bottom of the text area (the text, centred in it, then ends higher by half of this). */
    bodyBottomTrim: Float = 0f
) {
    // The window closes with a short fade-and-shrink instead of vanishing the moment the finger lifts, so the button's dip is seen through.
    val scope = rememberCoroutineScope()
    val leave = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    val closeWith: (() -> Unit) -> Unit = { action ->
        if (!leaving) {
            leaving = true
            scope.launch { leave.animateTo(1f, tween(130)); action() }
        }
    }
    Dialog(onDismissRequest = { closeWith(onDismiss) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { closeWith(onDismiss) }),
            contentAlignment = Alignment.Center
        ) {
            val frameW = minOf(maxWidth - 24.dp, 460.dp, (maxHeight - 48.dp) * (FrameW / FrameH))
            val u = frameW / FrameW
            val fontScale0 = LocalDensity.current.fontScale
            val fs: (Float) -> TextUnit = { px -> (px * u.value / fontScale0).sp }
            val context = LocalContext.current
            val sheet = remember { runCatching { BackdropCache.get(context.resources, R.drawable.dialog_frame_btn) }.getOrNull() }
            val pxK = (sheet?.width ?: FrameW.toInt()) / FrameW
            val sink = rememberSink(0.94f)
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
            Box(
                Modifier
                    .size(frameW, frameW * (FrameH / FrameW))
                    .graphicsLayer {
                        val e = enter.value * (1f - 0.5f * leave.value)
                        scaleX = 0.85f + 0.15f * e
                        scaleY = 0.85f + 0.15f * e
                        alpha = (e * 3f).coerceIn(0f, 1f) * (1f - leave.value)
                    }
                    // A tap on the window itself is not a tap outside it.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            ) {
                Image(
                    painter = painterResource(R.drawable.dialog_frame_btn),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                FitText(
                    text = title,
                    style = PaintedStyle(color = Color(0xFF3A2416), fontSize = fs(66f), textAlign = TextAlign.Center),
                    maxLines = 1,
                    minScale = 0.6f,
                    modifier = Modifier.offset(u * TitleRect[0], u * TitleRect[1]).size(u * (TitleRect[2] - TitleRect[0]), u * (TitleRect[3] - TitleRect[1]))
                )
                // The body is shrunk until all of it shows on the parchment (down to half size); only a text longer than that
                // still scrolls, so nothing is ever cut off.
                BoxWithConstraints(
                    modifier = Modifier
                        .offset(u * BodyRect[0], u * BodyRect[1])
                        .size(u * (BodyRect[2] - BodyRect[0]), u * (BodyRect[3] - BodyRect[1] - bodyBottomTrim))
                ) {
                    val bodyStyle = DescriptionStyle(fs(42f), fs(56f))
                    // the heading is set larger than the body, so it counts twice when measuring what has to fit
                    val measured = if (heading.isNullOrBlank()) body else "$heading\n$heading\n$body"
                    val bodyScale = rememberFitScale(measured, bodyStyle, Int.MAX_VALUE, 0.5f)
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (!heading.isNullOrBlank()) {
                            Text(
                                text = heading,
                                style = PaintedStyle(color = Color(0xFF3A2416), fontSize = fs(54f), textAlign = TextAlign.Center).scaledBy(bodyScale),
                                modifier = Modifier.fillMaxWidth()
                            )
                            // a thin painted rule between the heading and the text
                            Box(
                                Modifier
                                    .padding(vertical = u * 22f)
                                    .size(u * 220f, u * 6f)
                                    .background(
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0x00C99A5B), Color(0xFFC99A5B), Color(0x00C99A5B))),
                                        androidx.compose.foundation.shape.RoundedCornerShape(50)
                                    )
                            )
                        }
                        Text(text = body, style = bodyStyle.scaledBy(bodyScale), modifier = Modifier.fillMaxWidth())
                    }
                }
                val (x0, y0, x1, y1) = ButtonRect
                Box(
                    modifier = Modifier
                        .offset(u * x0, u * y0)
                        .size(u * (x1 - x0), u * (y1 - y0))
                        .sunkenFace(
                            sink, sheet, x0 * pxK, y0 * pxK, (x1 - x0) * pxK, (y1 - y0) * pxK,
                            inset = u * ButtonRimSide, corner = u * ((y1 - y0 - ButtonRimTop - ButtonRimBottom) / 2f),
                            insetTop = u * ButtonRimTop, insetBottom = u * ButtonRimBottom,
                            wellTop = Color(0xFF9A4509), wellBottom = Color(0xFFC4650F), dim = 0.05f
                        )
                        .clickable(interactionSource = sink.source, indication = null, onClick = { closeWith(onClick) })
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(start = u * 40f, end = u * 40f, top = u * ButtonRimTop, bottom = u * ButtonRimBottom).sinkWith(sink, 0.5f, 0.5f),
                        contentAlignment = Alignment.Center
                    ) {
                        LetteredText(text = buttonText, size = fs(60f), outline = Color(0xFF8A3A00), maxLines = 1)
                    }
                }
            }
        }
    }
}
