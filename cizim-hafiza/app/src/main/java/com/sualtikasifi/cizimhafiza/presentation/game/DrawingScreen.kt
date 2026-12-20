package com.sualtikasifi.cizimhafiza.presentation.game

import com.sualtikasifi.cizimhafiza.presentation.common.breathing
import com.sualtikasifi.cizimhafiza.presentation.common.pressable

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import com.sualtikasifi.cizimhafiza.presentation.common.springIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.domain.model.JokerType
import com.sualtikasifi.cizimhafiza.presentation.common.shortRes
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPress
import com.sualtikasifi.cizimhafiza.presentation.common.pressSink
import com.sualtikasifi.cizimhafiza.presentation.common.PressArt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.presentation.common.CircularCountdown
import com.sualtikasifi.cizimhafiza.presentation.common.DrawTool
import com.sualtikasifi.cizimhafiza.presentation.common.DrawableCanvas
import com.sualtikasifi.cizimhafiza.presentation.common.EraserGlyph
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.GameTopBar
import com.sualtikasifi.cizimhafiza.presentation.common.RaisedCard
import com.sualtikasifi.cizimhafiza.presentation.common.RaisedIconButton
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.StatPill
import com.sualtikasifi.cizimhafiza.presentation.common.TintedBadge
import com.sualtikasifi.cizimhafiza.presentation.common.currentWordLanguage
import com.sualtikasifi.cizimhafiza.presentation.common.dotGridBackground
import com.sualtikasifi.cizimhafiza.presentation.common.hardEdge
import com.sualtikasifi.cizimhafiza.presentation.common.screenBackground
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme
import com.sualtikasifi.cizimhafiza.presentation.theme.TimerWarning
import com.sualtikasifi.cizimhafiza.util.capitalizeForWordLanguage
import com.sualtikasifi.cizimhafiza.util.GameConstants

/** The painted "Sonraki Kelime" / "Çizimi Bitir" buttons (btn_next_word_tr, btn_finish_drawing_tr): width over height, and where their right end sits in the art's units. */
private const val NextWordArtRatio = 800f / 287f
private const val NextWordArtRight = 800f

