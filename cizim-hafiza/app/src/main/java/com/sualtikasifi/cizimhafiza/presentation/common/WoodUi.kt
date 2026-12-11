package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R

import androidx.compose.foundation.layout.ColumnScope

// bg_offline is this size; the title sign is painted on it, so the title is placed by fractions of the picture.
private const val ArtW = 841f
private const val ArtH = 1870f
val InkBrown = Color(0xFF5A321F)
/** Titles: white fill, dark-brown outline. */
val TitleOutline = Color(0xFF5A2815)
/** Descriptions and body lines laid over paper. */
val DescriptionInk = Color(0xFF5A321F)
/** Orange lettering for the white button. */
val ButtonOrange = Color(0xFFF47721)

/**
 * The lettering of every painted screen: the app's display face (Baloo 2) with the font's built-in top/bottom padding
 * removed and the line height set, so a label sits truly in the middle of whatever it is laid over.
 */
fun PaintedStyle(
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Unspecified,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    shadow: androidx.compose.ui.graphics.Shadow? = null
): TextStyle = TextStyle(
    color = color,
    fontSize = fontSize,
    fontWeight = fontWeight ?: FontWeight.ExtraBold,
    fontFamily = com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont,
    textAlign = textAlign,
    letterSpacing = letterSpacing,
    shadow = shadow,
    lineHeight = when {
        lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified -> lineHeight
        fontSize != androidx.compose.ui.unit.TextUnit.Unspecified -> fontSize * 1.2f
        else -> androidx.compose.ui.unit.TextUnit.Unspecified
    },
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None
    )
)

/** How far, in ems, a title is dropped below the middle of its box (0 = none); see LetteredText. */
private const val TitleLift = 0f

/**
 * The game's lettering: Baloo 2 ExtraBold, [fill] over a rounded [outline] (about 5 px on a 1080-px screen at title size,
 * thinner for smaller text) and a soft drop shadow. With no outline (orange on a white button) a warm shadow does the job.
 */
