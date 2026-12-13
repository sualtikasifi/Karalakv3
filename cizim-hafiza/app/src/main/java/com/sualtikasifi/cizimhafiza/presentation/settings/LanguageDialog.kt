package com.sualtikasifi.cizimhafiza.presentation.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.SupportedLanguage
import com.sualtikasifi.cizimhafiza.presentation.common.FitText
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.pressable
import com.sualtikasifi.cizimhafiza.presentation.common.springIn
import kotlinx.coroutines.launch

// The window is three painted slices of one picture, all 948 units wide: the ribbon on top, a plain parchment strip (a smooth blend between the
// rows above and below it) that is stretched to fit however many languages there are, and the foot with the star. Every size below is in those units.
private const val ArtW = 948f
private const val TopH = 500f      // rows 0..500 of the painting: ribbon, crown and star doodles, the top splashes whole
private const val BottomH = 302f   // rows 850..1152: parchment, the bottom splashes whole, the star
private const val RowsTop = 420f      // below the ribbon's tails and the doodles
private const val RowH = 112f
private const val RowGap = 28f
private const val RowsSide = 96f      // clear of the splashes in the corners
private const val FootGap = 10f       // the foot's first 80 units are plain parchment, so the last row may reach into it
private val RibbonOutline = Color(0xFF3A0F5E)
private val Ink = Color(0xFF3B2314)
private val ChosenOutline = Color(0xFF8A3A00)

/**
 * The language picker: the game's own painted window (ribbon title, parchment, gold frame) with one pill per language.
 * The language in use is the orange pill with a green tick; the others are cream. The order never changes (alphabetical by
 * each language's own name), so choosing one does not shuffle the list. A tap on a pill, the dim area or Back closes it;
 * a pill applies its language first. Taller lists than the screen scroll inside the window.
 */
@Composable
internal fun LanguageDialog(selected: SupportedLanguage, onPick: (SupportedLanguage) -> Unit, onDismiss: () -> Unit) {
    val labels = SupportedLanguage.entries.associateWith { stringResource(it.labelRes) }
    val ordered = remember(labels) { SupportedLanguage.entries.sortedBy { labels.getValue(it) } }

    // Closes with a short fade-and-shrink so a pressed pill is seen to dip before the window goes.
    val scope = rememberCoroutineScope()
    val leave = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    val closeWith: (() -> Unit) -> Unit = { action ->
        if (!leaving) {
            leaving = true
            scope.launch { leave.animateTo(1f, tween(130)); action() }
        }
    }

    Dialog(onDismissRequest = { closeWith(onDismiss) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { closeWith(onDismiss) }),
            contentAlignment = Alignment.Center
        ) {
            val wanted = RowsTop + ordered.size * (RowH + RowGap) - RowGap + FootGap - TopH   // the strip's height for every row
            val frameW = minOf(maxWidth - 24.dp, 460.dp)
            var u: Dp = frameW / ArtW
            // a window taller than the screen is narrowed until it fits, and only then does the list scroll
            val fits = (maxHeight - 40.dp) / u
            val windowH = TopH + wanted + BottomH
            if (windowH > fits) u = minOf(u, ((maxHeight - 40.dp) / (TopH + BottomH + 260f)).coerceAtLeast(0.1.dp))
            val midH = minOf(wanted, ((maxHeight - 40.dp) / u) - TopH - BottomH)
            val fontScale = LocalDensity.current.fontScale
            fun fs(art: Float) = (art * u.value / fontScale).sp
            val width = u * ArtW

            Box(
                Modifier
                    .width(width)
                    .height(u * (TopH + midH + BottomH))
                    .springIn(fromY = 60, stepMs = 0)
                    .graphicsLayer {
                        val e = 1f - 0.5f * leave.value
                        scaleX = e
                        scaleY = e
                        alpha = 1f - leave.value
                    }
                    // swallow taps on the window itself so only the dim area closes it
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            ) {
                Column(Modifier.fillMaxSize()) {
                    Image(painterResource(R.drawable.lang_frame_top), null, Modifier.fillMaxWidth().height(u * TopH), contentScale = ContentScale.FillBounds)
                    Image(painterResource(R.drawable.lang_frame_mid), null, Modifier.fillMaxWidth().height(u * midH), contentScale = ContentScale.FillBounds)
                    Image(painterResource(R.drawable.lang_frame_bot), null, Modifier.fillMaxWidth().height(u * BottomH), contentScale = ContentScale.FillBounds)
                }
                // the ribbon: the title
                LetteredText(
                    text = stringResource(R.string.settings_language),
                    size = fs(84f),
                    outline = RibbonOutline,
                    modifier = Modifier.offset(u * 225f, u * 140f).size(u * 510f, u * 105f),
                    minScale = 0.45f,
                    title = true
                )
                // the pills; they scroll under the ribbon's tails when the screen is too short for all of them
                Column(
                    Modifier
                        .offset(u * RowsSide, u * RowsTop)
                        .size(u * (ArtW - 2 * RowsSide), u * (TopH + midH + FootGap - RowsTop).coerceAtLeast(RowH))
                        .verticalScroll(rememberScrollState())
                ) {
                    ordered.forEachIndexed { i, language ->
                        if (i > 0) Spacer(Modifier.height(u * RowGap))
                        LanguageRow(
                            flag = language.flagEmoji,
                            label = labels.getValue(language),
                            chosen = language == selected,
                            u = u,
                            fs = ::fs,
                            onClick = { closeWith { if (language == selected) onDismiss() else onPick(language) } }
                        )
                    }
                }
            }
        }
    }
}