@Composable
fun DrawingScreen(
    state: GamePhase.Drawing,
    onStrokeFinished: (Int, DrawingStroke) -> Unit,
    onStrokeProgress: (Int, DrawingStroke) -> Unit,
    onClearCanvas: () -> Unit,
    onEraseStroke: (DrawingStroke) -> Unit,
    onUndoLastStroke: () -> Unit,
    onNextWord: () -> Unit,
    onBackClick: () -> Unit,
    onHintClick: () -> Unit = {},
    timeJokerCount: Int = 0,
    onTimeJoker: () -> Unit = {},
    musicEnabled: Boolean = true,
    onToggleMusic: () -> Unit = {},
    adUnavailable: Boolean = false,
    onAdUnavailableShown: () -> Unit = {},
    /** The player's chosen cosmetic pen (see domain.model.PenSkin); defaults keep the tutorial's call site unchanged. */
    penSkin: PenSkin = PenSkin.DEFAULT,
    /** Whether the "Sonraki Kelime" button shows: by default only without a clock; the tutorial also shows it on its timed second word. */
    nextWordButton: Boolean? = null,
    /** The tutorial's last word: the same button, but it ends the drawing ("Çizimi Bitir") and goes on to the answers. */
    lastWord: Boolean = false,
    /** Replaces the word on the notepad sign (the friend drawing screen puts a field there to write the drawing's name into). */
    wordContent: (@Composable () -> Unit)? = null
) {
    val showNextWord = nextWordButton ?: state.isUntimed
    // The painted "Sonraki Kelime" button has its Turkish words in the picture; other languages keep the pill with live words.
    val nextWordArt = showNextWord && androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "tr"
    val wordLanguage = currentWordLanguage()
    val backDescription = stringResource(R.string.cd_back)
    val timerColor = if (state.isWarning) TimerWarning else MaterialTheme.colorScheme.primary
    // Keyed on the word so every new turn starts on the pen again — finishing
    // one word with the eraser selected shouldn't leave the next word's blank
    // canvas in eraser mode, where the first strokes would silently do nothing.
    var tool by remember(state.word.id) { mutableStateOf(DrawTool.PEN) }

    // Guards against a double-tap firing two rewarded-ad loads for the same
    // click — resets per word, though once state.hintUsed flips true the
    // button is gone for the rest of the match anyway.
    var hintRequested by remember(state.word.id) { mutableStateOf(false) }
    // An ad that never loaded used to leave this button reading
    // "Yükleniyor…" and disabled until the word changed. Now the attempt
    // resolves: the button comes back, and a line says why nothing
    // happened.
    var adErrorShown by remember { mutableStateOf(false) }
    LaunchedEffect(adUnavailable) {
        if (adUnavailable) {
            hintRequested = false
            adErrorShown = true
            onAdUnavailableShown()
        }
    }
    if (adErrorShown) {
        LaunchedEffect(Unit) {
            delay(3_000)
            adErrorShown = false
        }
    }

    // Painted desk scene (bg_draw). Everything is placed in "art units": the picture is 841 wide, so one unit is
    // maxWidth / 841. Things at the top are measured from the top edge, things in the tray from the bottom edge, and
    // the canvas takes whatever height is left in between (the middle of the picture is only straight frame sides,
    // so it can stretch without anything looking squashed).
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val unit = maxWidth / ArtWidth
        fun a(v: Float): Dp = unit * v
        val screenHeight = maxHeight
        fun fromBottom(artY: Float): Dp = screenHeight - a(ArtHeight - artY)
        val f = (maxWidth.value / 411f).coerceIn(0.85f, 1.25f)
        // Phones with a tall status bar would hide the top of the header under it: slide the scene down by the excess.
        val topShift = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this).toDp() - 38.dp).coerceAtLeast(0.dp) }
        val ink = Color(0xFF3A2A22)
        val noRipple = remember { MutableInteractionSource() }

        // The "+10 Saniye" joker: a spark flies from its button to the countdown ring, and the ten seconds are added when it
        // lands (the ring pops and a "+10" rises), like the XP spark on the way home.
        // The "+10 seconds" nudge: in the last five seconds, while the player is still drawing (a line added or under the finger in the last
        // 2.5 s) and has not stopped to look at it, the offer that is open to them breathes gently: the joker if they hold one, otherwise
        // the rewarded-ad button. Someone who put the pen down several seconds ago has most likely finished, and is left alone.
        var lastDrawAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
        LaunchedEffect(state.strokes) { lastDrawAt = android.os.SystemClock.elapsedRealtime() }
        val stillDrawing = state.strokes.isNotEmpty() && android.os.SystemClock.elapsedRealtime() - lastDrawAt <= 2500L
        val nudgeTime = !state.isUntimed && state.secondsLeft in 1..5 && stillDrawing && !state.jokerTimeUsed
        var flyTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var flying by remember { mutableStateOf(false) }
        val flight = remember { androidx.compose.animation.core.Animatable(0f) }
        val landed = remember { androidx.compose.animation.core.Animatable(0f) }
        val latestTimeJoker by androidx.compose.runtime.rememberUpdatedState(onTimeJoker)
        var pillCenter by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        var ringCenter by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        LaunchedEffect(flyTrigger) {
            if (flyTrigger == 0) return@LaunchedEffect
            if (pillCenter == null || ringCenter == null) { latestTimeJoker(); return@LaunchedEffect }
            flying = true
            flight.snapTo(0f); landed.snapTo(0f)
            flight.animateTo(1f, androidx.compose.animation.core.tween(620, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            latestTimeJoker()
            landed.animateTo(1f, androidx.compose.animation.core.tween(650))
            flying = false
        }

        ThreeSliceBackground(
            res = R.drawable.bg_draw,
            topSrc = 720,
            bottomSrc = 801,
            topOffset = topShift,
            modifier = Modifier.fillMaxSize()
        )

        Box(modifier = Modifier.fillMaxSize().offset(y = topShift)) {
        // --- Header: back (painted into the picture), clock + progress, music, countdown ring ---
        // The back button (painted into the picture): its face darkens and its arrow sinks while it is pressed.
        val backSource = remember { MutableInteractionSource() }
        val backPress = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(backSource)
        com.sualtikasifi.cizimhafiza.presentation.common.PressShade(a(26f), backPress, Modifier.offset(a(30f), a(86f)).size(a(100f), a(94f)))
        Box(
            Modifier
                .offset(a(30f), a(86f))
                .size(a(100f), a(94f))
                .pressSink(backPress)
                .clickable(interactionSource = backSource, indication = null, onClick = onBackClick)
                .semantics { contentDescription = backDescription }
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.offset(a(162f), a(98f)).size(a(276f), a(70f))
        ) {
            val matchClock = state.matchSecondsRemaining?.let { formatMmSs(it) }
            val progress = "${state.wordNumber} / ${state.totalWords}"
            if (matchClock != null) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = Color(0xFFF26A1B), modifier = Modifier.size(18.dp * f))
                Spacer(Modifier.width(5.dp))
                Text(matchClock, style = PaintedStyle(color = ink, fontSize = 17.sp * f), maxLines = 1)
                Text("  ·  ", style = PaintedStyle(color = ink, fontSize = 17.sp * f), maxLines = 1)
            }
            Text(progress, style = PaintedStyle(color = ink, fontSize = 17.sp * f), maxLines = 1)
        }
        val musicSource = remember { MutableInteractionSource() }
        val musicPress = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(musicSource)
        com.sualtikasifi.cizimhafiza.presentation.common.PressShade(a(24f), musicPress, Modifier.offset(a(589f), a(91f)).size(a(91f), a(86f)))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(a(589f), a(91f))
                .size(a(91f), a(86f))
                .pressSink(musicPress)
                .clickable(interactionSource = musicSource, indication = null, onClick = onToggleMusic)
        ) {
            Icon(
                imageVector = if (musicEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = stringResource(if (musicEnabled) R.string.cd_music_on else R.string.cd_music_off),
                tint = ink,
                modifier = Modifier.size(a(52f))
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(a(712f), a(84f))
                .size(a(98f))
                .onGloballyPositioned { c ->
                    val pos = c.positionInRoot()
                    ringCenter = pos + androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f)
                }
                .graphicsLayer {
                    val s = 1f + 0.22f * kotlin.math.sin(Math.PI.toFloat() * landed.value)
                    scaleX = s
                    scaleY = s
                }
                .background(Color.White, CircleShape)
                .border(1.dp, Color(0x33000000), CircleShape)
        ) {
            if (state.isUntimed) {
                Icon(Icons.Filled.SelfImprovement, contentDescription = null, tint = Color(0xFFF26A1B), modifier = Modifier.size(28.dp * f))
            } else {
                CircularCountdown(
                    secondsLeft = state.secondsLeft,
                    totalSeconds = state.totalSeconds,
                    ringColor = timerColor,
                    trackColor = Color(0xFFFFE3CC),
                    strokeWidth = 5.dp,
                    textStyle = PaintedStyle(color = timerColor, fontSize = 22.sp * f),
                    modifier = Modifier.fillMaxSize().padding(2.dp)
                )
            }
        }

        // --- The word, on the notepad sign ---
        val wordText = state.word.text.capitalizeForWordLanguage(wordLanguage).let { w ->
            // A phrase of any length: two lines, broken at the space nearest its middle, instead of one line squeezed to the sign's edges.
            val mid = w.length / 2
            val cut = if (w.length > 11) w.indices.filter { w[it] == ' ' }.minByOrNull { kotlin.math.abs(it - mid) } else null
            if (cut != null) w.substring(0, cut) + "\n" + w.substring(cut + 1) else w
        }
        // Short words at full size on one line; long ones (or phrases) drop a little in size and run onto two or three
        // lines inside the sign — measured, so nothing is ever cut off — breaking a single very long word with a hyphen
        // rather than shrinking it to nothing.
        // Short words in one line at full size; longer ones drop a step and run onto a second line inside the sign (its inner width
        // is about 410 units, the mascot's pencil covers the right end), three lines only for a long phrase.
        val longestLine = wordText.split('\n').maxOf { it.length }
        val wordSize = when {
            longestLine <= 9 -> 34f
            longestLine <= 13 -> 30f
            else -> 26f
        } * f
        // The box is the sign's parchment face, measured off the picture (left 131.6, top 248.5, bottom 401.8, and on the right
        // up to where the mascot's pencil starts, 569): its centre is (350.3, 325.15); the box sits 1.5 units lower, where the face
        // measures on the picture (its parchment runs 248..406, centre 327). The word is centred on that point by its
        // own ink (see CenteredInkText), one line or two.
        Box(
            modifier = Modifier.offset(a(139.8f), a(250.5f)).size(a(421f), a(152.3f)).springIn(key = state.word.id, fromY = -26, stepMs = 0)
        ) {
            if (wordContent != null) wordContent() else com.sualtikasifi.cizimhafiza.presentation.common.CenteredInkText(
                text = wordText,
                sizeSp = wordSize,
                color = ink,
                maxLines = if (wordText.length > 24) 3 else 2,
                minScale = 0.55f,
                modifier = Modifier.fillMaxSize()
            )
        }

        }

        // --- The canvas ---
        val canvasHeight = (screenHeight - topShift - a(454f) - a(ArtHeight - 1384f)).coerceAtLeast(120.dp)
        key(state.word.id) {
            val wordId = state.word.id
            Box(
                modifier = Modifier
                    .offset(a(34f), a(454f) + topShift)
                    .size(a(774f), canvasHeight)
                    .clip(RoundedCornerShape(a(26f)))
                    .background(AppTheme.tokens.canvasPaper)
                    .dotGridBackground(dotColor = AppTheme.tokens.canvasGrid, spacing = 22.dp, radius = 1.2.dp)
            ) {
                DrawableCanvas(
                    liveStrokes = state.strokes,
                    onStrokeFinished = { onStrokeFinished(wordId, it) },
                    onStrokeProgress = { lastDrawAt = android.os.SystemClock.elapsedRealtime(); onStrokeProgress(wordId, it) },
                    tool = tool,
                    onEraseStroke = onEraseStroke,
                    penSkin = penSkin,
                    modifier = Modifier.fillMaxSize()
                )
                if (!state.isUntimed) {
                    TimeJokerPill(
                        count = timeJokerCount,
                        enabled = !state.jokerTimeUsed && !flying,
                        onClick = { if (!flying) flyTrigger++ },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = a(8f), end = a(10f))
                            .then(if (nudgeTime && timeJokerCount > 0 && !flying) Modifier.breathing(0.05f, 1000) else Modifier)
                            .onGloballyPositioned { c ->
                                val pos = c.positionInRoot()
                                pillCenter = pos + androidx.compose.ui.geometry.Offset(c.size.width * 0.4f, c.size.height / 2f)
                            }
                    )
                }
            }
            // The last seconds: sparks fly off the drawing area's edges, more and more of them, instead of a red frame.
            // Laid over the canvas unclipped, so they spill out around it; it takes no touches.
            if (!state.isUntimed && state.secondsLeft in 1..GameConstants.WARNING_THRESHOLD_SECONDS + 1) {
                EdgeSparkles(Modifier.offset(a(34f), a(454f) + topShift).size(a(774f), canvasHeight))
            }
        }

        // --- Tray: pen, eraser, undo, clear, and the ad / next-word action ---
        val toolSize = a(98f)
        val toolTop = fromBottom(1433f)
        // The four tool buttons are painted into the tray; each is pressed for real (its cut-out sinks) with its live icon on it.
        // (x, y, w, h) of each plate in the picture; the tray is anchored to the bottom, so the scene box is too.
        val toolRects = listOf(floatArrayOf(44f, 1431f, 103f, 98f), floatArrayOf(166f, 1432f, 101f, 97f), floatArrayOf(290f, 1432f, 101f, 97f), floatArrayOf(415f, 1432f, 100f, 97f))
        val toolOn = listOf(true, true, state.strokes.isNotEmpty(), state.strokes.isNotEmpty())
        val toolSel = listOf(tool == DrawTool.PEN, tool == DrawTool.ERASER, false, false)
        // The eraser, undo and clear change what the canvas shows (every stroke is drawn again), and that work used to land in the
        // middle of the button's release, so the spring stuttered and read as a second press. They now act once the button has settled.
        val trayScope = androidx.compose.runtime.rememberCoroutineScope()
        val afterRelease = { act: () -> Unit -> { trayScope.launch { delay(TrayActionDelayMs); act() }; Unit } }
        val toolAct = listOf<() -> Unit>({ tool = DrawTool.PEN }, afterRelease { tool = DrawTool.ERASER }, afterRelease(onUndoLastStroke), afterRelease(onClearCanvas))
        val toolDesc = listOf(R.string.tool_pen, R.string.tool_eraser, R.string.tool_undo, R.string.clear_canvas)
        val descriptions = toolDesc.map { stringResource(it) }
        Box(Modifier.offset(0.dp, screenHeight - a(ArtHeight)).wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(a(ArtWidth), a(ArtHeight))) {
            toolRects.forEachIndexed { i, r ->
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (toolOn[i]) 1f else 0.4f }) {
                    PaintedPress(
                        R.drawable.bg_draw, r[0] / ArtWidth, r[1] / ArtHeight, r[2] / ArtWidth, r[3] / ArtHeight, a(ArtWidth), a(ArtHeight), corner = 22.dp,
                        enabled = toolOn[i], art = drawPressArt(i), quick = true, onClick = toolAct[i]
                    ) {
                        val shape = RoundedCornerShape(a(26f))
                        Box(
                            Modifier.fillMaxSize()
                                .then(if (toolSel[i]) Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFB45C), Color(0xFFF58A1F))), shape).border(2.dp, Color(0xFFE5701A), shape) else Modifier)
                                .semantics { contentDescription = descriptions[i] },
                            contentAlignment = Alignment.Center
                        ) {
                            val tint = if (toolSel[i]) Color.White else Color(0xFF3A2A22)
                            val sz = a(54f)
                            when (i) {
                                0 -> Icon(Icons.Filled.Create, contentDescription = null, tint = tint, modifier = Modifier.size(sz))
                                1 -> EraserGlyph(tint = tint, size = sz)
                                2 -> Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = tint, modifier = Modifier.size(sz))
                                else -> Icon(Icons.Filled.Delete, contentDescription = null, tint = tint, modifier = Modifier.size(sz))
                            }
                        }
                    }
                }
            }
        }

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.offset(a(520f), fromBottom(1428f)).size(a(278f), a(104f))
        ) {
            if (showNextWord) {
                if (!nextWordArt) {
                    // The painted orange pill, its words centred on it; it caves in under the finger like the other painted buttons.
                    val nextSink = com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink(0.9f)
                    val nextFontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            // 252 wide, nudged 6 left of the slot's end: centred between the bin button and the tray's edge.
                            .offset(x = -a(6f))
                            .size(a(252f), a(70f))
                            .graphicsLayer { scaleX = nextSink.scale.value; scaleY = nextSink.scale.value }
                            .clickable(interactionSource = nextSink.source, indication = null, onClick = onNextWord)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.btn_next_word),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                            text = stringResource(if (lastWord) R.string.finish_drawing else R.string.next_word),
                            size = (a(36f).value / nextFontScale).sp,
                            outline = Color(0xFF8A3A00),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = a(34f))
                        )
                    }
                }
            } else if (!state.hintUsed && GameConstants.ADMOB_ENABLED) {
                // One rewarded-ad "+time" hint per whole match, not per word — separate budget from the guessing
                // screen's hint (see GameViewModel/OnlineGameViewModel.useDrawingHint). Hidden entirely while ads
                // are off: the offer is the ad.
                val label = stringResource(if (hintRequested) R.string.loading_hint else R.string.watch_ad_for_extra_time)
                val hintOnline = com.sualtikasifi.cizimhafiza.presentation.common.LocalOnline.current
                val hintTap = com.sualtikasifi.cizimhafiza.presentation.common.adOnly {
                    if (!hintRequested) {
                        hintRequested = true
                        onHintClick()
                    }
                }
                // The painted "+10 sn" ad button (TV with a stopwatch): the picture is the whole button, 2.74 : 1, it dips under the
                // finger like the game's other painted buttons, and dims while the ad loads or there is no internet.
                Image(
                    painter = painterResource(R.drawable.btn_ad_extra_time),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .graphicsLayer { alpha = if (hintOnline && !hintRequested) 1f else 0.55f }
                        .size(a(270f), a(270f / 2.736f))
                        .then(if (nudgeTime && timeJokerCount <= 0 && !hintRequested && hintOnline) Modifier.breathing(0.05f, 1000) else Modifier)
                        .pressable(enabled = !hintRequested, pressedScale = 0.92f, onClick = hintTap)
                )
            }
        }
        if (nextWordArt) {
            // The picture button: as tall as the tool buttons beside it (same top, same bottom), its right end where the pill's was.
            val nextSink = com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink(0.92f)
            val nextW = toolSize * NextWordArtRatio
            Image(
                painter = painterResource(if (lastWord) R.drawable.btn_finish_drawing_tr else R.drawable.btn_next_word_tr),
                contentDescription = stringResource(if (lastWord) R.string.finish_drawing else R.string.next_word),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .offset(a(NextWordArtRight) - nextW, toolTop)
                    .size(nextW, toolSize)
                    .graphicsLayer { scaleX = nextSink.scale.value; scaleY = nextSink.scale.value }
                    .clickable(interactionSource = nextSink.source, indication = null, onClick = onNextWord)
            )
        }
        if (flying) {
            TimeJokerFlight(from = pillCenter, to = ringCenter, flight = flight.value, landed = landed.value)
        }
        if (adErrorShown) {
            TintedBadge(
                text = stringResource(R.string.ad_unavailable),
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.offset(a(40f), fromBottom(1385f) - 34.dp)
            )
        }
    }
}