@Composable
fun LetteredText(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    fill: Color = Color.White,
    outline: Color? = TitleOutline,
    weight: FontWeight = FontWeight.ExtraBold,
    maxLines: Int = 1,
    /** How far the lettering may shrink to fit the space it is given before it is ellipsised instead. */
    minScale: Float = 0.55f,
    /** A page title: always gets the wide soft shadow, however small the screen makes it. */
    title: Boolean = false,
    /** What the title is tuned under (see TitleNudge) when its words carry a name that changes: the same for every name. */
    tuneKey: String? = null,
    /** The distance between two lines, in ems (1.2 is the lettering's usual). */
    lineSpacing: Float = 1.2f,
    /**
     * A set curve for this lettering (hundredths of its size, positive arches it up), instead of the one tuned under
     * its key in the title tuning (TitleNudge): for a title drawn to sit on a painted arch of its own.
     */
    fixedBend: Int? = null
) {
    val density = LocalDensity.current
    // The outline is drawn outside the glyphs, so the space it takes is kept out of what the letters may fill.
    val strokeDp0 = (size.value * 0.11f).coerceIn(1.3f, 4.2f)
    val full = PaintedStyle(fontSize = size, fontWeight = weight, textAlign = TextAlign.Center)
        .let { if (lineSpacing != 1.2f) it.copy(lineHeight = size * lineSpacing) else it }
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // How many lines this title is set in (see TitleNudge.linesOf): chosen in the tuning panel, or left to the lettering.
        TitleNudge.load(LocalContext.current)
        val lineMode = if (title) TitleNudge.linesOf(tuneKey ?: TitleNudge.keyOf(text)) else 0
        val inText = text
        val text = when (lineMode) {
            1 -> inText.replace('\n', ' ')
            2 -> if (!inText.contains('\n') && inText.contains(' ')) {
                val mid = inText.length / 2
                val cut = inText.indices.filter { inText[it] == ' ' }.minBy { kotlin.math.abs(it - mid) }
                inText.substring(0, cut) + "\n" + inText.substring(cut + 1)
            } else inText
            else -> inText
        }
        val maxLines = when (lineMode) { 1 -> 1; 2 -> 2; else -> maxLines }
        // One fitted size for both layers: the outline and the fill have to break and shrink identically.
        val scale = rememberFitScale(text, full, maxLines, minScale)
        val base = full.scaledBy(scale)
        val strokeDp = (strokeDp0 * scale).coerceAtLeast(1.1f)
        // Titles can be dropped by TitleLift ems so the letters themselves, not their line box, are centred (0 for now:
        // each sign's box is placed by measuring its picture instead).
        val lift = if (title) (size.value * scale * TitleLift).dp else 0.dp
        // Hand-tuned position of this title (see TitleNudge): hundredths of the title's size, right and down.
        val nudgeContext = LocalContext.current
        if (title) {
            TitleNudge.load(nudgeContext)
            if (TitleNudge.enabled) DisposableEffect(text) { val k = tuneKey ?: TitleNudge.keyOf(text); TitleNudge.show(k); onDispose { TitleNudge.hide(k) } }
        }
        val (nudgeX, nudgeY) = if (title) TitleNudge.offsetOf(tuneKey ?: TitleNudge.keyOf(text)) else (0 to 0)
        val bend = fixedBend ?: if (title) TitleNudge.bendOf(tuneKey ?: TitleNudge.keyOf(text)) else 0
        val nx = (size.value * scale * nudgeX / 100f).dp
        val ny = (size.value * scale * nudgeY / 100f).dp
        // Page titles (and any title-sized lettering) also get a wide, soft shadow underneath, so a title laid on a
        // painted sign reads as part of the picture instead of as text put on afterwards. Titles are sized from the
        // screen width, so on a narrow phone they can come out small; their shadow keeps a floor so it still shows.
        if (bend != 0) {
            // A curved title is drawn by hand along an arc (the layers below can only lay text on a straight line).
            // In a box that only wraps its content (a sign whose height comes from its words) the canvas would get no height
            // at all and the title would vanish, so it is given the height its lines need there.
            val lines = text.split('\n').size.coerceAtMost(maxLines.coerceAtLeast(1))
            // A box of a set height (size(...), fillMaxSize()) is filled; anywhere else the canvas is as tall as its lines,
            // as straight text would be — filling all the height a parent merely allows dropped the words far below the sign.
            val linesDp = (size.value * scale * (1.25f * lines + 0.35f)).dp
            val canvasModifier = if (constraints.hasFixedHeight) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().height(maxOf(linesDp, with(density) { constraints.minHeight.toDp() }).coerceAtMost(maxHeight))
            CurvedLettering(
                text = text, sizeSp = size.value * scale, bend = bend, fill = fill, outline = outline,
                strokeDp = strokeDp, offsetX = nx, offsetY = lift + ny, modifier = canvasModifier, maxLines = maxLines
            )
            return@BoxWithConstraints
        }
        if (title || size.value >= 26f) {
            val d = (size.value * scale).coerceAtLeast(22f)
            Text(
                text,
                style = base.copy(
                    color = Color(0x40000000),
                    drawStyle = Stroke(width = with(density) { (strokeDp + 1.5f).dp.toPx() }, join = StrokeJoin.Round),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0x66200C00), androidx.compose.ui.geometry.Offset(0f, with(density) { (d * 0.09f).dp.toPx() }), with(density) { (d * 0.16f).dp.toPx() })
                ),
                maxLines = maxLines,
                // Visible: the soft shadow reaches past the letters' own box and must not be cut off along it
                // (it used to end in a hard vertical edge at both sides of the title).
                overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                softWrap = maxLines > 1,
                modifier = Modifier.offset(x = nx, y = lift + ny + (d * 0.07f).dp)
            )
        }
        if (outline != null) {
            Text(
                text,
                style = base.copy(
                    color = outline,
                    drawStyle = Stroke(width = with(density) { strokeDp.dp.toPx() }, join = StrokeJoin.Round),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, with(density) { 2.dp.toPx() }), with(density) { 3.dp.toPx() })
                ),
                maxLines = maxLines,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.offset(x = nx, y = lift + ny)
            )
        }
        Text(
            text,
            modifier = Modifier.offset(x = nx, y = lift + ny),
            style = base.copy(
                color = fill,
                shadow = if (outline == null) androidx.compose.ui.graphics.Shadow(Color(0x66A04000), androidx.compose.ui.geometry.Offset(0f, with(density) { 1.5.dp.toPx() }), with(density) { 2.dp.toPx() }) else null
            ),
            maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

/** Body text on paper: Baloo 2 SemiBold in the calm brown. */
fun DescriptionStyle(size: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified): TextStyle =
    PaintedStyle(color = DescriptionInk, fontSize = size, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = lineHeight)

/**
 * The workshop scene shared by the offline and create-room screens: the painted background with its hanging sign
 * carrying [title], a scrolling stack of wooden sections in the middle, and one action pinned below.
 */
@Composable
fun WoodScreen(
    title: String,
    onBack: () -> Unit,
    action: @Composable (Modifier) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val s = maxOf(widthPx / ArtW, heightPx / ArtH)
        val offX = (widthPx - ArtW * s) / 2f
        val offY = 0f
        fun yOf(fraction: Float): Dp = with(density) { (offY + ArtH * s * fraction).toDp() }
        fun len(artPx: Float): Dp = with(density) { (artPx * s).toDp() }

        Image(
            painter = cachedPainterResource(R.drawable.bg_offline),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        )

        val signCentreX = with(density) { (offX + ArtW * s * 0.505f).toDp() }
        Box(
            modifier = Modifier.offset(x = signCentreX - len(300f), y = yOf(0.172f) - len(47f)).width(len(600f)),
            contentAlignment = Alignment.Center
        ) {
            LetteredText(title, with(density) { (46f * s).toSp() }, title = true)
        }

        val compact = maxHeight < 780.dp
        val startHeight = if (compact) 74.dp else 84.dp
        // Everything between the sign and the action scrolls; the cards melt away at the top edge.
        androidx.compose.runtime.CompositionLocalProvider(LocalPanelScale provides if (compact) 0.85f else 1f) {
        val woodScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = yOf(0.212f), bottom = startHeight + 30.dp)
                .edgeFade(top = 28.dp, bottom = 32.dp, bottomActive = { woodScroll.canScrollForward })
                .verticalScroll(woodScroll)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
        }

        action(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp).height(startHeight).springIn(index = 5, stepMs = 70, fromY = 60))

        Image(
            painter = painterResource(R.drawable.join_back),
            contentDescription = stringResource(R.string.cd_back),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 12.dp)
                .size(56.dp)
                .pressable(pressedScale = 0.88f, onClick = onBack)
        )
    }
}

