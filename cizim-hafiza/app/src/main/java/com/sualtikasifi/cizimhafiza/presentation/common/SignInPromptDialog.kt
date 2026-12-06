package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.repository.AuthState
import com.sualtikasifi.cizimhafiza.presentation.account.AccountViewModel
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sunkenArt
import com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont
import com.sualtikasifi.cizimhafiza.util.asString

// The painted window's own size, and the spots on it where live things go (all in the picture's pixels).
private const val ArtW = 1195f
private const val ArtH = 1316f
private val TitleBox = floatArrayOf(250f, 150f, 945f, 268f)
private val BodyBox = floatArrayOf(175f, 772f, 1020f, 866f)
private val ErrorBox = floatArrayOf(175f, 862f, 1020f, 902f)

// Each button's strip: its painted face (green 135..1052 x 908..1060, cream 263..921 x 1082..1176) with a margin, over clean paper.
private val GreenRect = floatArrayOf(123f, 896f, 1064f, 1072f)
private val CreamRect = floatArrayOf(252f, 1078f, 932f, 1180f)

private val Ink = Color(0xFF3B2314)

/**
 * Shown once, right after a new player's very first finished match (see
 * util/PostMatchPrompts.shouldShowSignIn) — before there is much progress
 * to lose, but while "you could lose this" is still a persuasive thing to
 * say, rather than waiting until there is a lot on the line and the player
 * has already gotten used to not being asked.
 *
 * Reuses [AccountViewModel] rather than talking to AuthRepository directly:
 * signIn()'s linkWithCredential path already keeps this device's progress
 * exactly as it is (see AccountViewModel's own doc), so there is no separate
 * "migrate progress" step to build here — signing in through the normal
 * account flow already does it. This dialog is just an earlier, friendlier
 * front door to that same flow, not a second implementation of it.
 */
@Composable
fun SignInPromptDialog(onDismiss: () -> Unit, viewModel: AccountViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    // The moment sign-in actually lands, this has done its job — no reason
    // to keep sitting over the result screen waiting for a manual close.
    LaunchedEffect(uiState.authState) {
        if (uiState.authState is AuthState.Linked) onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            val frameW = minOf(maxWidth - 16.dp, (maxHeight - 24.dp) * (ArtW / ArtH))
            val u = frameW / ArtW
            val fontScale = LocalDensity.current.fontScale
            val fs: (Float) -> androidx.compose.ui.unit.TextUnit = { px -> (px * u.value / fontScale).sp }
            val context = LocalContext.current
            val sheet = remember { runCatching { BackdropCache.get(context.resources, R.drawable.signin_window) }.getOrNull() }
            val greenSocket = remember { runCatching { BackdropCache.get(context.resources, R.drawable.signin_socket_green) }.getOrNull() }
            val creamSocket = remember { runCatching { BackdropCache.get(context.resources, R.drawable.signin_socket_cream) }.getOrNull() }
            val pxK = (sheet?.width ?: ArtW.toInt()) / ArtW

            // Rises from below, fast, like the other painted windows.
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = LinearOutSlowInEasing)) }

            Box(
                Modifier
                    .size(frameW, frameW * (ArtH / ArtW))
                    .graphicsLayer {
                        translationY = (1f - enter.value) * (size.height * 0.5f + 160.dp.toPx())
                        alpha = (enter.value * 2.5f).coerceIn(0f, 1f)
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
                Image(
                    painter = painterResource(R.drawable.signin_window),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                // The title, arched to follow the ribbon.
                LetteredText(
                    text = stringResource(R.string.sign_in_prompt_title),
                    size = fs(72f),
                    title = true,
                    tuneKey = "sign_in_prompt_title",
                    outline = Color(0xFF6A0A3C),
                    maxLines = 2,
                    modifier = Modifier.at(u, TitleBox)
                )

                FitText(
                    text = stringResource(R.string.sign_in_prompt_body),
                    style = TextStyle(
                        fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(46f),
                        color = Ink, textAlign = TextAlign.Center, lineHeight = fs(54f)
                    ),
                    maxLines = 3, minScale = 0.55f,
                    modifier = Modifier.at(u, BodyBox)
                )
                uiState.errorMessage?.let { message ->
                    FitText(
                        text = message.asString(),
                        style = TextStyle(
                            fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(32f),
                            color = Color(0xFFB3261E), textAlign = TextAlign.Center
                        ),
                        maxLines = 1, minScale = 0.6f,
                        modifier = Modifier.at(u, ErrorBox)
                    )
                }

                SunkButton(
                    u = u, rect = GreenRect, sheet = sheet, socket = greenSocket, pxK = pxK,
                    enabled = !uiState.isBusy, onClick = viewModel::signIn
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 4.dp, modifier = Modifier.size(u * 80f))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(u * 92f).background(Color.White, androidx.compose.foundation.shape.CircleShape)
                            ) {
                                Image(painterResource(R.drawable.ic_google_g), null, Modifier.size(u * 62f))
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.size(u * 22f))
                            LetteredText(
                                text = stringResource(R.string.account_sign_in_google),
                                size = fs(60f),
                                outline = Color(0xFF1B4D00),
                                maxLines = 1,
                                modifier = Modifier.size(u * 520f, u * 96f)
                            )
                        }
                    }
                }

                SunkButton(
                    u = u, rect = CreamRect, sheet = sheet, socket = creamSocket, pxK = pxK,
                    enabled = !uiState.isBusy, onClick = onDismiss
                ) {
                    FitText(
                        text = stringResource(R.string.sign_in_prompt_later_button),
                        style = TextStyle(
                            fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(48f),
                            color = Color(0xFF8A4A1C), textAlign = TextAlign.Center
                        ),
                        maxLines = 1, minScale = 0.6f,
                        modifier = Modifier.size(u * 560f, u * 80f)
                    )
                }
            }
        }
    }
}

/** Places a box at the picture's rectangle [r] (left, top, right, bottom), [u] being one picture pixel in dp. */
private fun Modifier.at(u: Dp, r: FloatArray): Modifier =
    offset(u * r[0], u * r[1]).size(u * (r[2] - r[0]), u * (r[3] - r[1]))

/**
 * One of the window's painted buttons. Its picture is already part of the window, so a press re-draws just that
 * area, shrunk, onto the clean paper strip behind it ([socket]); the live [content] on top dips with it.
 */
@Composable
private fun SunkButton(
    u: Dp,
    rect: FloatArray,
    sheet: ImageBitmap?,
    socket: ImageBitmap?,
    pxK: Float,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val sink = rememberSink(0.95f)
    val w = rect[2] - rect[0]
    val h = rect[3] - rect[1]
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .at(u, rect)
            .sunkenArt(
                sink, sheet, rect[0] * pxK, rect[1] * pxK, w * pxK, h * pxK, u * (h / 2f),
                socket = socket, socketTop = 0f, socketSize = IntSize(w.toInt(), h.toInt())
            )
            .clickable(enabled = enabled, interactionSource = sink.source, indication = null, role = Role.Button, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .graphicsLayer {
                    val k = sink.scale.value
                    scaleX = k; scaleY = k
                }
        ) { content() }
    }
}