/** The painted buttons of bg_draw cut out for pressing: 0..3 the tools, 4 the music button, 5 the back button. */
private fun drawPressArt(i: Int): PressArt {
    val b = DrawPressBoxes[i]
    val res = when (i) {
        0 -> R.drawable.draw_press_0_cut to R.drawable.draw_press_0_patch
        1 -> R.drawable.draw_press_1_cut to R.drawable.draw_press_1_patch
        2 -> R.drawable.draw_press_2_cut to R.drawable.draw_press_2_patch
        3 -> R.drawable.draw_press_3_cut to R.drawable.draw_press_3_patch
        4 -> R.drawable.draw_press_4_cut to R.drawable.draw_press_4_patch
        else -> R.drawable.draw_press_5_cut to R.drawable.draw_press_5_patch
    }
    val gentle = i >= 4
    return PressArt(
        res.first, res.second, b[0] / ArtWidth, b[1] / ArtHeight, b[2] / ArtWidth, b[3] / ArtHeight,
        shrink = if (gentle) 0.03f else 0.045f, dropDp = if (gentle) 1.5f else 2.5f
    )
}

private val DrawPressBoxes = listOf(
    floatArrayOf(38f, 1425f, 115f, 116f), floatArrayOf(160f, 1426f, 113f, 115f), floatArrayOf(284f, 1426f, 113f, 115f),
    floatArrayOf(409f, 1426f, 112f, 115f), floatArrayOf(575f, 77f, 119f, 114f), floatArrayOf(16f, 72f, 128f, 122f)
)