/**
 * Draws [res] stretched to any size without squashing its edges: the picture is cut into nine pieces at
 * [slicePx] from each side and only the middle pieces stretch; the corners are drawn [edge] wide.
 */
@Composable
fun NinePatch(
    res: Int,
    slicePx: Int,
    edge: Dp,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.ColorFilter? = null,
    sliceYPx: Int = slicePx,
    edgeY: Dp = edge,
    /** False lets a wide corner piece (a clock on the end of a pill) keep its full width on a short strip. */
    clampEdgeToHeight: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val img: ImageBitmap = ImageBitmap.imageResource(res)
    val edgePx = with(LocalDensity.current) { edge.roundToPx() }
    val edgeYPx = with(LocalDensity.current) { edgeY.roundToPx() }
    Box(
        modifier = modifier.drawBehind {
            val w = size.width.toInt()
            val h = size.height.toInt()
            val d = if (clampEdgeToHeight) minOf(edgePx, w / 2, h / 2) else minOf(edgePx, w / 2)
            val dY = minOf(edgeYPx, w / 2, h / 2)
            val sx = intArrayOf(0, slicePx, img.width - slicePx, img.width)
            val sy = intArrayOf(0, sliceYPx, img.height - sliceYPx, img.height)
            val dx = intArrayOf(0, d, w - d, w)
            val dy = intArrayOf(0, dY, h - dY, h)
            // Neighbouring pieces overlap by a pixel: while the whole panel is scaled (a pressed pill) their edges fall between
            // device pixels, and without the overlap a hairline of the background shows along every seam.
            val ov = 1
            for (r in 0..2) for (c in 0..2) {
                val l = dx[c] - (if (c > 0) ov else 0)
                val t = dy[r] - (if (r > 0) ov else 0)
                val rr = dx[c + 1] + (if (c < 2) ov else 0)
                val bb = dy[r + 1] + (if (r < 2) ov else 0)
                drawImage(
                    image = img,
                    srcOffset = IntOffset(sx[c], sy[r]),
                    srcSize = IntSize(sx[c + 1] - sx[c], sy[r + 1] - sy[r]),
                    dstOffset = IntOffset(l, t),
                    dstSize = IntSize(rr - l, bb - t),
                    filterQuality = FilterQuality.Medium,
                    colorFilter = tint
                )
            }
        },
        content = content
    )
}

