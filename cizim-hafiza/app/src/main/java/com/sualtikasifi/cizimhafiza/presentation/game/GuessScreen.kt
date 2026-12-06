package com.sualtikasifi.cizimhafiza.presentation.game

import com.sualtikasifi.cizimhafiza.presentation.common.floating
import com.sualtikasifi.cizimhafiza.presentation.common.pressable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.sualtikasifi.cizimhafiza.presentation.common.ButtonOrange
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.StretchBackground
import com.sualtikasifi.cizimhafiza.presentation.common.pressSink
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SkipNext
import com.sualtikasifi.cizimhafiza.presentation.common.JokerArt
import com.sualtikasifi.cizimhafiza.presentation.common.shortRes
import com.sualtikasifi.cizimhafiza.presentation.common.tint
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.strokeFitFor
import com.sualtikasifi.cizimhafiza.presentation.common.strokesCross
import kotlinx.coroutines.delay
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.LevelProgressState
import com.sualtikasifi.cizimhafiza.presentation.common.AppTextField
import com.sualtikasifi.cizimhafiza.presentation.common.CircularCountdown
import com.sualtikasifi.cizimhafiza.presentation.common.GameTopBar
import com.sualtikasifi.cizimhafiza.presentation.common.LiveLevelBadge
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.StatPill
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.common.TintedBadge
import com.sualtikasifi.cizimhafiza.presentation.common.currentWordLanguage
import com.sualtikasifi.cizimhafiza.presentation.common.dotGridBackground
import com.sualtikasifi.cizimhafiza.presentation.common.hardEdge
import com.sualtikasifi.cizimhafiza.presentation.common.screenBackground
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme
import com.sualtikasifi.cizimhafiza.presentation.theme.OrangeDeep
import com.sualtikasifi.cizimhafiza.presentation.theme.TimerWarning
import com.sualtikasifi.cizimhafiza.util.capitalizeForWordLanguage
import com.sualtikasifi.cizimhafiza.util.GameConstants

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GuessScreen(
    state: GamePhase.Guessing,
    onSubmit: (String) -> Unit,
    /** "Atla" parks the word for a second look at the end. Null (the tutorial) keeps the plain skip-as-wrong. */
    onSkip: (() -> Unit)? = null,
    onAnswerChanged: (String) -> Unit = {},
    onHintClick: () -> Unit = {},
    jokers: Map<com.sualtikasifi.cizimhafiza.domain.model.JokerType, Int> = emptyMap(),
    onFirstLetterJoker: () -> Unit = {},
    onLetterCountJoker: () -> Unit = {},
    levelProgress: LevelProgressState? = null,
    selectedFrame: AvatarFrame? = null,
    musicEnabled: Boolean = true,
    onToggleMusic: () -> Unit = {},
    adUnavailable: Boolean = false,
    onAdUnavailableShown: () -> Unit = {},
    /** The tutorial only: dim everything but one joker button and ask the player to use it. */
    jokerSpotlight: JokerSpotlight? = null,
    onBackClick: () -> Unit = {},
    /** The pen the drawing was made with, so it looks the same here as it did on the drawing screen. */
    penSkin: com.sualtikasifi.cizimhafiza.domain.model.PenSkin? = null,
    /** False only in the debug preview, which must not open the keyboard over the screen being looked at. */
    autoKeyboard: Boolean = true
) {
    val wordLanguage = currentWordLanguage()
    val backDescription = stringResource(R.string.cd_back)
    var answer by remember(state.guessNumber) { mutableStateOf("") }
    val isAnswered = state.feedback != null || state.skipSavedSeconds != null
    val timerColor = if (state.isWarning) TimerWarning else MaterialTheme.colorScheme.primary

    // Guards against a double-tap firing two rewarded-ad loads for the same
    // click — resets per word, though once state.hintUsed flips true the
    // button is gone for the rest of the match anyway.
    var hintRequested by remember(state.guessNumber) { mutableStateOf(false) }
    // An ad that never loaded used to leave this button reading
    // "Yükleniyor…" and disabled until the word changed. Now the attempt
    // resolves: the button comes back, and a line says why nothing
    // happened.
    var adErrorShown by remember { mutableStateOf(false) }
    // Between two words the jokers and "Atla" keep their normal look but do nothing; tapping one says why, for two seconds.
    var transitionNoteShown by remember { mutableStateOf(false) }
    val onTransitionTap: () -> Unit = { transitionNoteShown = true }
    if (transitionNoteShown) {
        LaunchedEffect(Unit) {
            delay(2_000)
            transitionNoteShown = false
        }
    }
    // A new word ends the note at once.
    LaunchedEffect(state.guessNumber) { transitionNoteShown = false }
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

    // Kept focused (and thus the keyboard kept open) across the whole
    // guessing phase. The field's enabled/readOnly state never changes —
    // even toggling readOnly while focused can make the system hide the
    // IME — so edits during the brief feedback window are blocked purely
    // by ignoring onValueChange, and focus+keyboard are explicitly
    // reasserted on every new guess as a safety net.
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // The tutorial's joker lessons keep the keyboard up like any other guess: closing it for each lesson and opening it again
    // after made the keyboard (and the whole scene with it) jump up and down.
    LaunchedEffect(state.guessNumber) {
        if (!autoKeyboard) return@LaunchedEffect
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    // The XP earned so far this round: each answered word's award, counted once.
    val xpByGuess = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    LaunchedEffect(state.guessNumber, state.feedback) {
        state.feedback?.let { xpByGuess[state.guessNumber] = it.xpAwarded }
    }
    val roundXp = xpByGuess.values.sum()

    var spotlightHole by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val noRipple = remember { MutableInteractionSource() }
    Box(modifier = Modifier.fillMaxSize()) {
        // The painted desk scene (bg_guess), 841 art units wide. The header sits on the top band, the answer tray and
        // the joker row on the bottom band, and the drawing frame in between stretches to whatever height is left. With
        // the keyboard up, the desk props under the joker row and the lamp above the header are dropped so the drawing
        // keeps as much room as possible.
        // The keyboard never resizes the scene. The whole layout is set out ONCE for the keyboard being up — the
        // drawing, the answer tray and the joker row all sit above where the keyboard goes — and the keyboard simply
        // slides in over the desk underneath. Closing or opening it moves nothing (the drawing used to stretch and
        // shrink with every open and close). The keyboard's height is learnt from the first time it opens and kept,
        // so from then on even the very first frame is laid out right.
        val context = androidx.compose.ui.platform.LocalContext.current
        val density = LocalDensity.current
        val prefs = remember { context.getSharedPreferences("guess_layout", android.content.Context.MODE_PRIVATE) }
        val imeInsets = WindowInsets.ime
        val imeNow = imeInsets.getBottom(density)
        val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
        var keyboardPx by remember {
            mutableStateOf(prefs.getInt("ime_px", with(density) { (screenH * 0.40f).dp.roundToPx() }))
        }
        LaunchedEffect(imeNow) {
            // Only a fully open keyboard counts (the inset grows through its slide-in animation); a larger one than
            // known replaces it, and a noticeably smaller one too (another keyboard app), but not a mid-slide value.
            kotlinx.coroutines.delay(350)
            val settled = imeNow
            if (settled > with(density) { 120.dp.roundToPx() } && kotlin.math.abs(settled - keyboardPx) > with(density) { 8.dp.roundToPx() }) {
                keyboardPx = settled
                prefs.edit().putInt("ime_px", settled).apply()
            }
        }
        // Space is kept for the keyboard while it is up or about to come up (the answer field asks for it at once).
        // If it stays away (closed by the player, a hardware keyboard), the scene grows into that space instead of
        // leaving an empty strip of desk, and eases back when the keyboard returns.
        var keyboardExpected by remember { mutableStateOf(true) }
        // Once the keyboard has been up, closing it gives the space back at once — on the very first frame of its
        // slide down, not after it is gone, so the desk under it is hardly ever seen; the wait below is only for the
        // very start, while the answer field is still asking for the keyboard for the first time.
        var keyboardWasUp by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            val firstWait = launch {
                kotlinx.coroutines.delay(1_200)
                if (!keyboardWasUp) keyboardExpected = false
            }
            var prev = 0
            androidx.compose.runtime.snapshotFlow { imeInsets.getBottom(density) }.collect { now ->
                when {
                    now > prev && now > 0 -> {
                        keyboardWasUp = true
                        keyboardExpected = true
                        firstWait.cancel()
                    }
                    // Sliding down (a smaller keyboard swapped in stays above 90% of the known height and is ignored).
                    now < prev && keyboardWasUp && now < keyboardPx * 0.9f -> keyboardExpected = false
                }
                prev = now
            }
        }
        // A keyboard that has settled open always gets its space (the safety net for the slide-down guess above).
        LaunchedEffect(imeNow) {
            kotlinx.coroutines.delay(350)
            if (imeNow > with(density) { 120.dp.roundToPx() }) {
                keyboardWasUp = true
                keyboardExpected = true
            }
        }
        val navBarDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val keyboardDp by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (keyboardExpected) with(density) { keyboardPx.toDp() } else navBarDp,
            // Growing into the freed space is instant; making room again eases a little behind the rising keyboard.
            animationSpec = if (keyboardExpected) androidx.compose.animation.core.tween(160) else androidx.compose.animation.core.snap(),
            label = "keyboardSpace"
        )
        // Under the keyboard: the desk the scene stands on, so nothing looks missing when the keyboard is closed.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(keyboardDp + 2.dp)) {
            androidx.compose.foundation.Image(
                painter = com.sualtikasifi.cizimhafiza.presentation.common.cachedPainterResource(R.drawable.bg_result_wood),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize()
            )
            StretchBackground(
                res = R.drawable.bg_guess,
                artHeight = ArtH,
                topFrom = 1630f,
                topEnd = ArtH,
                bottomStart = ArtH,
                bottomTo = ArtH,
                modifier = Modifier.fillMaxWidth().aspectRatio(ArtW / (ArtH - 1630f))
            )
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(bottom = keyboardDp)) {
            val unit = maxWidth / ArtW
            fun a(v: Float): Dp = unit * v
            val boxHeight = maxHeight
            // The layout is always the keyboard-up one (see above).
            val compactT = 1f
            val inset = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
            val f = (maxWidth.value / 411f).coerceIn(0.85f, 1.25f)
            val ink = Color(0xFF3A2A22)
            // Where the pills of the header should start: just under the status bar.
            val headTop = inset + 8.dp
            val topFromUp = (HeaderTop - headTop / unit).coerceIn(0f, HeaderTop)
            val shiftDown = (headTop - a(HeaderTop)).coerceAtLeast(0.dp)
            val topFrom = topFromUp * compactT
            val shift = shiftDown * (1f - compactT)
            val bottomTo = ArtH + (1630f - ArtH) * compactT
            fun yTop(v: Float): Dp = shift + a(v - topFrom)
            fun yBottom(v: Float): Dp = boxHeight - a(bottomTo - v)

            StretchBackground(
                res = R.drawable.bg_guess,
                artHeight = ArtH,
                topFrom = topFrom,
                topEnd = TopBandEnd,
                bottomStart = BottomBandStart,
                bottomTo = bottomTo,
                shift = shift,
                modifier = Modifier.fillMaxSize()
            )

            // --- Header ---
            val backSource = remember { MutableInteractionSource() }
            val backPress = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(backSource)
            com.sualtikasifi.cizimhafiza.presentation.common.PressShade(a(26f), backPress, Modifier.offset(a(15f), yTop(122f)).size(a(90f), a(80f)))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(a(15f), yTop(122f))
                    .size(a(90f), a(80f))
                    .pressSink(backPress)
                    .clickable(interactionSource = backSource, indication = null, onClick = onBackClick)
                    .semantics { contentDescription = backDescription }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(a(46f)))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.offset(a(118f), yTop(124f)).size(a(106f), a(70f))
            ) {
                Text(
                    text = "${state.guessNumber.coerceAtMost(state.totalGuesses)} / ${state.totalGuesses}",
                    style = PaintedStyle(color = ink, fontSize = 17.sp * f, textAlign = TextAlign.Center),
                    maxLines = 1
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(a(243f), yTop(124f))
                    .size(a(72f), a(66f))
                    .pressable(pressedScale = 0.88f, onClick = onToggleMusic)
            ) {
                Icon(
                    imageVector = if (musicEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(if (musicEnabled) R.string.cd_music_on else R.string.cd_music_off),
                    tint = ink,
                    modifier = Modifier.size(24.dp * f)
                )
            }
            // The XP this round has earned so far, in the cream pill of the header (painted into bg_guess).
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.offset(a(332f), yTop(124f)).size(a(179f), a(70f))
            ) {
                val xpShown by androidx.compose.animation.core.animateIntAsState(
                    roundXp,
                    androidx.compose.animation.core.tween(600),
                    label = "roundXp"
                )
                // Kept inside the pill however many digits the total grows to: the figure shrinks to fit rather than
                // running out of its right side.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxSize().padding(horizontal = a(16f))
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF2A100), modifier = Modifier.size(18.dp * f))
                    com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                        text = stringResource(R.string.xp_gained_format, xpShown),
                        style = PaintedStyle(color = Color(0xFFE8650F), fontSize = 18.sp * f, textAlign = TextAlign.Center),
                        maxLines = 1,
                        minScale = 0.55f,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            // totalSeconds == 0 means this guess turn is untimed (the first-launch tutorial) — an empty ring reading
            // "0" would look like an expired timer, so show nothing instead.
            if (state.totalSeconds > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.offset(a(522f), yTop(121f)).size(a(194f), a(82f))
                ) {
                    // Keyed to the time already used, not the time left: a long word gets a longer clock, but the speed bonus
                    // is still earned in the first seconds.
                    LiveXpBonusBadge(
                        secondsLeft = state.secondsLeft - (state.totalSeconds - GameConstants.GUESS_DURATION_SECONDS),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // White until three seconds are left, then running smoothly to red as the clock reaches zero.
                val redness by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (state.secondsLeft <= 3) ((3 - state.secondsLeft + 1) / 3f).coerceIn(0f, 1f) else 0f,
                    animationSpec = androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing),
                    label = "timerRed"
                )
                val pulse by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (state.skipSavedSeconds != null) 1.22f else 1f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 300f),
                    label = "timerPulse"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    // The orange ring and its white face are live (the picture leaves this corner to the window).
                    modifier = Modifier
                        .offset(a(733f), yTop(120f))
                        .size(a(84f))
                        .graphicsLayer { scaleX = pulse; scaleY = pulse }
                        .shadow(5.dp, CircleShape)
                        .border(a(5f), Color(0xFFF58A1F), CircleShape)
                        .background(androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFE53935), redness), CircleShape)
                ) {
                    CircularCountdown(
                        secondsLeft = state.secondsLeft,
                        totalSeconds = state.totalSeconds,
                        ringColor = timerColor,
                        trackColor = Color(0xFFFFE3CC),
                        strokeWidth = 4.dp,
                        textStyle = PaintedStyle(color = if (redness > 0.5f) Color.White else timerColor, fontSize = 20.sp * f),
                        modifier = Modifier.fillMaxSize().padding(3.dp)
                    )
                }
            }

            // --- The drawing ---
            val canvasTop = yTop(286f)
            val canvasBottom = yBottom(1272f)
            // The puppy and the paint pots, with the clean paper under them, are laid out here, OUTSIDE the drawing's clip: the
            // clean plates then cover the whole corner of the notebook, so when one of them steps aside no sliver of the painted
            // scenery (the purple splash at the left edge) is left behind. They go fully, not to a faded ghost, and come back
            // when the drawing changes.
            // They are drawn first and the drawing is laid over them. A line over the puppy's face looks untidy, so whichever of the
            // two a drawing actually runs through steps aside (shrinks a little into the corner and fades out) while that drawing is
            // on screen; one the drawing keeps clear of stays in full colour.
            val density = LocalDensity.current
            val dogBox = with(density) {
                androidx.compose.ui.geometry.Rect(0f, (yBottom(1040f) - canvasTop).toPx(), a(256f).toPx(), (yBottom(1040f) - canvasTop + a(240f)).toPx())
            }
            val propsBox = with(density) {
                androidx.compose.ui.geometry.Rect(a(501f).toPx(), (yBottom(1035f) - canvasTop).toPx(), a(754f).toPx(), (yBottom(1035f) - canvasTop + a(245f)).toPx())
            }
            val canvasHeight = (canvasBottom - canvasTop).coerceAtLeast(60.dp)
            val (dogHit, propsHit) = remember(state.strokes, dogBox, propsBox, canvasHeight, unit) {
                val fit = with(density) { strokeFitFor(state.strokes, a(754f).toPx(), canvasHeight.toPx()) }
                if (fit == null) false to false else {
                    val pen = with(density) { a(18f).toPx() }
                    strokesCross(state.strokes, fit, dogBox.inflate(pen)) to strokesCross(state.strokes, fit, propsBox.inflate(pen))
                }
            }
            val dogAlpha by androidx.compose.animation.core.animateFloatAsState(if (dogHit) 0f else 1f, androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "guessDogAlpha")
            val propsAlpha by androidx.compose.animation.core.animateFloatAsState(if (propsHit) 0f else 1f, androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "guessPropsAlpha")
            // The background picture has the puppy and the pots painted into it, so fading only the cut-outs below would just show them
            // again underneath. These two plates are the same patches of paper without them: they sit behind the cut-outs, invisible
            // while the cut-outs are in full colour, and what is left when one fades.
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.guess_plate_dog),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.offset(0.dp, yBottom(1040f)).size(a(300f), a(240f))
            )
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.guess_plate_props),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.offset(a(545f), yBottom(1035f)).size(a(265f), a(245f))
            )
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.guess_fg_dog),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.offset(0.dp, yBottom(1040f)).size(a(300f), a(240f)).graphicsLayer { alpha = dogAlpha; val k = 0.92f + 0.08f * dogAlpha; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.4f, 1f) }
            )
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.guess_fg_props),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.offset(a(545f), yBottom(1035f)).size(a(265f), a(245f)).graphicsLayer { alpha = propsAlpha; val k = 0.92f + 0.08f * propsAlpha; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.6f, 1f) }
            )
            Box(
                modifier = Modifier
                    .offset(a(44f), canvasTop)
                    .size(a(754f), (canvasBottom - canvasTop).coerceAtLeast(60.dp))
                    .clip(RoundedCornerShape(a(16f)))
            ) {
                StrokeCanvas(strokes = state.strokes, modifier = Modifier.fillMaxSize(), penSkin = penSkin, animated = true)

                // Correct/wrong feedback is drawn ON TOP of the canvas rather than appended below it, so the layout
                // never moves when an answer lands.
                GuessFeedbackOverlay(
                    visible = state.feedback != null,
                    feedback = state.feedback,
                    guessNumber = state.guessNumber,
                    wordLanguage = wordLanguage,
                    modifier = Modifier
                )

                if (state.isRevisit) {
                    // A see-through note that blinks for three seconds and then fades away, so it never hides the drawing.
                    val fade = remember(state.strokes) { androidx.compose.animation.core.Animatable(1f) }
                    LaunchedEffect(state.strokes) {
                        fade.snapTo(1f)
                        kotlinx.coroutines.delay(2400)
                        fade.animateTo(0f, androidx.compose.animation.core.tween(600))
                    }
                    val blink by androidx.compose.animation.core.rememberInfiniteTransition(label = "revisitBlink").animateFloat(
                        initialValue = 1f,
                        targetValue = 0.45f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            androidx.compose.animation.core.tween(450),
                            androidx.compose.animation.core.RepeatMode.Reverse
                        ),
                        label = "revisitBlinkAlpha"
                    )
                    if (fade.value > 0f) {
                        Text(
                            text = stringResource(R.string.guess_revisit),
                            style = PaintedStyle(color = Color.White, fontSize = 13.sp * f, textAlign = TextAlign.Center),
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .graphicsLayer { alpha = blink * fade.value }
                                .background(Color(0x808A2A10), RoundedCornerShape(50))
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                }
                state.skipSavedSeconds?.let { SkipSavedChip(seconds = it, modifier = Modifier.align(Alignment.Center)) }

                // Revealed hints sit on the drawing itself instead of taking rows of their own below it.
                //
                // The letter-count joker draws one blank per letter, hangman style, with a gap between words. If the
                // first-letter joker (or the ad hint) was used as well, that letter is written over the first blank.
                // On its own the first letter keeps its plain "İlk harf: B" badge.
                val blankGroups = state.letterGroups ?: state.letterCount?.let { listOf(it) }
                val firstLetterShown = state.hintLetter?.capitalizeForWordLanguage(wordLanguage)
                if (blankGroups != null) {
                    LetterBlanks(
                        groups = blankGroups,
                        firstLetter = firstLetterShown,
                        modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                } else if (firstLetterShown != null) {
                    // Capitalized the same way the word itself is displayed everywhere else — a Turkish "i" has to
                    // become "İ", not "I".
                    TintedBadge(
                        text = stringResource(R.string.hint_first_letter, firstLetterShown),
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    )
                }
            }

            // --- Answer tray ---
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.offset(a(60f), yBottom(1307f)).size(a(468f), a(90f))
            ) {
                BasicTextField(
                    value = answer,
                    onValueChange = { newValue ->
                        // Ignore edits once answered instead of toggling enabled/readOnly, so the field never loses focus.
                        if (!isAnswered) {
                            answer = newValue
                            onAnswerChanged(newValue)
                        }
                    },
                    singleLine = true,
                    textStyle = PaintedStyle(color = ink, fontSize = 21.sp * f, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(ButtonOrange),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!isAnswered && answer.isNotBlank()) onSubmit(answer) }
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                            if (answer.isEmpty()) {
                                // "Bu neydi?" used to be a title of its own above the buttons; as the placeholder it
                                // costs no height at all.
                                Text(
                                    text = stringResource(R.string.what_did_you_draw),
                                    style = PaintedStyle(color = Color(0xFF9C8F82), fontSize = 21.sp * f, textAlign = TextAlign.Center),
                                    maxLines = 1
                                )
                            }
                            inner()
                        }
                    }
                )
            }
            val canSubmit = !isAnswered && answer.isNotBlank()
            val sendSource = remember { MutableInteractionSource() }
            val sendPress = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(sendSource, canSubmit)
            com.sualtikasifi.cizimhafiza.presentation.common.PressShade(a(34f), sendPress, Modifier.offset(a(566f), yBottom(1301f)).size(a(244f), a(106f)))
            // Not usable yet (nothing typed): the button's own shape veiled, edge to edge.
            if (!canSubmit) {
                val v = GuessVeilBoxes[4]
                com.sualtikasifi.cizimhafiza.presentation.common.PressVeil(R.drawable.guess_press_4_cut, a(v[0]), yBottom(v[1]), a(v[2]), a(v[3]), Color(0x80D6BE98))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(a(568f), yBottom(1303f))
                    .size(a(240f), a(104f))
                    .pressSink(sendPress)
                    .clickable(interactionSource = sendSource, indication = null, enabled = canSubmit) { onSubmit(answer) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.alpha(if (canSubmit) 1f else 0.92f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp * f))
                    LetteredText(stringResource(R.string.submit_guess), 19.sp * f, outline = Color(0xFF8A3A00))
                }
            }

            // --- Joker row: ad hint, the two jokers, skip. Kept on screen (merely disabled) through the isAnswered
            // pause so nothing reflows between words. ---
            val tileTop = yBottom(1440f)
            val tileH = a(162f)
            val firstType = com.sualtikasifi.cizimhafiza.domain.model.JokerType.FIRST_LETTER
            val countType = com.sualtikasifi.cizimhafiza.domain.model.JokerType.LETTER_COUNT
            val firstCount = jokers[firstType] ?: 0
            val letterCountCount = jokers[countType] ?: 0
            val hintAvailable = !state.hintUsed && state.hintLetter == null && GameConstants.ADMOB_ENABLED
            val hintOnline = com.sualtikasifi.cizimhafiza.presentation.common.LocalOnline.current
            val hintTap = com.sualtikasifi.cizimhafiza.presentation.common.adOnly {
                // Countdown is paused (see useHint) the instant this is tapped, so the label changes to make clear
                // something is happening.
                if (!hintRequested) {
                    hintRequested = true
                    onHintClick()
                }
            }
            JokerTile(
                x = a(27f), top = tileTop, width = a(184f), height = tileH, skin = guessPressArt(0), skinX = a(23f), skinY = yBottom(1434f), skinW = a(192f), skinH = a(168f), veilX = a(GuessVeilBoxes[0][0]), veilY = yBottom(GuessVeilBoxes[0][1]), veilW = a(GuessVeilBoxes[0][2]), veilH = a(GuessVeilBoxes[0][3]),
                label = stringResource(if (hintRequested) R.string.loading_hint else R.string.guess_tile_hint),
                labelColor = Color(0xFFB4501A), outline = null,
                enabled = hintAvailable && !hintRequested,
                inTransition = isAnswered, onLockedTap = onTransitionTap,
                badge = null, badgeColor = Color.Unspecified,
                onClick = hintTap,
                forceVeil = hintAvailable && !hintOnline,
                icon = { Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = Color(0xFFF26A1B), modifier = Modifier.size(a(66f))) }
            )
            JokerTile(
                x = a(228f), top = tileTop, width = a(185f), height = tileH, skin = guessPressArt(1), skinX = a(224f), skinY = yBottom(1434f), skinW = a(193f), skinH = a(168f), veilX = a(GuessVeilBoxes[1][0]), veilY = yBottom(GuessVeilBoxes[1][1]), veilW = a(GuessVeilBoxes[1][2]), veilH = a(GuessVeilBoxes[1][3]),
                label = stringResource(firstType.shortRes()),
                labelColor = Color.White, outline = Color(0xFF4A1F8A),
                enabled = state.hintLetter == null && firstCount > 0,
                inTransition = isAnswered, onLockedTap = onTransitionTap,
                badge = firstCount, badgeColor = Color(0xFF6A2DBF),
                modifier = Modifier.onGloballyPositioned {
                    if (jokerSpotlight?.type == firstType) spotlightHole = it.boundsInWindow()
                },
                onClick = onFirstLetterJoker,
                icon = { JokerArt(firstType, a(66f)) }
            )
            JokerTile(
                x = a(428f), top = tileTop, width = a(186f), height = tileH, skin = guessPressArt(2), skinX = a(424f), skinY = yBottom(1434f), skinW = a(194f), skinH = a(168f), veilX = a(GuessVeilBoxes[2][0]), veilY = yBottom(GuessVeilBoxes[2][1]), veilW = a(GuessVeilBoxes[2][2]), veilH = a(GuessVeilBoxes[2][3]),
                label = stringResource(countType.shortRes()),
                labelColor = Color.White, outline = Color(0xFF0B4F8A),
                enabled = state.letterCount == null && letterCountCount > 0,
                inTransition = isAnswered, onLockedTap = onTransitionTap,
                badge = letterCountCount, badgeColor = Color(0xFF1B7FE0),
                modifier = Modifier.onGloballyPositioned {
                    if (jokerSpotlight?.type == countType) spotlightHole = it.boundsInWindow()
                },
                onClick = onLetterCountJoker,
                icon = { JokerArt(countType, a(66f)) }
            )
            JokerTile(
                x = a(630f), top = tileTop, width = a(180f), height = tileH, skin = guessPressArt(3), skinX = a(625f), skinY = yBottom(1434f), skinW = a(190f), skinH = a(168f), veilX = a(GuessVeilBoxes[3][0]), veilY = yBottom(GuessVeilBoxes[3][1]), veilW = a(GuessVeilBoxes[3][2]), veilH = a(GuessVeilBoxes[3][3]),
                label = stringResource(R.string.skip_guess),
                labelColor = Color(0xFF4A2A10), outline = null,
                enabled = onSkip == null || state.canSkip,
                inTransition = isAnswered, onLockedTap = onTransitionTap,
                badge = null, badgeColor = Color.Unspecified,
                onClick = { if (onSkip != null) onSkip() else onSubmit("") },
                icon = { Icon(Icons.Filled.SkipNext, contentDescription = null, tint = Color(0xFF4A2A10), modifier = Modifier.size(a(66f))) }
            )
            if (transitionNoteShown) {
                Text(
                    text = stringResource(R.string.guess_transition_locked),
                    style = PaintedStyle(color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center),
                    modifier = Modifier
                        .offset(a(60f), tileTop - 22.dp)
                        .background(Color(0xCC8A2A10), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
            if (adErrorShown) {
                Text(
                    text = stringResource(R.string.ad_unavailable),
                    style = PaintedStyle(color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center),
                    modifier = Modifier
                        .offset(a(60f), tileTop - 22.dp)
                        .background(Color(0xCC8A2A10), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
        }
        jokerSpotlight?.let { JokerSpotlightOverlay(it, spotlightHole) }
    }
}

/** The painted buttons of bg_guess cut out for pressing: 0..3 the four tiles, 4 the send button, 5 the back button. */
private fun guessPressArt(i: Int): com.sualtikasifi.cizimhafiza.presentation.common.PressArt {
    val b = GuessPressBoxes[i]
    val res = when (i) {
        0 -> R.drawable.guess_press_0_cut to R.drawable.guess_press_0_patch
        1 -> R.drawable.guess_press_1_cut to R.drawable.guess_press_1_patch
        2 -> R.drawable.guess_press_2_cut to R.drawable.guess_press_2_patch
        3 -> R.drawable.guess_press_3_cut to R.drawable.guess_press_3_patch
        4 -> R.drawable.guess_press_4_cut to R.drawable.guess_press_4_patch
        else -> R.drawable.guess_press_5_cut to R.drawable.guess_press_5_patch
    }
    val gentle = i >= 4
    return com.sualtikasifi.cizimhafiza.presentation.common.PressArt(
        res.first, res.second, b[0] / ArtW, b[1] / ArtH, b[2] / ArtW, b[3] / ArtH,
        shrink = if (gentle) 0.03f else 0.045f, dropDp = if (gentle) 1.5f else 2.5f
    )
}

/**
 * Where each painted button's cut-out picture (guess_press_N_cut) sits over the scene, in art units — found by matching the cut-out
 * against bg_guess, so a veil drawn with it lies on the button to the pixel: x, y, width, height.
 */
private val GuessVeilBoxes = listOf(
    floatArrayOf(7.8f, 1420.4f, 220.4f, 196.3f), floatArrayOf(209.5f, 1420.4f, 221.2f, 196.3f), floatArrayOf(408.8f, 1421.1f, 222.0f, 196.3f),
    floatArrayOf(615.2f, 1420.4f, 217.3f, 196.3f), floatArrayOf(550.5f, 1284.9f, 271.8f, 136.3f)
)

private val GuessPressBoxes = listOf(
    floatArrayOf(9f, 1389f, 220f, 196f), floatArrayOf(210f, 1389f, 221f, 196f), floatArrayOf(410f, 1389f, 222f, 196f),
    floatArrayOf(614f, 1389f, 217f, 196f), floatArrayOf(552f, 1246f, 272f, 136f), floatArrayOf(1f, 108f, 118f, 108f)
)

private const val ArtW = 841f
private const val ArtH = 1870f
/** Top of the header pills in the picture. */
private const val HeaderTop = 125f
private const val TopBandEnd = 430f
private const val BottomBandStart = 1000f

private val JokerSparkles = listOf(
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.10f, 0.14f, 0.085f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.92f, 0.30f, 0.065f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.84f, 0.90f, 0.075f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.06f, 0.78f, 0.06f)
)

/**
 * One tile of the joker row, drawn over the painted tile of the scene: the icon on top, the label under it and, for the
 * two jokers, how many are left in a white badge on the corner. A tile that can't be used right now is veiled.
 */
@Composable
private fun JokerTile(
    x: androidx.compose.ui.unit.Dp,
    top: androidx.compose.ui.unit.Dp,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    label: String,
    labelColor: Color,
    outline: Color?,
    enabled: Boolean,
    skin: com.sualtikasifi.cizimhafiza.presentation.common.PressArt,
    skinX: androidx.compose.ui.unit.Dp,
    skinY: androidx.compose.ui.unit.Dp,
    skinW: androidx.compose.ui.unit.Dp,
    skinH: androidx.compose.ui.unit.Dp,
    /** Where the tile's cut-out picture (the veil's shape, see PressVeil) sits over the scene. */
    veilX: androidx.compose.ui.unit.Dp,
    veilY: androidx.compose.ui.unit.Dp,
    veilW: androidx.compose.ui.unit.Dp,
    veilH: androidx.compose.ui.unit.Dp,
    badge: Int?,
    badgeColor: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** Veiled like a disabled tile but still tappable (an ad tile with no internet explains itself when tapped). */
    forceVeil: Boolean = false,
    /** Between words: the tile keeps its normal look, does nothing, and [onLockedTap] explains why. */
    inTransition: Boolean = false,
    onLockedTap: () -> Unit = {}
) {
    val interaction = remember { MutableInteractionSource() }
    val press = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(interaction, enabled || inTransition)
    Box(
        // [modifier] goes AFTER the offset and size: the tutorial's spotlight measures the tile through it, and
        // measured before the offset it read the tile as sitting in the top-left corner — the hole and the pointing
        // hand went there, and the real button stayed covered and untappable.
        modifier = Modifier
            .offset(x, top)
            .size(width, height)
            .then(modifier)
    ) {
    // the tile's own picture sinks as a cut-out (see PressArt); everything on it goes down with it
    com.sualtikasifi.cizimhafiza.presentation.common.PressShade(skinH * 0.18f, press, Modifier.offset(skinX - x, skinY - top).size(skinW, skinH))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val k = 1f - 0.03f * press
                scaleX = k; scaleY = k
                translationY = 1.5.dp.toPx() * press
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled || inTransition,
                onClick = if (inTransition) onLockedTap else onClick
            )
    ) {
        Column(
            // Icon and label sit right in the middle of every tile: the painted lip along the bottom is the same on
            // all four, so the jokers are not lifted above it (they used to be, and read as sitting too high).
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (badge != null) {
                // The two jokers: the picture floats over a soft pulsing glow with a few twinkling stars, so it reads as
                // something precious rather than a sticker pasted on the tile.
                val glowT by androidx.compose.animation.core.rememberInfiniteTransition(label = "jokerGlow").animateFloat(
                    initialValue = 0.28f, targetValue = 0.62f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        androidx.compose.animation.core.tween(1700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        androidx.compose.animation.core.RepeatMode.Reverse
                    ),
                    label = "jokerGlowT"
                )
                Box(contentAlignment = Alignment.Center) {
                    // The glow and the stars are drawn past the framed picture but take no room of their own: sized
                    // larger they made this box taller than the picture and squeezed the label underneath to a whisper.
                    if (enabled) {
                        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                            val r = size.minDimension * 0.75f
                            drawCircle(
                                androidx.compose.ui.graphics.Brush.radialGradient(
                                    listOf(Color(0xFFFFF1B8).copy(alpha = glowT), Color(0xFFFFF1B8).copy(alpha = glowT * 0.35f), Color.Transparent),
                                    center = center,
                                    radius = r
                                ),
                                radius = r
                            )
                        }
                    }
                    // A thin cream-and-gold frame round the picture, over a faint light plate.
                    val plate = androidx.compose.foundation.shape.RoundedCornerShape(11.dp)
                    Box(
                        Modifier
                            .then(if (enabled) Modifier.floating(2f, 1.5f, 2300) else Modifier)
                            .background(Color(0x40FFFFFF), plate)
                            .border(
                                2.dp,
                                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFF3C4), Color(0xFFE8B84A))),
                                plate
                            )
                            .padding(3.dp)
                    ) { icon() }
                    if (enabled) {
                        com.sualtikasifi.cizimhafiza.presentation.common.SparkleField(
                            spots = JokerSparkles,
                            modifier = Modifier.matchParentSize().graphicsLayer { scaleX = 1.38f; scaleY = 1.38f },
                            periodMs = 2100
                        )
                    }
                }
            } else {
                icon()
            }
            Spacer(modifier = Modifier.height(2.dp))
            val size = (height.value * 0.115f).coerceIn(12f, 17f)
            if (outline != null) {
                LetteredText(label, size.sp, outline = outline)
            } else {
                Text(label, style = PaintedStyle(color = labelColor, fontSize = size.sp, textAlign = TextAlign.Center), maxLines = 1)
            }
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = height * 0.04f, end = width * 0.03f)
                    .size(height * 0.245f)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.5.dp, badgeColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge.toString(),
                    style = PaintedStyle(color = badgeColor, fontSize = 13.sp, textAlign = TextAlign.Center),
                    maxLines = 1
                )
            }
        }
    }
    // Not usable right now: the painted tile's own shape veiled, rim and corners included (see PressVeil).
    if (!enabled || forceVeil) {
        com.sualtikasifi.cizimhafiza.presentation.common.PressVeil(
            skin.cut, veilX - x, veilY - top, veilW, veilH, Color(0xA6F1E3D0)
        )
    }
    }
}