private const val ArtWidth = 841f
private const val ArtHeight = 1870f

/** How long the eraser, undo and clear wait after the tap, so their button finishes its press before the canvas redraws. */
private const val TrayActionDelayMs = 60L

/**
 * The scene picture cut into three bands: the top and bottom are drawn at their natural proportions (header, sign,
 * mascot / tray, desk props), and the middle — only the straight sides of the canvas frame — stretches to fill
 * whatever height the phone has.
 */
@Composable
private fun ThreeSliceBackground(res: Int, topSrc: Int, bottomSrc: Int, topOffset: Dp = 0.dp, modifier: Modifier = Modifier) {
    // From the backdrop cache: decoding this 10 MB picture on the main thread used to stall the slide into the game.
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val img = remember(res) { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(resources, res) }
    Box(
        modifier = modifier.drawBehind {
            val k = size.width / img.width
            val topDst = (topSrc * k).roundToInt()
            val bottomDst = (bottomSrc * k).roundToInt()
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            val off = topOffset.toPx().roundToInt()
            val midDst = (h - off - topDst - bottomDst).coerceAtLeast(0)
            val midSrc = img.height - topSrc - bottomSrc
            fun slice(sy: Int, sh: Int, dy: Int, dh: Int) = drawImage(
                image = img,
                srcOffset = IntOffset(0, sy),
                srcSize = IntSize(img.width, sh),
                dstOffset = IntOffset(0, dy),
                dstSize = IntSize(w, dh),
                filterQuality = FilterQuality.Medium
            )
            if (off > 0) slice(0, 1, 0, off)
            slice(0, topSrc, off, topDst)
            if (midDst > 0) slice(topSrc, midSrc, off + topDst, midDst)
            slice(img.height - bottomSrc, bottomSrc, h - bottomDst, bottomDst)
        }
    )
}