/** A wooden panel with a paper ribbon on its top edge carrying the section's name. */
@Composable
fun WoodSection(title: String, content: @Composable () -> Unit) {
    val ribbonHeight = 40.dp
    Box(modifier = Modifier.fillMaxWidth()) {
        NinePatch(
            res = R.drawable.offline_panel,
            slicePx = 92,
            edge = 17.dp,
            modifier = Modifier.fillMaxWidth().padding(top = ribbonHeight / 2)
        ) {
            Box(modifier = Modifier.padding(start = 17.dp, end = 17.dp, top = ribbonHeight / 2 + 16.dp, bottom = 16.dp)) { content() }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.TopCenter).widthIn(min = 190.dp).height(ribbonHeight)
        ) {
            Image(
                painter = painterResource(R.drawable.offline_ribbon),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = title,
                style = PaintedStyle(
                    color = InkBrown,
                    fontSize = when {
                        title.length <= 26 -> 16.sp
                        title.length <= 32 -> 14.sp
                        else -> 12.5.sp
                    },
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 26.dp).offset(y = 0.9.dp)
            )
        }
    }
}


/** 1 on a normal phone; a little less on a short screen so the whole setup still fits without scrolling. */
val LocalPanelScale = androidx.compose.runtime.compositionLocalOf { 1f }

/**
 * One wooden panel holding several labelled choice rows — the compact form of the setup screens, so everything fits
 * the screen at once instead of being a stack of separate framed sections.
 */
@Composable
fun CompactPanel(paper: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val k = LocalPanelScale.current
    val rows = remember { RowCounter() }
    if (paper) {
        // The painted paper board (offline_paper, 1099 x 1431 px): leaf corners, doodles and splashes sit in the four
        // corner pieces (250 px across, 520 px down) and only the plain paper between them stretches, so nothing is
        // ever squashed. One dp is about 3.3 picture px at a normal phone width.
        NinePatch(
            res = R.drawable.offline_paper,
            slicePx = 250,
            edge = 76.dp,
            sliceYPx = 520,
            edgeY = 158.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 34.dp, end = 34.dp, top = 52.dp * k, bottom = 64.dp * k),
                verticalArrangement = Arrangement.spacedBy(8.dp * k),
                content = {
                    androidx.compose.runtime.CompositionLocalProvider(LocalRowCounter provides rows, LocalPanelPaper provides true) { content() }
                }
            )
        }
        return
    }
    NinePatch(
        res = R.drawable.offline_panel,
        slicePx = 92,
        edge = 17.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp * k, bottom = 14.dp * k),
            verticalArrangement = Arrangement.spacedBy(8.dp * k),
            content = { androidx.compose.runtime.CompositionLocalProvider(LocalRowCounter provides rows) { content() } }
        )
    }
}