/** One language: flag, its own name, and, for the one in use, an orange pill with a green tick. The whole pill dips when pressed. */
@Composable
private fun LanguageRow(flag: String, label: String, chosen: Boolean, u: Dp, fs: (Float) -> androidx.compose.ui.unit.TextUnit, onClick: () -> Unit) {
    val lip = if (chosen) Color(0xFFB84E05) else Color(0xFFC98A22)
    val rim = if (chosen) Color(0xFFFFD25A) else Color(0xFFE6AB3C)
    val faceTop = if (chosen) Color(0xFFFFC247) else Color(0xFFFFF6DF)
    val faceBottom = if (chosen) Color(0xFFEF5F06) else Color(0xFFF7DCAA)
    Box(
        Modifier
            .fillMaxWidth()
            .height(u * RowH)
            .pressable(pressedScale = 0.96f, onClick = onClick)
            .semantics { role = Role.RadioButton; this.selected = chosen }
            .drawBehind {
                val lipPx = (u * 7f).toPx()
                val h = size.height - lipPx
                val r = CornerRadius(h / 2f)
                drawRoundRect(lip, Offset(0f, lipPx), Size(size.width, h), r)
                drawRoundRect(Brush.verticalGradient(listOf(faceTop, faceBottom), endY = h), Offset.Zero, Size(size.width, h), r)
                val s = (u * 5f).toPx()
                drawRoundRect(rim, Offset(s / 2f, s / 2f), Size(size.width - s, h - s), CornerRadius((h - s) / 2f), style = Stroke(s))
            }
            .padding(start = u * 34f, end = u * 34f, bottom = u * 6f),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = flag, fontSize = fs(54f), modifier = Modifier.width(u * 84f))
            // every name is centred between the flag and a slot the size of the tick, so the chosen row lines up with the rest
            if (chosen) {
                LetteredText(text = label, size = fs(46f), outline = ChosenOutline, modifier = Modifier.weight(1f), minScale = 0.5f)
                Tick(u * 62f)
            } else {
                FitText(
                    text = label,
                    style = PaintedStyle(color = Ink, fontSize = fs(46f), textAlign = TextAlign.Center),
                    modifier = Modifier.weight(1f),
                    minScale = 0.5f,
                    contentAlignment = Alignment.Center
                )
                Spacer(Modifier.width(u * 62f))
            }
        }
    }
}

/** The green badge with a white tick that marks the language in use. */
@Composable
private fun Tick(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF7BE34A), Color(0xFF2FA51D))))
                drawCircle(Color.White, style = Stroke(this.size.minDimension * 0.07f))
                val w = this.size.width
                val tick = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.27f, w * 0.52f)
                    lineTo(w * 0.43f, w * 0.68f)
                    lineTo(w * 0.74f, w * 0.34f)
                }
                drawPath(tick, Color.White, style = Stroke(w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
    )
}