/** A paper-cream square tool button; orange when it is the active tool. */
@Composable
private fun ToolButton(
    modifier: Modifier,
    size: Dp,
    selected: Boolean,
    onClick: () -> Unit,
    description: String,
    enabled: Boolean = true,
    icon: @Composable (tint: Color, size: Dp) -> Unit
) {
    val shape = RoundedCornerShape(size * 0.24f)
    val tint = if (selected) Color(0xFF4A2A10) else Color(0xFF3A2A22)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .shadow(3.dp, shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0xFFFFA24A), Color(0xFFF58A1F)))
                else Brush.verticalGradient(listOf(Color(0xFFFFFDF8), Color(0xFFF3EDE2))),
                shape
            )
            .border(1.5.dp, if (selected) Color(0xFFE5701A) else Color(0xFFB9AFA3), shape)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        icon(tint, size * 0.5f)
    }
}

/**
 * The "+10 sn" joker: a glossy painted orange button with the joker's tile, the lettered label and the remaining
 * count as a small badge on its corner; it dims when none are left and sinks a little under the finger.
 */
@Composable
private fun TimeJokerPill(count: Int, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val type = com.sualtikasifi.cizimhafiza.domain.model.JokerType.EXTRA_TIME
    val active = enabled && count > 0
    Box(modifier = modifier.alpha(if (active) 1f else 0.55f)) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp, end = 8.dp)
                .height(34.dp)
                .pressable(enabled = active, pressedScale = 0.92f, onClick = onClick),
            contentAlignment = Alignment.CenterStart
        ) {
            com.sualtikasifi.cizimhafiza.presentation.common.NinePatch(
                res = R.drawable.st_pill_orange,
                slicePx = 72,
                edge = 20.dp,
                modifier = Modifier.matchParentSize()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 6.dp, end = 13.dp)
            ) {
                // The joker's picture is a square tile: cut to a rounded shape and ringed in gold (with a fine dark line outside it), so it sits
                // on the orange button like a small enamel badge rather than a bare rectangle.
                val tileShape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .shadow(2.dp, tileShape, clip = false)
                        .border(1.dp, Color(0xFF7A3A08), tileShape)
                        .padding(1.dp)
                        .clip(tileShape)
                        .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF0B8), Color(0xFFE3A732), Color(0xFFB87414))), tileShape),
                    contentAlignment = Alignment.Center
                ) {
                    com.sualtikasifi.cizimhafiza.presentation.common.JokerArt(type, 21.dp)
                }
                com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                    text = stringResource(R.string.drawing_time_joker),
                    size = 14.sp,
                    outline = Color(0xFF8A3A00),
                    modifier = Modifier.width(72.dp).height(22.dp),
                    minScale = 0.7f
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(20.dp)
                .shadow(2.dp, CircleShape)
                .background(Color(0xFF3A2112), CircleShape)
                .border(1.5.dp, Color(0xFFFFC94D), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(count.toString(), style = PaintedStyle(color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center), maxLines = 1)
        }
    }
}