/** True inside a paper-board [CompactPanel]: captions are dark ink instead of cream. */
val LocalPanelPaper = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Numbers the rows of a [CompactPanel] in the order they first appear, so they can spring in one after another. */
class RowCounter { var next = 0 }
val LocalRowCounter = androidx.compose.runtime.staticCompositionLocalOf<RowCounter?> { null }

/** A small centred caption above a row of choices. */
@Composable
fun PanelRow(label: String, content: @Composable () -> Unit) {
    val counter = LocalRowCounter.current
    val order = remember { counter?.let { it.next++ } ?: 0 }
    Column(modifier = Modifier.fillMaxWidth().springIn(index = order, stepMs = 70, fromY = 22)) {
        val onPaper = LocalPanelPaper.current
        Text(
            text = label,
            style = PaintedStyle(
                color = if (onPaper) InkBrown else Color(0xFFFFEBC8), fontSize = 13.5.sp, textAlign = TextAlign.Center,
                shadow = if (onPaper) null else androidx.compose.ui.graphics.Shadow(Color(0xAA2A1005), androidx.compose.ui.geometry.Offset(0f, 2f), 3f)
            ),
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp)
        )
        content()
    }
}

/**
 * A very light drop shadow under a painted pill or button, so it lifts off the paper a little. Warm brown rather than black,
 * and faint on purpose: it should be felt more than seen. Put it after any graphicsLayer so it scales with the control.
 */
fun Modifier.softShadow(): Modifier = this.shadow(
    elevation = 3.dp,
    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
    clip = false,
    ambientColor = Color(0x143B2314),
    spotColor = Color(0x2E3B2314)
)

/** A single-line text field painted as a cream pill. */
@Composable
fun PillField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default
) {
    val onPaper = LocalPanelPaper.current
    NinePatch(
        res = R.drawable.offline_pill_off,
        slicePx = 90,
        edge = 20.dp,
        tint = if (onPaper) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
                0.93f, 0f, 0f, 0f, -4f,
                0f, 0.86f, 0f, 0f, -6f,
                0f, 0f, 0.72f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            ))
        ) else null,
        modifier = modifier.fillMaxWidth().height(40.dp * LocalPanelScale.current).graphicsLayer { alpha = if (enabled) 1f else 0.7f }.softShadow()
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = PaintedStyle(color = InkBrown, fontSize = 16.sp, textAlign = TextAlign.Center),
            keyboardOptions = keyboardOptions,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ButtonOrange),
            modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = 18.dp)
        )
    }
}

/** Choices laid out [columns] to a row, every cell the same width. */
@Composable
fun <T> ChoiceGrid(
    items: List<T>,
    columns: Int,
    pillHeight: Dp,
    textSize: androidx.compose.ui.unit.TextUnit,
    label: @Composable (T) -> String,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    maxLines: Int = 1
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items.chunked(columns).forEach { rowItems ->
            val missing = columns - rowItems.size
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                // A short last row is centred under the full ones (half the missing width on each side) instead of
                // hugging the left edge with a gap on the right.
                if (missing > 0) Spacer(modifier = Modifier.weight(missing / 2f))
                rowItems.forEach { item ->
                    ChoicePill(
                        label = label(item),
                        selected = isSelected(item),
                        onClick = { onSelect(item) },
                        modifier = Modifier.weight(1f),
                        height = pillHeight * LocalPanelScale.current,
                        textSize = textSize,
                        maxLines = maxLines
                    )
                }
                if (missing > 0) Spacer(modifier = Modifier.weight(missing / 2f))
            }
        }
    }
}