/**
 * The word as a row of blanks — one per letter, grouped by word — with an
 * optional [firstLetter] written on the very first one. Wraps onto further
 * lines for a long answer instead of running off the canvas.
 */
@Composable
private fun LetterBlanks(groups: List<Int>, firstLetter: String?, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    FlowRow(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .border(1.dp, ink.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        groups.forEachIndexed { groupIndex, length ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(length) { letterIndex ->
                    val letter = if (groupIndex == 0 && letterIndex == 0) firstLetter else null
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.width(15.dp).height(19.dp), contentAlignment = Alignment.BottomCenter) {
                            if (letter != null) {
                                val pop = remember { androidx.compose.animation.core.Animatable(0.3f) }
                                LaunchedEffect(letter) {
                                    pop.animateTo(
                                        1f,
                                        androidx.compose.animation.core.spring(
                                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy
                                        )
                                    )
                                }
                                Text(
                                    modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                                    text = letter,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = ink,
                                    maxLines = 1
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(15.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(ink)
                        )
                    }
                }
            }
        }
    }
}

/**
 * What an answer gets: a slim result strip that slides up from the bottom of the drawing (the top is where the letter-count joker's
 * blanks are drawn, and the two must never overlap), and a thin frame in the same
 * colour around the canvas. The strip holds a small mark that draws itself (tick or cross), the word, and for a right
 * answer the XP it paid on a gold chip. Nothing sits on the middle of the drawing, so it stays in view the whole time.
 * Extracted into its own composable so [AnimatedVisibility] resolves against no implicit receiver.
 */
@Composable
private fun GuessFeedbackOverlay(
    visible: Boolean,
    feedback: GuessFeedback?,
    guessNumber: Int,
    wordLanguage: String,
    modifier: Modifier = Modifier
) {
    val accent = if (feedback?.isCorrect == true) Color(0xFF22A552) else Color(0xFFD9483B)
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = androidx.compose.animation.slideInVertically(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(120)),
            exit = androidx.compose.animation.fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp, start = 14.dp, end = 14.dp)
        ) {
            if (feedback != null) {
                val shake = remember(guessNumber) { Animatable(0f) }
                val mark = remember(guessNumber) { Animatable(0f) }
                LaunchedEffect(feedback) {
                    launch { delay(120); mark.animateTo(1f, tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                    if (!feedback.isCorrect) shake.animateTo(0f, keyframes {
                        durationMillis = 360
                        0f at 0; -10f at 60; 10f at 120; -6f at 190; 6f at 260; 0f at 360
                    })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(shake.value.dp.roundToPx(), 0) }
                        .shadow(6.dp, RoundedCornerShape(50))
                        .background(Color(0xFFFFFAF0), RoundedCornerShape(50))
                        .border(2.dp, accent, RoundedCornerShape(50))
                        .padding(start = 6.dp, end = if (feedback.isCorrect && feedback.xpAwarded > 0) 6.dp else 16.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    ResultMark(correct = feedback.isCorrect, progress = mark.value, color = accent)
                    Spacer(Modifier.width(10.dp))
                    val word = feedback.correctAnswer.capitalizeForWordLanguage(wordLanguage)
                    Text(
                        text = if (feedback.isCorrect) word else stringResource(R.string.correct_answer_was, word),
                        style = PaintedStyle(color = Color(0xFF3B2414), fontSize = 17.sp),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    // Absent for the daily challenge, which pays its own reward at the end (xpAwarded is 0 there).
                    if (feedback.isCorrect && feedback.xpAwarded > 0) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.xp_gained_format, feedback.xpAwarded),
                            style = PaintedStyle(color = Color(0xFF6B3D00), fontSize = 14.sp),
                            maxLines = 1,
                            modifier = Modifier
                                .background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFC53D))), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/** The strip's mark: a flat disc in the answer's colour with a white tick or cross that draws itself as [progress] goes 0..1. */
@Composable
private fun ResultMark(correct: Boolean, progress: Float, color: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(30.dp)) {
        val c = center
        val r = size.minDimension / 2f
        drawCircle(color, r, c)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // one line for the tick, two for the cross, drawn one after the other
        val lines: List<List<Offset>> = if (correct) listOf(
            listOf(Offset(c.x - r * 0.44f, c.y + r * 0.02f), Offset(c.x - r * 0.12f, c.y + r * 0.34f), Offset(c.x + r * 0.46f, c.y - r * 0.30f))
        ) else listOf(
            listOf(Offset(c.x - r * 0.34f, c.y - r * 0.34f), Offset(c.x + r * 0.34f, c.y + r * 0.34f)),
            listOf(Offset(c.x + r * 0.34f, c.y - r * 0.34f), Offset(c.x - r * 0.34f, c.y + r * 0.34f))
        )
        lines.forEachIndexed { i, pts ->
            val share = (progress * lines.size - i).coerceIn(0f, 1f)
            if (share <= 0f) return@forEachIndexed
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val measure = PathMeasure().apply { setPath(path, false) }
            val part = Path()
            measure.getSegment(0f, measure.length * share, part, true)
            drawPath(part, Color.White, style = stroke)
        }
    }
}

/** A touch brighter than [AppTheme.tokens.success] — the "still sparkling" top band. */
private val XpBonusSparkleGreen = Color(0xFF4FD97D)
private val XpBonusYellow = Color(0xFFE0C22E)

/**
 * Live preview of the speed bonus answering right now would earn, read
 * straight off the countdown number the player is already looking at: 10-8
 * seconds left → +3, 7-6 → +2, 5-4 → +1, below that → 0. Deliberately keyed
 * to [secondsLeft] itself (GUESS_DURATION_SECONDS is always 10 for this
 * screen) rather than re-derived from XpAwards.wordXp's own millisecond
 * thresholds — the two used to disagree by up to a second depending on
 * exactly when within a tick the countdown re-rendered, which is what made
 * an earlier version of this badge feel like it was lying. Matching the
 * visible number the player is timing themselves against is what actually
 * reads as honest, even though it means this is its own small ladder rather
 * than a mirror of the scoring formula.
 */
@Composable
private fun LiveXpBonusBadge(secondsLeft: Int, modifier: Modifier = Modifier) {
    val bonus = when {
        secondsLeft >= 8 -> 3
        secondsLeft >= 6 -> 2
        secondsLeft >= 4 -> 1
        else -> 0
    }
    val stage = when {
        secondsLeft >= 8 -> 0
        secondsLeft >= 6 -> 1
        secondsLeft >= 4 -> 2
        secondsLeft >= 2 -> 3
        else -> 4
    }
    val targetColor = when (stage) {
        0 -> XpBonusSparkleGreen
        1 -> AppTheme.tokens.success
        2 -> XpBonusYellow
        3 -> OrangeDeep
        else -> TimerWarning
    }
    val color by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 400),
        label = "xpBonusColor"
    )
    // Only the top band actually sparkles — a gentle pulse marking the one
    // band worth rushing to stay in, rather than decoration on all five.
    val sparkle = rememberInfiniteTransition(label = "xpBonusSparkle")
    val sparklePulse by sparkle.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "xpBonusSparkleAlpha"
    )
    val glow = if (stage == 0) sparklePulse else 1f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(CircleShape)
            // A solid pill in the stage colour with white lettering, fully opaque and drawn over the whole painted pill of the
            // picture (which only marks the place), so no second outline shows round it.
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.18f * (1f - glow) + 0.10f), color)
                )
            )
            .border(2.5.dp, Color.White, CircleShape)
            .padding(horizontal = 16.dp, vertical = 5.dp)
    ) {
        com.sualtikasifi.cizimhafiza.presentation.common.FitText(
            modifier = Modifier.weight(1f),
            minScale = 0.6f,
            // "bonus", not the plain xp_gained_format used for the actual
            // post-answer award (GuessScreen's feedback text) — this number
            // is on TOP of the word's own base XP, not the whole reward, and
            // the badge used to read exactly like a total.
            text = stringResource(R.string.xp_live_bonus_format, bonus),
            style = com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle(
                color = Color.White,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x55000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 2f)
            )
        )
    }
}

/** The "time saved" note shown over the drawing for the moment after "Atla": it pops in, then drifts up and fades. */
@Composable
private fun SkipSavedChip(seconds: Int, modifier: Modifier = Modifier) {
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, androidx.compose.animation.core.tween(1_000, easing = androidx.compose.animation.core.LinearEasing))
    }
    val p = progress.value
    val pop = androidx.compose.animation.core.FastOutSlowInEasing.transform((p / 0.25f).coerceIn(0f, 1f))
    val fade = if (p < 0.7f) 1f else (1f - (p - 0.7f) / 0.3f)
    Text(
        text = stringResource(R.string.guess_skip_saved, seconds),
        style = PaintedStyle(color = Color.White, fontSize = 20.sp, textAlign = TextAlign.Center),
        maxLines = 1,
        modifier = modifier
            .graphicsLayer {
                scaleX = 0.6f + 0.4f * pop
                scaleY = 0.6f + 0.4f * pop
                alpha = fade
                translationY = -40f * p * density
            }
            .background(Color(0xE6E8650F), RoundedCornerShape(50))
            .padding(horizontal = 18.dp, vertical = 8.dp)
    )
}