/** The spark of the "+10 Saniye" joker: a glowing head with a trail curving from the joker's button to the countdown ring, then a burst and a rising "+10". */
@Composable
private fun TimeJokerFlight(
    from: androidx.compose.ui.geometry.Offset?,
    to: androidx.compose.ui.geometry.Offset?,
    flight: Float,
    landed: Float
) {
    if (from == null || to == null) return
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val a = from - origin
    val b = to - origin
    val gold = Color(0xFFFFD34D)
    val orange = Color(0xFFFF8A1F)
    Box(modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val control = androidx.compose.ui.geometry.Offset((a.x + b.x) / 2f - size.width * 0.12f, minOf(a.y, b.y) - size.height * 0.05f)
            fun at(t: Float): androidx.compose.ui.geometry.Offset {
                val u = 1f - t
                return androidx.compose.ui.geometry.Offset(
                    u * u * a.x + 2 * u * t * control.x + t * t * b.x,
                    u * u * a.y + 2 * u * t * control.y + t * t * b.y
                )
            }
            if (flight < 1f) {
                val head = at(flight)
                for (k in 0 until 12) {
                    val f = 1f - k / 12f
                    drawCircle(orange.copy(alpha = 0.55f * f), 10.dp.toPx() * f, at((flight - k * 0.025f).coerceAtLeast(0f)))
                }
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, gold, orange.copy(alpha = 0.6f), Color.Transparent), center = head, radius = 26.dp.toPx()),
                    radius = 26.dp.toPx(),
                    center = head
                )
            }
            if (landed > 0f && landed < 1f) {
                val fade = 1f - landed
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f * fade), gold.copy(alpha = 0.6f * fade), Color.Transparent), center = b, radius = 80.dp.toPx() * (0.3f + landed)),
                    radius = 80.dp.toPx() * (0.3f + landed),
                    center = b
                )
                for (i in 0 until 10) {
                    val ang = i * 2f * Math.PI.toFloat() / 10f
                    val r = 60.dp.toPx() * landed
                    drawCircle(gold.copy(alpha = fade), 3.dp.toPx() * fade + 1f, b + androidx.compose.ui.geometry.Offset(kotlin.math.cos(ang) * r, kotlin.math.sin(ang) * r))
                }
            }
        }
        if (landed > 0f && landed < 1f) {
            Text(
                text = "+10",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                modifier = Modifier
                    .offset { IntOffset((b.x - 18.dp.toPx()).toInt(), (b.y + 44.dp.toPx() + 30.dp.toPx() * landed).toInt()) }
                    .alpha(1f - landed)
            )
        }
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    return "%d:%02d".format(clamped / 60, clamped % 60)
}