/** An option: cream when free, orange when chosen, and a little larger while chosen. */
@Composable
fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    textSize: androidx.compose.ui.unit.TextUnit = 16.sp,
    maxLines: Int = 1
) {
    val scale by animateFloatAsState(if (selected) 1.04f else 1f, label = "pill")
    val source = remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val sink by animateFloatAsState(
        if (held) 0.9f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 650f),
        label = "pillSink"
    )
    val onPaper = LocalPanelPaper.current
    NinePatch(
        res = if (selected) R.drawable.offline_pill_on else R.drawable.offline_pill_off,
        slicePx = 90,
        edge = height / 2,
        // On the paper board the free (cream) pills would vanish into the paper: they get a warm tan tint.
        tint = if (onPaper && !selected) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
                0.93f, 0f, 0f, 0f, -4f,
                0f, 0.86f, 0f, 0f, -6f,
                0f, 0f, 0.72f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            ))
        ) else null,
        modifier = modifier
            .height(height)
            .graphicsLayer { scaleX = scale * sink; scaleY = scale * sink }
            .softShadow()
            .clickable(interactionSource = source, indication = null, onClick = onClick)
    ) {
        // Shrinks to stay on its line rather than wrapping ("🐶 Hayvanlar" used to break into emoji-over-word).
        FitText(
            text = label,
            style = PaintedStyle(
                color = if (selected) Color.White else InkBrown,
                fontSize = textSize,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                lineHeight = textSize * 1.1f,
                shadow = if (selected) androidx.compose.ui.graphics.Shadow(Color(0xFF8A3A00), androidx.compose.ui.geometry.Offset(0f, 2f), 3f) else null
            ),
            maxLines = maxLines,
            minScale = 0.62f,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 6.dp)
        )
    }
}

@Composable
fun StartButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, loading: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 650f), label = "start")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1015f / 246f)
            .breathing(0.022f, 1400)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .softShadow()
            .glint(3200, 0.38f, 30.dp)
            .clickable(interactionSource = interaction, indication = null, enabled = !loading, onClick = onClick)
    ) {
        Image(painter = painterResource(R.drawable.offline_start), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        // While the work runs the label turns into the spinner: the button stays where it is, only its content changes.
        if (loading) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Color.White, strokeWidth = 4.dp)
        else LetteredText(text, 30.sp, outline = Color(0xFF0B4F5C))
    }
}



/**
 * The lettering of [LetteredText] set along an arc: the same Baloo 2 ExtraBold, shadow, outline and fill, drawn with the
 * platform canvas because Compose text cannot follow a path. [bend] is in hundredths of the text size; positive lifts the
 * middle (an arch), negative drops it.
 */
@Composable
private fun CurvedLettering(
    text: String,
    sizeSp: Float,
    bend: Int,
    fill: Color,
    outline: Color?,
    strokeDp: Float,
    offsetX: Dp,
    offsetY: Dp,
    modifier: Modifier = Modifier,
    /** Centre the letters themselves (the height of capitals and digits) in the box instead of their line box. */
    optical: Boolean = false,
    /** The wide soft shadow of a page title; small lettering on a button wants only its outline. */
    softShadow: Boolean = true,
    /** Lines it may use: the text's own line breaks, or — with more than one allowed — a break at the middle space when it is too wide. */
    maxLines: Int = 1
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val typeface = remember { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.baloo2_extrabold) }
    androidx.compose.foundation.Canvas(modifier) {
        var textPx = sizeSp.sp.toPx()
        val strokePx = strokeDp * density.density
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = textPx
            strokeJoin = android.graphics.Paint.Join.ROUND
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        var lines = text.split('\n')
        // (one line shrunk to fit is kept unless that would make the letters tiny: then it breaks at the space nearest the middle)
        if (lines.size == 1 && maxLines > 1 && paint.measureText(text) > size.width * 0.96f / 0.62f && text.contains(' ')) {
            // far too wide for one line: break at the space nearest the middle
            val mid = text.length / 2
            val cut = text.indices.filter { text[it] == ' ' }.minBy { kotlin.math.abs(it - mid) }
            lines = listOf(text.substring(0, cut), text.substring(cut + 1))
        }
        var width = lines.maxOf { paint.measureText(it) }
        // shrink rather than spill out of the box, in width and in height
        val fit = minOf(size.width * 0.96f / width, if (lines.size > 1) size.height / (textPx * 1.12f * lines.size) else 1f)
        if (fit < 1f) {
            textPx *= fit
            paint.textSize = textPx
            width = lines.maxOf { paint.measureText(it) }
        }
        val fm = paint.fontMetrics
        val cx = size.width / 2f + offsetX.toPx()
        val lineGap = textPx * 1.05f
        // the baseline of the middle of the block of lines, centred in the box
        val base0 = if (optical) {
            val ref = android.graphics.Rect()
            paint.getTextBounds("0H", 0, 2, ref)
            size.height / 2f - (ref.top + ref.bottom) / 2f + offsetY.toPx()
        } else size.height / 2f - (fm.ascent + fm.descent) / 2f + offsetY.toPx()
        val sag = bend / 100f * textPx
        // every line on the SAME curve: one parabola for the whole block, so a short second line follows the arch of the long
        // first one (its ends rise less, as they are nearer the middle) instead of being bent on a curve of its own
        val refHalf = (width / 2f).coerceAtLeast(1f)
        val k = sag / (refHalf * refHalf)
        val placed = lines.mapIndexed { i, line ->
            val lw = paint.measureText(line)
            val h = lw / 2f
            val ya = base0 + (i - (lines.size - 1) / 2f) * lineGap - sag / 2f   // where the line's middle sits
            val path = android.graphics.Path().apply {
                moveTo(cx - h, ya + k * h * h)
                quadTo(cx, ya - k * h * h, cx + h, ya + k * h * h)
            }
            val length = android.graphics.PathMeasure(path, false).length
            Triple(line, path, ((length - lw) / 2f).coerceAtLeast(0f))
        }
        fun drawAll(nc: android.graphics.Canvas) = placed.forEach { (line, path, hOffset) -> nc.drawTextOnPath(line, path, hOffset, 0f, paint) }
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            paint.style = android.graphics.Paint.Style.STROKE
            if (softShadow) {
                // the wide soft shadow of a title
                paint.strokeWidth = strokePx + 1.5f * density.density
                paint.color = 0x40000000
                paint.setShadowLayer(textPx * 0.16f, 0f, textPx * 0.09f, 0x66200C00)
                nc.save(); nc.translate(0f, textPx * 0.07f); drawAll(nc); nc.restore()
                paint.clearShadowLayer()
            }
            if (outline != null) {
                paint.strokeWidth = strokePx
                paint.color = outline.toArgb()
                paint.setShadowLayer(3f * density.density, 0f, 2f * density.density, 0x66000000)
                drawAll(nc)
                paint.clearShadowLayer()
            }
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = fill.toArgb()
            if (outline == null) paint.setShadowLayer(2f * density.density, 0f, 1.5f * density.density, 0x66A04000)
            drawAll(nc)
        }
    }
}


/**
 * Lettering for a label on a painted button or pill: the game's Baloo 2 ExtraBold, [fill] over a rounded [outline], the
 * letters (not their line box) centred in the box both ways, shrunk to fit its width rather than clipped.
 */
@Composable
fun ButtonLettering(
    text: String,
    sizeSp: Float,
    fill: Color,
    outline: Color,
    modifier: Modifier = Modifier
) = CurvedLettering(
    text = text, sizeSp = sizeSp, bend = 0, fill = fill, outline = outline,
    strokeDp = (sizeSp * 0.11f).coerceIn(1.3f, 4.2f), offsetX = 0.dp, offsetY = 0.dp,
    modifier = modifier, optical = true, softShadow = false
)

/**
 * A word set in the game's lettering and centred by the INK itself: the box's centre is the centre of the letters as they are drawn
 * (the left edge of the first letter to the right edge of the last, the top of the tallest letter to the bottom of the lowest, over all
 * the lines of the block), not of the line boxes the layout would use, which sit visibly off for any word with a descender or a tall
 * accent. A line too wide for the box is broken at the space nearest its middle (at most [maxLines] lines), and the whole block is then
 * shrunk, never below [minScale], until it fits.
 */
@Composable
fun CenteredInkText(
    text: String,
    sizeSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    minScale: Float = 0.55f,
    lineSpacing: Float = 1.02f,
    /**
     * How much of the last line's descenders (the tails of g, y, p, ğ, ç …) count when the block is centred. The eye centres a word on its
     * letter bodies, so centring on the full ink, tails included, sat any word that ends in a tail visibly high — most of all a two-line
     * phrase, whose tail-bearing last line drags the whole block up. 1 centres on the full ink.
     */
    descenderWeight: Float = 0.4f
) {
    val context = LocalContext.current
    val typeface = remember { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.baloo2_extrabold) }
    androidx.compose.foundation.Canvas(modifier) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.color = color.toArgb()
        }
        var textPx = sizeSp.sp.toPx()
        paint.textSize = textPx
        var lines = text.split('\n')
        // break the widest line at the space nearest its middle while it is too wide at the smallest allowed size
        while (lines.size < maxLines) {
            paint.textSize = textPx * minScale
            val widest = lines.maxByOrNull { paint.measureText(it) } ?: break
            if (paint.measureText(widest) <= size.width * 0.96f || !widest.contains(' ')) break
            val mid = widest.length / 2
            val cut = widest.indices.filter { widest[it] == ' ' }.minBy { kotlin.math.abs(it - mid) }
            val at = lines.indexOf(widest)
            lines = lines.take(at) + listOf(widest.substring(0, cut), widest.substring(cut + 1)) + lines.drop(at + 1)
        }
        paint.textSize = textPx
        // the block's ink, at this size
        fun inkBounds(px: Float): Triple<List<android.graphics.Rect>, Float, Float> {
            paint.textSize = px
            val gap = px * lineSpacing
            val rects = lines.map { l -> android.graphics.Rect().also { paint.getTextBounds(l, 0, l.length, it) } }
            val top = rects.first().top.toFloat()                                  // above the first baseline (negative)
            val bottom = gap * (lines.size - 1) + rects.last().bottom.toFloat()    // below the first baseline
            val width = rects.maxOf { it.width() }.toFloat()
            return Triple(rects, bottom - top, width)
        }
        var (rects, blockH, blockW) = inkBounds(textPx)
        val fit = minOf(size.width * 0.98f / blockW.coerceAtLeast(1f), size.height * 0.98f / blockH.coerceAtLeast(1f), 1f).coerceAtLeast(minScale)
        if (fit < 1f) { textPx *= fit; val r = inkBounds(textPx); rects = r.first; blockH = r.second; blockW = r.third }
        paint.textSize = textPx
        val gap = textPx * lineSpacing
        val top = rects.first().top.toFloat()
        // the first baseline that puts the middle of the block's ink on the middle of the box
        val base0 = size.height / 2f - (top + (gap * (lines.size - 1) + rects.last().bottom.coerceAtLeast(0) * descenderWeight)) / 2f
        drawIntoCanvas { c ->
            lines.forEachIndexed { i, line ->
                val r = rects[i]
                // each line is centred by its own ink horizontally
                val x = size.width / 2f - (r.left + r.right) / 2f
                c.nativeCanvas.drawText(line, x, base0 + gap * i, paint)
            }
        }
    }
}
