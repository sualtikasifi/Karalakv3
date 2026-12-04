package com.sualtikasifi.cizimhafiza.presentation.mainmenu

import com.sualtikasifi.cizimhafiza.presentation.common.cachedPainterResource
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import com.sualtikasifi.cizimhafiza.presentation.common.breathing
import com.sualtikasifi.cizimhafiza.presentation.common.glint
import com.sualtikasifi.cizimhafiza.presentation.common.pressable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.DailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.LevelProgressState
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.presentation.common.FitText
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.LevelAvatar
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.a11yButton
import com.sualtikasifi.cizimhafiza.presentation.common.nameRes
import com.sualtikasifi.cizimhafiza.domain.model.XpAwards
import java.text.NumberFormat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.State
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

private const val ArtW = 841f
/** (left, top) of a card or tile in the picture's units -> (its strip's top in home_tile_fill, the strip's width to height in pixels). */
private val TileFills = listOf(
        Triple(30f to 531f, 0f, 251 to 277),
        Triple(613f to 529f, 277f, 247 to 277),
        Triple(30f to 776f, 554f, 331 to 303),
        Triple(294f to 776f, 857f, 331 to 303),
        Triple(558f to 776f, 1160f, 331 to 303),
        Triple(30f to 1018f, 1463f, 331 to 239),
        Triple(294f to 1018f, 1702f, 331 to 239),
        Triple(558f to 1018f, 1941f, 331 to 239),
        Triple(30f to 1210f, 2180f, 331 to 241),
        Triple(294f to 1210f, 2421f, 331 to 241),
        Triple(558f to 1210f, 2662f, 331 to 241)
)
private const val ArtH = 1870f
private val HomeInk = Color(0xFF2B1A10)
/** Secondary lettering on the parchment: dark enough to read on the painted grain (the old #6B5446 washed out). */
private val HomeInkSoft = Color(0xFF4A3426)

private val GoldSparkles = listOf(
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.20f, 0.18f, 0.075f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.82f, 0.26f, 0.06f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.12f, 0.62f, 0.05f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.88f, 0.70f, 0.07f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.52f, 0.06f, 0.055f)
)
private val ChestSparkles = listOf(
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.16f, 0.22f, 0.075f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.86f, 0.18f, 0.06f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.90f, 0.72f, 0.05f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.10f, 0.76f, 0.06f),
    com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot(0.50f, 0.04f, 0.055f)
)

/** Lettering size of the "Reklam izle" pill on both ad cards, so the two read as one button. */
private const val AdPillText = 27f

/**
 * The home screen as ONE painted scene (bg_home_scene): the picture carries every frame, tile and panel; this places the
 * live numbers, names and states over it. Positions are in picture units (841 x 1870): x scales with the width of the
 * screen and y with its height, so on any phone the writing sits exactly on its painted spot.
 */
@Composable
internal fun PaintedHome(
    nickname: String,
    progress: LevelProgressState,
    frame: AvatarFrame,
    photo: com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto,
    pen: PenSkin,
    gold: Int,
    xpEvent: com.sualtikasifi.cizimhafiza.domain.repository.XpEvent?,
    /** When the player's own ad-earned 2x ends (0 when none): it outranks a weaker event on the Hızlı Eşleş card. */
    personalBoostUntil: Long = 0L,
    dailyState: com.sualtikasifi.cizimhafiza.util.DailyChallengeState,
    adGoldNextAt: Long,
    adChestNextAt: Long,
    pendingFriendRequests: Int,
    hasUnseenAchievement: Boolean,
    accountNotLinked: Boolean,
    onFrameClick: () -> Unit,
    onPenClick: () -> Unit,
    onRankClick: () -> Unit,
    onGoldClick: () -> Unit,
    onWatchGold: () -> Unit,
    onWatchChest: () -> Unit,
    onDaily: () -> Unit,
    onPlayOnline: () -> Unit,
    onQuickMatch: () -> Unit,
    onPlay: () -> Unit,
    onLevels: () -> Unit,
    onFriends: () -> Unit,
    onAchievements: () -> Unit,
    onLeague: () -> Unit,
    onStore: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the Rünler sign says under its name: what the gold buys now, or what the next rune still needs. */
    runeHint: com.sualtikasifi.cizimhafiza.domain.model.RuneHint = com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Complete,
    /** The mascot offers to show a player who has never bought a rune their first one (a speech balloon beside it). */
    runePrompt: Boolean = false,
    onRunePromptShow: () -> Unit = {},
    onRunePromptClose: () -> Unit = {},
    /** Opens Karalak Rünleri; [source] says from where ("chip": the sign, "mascot": the dog above it). */
    onRunes: (source: String) -> Unit = {}
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // ONE scale for both directions, so the picture is never stretched: on a phone shaped like it the picture fills
        // the screen exactly; on a wider or taller one it is centred and the spare strips show a blurred copy of it.
        val unit = minOf(maxWidth / ArtW, maxHeight / ArtH)
        val offX = (maxWidth - unit * ArtW) / 2
        val offY = (maxHeight - unit * ArtH) / 2
        val us = unit.value
        val online = com.sualtikasifi.cizimhafiza.presentation.common.LocalOnline.current
        val veil = Color(0x70EADBC4)
        // Lettering on the scene follows the picture, not the system font-size setting (see FitLettered).
        val fontScale0 = LocalDensity.current.fontScale
        fun fs(art: Float) = (art * us / fontScale0).sp
        fun box(x0: Float, y0: Float, x1: Float, y1: Float): Modifier =
            Modifier.offset(offX + unit * x0, offY + unit * y0).size(unit * (x1 - x0), unit * (y1 - y0))
        val noRipple = remember { MutableInteractionSource() }

        // Gold and XP climb from what this screen showed last time to the real values, so a match's winnings are
        // seen arriving instead of just being there (see HomeShownStats).
        val goldStart = remember { (gold - com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingGold).coerceIn(0, gold) }
        val xpStart = remember { (progress.totalXp - com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingXp).coerceIn(0, progress.totalXp) }
        val goldAnim = remember { androidx.compose.animation.core.Animatable(goldStart.toFloat()) }
        val xpAnim = remember { androidx.compose.animation.core.Animatable(xpStart.toFloat()) }
        // Only a real win animates (and shows its "+N"). Any other change — the numbers arriving a moment after the screen
        // first draws, a restore — just takes its value, so the lifetime total never climbs from zero.
        var goldGain by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var xpGain by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        LaunchedEffect(gold) {
            val earned = com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingGold
            com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingGold = 0
            val lost = com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingGoldLoss
            com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingGoldLoss = 0
            if (lost > 0 && goldAnim.value.toInt() != gold) {
                goldGain = -lost
                goldAnim.animateTo(gold.toFloat(), tween(1800, easing = FastOutSlowInEasing))
            } else if (earned > 0 && goldAnim.value.toInt() != gold) {
                goldGain = earned
                goldAnim.animateTo(gold.toFloat(), tween(1400, easing = FastOutSlowInEasing))
            } else {
                goldAnim.snapTo(gold.toFloat())
            }
        }
        LaunchedEffect(progress.totalXp) {
            val earned = com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingXp
            com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingXp = 0
            val lost = com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingXpLoss
            com.sualtikasifi.cizimhafiza.util.HomeShownStats.pendingXpLoss = 0
            if (lost > 0 && xpAnim.value.toInt() != progress.totalXp) {
                xpGain = -lost
                xpAnim.animateTo(progress.totalXp.toFloat(), tween(1800, easing = FastOutSlowInEasing))
            } else if (earned > 0 && xpAnim.value.toInt() != progress.totalXp) {
                xpGain = earned
                xpAnim.animateTo(progress.totalXp.toFloat(), tween(1600, easing = FastOutSlowInEasing))
            } else {
                xpAnim.snapTo(progress.totalXp.toFloat())
            }
        }
        val shownProgress = com.sualtikasifi.cizimhafiza.domain.model.LevelProgressState.forXp(xpAnim.value.toInt())

        @Composable
        fun FitLettered(text: String, baseArt: Float, outline: Color?, maxLines: Int, modifier: Modifier, fill: Color = Color.White, lineSpacing: Float = 1.2f) {
            // The lettering measures itself against the box it is laid in and shrinks to fit (see LetteredText).
            LetteredText(text, fs(baseArt), fill = fill, outline = outline, maxLines = maxLines, modifier = modifier, minScale = 0.62f, lineSpacing = lineSpacing)
        }

        val scene = cachedPainterResource(R.drawable.bg_home_scene)
        // The same picture, as pixels, for the press "sink" of the areas painted into it (see sunkenArt).
        val sceneContext = androidx.compose.ui.platform.LocalContext.current
        val sceneBitmap = remember {
            runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(sceneContext.resources, R.drawable.bg_home_scene) }.getOrNull()
        }
        val pixelsPerArtX = (sceneBitmap?.width ?: 1) / ArtW
        val pixelsPerArtY = (sceneBitmap?.height ?: 1) / ArtH
        // The plain floor behind each card and tile (one strip each, stacked): a pressed one dips onto it, with no
        // darkened copy and no drawn shadow around it.
        val tileFill = remember { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(sceneContext.resources, R.drawable.home_tile_fill) }.getOrNull() }
        fun sunk(sink: SinkState, x0: Float, y0: Float, x1: Float, y1: Float, cornerArt: Float): Modifier {
            val slot = TileFills.firstOrNull { it.first.first == x0 && it.first.second == y0 }
            return if (slot != null && tileFill != null) Modifier.sunkenArt(
                sink, sceneBitmap, x0 * pixelsPerArtX, y0 * pixelsPerArtY, (x1 - x0) * pixelsPerArtX, (y1 - y0) * pixelsPerArtY, (cornerArt * us).dp,
                socket = tileFill, socketTop = slot.second, socketSize = androidx.compose.ui.unit.IntSize(slot.third.first, slot.third.second)
            ) else Modifier.sunkenArt(sink, sceneBitmap, x0 * pixelsPerArtX, y0 * pixelsPerArtY, (x1 - x0) * pixelsPerArtX, (y1 - y0) * pixelsPerArtY, (cornerArt * us).dp)
        }
        /** A live piece (label, pill, number) laid in [x0]..[y1] over an area whose centre is ([cx],[cy]) dips with it. */
        fun follow(sink: SinkState, cx: Float, cy: Float, x0: Float, y0: Float, x1: Float, y1: Float): Modifier =
            Modifier.sinkWith(sink, (cx - x0) / (x1 - x0), (cy - y0) / (y1 - y0))
        if (offX > 1.dp || offY > 1.dp) {
            com.sualtikasifi.cizimhafiza.presentation.common.BlurredSceneFill(R.drawable.bg_home_scene, scene, 20.dp)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
        }
        Image(scene, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = box(0f, 0f, ArtW, ArtH))

        @Composable
        fun AdPill(rect: Modifier, text: String) {
            Row(
                rect
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFF3D6), Color(0xFFFFD98A))), RoundedCornerShape(50))
                    .border(2.dp, Color(0xFFE08A1B), RoundedCornerShape(50))
                    .padding(horizontal = (6f * us).dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size((26f * us).dp).background(Color(0xFFF58A1F), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size((20f * us).dp))
                }
                FitText(
                    text = text,
                    style = PaintedStyle(color = HomeInk, fontSize = fs(AdPillText), textAlign = TextAlign.Center),
                    minScale = 0.6f,
                    modifier = Modifier.weight(1f).padding(horizontal = (4f * us).dp)
                )
            }
        }

        // ── Top chips ──
        // Both are painted as one set: a pill with a dark well 10 px in from every side, its icon (the coin, the
        // pencil) on the well's left end. The writing is centred in the rest of the well.
        // The gold and pen chips are the same code-drawn pill as the Rünler sign (a thin orange rim, the dark well close
        // to it), laid over the ones painted in the scene so all three have the same black margins.
        HomeChip(
            us = us,
            modifier = box(40f, 258f, 256f, 326f)
                .pressable(pressedScale = 0.95f, onClick = onGoldClick),
            iconModifier = box(28f, 250f, 110f, 332f),
            icon = R.drawable.icon_gold_coin
        ) {
            // Counts to the new total whenever gold changes (a reward, a purchase) instead of jumping.
            val goldShown = goldAnim.value.toInt()
            LetteredText(NumberFormat.getIntegerInstance().format(goldShown), fs(30f), outline = Color(0xFF3A1E08), maxLines = 1, minScale = 0.6f)
        }
        HomeChip(
            us = us,
            modifier = box(264f, 258f, 512f, 326f)
                .pressable(pressedScale = 0.95f, onClick = onPenClick)
                .a11yButton(stringResource(pen.labelRes)),
            iconModifier = box(254f, 250f, 336f, 332f),
            icon = R.drawable.st_ic_pencil
        ) {
            LetteredText(stringResource(pen.labelRes), fs(30f), outline = Color(0xFF3A1E08), maxLines = 1, minScale = 0.6f)
        }

        // ── The mascot (top right) opens the rune map too ──
        Box(
            box(520f, 86f, 760f, 258f)
                .pressable(pressedScale = 0.96f, onClick = { onRunes("mascot") })
                .a11yButton(stringResource(R.string.rune_screen_title))
        ) {}

        // ── The Rünler sign: the third chip of the row, in front of the mascot ──
        // Painted in code in the chips' own colours (the orange rim, the dark well), so it reads as one of the set; the
        // number on its right says how many rune levels the gold buys now, so the map is a reason to come back, not a
        // hidden door (the longer wording is what a screen reader says).
        RuneChip(
            hint = runeHint,
            us = us,
            fs = ::fs,
            modifier = box(528f, 258f, 812f, 326f)
                .pressable(pressedScale = 0.95f, onClick = { onRunes("chip") })
                .a11yButton(stringResource(R.string.rune_screen_title) + ", " + runeHintLine(runeHint)),
            iconModifier = box(516f, 250f, 598f, 332f)
        )
        // ── The mascot's first-rune offer: a speech balloon to its left, over the logo sign ──
        if (runePrompt) {
            LaunchedEffect(Unit) { onRunePromptShow() }
            RunePromptBalloon(
                us = us,
                fs = ::fs,
                onShow = { onRunes("prompt") },
                onClose = onRunePromptClose,
                modifier = box(224f, 88f, 586f, 252f)
            )
        }

        // ── Profile ──
        Box(
            box(66f, 358f, 204f, 500f).clickable(interactionSource = noRipple, indication = null, onClick = onFrameClick)
                .a11yButton(stringResource(R.string.avatar_frame_change_cd)),
            contentAlignment = Alignment.Center
        ) {
            LevelAvatar(level = shownProgress.level, frame = frame, photo = photo, size = (132f * us).dp)
            // A small pencil badge on the photo's top-right corner: the picture is a button, and this says what for.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (4f * us).dp, y = (-2f * us).dp)
                    .size((38f * us).dp)
                    .breathing(0.08f, 1300)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFB03D), Color(0xFFF26A1B))), CircleShape)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Create, contentDescription = null, tint = Color.White, modifier = Modifier.size((22f * us).dp))
            }
        }
        Box(box(224f, 357f, 780f, 399f), contentAlignment = Alignment.CenterStart) {
            // The level sits on the SAME BASELINE as the name (they are two sizes, so aligning their bottoms or centres
            // leaves the smaller one visibly floating).
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = nickname,
                    style = PaintedStyle(color = HomeInk, fontSize = fs(36f), textAlign = TextAlign.Start),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                )
                Text(
                    text = "• " + stringResource(R.string.home_level_inline, shownProgress.level),
                    style = PaintedStyle(color = HomeInkSoft, fontSize = fs(26f), fontWeight = FontWeight.Bold, textAlign = TextAlign.Start),
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
        Box(
            box(222f, 400f, 488f, 447f).clickable(interactionSource = noRipple, indication = null, onClick = onRankClick),
            contentAlignment = Alignment.CenterStart
        ) {
            // The rank chip: a ribbon in the rank's own colour (a darker rim and a light-to-dark gradient, no light frame inside)
            // with the rank's medal pinned over its left end, larger than the ribbon itself so it reads as a badge, and the name
            // on the ribbon (line boxes trimmed, so the letters themselves sit in the middle, not their padding).
            val chip = RoundedCornerShape(50)
            val look = rankChipLook(shownProgress.tier.rank)
            Box(contentAlignment = Alignment.CenterStart) {
                Box(
                    modifier = Modifier
                        .padding(start = (22f * us).dp)
                        .height((32f * us).dp)
                        .shadow(3.dp, chip, ambientColor = Color(0x33000000), spotColor = Color(0x59000000))
                        .background(Brush.verticalGradient(listOf(look.top, look.mid, look.bottom)), chip)
                        .border(1.5.dp, look.rim, chip)
                        .padding(start = (30f * us).dp, end = (18f * us).dp),
                    contentAlignment = Alignment.Center
                ) {
                    FitText(
                        text = stringResource(shownProgress.tier.rank.nameRes),
                        style = PaintedStyle(
                            color = Color.White, fontSize = fs(29f), textAlign = TextAlign.Center, lineHeight = fs(29f),
                            shadow = androidx.compose.ui.graphics.Shadow(look.rim.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(0f, 2f), 3f)
                        ).copy(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                            )
                        ),
                        minScale = 0.7f
                    )
                }
                // the rank's own medal (painted art, one per rank — see rankMedalRes), on top of the ribbon's left end
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(rankMedalRes(shownProgress.tier.rank)),
                    contentDescription = null,
                    modifier = Modifier.size((46f * us).dp)
                )
            }
        }
        FitText(
            text = if (shownProgress.isMaxLevel) "MAX" else stringResource(R.string.home_xp_to_next, shownProgress.xpToNextLevel, shownProgress.level + 1),
            style = PaintedStyle(color = HomeInkSoft, fontSize = fs(29f), fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
            contentAlignment = Alignment.CenterEnd,
            modifier = box(496f, 406f, 780f, 446f)
        )
        Box(box(222f, 452f, 772f, 492f)) {
            XpBar(
                fraction = shownProgress.progressFraction,
                label = stringResource(R.string.home_xp_format, shownProgress.xpIntoLevel, shownProgress.xpForThisLevel),
                modifier = Modifier.fillMaxSize()
            )
        }

        androidx.compose.runtime.key(xpGain) { if (xpGain != 0) GainFloat("${if (xpGain > 0) "+" else "-"}${NumberFormat.getIntegerInstance().format(kotlin.math.abs(xpGain))} XP", fs(30f), box(540f, 396f, 780f, 450f), loss = xpGain < 0) }
        androidx.compose.runtime.key(goldGain) { if (goldGain != 0) GainFloat("${if (goldGain > 0) "+" else "-"}${NumberFormat.getIntegerInstance().format(kotlin.math.abs(goldGain))}", fs(30f), box(110f, 226f, 250f, 272f), loss = goldGain < 0) }

        // ── Cards ──
        val tintMatrix = remember {
            // Rotates the hue of the green card towards purple (the "ready to play" colour).
            val a = Math.toRadians(135.0)
            val c = Math.cos(a).toFloat(); val s = Math.sin(a).toFloat()
            ColorMatrix(floatArrayOf(
                0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
        }
        val available = dailyState.isAvailableToday
        val dailyTap = com.sualtikasifi.cizimhafiza.presentation.common.onlineOnly(onDaily)
        if (available) {
            Image(
                painter = painterResource(R.drawable.home_daily_card),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.colorMatrix(tintMatrix),
                modifier = box(236f, 538f, 608f, 756f)
            )
        }
        val flags = dailyState.todayResult?.correctFlags.orEmpty()
        val multiplier = XpAwards.dailyStreakMultiplier(dailyState.streakIfCompletedToday)
        val cardInk = if (available) Color(0xFF2E1A66) else Color(0xFF0B4F2A)
        FitLettered(stringResource(R.string.daily_challenge_title), 30f, cardInk, 2, box(384f, 546f, 598f, 626f))
        Box(
            box(256f, 630f, 360f, 676f)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFE9B0), Color(0xFFFFC04A))), RoundedCornerShape(50))
                .border(2.dp, Color(0xFFE08A1B), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) {
            FitLettered("🔥 ${multiplier}x", 30f, null, 1, Modifier.fillMaxSize().padding(horizontal = 4.dp), fill = Color(0xFF8A3A00))
        }
        Box(box(394f, 628f, 594f, 676f), contentAlignment = Alignment.Center) {
            com.sualtikasifi.cizimhafiza.presentation.common.DailyPips(
                flags = flags,
                count = DailyChallenge.WORD_COUNT,
                size = (33f * us).dp,
                gap = (7f * us).dp
            )
        }
        if (available) {
            Box(
                box(264f, 688f, 596f, 744f)
                    .breathing(0.03f, 1100)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB300))), RoundedCornerShape(50))
                    .border(2.dp, Color(0xFFB36B00), RoundedCornerShape(50))
                    .glint(2400, 0.55f, 40.dp)
                    .pressable(pressedScale = 0.95f, onClick = dailyTap),
                contentAlignment = Alignment.Center
            ) {
                FitText(
                    text = stringResource(R.string.daily_play_now).uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale) + " ▸",
                    style = PaintedStyle(color = Color(0xFF4A2600), fontSize = fs(34f), textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)
                )
            }
        } else {
            // The countdown to tomorrow sits where the picture leaves room at the card's lower left.
            FitText(
                text = midnightCountdownText(),
                style = PaintedStyle(
                    color = Color.White, fontSize = fs(29f), textAlign = TextAlign.Center,
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0x88000000), androidx.compose.ui.geometry.Offset(0f, 2f), 3f)
                ),
                minScale = 0.6f,
                modifier = box(262f, 692f, 404f, 740f)
            )
            Row(
                box(410f, 690f, 598f, 740f)
                    .background(Brush.verticalGradient(listOf(Color(0xFF5BD070), Color(0xFF2EA043))), RoundedCornerShape(50))
                    .border(2.dp, Color(0xFFB8F5CF), RoundedCornerShape(50))
                    .padding(horizontal = (12f * us).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size((28f * us).dp))
                Spacer(Modifier.size((4f * us).dp))
                LetteredText(
                    stringResource(R.string.daily_done_badge), fs(28f), outline = Color(0xFF14602A), maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        // No internet: the daily challenge (a source of rewarded ads) is veiled like the other online tiles.
        if (!online) Box(box(236f, 538f, 608f, 756f).clip(RoundedCornerShape(26.dp)).background(veil))

        // Ad gold (left)
        val goldNow = rememberNowUntil(adGoldNextAt)
        val goldRemaining = adGoldNextAt - goldNow
        val goldReady = goldRemaining <= 0
        val goldCardSink = rememberSink(0.95f)
        Box(
            box(30f, 531f, 231f, 767f)
                .then(sunk(goldCardSink, 30f, 531f, 231f, 767f, 30f))
                .clickable(enabled = goldReady, interactionSource = goldCardSink.source, indication = null, onClick = com.sualtikasifi.cizimhafiza.presentation.common.adOnly(onWatchGold))
        ) {}
        if (!online) Box(box(30f, 531f, 231f, 767f).clip(RoundedCornerShape(30.dp)).background(veil))
        FitLettered(stringResource(R.string.home_ad_gold_label), 36f, Color(0xFF8A4E12), 1, box(40f, 648f, 226f, 698f).then(follow(goldCardSink, 130.5f, 649f, 40f, 648f, 226f, 698f)))
        // The coins are painted into the scene, so they cannot move on their own: glitter and a passing glint over them
        // do the calling instead, while there is a reward to take.
        com.sualtikasifi.cizimhafiza.presentation.common.SparkleField(
            spots = GoldSparkles,
            active = goldReady,
            modifier = box(48f, 548f, 232f, 672f)
        )
        if (goldReady) {
            Box(box(70f, 566f, 214f, 650f).glint(periodMs = 2600, strength = 0.38f, corner = 40.dp))
        }
        AdPill(box(64f, 702f, 200f, 740f).then(follow(goldCardSink, 130.5f, 649f, 64f, 702f, 200f, 740f)), if (goldReady) stringResource(R.string.home_ad_watch) else "⏳ " + hms(goldRemaining / 1000))

        // Free chest ad (right)
        val chestNow = rememberNowUntil(adChestNextAt)
        val chestRemaining = adChestNextAt - chestNow
        val adChestAvailable = chestRemaining <= 0
        val chestCardSink = rememberSink(0.95f)
        Box(
            box(613f, 529f, 814f, 765f)
                .then(sunk(chestCardSink, 613f, 529f, 814f, 765f, 30f))
                .clickable(enabled = adChestAvailable, interactionSource = chestCardSink.source, indication = null, onClick = com.sualtikasifi.cizimhafiza.presentation.common.adOnly(onWatchChest))
        ) {}
        if (!online) Box(box(613f, 529f, 814f, 765f).clip(RoundedCornerShape(30.dp)).background(veil))
        FitLettered(stringResource(R.string.home_ad_chest_label), 27f, Color(0xFF14549A), 2, box(634f, 640f, 796f, 706f).then(follow(chestCardSink, 713.5f, 647f, 634f, 640f, 796f, 706f)))
        // Same for the chest: it cannot move, so it glitters and catches the light while a free one is waiting.
        com.sualtikasifi.cizimhafiza.presentation.common.SparkleField(
            spots = ChestSparkles,
            active = adChestAvailable,
            color = Color(0xFFCFF0FF),
            modifier = box(626f, 544f, 800f, 650f)
        )
        if (adChestAvailable) {
            Box(box(660f, 560f, 776f, 640f).glint(periodMs = 2900, strength = 0.34f, corner = 30.dp))
        }
        // The very same pill as the gold card's: both are drawn here (the picture leaves them empty), same size, same
        // colours, same row, each centred in its card with the same gap to the card's frame.
        AdPill(box(646f, 702f, 782f, 740f).then(follow(chestCardSink, 713.5f, 647f, 646f, 702f, 782f, 740f)), if (adChestAvailable) stringResource(R.string.home_ad_watch) else "⏳ " + hms(chestRemaining / 1000))

        // ── Tiles ──
        @Composable
        fun Tile(x0: Float, y0: Float, x1: Float, y1: Float, lx0: Float, ly0: Float, lx1: Float, ly1: Float, label: String, onClick: () -> Unit, needsNet: Boolean = false, content: @Composable () -> Unit = {}) {
            val sink = rememberSink(0.92f)
            val tap = if (needsNet) com.sualtikasifi.cizimhafiza.presentation.common.onlineOnly(onClick) else onClick
            Box(
                box(x0, y0, x1, y1)
                    .then(sunk(sink, x0, y0, x1, y1, 26f))
                    .clickable(interactionSource = sink.source, indication = null, onClick = tap)
                    .a11yButton(label)
            ) {}
            // No internet: the tile stays but is veiled; tapping it says why it is closed.
            if (needsNet && !online) Box(box(x0, y0, x1, y1).clip(RoundedCornerShape(26.dp)).background(veil))
            // a two-line label is set tight, so its lower line stays clear of the tile's bottom edge
            FitLettered(
                label, 31f, Color(0xFF241408), 2, box(lx0, ly0, lx1, ly1).then(follow(sink, (x0 + x1) / 2f, (y0 + y1) / 2f, lx0, ly0, lx1, ly1)),
                lineSpacing = if ('\n' in label) 0.98f else 1.2f
            )
            content()
        }
        Tile(30f, 776f, 288f, 1012f, 50f, 922f, 274f, 996f, stringResource(R.string.menu_play_online).replaceFirst(' ', '\n'), onPlayOnline, needsNet = true)
        Tile(294f, 776f, 552f, 1012f, 330f, 940f, 520f, 986f, stringResource(R.string.quick_match_title), onQuickMatch, needsNet = true) {
            if (xpEvent != null && xpEvent.endsAtMillis > System.currentTimeMillis()) {
                // centred on the card, half over its top edge, above the picture's own top
                val eventBox = if (boostSignIsWide(xpEvent.multiplier)) box(371f, 745f, 475f, 829f) else box(381f, 750f, 465f, 824f)
                val own = com.sualtikasifi.cizimhafiza.util.XpBoostRules.multiplier(personalBoostUntil, System.currentTimeMillis())
                if (own > xpEvent.multiplier) {
                    // the player's own 2x outranks the event: its sign takes the weaker one's place
                    BoostSignTakeover(xpEvent.multiplier, own, eventBox, box(381f, 750f, 465f, 824f))
                } else BoostSign(xpEvent.multiplier, eventBox)
            }
        }
        // two lines like the card beside it ("Arkadaşınla / Yarış"): the first word on top, the rest below (a language
        // whose name for it is one word stays on one line)
        Tile(558f, 776f, 816f, 1012f, 578f, 922f, 798f, 996f, stringResource(R.string.menu_play).replaceFirst(' ', '\n'), onPlay)
        Tile(30f, 1018f, 288f, 1204f, 50f, 1142f, 268f, 1188f, stringResource(R.string.menu_levels), onLevels)
        Tile(294f, 1018f, 552f, 1204f, 320f, 1142f, 526f, 1188f, stringResource(R.string.menu_friends), onFriends, needsNet = true) {
            if (pendingFriendRequests > 0) CornerCount(box(484f, 1024f, 548f, 1072f), pendingFriendRequests)
        }
        Tile(558f, 1018f, 816f, 1204f, 584f, 1142f, 792f, 1188f, stringResource(R.string.menu_achievements), onAchievements) {
            if (hasUnseenAchievement) CornerDot(box(764f, 1028f, 804f, 1068f))
        }
        Tile(30f, 1210f, 288f, 1398f, 50f, 1332f, 268f, 1380f, stringResource(R.string.league_title), onLeague, needsNet = true)
        Tile(294f, 1210f, 552f, 1398f, 340f, 1332f, 510f, 1380f, stringResource(R.string.store_title), onStore)
        Tile(558f, 1210f, 816f, 1398f, 590f, 1332f, 786f, 1380f, stringResource(R.string.menu_settings), onSettings) {
            if (accountNotLinked) CornerDot(box(766f, 1218f, 806f, 1258f))
        }

        // ── Chests ──
        HomeChestsPainted(box = { a, b, c, d -> box(a, b, c, d) }, fs = { fs(it) })

        // ── A running XP event, floated along the top ──
        xpEvent?.let { event ->
            // lifted so its lower edge stays above the gold / pen / runes row
            Box(Modifier.fillMaxWidth().statusBarsPadding().offset(y = (-10).dp), contentAlignment = Alignment.TopCenter) { XpEventBanner(event = event, modifier = Modifier.fillMaxWidth(0.75f)) }
        }
    }
}

@Composable
private fun CornerDot(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.error, CircleShape).border(2.dp, Color.White, CircleShape))
    }
}

@Composable
private fun CornerCount(modifier: Modifier, count: Int) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.background(MaterialTheme.colorScheme.error, CircleShape).border(2.dp, Color.White, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp)) {
            Text(text = count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onError)
        }
    }
}



/** Press state of an area painted into the scene: [scale] dips to [depth] while a finger is down and springs back. */
internal class SinkState(val source: MutableInteractionSource, val scale: State<Float>)

@Composable
internal fun rememberSink(depth: Float = 0.9f): SinkState {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) depth else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "sink"
    )
    return SinkState(source, scale)
}

/**
 * The press "sink" for something that is PAINTED into the scene picture and so cannot scale itself: while pressed, the
 * area's own pixels are drawn again, shrunk, over a darker recess that hides the full-size original — the button
 * visibly caves in, like the room buttons do. [srcLeft]..[srcH] are the area's rectangle in the picture's own pixels.
 */
internal fun Modifier.sunkenArt(
    sink: SinkState,
    scene: ImageBitmap?,
    srcLeft: Float, srcTop: Float, srcW: Float, srcH: Float,
    corner: Dp,
    /**
     * A clean picture of what lies BEHIND the tile (the plain wood), [socketTop] down the strip, [srcW] x [srcH] pixels.
     * With it the tile dips onto that wood, with no darkened copy of itself and no drawn shadow around it; without it the
     * older darkened-socket look is used.
     */
    socket: ImageBitmap? = null,
    socketTop: Float = 0f,
    socketSize: IntSize? = null
): Modifier = drawWithContent {
    val k = sink.scale.value
    if (scene != null && socket != null && k < 0.9995f) {
        val r = corner.toPx()
        val depthFrac = ((1f - k) / 0.03f).coerceIn(0f, 1f)
        val shapePath = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
        clipPath(shapePath) {
            drawImage(
                socket,
                srcOffset = IntOffset(0, socketTop.roundToInt()),
                srcSize = socketSize ?: IntSize(srcW.roundToInt(), srcH.roundToInt()),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                alpha = depthFrac,
                filterQuality = FilterQuality.Low
            )
        }
        scale(k, k, pivot = center) {
            clipPath(shapePath) {
                drawImage(
                    scene,
                    srcOffset = IntOffset(srcLeft.roundToInt(), srcTop.roundToInt()),
                    srcSize = IntSize(srcW.roundToInt(), srcH.roundToInt()),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.Low
                )
            }
        }
    } else if (scene != null && k < 0.9995f) {
        val r = corner.toPx()
        // 0 at rest .. 1 at full depth, so every layer below fades in with the dip instead of popping.
        val depthFrac = ((1f - k) / 0.08f).coerceIn(0f, 1f)
        val shapePath = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
        fun drawArt() = drawImage(
            scene,
            srcOffset = IntOffset(srcLeft.roundToInt(), srcTop.roundToInt()),
            srcSize = IntSize(srcW.roundToInt(), srcH.roundToInt()),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Low
        )
        // The socket: the tile's OWN picture (its frame and colours), darkened, so what is left around the dipped tile is
        // the same tile in shadow — never a flat patch, never a hole in the scene.
        clipPath(shapePath) {
            drawArt()
            drawRect(Color.Black.copy(alpha = 0.42f * depthFrac))
            drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f * depthFrac), Color.Transparent), endY = size.height * 0.45f)
            )
        }
        scale(k, k, pivot = center) {
            // A soft contact shadow hugging the dipped tile, built from a few widening, fading outlines.
            for (i in 3 downTo 1) {
                val g = i * 1.6.dp.toPx()
                drawRoundRect(
                    Color.Black.copy(alpha = 0.10f * depthFrac),
                    Offset(-g, -g), Size(size.width + g * 2, size.height + g * 2), CornerRadius(r + g)
                )
            }
            clipPath(shapePath) {
                drawArt()
                drawRect(Color.Black.copy(alpha = 0.10f * depthFrac))
            }
        }
    }
    drawContent()
}

/**
 * A painted button whose FACE sinks into its own frame: the frame (its outer border, [inset] wide) stays exactly where it is, the
 * face inside it shrinks, and the gap it leaves is a flat warm shadow, so it reads as a button pushed in, never as a smaller
 * button with a copy of itself behind it. The picture's pixels are drawn again from [scene]; [srcLeft]..[srcH] is the whole
 * button's rectangle in the picture's own pixels.
 */
internal fun Modifier.sunkenFace(
    sink: SinkState,
    scene: ImageBitmap?,
    srcLeft: Float, srcTop: Float, srcW: Float, srcH: Float,
    inset: Dp,
    corner: Dp,
    /** The well the face sinks into: its colour at the top and at the bottom (the default is the warm wood of the room buttons). */
    wellTop: Color = Color(0xFFB98650),
    wellBottom: Color = Color(0xFFD9AE7B),
    /** How much darker the face gets at full depth (0 = not at all): a pressed key is a little in shade. */
    dim: Float = 0f
): Modifier = drawWithContent {
    val k = sink.scale.value
    if (scene != null && k < 0.9995f) {
        val ins = inset.toPx()
        val w = size.width - 2 * ins
        val h = size.height - 2 * ins
        val sx = srcW / size.width
        val sy = srcH / size.height
        val srcOffset = IntOffset((srcLeft + ins * sx).roundToInt(), (srcTop + ins * sy).roundToInt())
        val srcSize = IntSize((w * sx).roundToInt(), (h * sy).roundToInt())
        val depth = ((1f - k) / 0.03f).coerceIn(0f, 1f)
        val face = Path().apply { addRoundRect(RoundRect(ins, ins, ins + w, ins + h, CornerRadius(corner.toPx()))) }
        // the well the face sank into: flat, warm, a little darker at its top edge
        clipPath(face) {
            drawRect(
                Brush.verticalGradient(listOf(wellTop.copy(alpha = depth), wellBottom.copy(alpha = depth))),
                topLeft = Offset(ins, ins), size = Size(w, h)
            )
        }
        scale(k, k, pivot = center) {
            clipPath(face) {
                drawImage(
                    scene,
                    srcOffset = srcOffset,
                    srcSize = srcSize,
                    dstOffset = IntOffset(ins.roundToInt(), ins.roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Low,
                    colorFilter = if (dim > 0f) {
                        val b = 1f - dim * depth
                        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
                    } else null
                )
            }
        }
    }
    drawContent()
}

/** Makes a live piece laid over a painted area (its label, its pill) dip together with it, about the area's centre. */
internal fun Modifier.sinkWith(sink: SinkState, pivotX: Float, pivotY: Float): Modifier = graphicsLayer {
    val k = sink.scale.value
    scaleX = k
    scaleY = k
    transformOrigin = TransformOrigin(pivotX, pivotY)
}

/** "+12 XP" / "+30": appears next to a number that just climbed, drifts up and fades — once. */
@Composable
private fun GainFloat(text: String, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier, loss: Boolean = false) {
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(350)
        progress.animateTo(1f, tween(1800, easing = androidx.compose.animation.core.LinearEasing))
    }
    val p = progress.value
    if (p <= 0f || p >= 1f) return
    val fade = if (p < 0.15f) p / 0.15f else if (p > 0.7f) (1f - p) / 0.3f else 1f
    Box(
        modifier = modifier.graphicsLayer { alpha = fade; translationY = (if (loss) 60f else -60f) * p * density },
        contentAlignment = Alignment.Center
    ) {
        LetteredText(text, fontSize, fill = if (loss) Color(0xFFFF5A4D) else Color(0xFFFFE066), outline = Color(0xFF3A1E08), maxLines = 1, minScale = 0.6f)
    }
}


/** What the sign's hint says in words (for a screen reader; the chip itself only shows the count). */
@Composable
private fun runeHintLine(hint: com.sualtikasifi.cizimhafiza.domain.model.RuneHint): String = when (hint) {
    is com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Affordable -> stringResource(R.string.rune_chip_affordable, hint.count)
    is com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Saving -> stringResource(R.string.rune_chip_saving, NumberFormat.getIntegerInstance().format(hint.goldNeeded))
    is com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Locked -> stringResource(R.string.rune_chip_locked, hint.level)
    com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Complete -> stringResource(R.string.rune_chip_complete)
}

/**
 * The home screen's Rünler sign: an orange-rimmed pill with a dark well like the gold and pen chips beside it, the rune
 * map's centre (the dog in its gold ring) on its left and the name at the same size as theirs. When the gold buys rune
 * levels, a green count (pulsing gently) sits at the right end of the well.
 */
@Composable
private fun RuneChip(
    hint: com.sualtikasifi.cizimhafiza.domain.model.RuneHint,
    us: Float,
    fs: (Float) -> androidx.compose.ui.unit.TextUnit,
    modifier: Modifier,
    iconModifier: Modifier
) {
    val count = (hint as? com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Affordable)?.count
    HomeChip(us = us, modifier = modifier, iconModifier = iconModifier, icon = null, iconContent = {
        Image(painterResource(R.drawable.rune_root), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painterResource(R.drawable.rune_icon_dog), contentDescription = null, modifier = Modifier.fillMaxSize(0.66f))
    }) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            LetteredText(stringResource(R.string.rune_chip_title), fs(30f), outline = Color(0xFF3A1E08), maxLines = 1, minScale = 0.6f)
        }
        if (count != null) {
            val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "runeCount")
            val k by pulse.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.1f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse),
                label = "runeCountScale"
            )
            Box(
                Modifier
                    .size((44f * us).dp)
                    .graphicsLayer { scaleX = k; scaleY = k }
                    .background(Brush.verticalGradient(listOf(Color(0xFF6BE04A), Color(0xFF22A12A))), CircleShape)
                    .border((1.5f).dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                LetteredText(count.toString(), fs(if (count > 99) 20f else 27f), outline = Color(0xFF14501A), maxLines = 1, minScale = 0.5f)
            }
        }
    }
    }
}

/** The chip set's shared pill: an orange rim, a dark well 7 art-px in from it, the icon over the well's left end. */
@Composable
private fun HomeChip(
    us: Float,
    modifier: Modifier,
    iconModifier: Modifier,
    icon: Int?,
    iconContent: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    // The scene's own painted gold and pen pills end in a dark lip about 6 art-px under the rim; the pill laid over them hides everything
    // but that lip, which then showed under those two chips and not under the Rünler sign. Every chip draws the lip, so all three
    // have the same bottom edge.
    Box(
        modifier
            .drawBehind {
                val lip = 6f * us * density
                drawRoundRect(Color(0xFF400A06), topLeft = androidx.compose.ui.geometry.Offset(0f, lip), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
            }
            .background(Brush.verticalGradient(listOf(Color(0xFFFFB73E), Color(0xFFE5670B))), RoundedCornerShape(50))
            .border((1.5f).dp, Color(0xFFB04A08), RoundedCornerShape(50))
            .padding((7f * us).dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF4A1D0A), Color(0xFF5E2A10))), RoundedCornerShape(50))
            .padding(start = (66f * us).dp, end = (8f * us).dp),
        contentAlignment = Alignment.Center,
        content = content
    )
    Box(iconModifier, contentAlignment = Alignment.Center) {
        if (iconContent != null) iconContent() else if (icon != null) Image(painterResource(icon), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

/**
 * The mascot's offer to a player who has never bought a rune: a parchment speech balloon with its tail towards the dog,
 * a line of what runes are, "Göster" and a close button. It pops out of the tail and then bobs gently, so it is seen
 * without being in the way; it never blocks the screen the way a window would.
 */
@Composable
private fun RunePromptBalloon(
    us: Float,
    fs: (Float) -> androidx.compose.ui.unit.TextUnit,
    onShow: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier
) {
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
    val bob = androidx.compose.animation.core.rememberInfiniteTransition(label = "balloonBob")
    val dy by bob.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "balloonBobY"
    )
    val paper = Color(0xFFFFF4DC)
    val rim = Color(0xFF8A4A1C)
    Box(
        modifier.graphicsLayer {
            val p = pop.value
            scaleX = 0.4f + 0.6f * p
            scaleY = 0.4f + 0.6f * p
            alpha = p.coerceIn(0f, 1f)
            translationY = dy * 3f * us * density
            // grows out of its tail, which points at the dog on the right
            transformOrigin = TransformOrigin(1f, 0.62f)
        }
    ) {
        // the balloon and its tail, drawn as one shape so the outline runs round both
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val tail = 26f * us * density
            val r = 30f * us * density
            val w = size.width - tail
            val h = size.height
            val path = Path().apply {
                addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(r, r)))
            }
            val tailPath = Path().apply {
                moveTo(w - 2f, h * 0.48f)
                lineTo(size.width, h * 0.62f)
                lineTo(w - 2f, h * 0.76f)
                close()
            }
            // a soft drop shadow a few pixels down, so the balloon lifts off the painted sign under it
            translate(top = 3f * density) {
                drawPath(path, Color(0x40000000))
                drawPath(tailPath, Color(0x40000000))
            }
            drawPath(tailPath, paper)
            drawPath(path, paper)
            drawPath(path, rim, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f * density))
            drawLine(rim, Offset(w - 2f, h * 0.48f), Offset(size.width, h * 0.62f), strokeWidth = 2.2f * density)
            drawLine(rim, Offset(size.width, h * 0.62f), Offset(w - 2f, h * 0.76f), strokeWidth = 2.2f * density)
        }
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxSize()
                .padding(start = (18f * us).dp, end = (44f * us).dp, top = (14f * us).dp, bottom = (14f * us).dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            FitText(
                text = stringResource(R.string.rune_prompt_text),
                style = PaintedStyle(color = HomeInk, fontSize = fs(25f), textAlign = TextAlign.Start, lineHeight = fs(30f)),
                maxLines = 2,
                minScale = 0.6f,
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Box(
                Modifier
                    .padding(top = (6f * us).dp)
                    .pressable(pressedScale = 0.92f, onClick = onShow)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFF9A3A), Color(0xFFE5600A))), RoundedCornerShape(50))
                    .border((1.5f).dp, Color(0xFFB04A08), RoundedCornerShape(50))
                    .padding(horizontal = (22f * us).dp, vertical = (6f * us).dp)
                    .a11yButton(stringResource(R.string.rune_prompt_action)),
                contentAlignment = Alignment.Center
            ) {
                LetteredText(stringResource(R.string.rune_prompt_action), fs(24f), outline = Color(0xFF8A3A00), maxLines = 1)
            }
        }
        // close: a small round button on the balloon's top-right corner
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = (26f * us).dp)
                .offset(x = (10f * us).dp, y = (-10f * us).dp)
                .size((40f * us).dp)
                .pressable(pressedScale = 0.88f, onClick = onClose)
                .background(Color(0xFF8A4A1C), CircleShape)
                .border((1.5f).dp, paper, CircleShape)
                .a11yButton(stringResource(R.string.rune_prompt_close)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = paper, modifier = Modifier.size((24f * us).dp))
        }
    }
}

/** The colours of the home screen's rank chip, one set per rank (top, middle and bottom of the pill, and its rim). */
private class RankChipLook(val top: Color, val mid: Color, val bottom: Color, val rim: Color)

@androidx.annotation.DrawableRes
private fun rankMedalRes(rank: com.sualtikasifi.cizimhafiza.domain.model.PlayerRank): Int = when (rank) {
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.KARALAMACI -> R.drawable.rank_medal_1
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.CIRAK -> R.drawable.rank_medal_2
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.RESSAM -> R.drawable.rank_medal_3
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.USTA_RESSAM -> R.drawable.rank_medal_4
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.SANATCI -> R.drawable.rank_medal_5
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.BUYUK_USTA -> R.drawable.rank_medal_6
}

private fun rankChipLook(rank: com.sualtikasifi.cizimhafiza.domain.model.PlayerRank): RankChipLook = when (rank) {
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.KARALAMACI -> RankChipLook(Color(0xFFA9B2C0), Color(0xFF707B8D), Color(0xFF4B5567), Color(0xFF343C4A))
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.CIRAK -> RankChipLook(Color(0xFF72C4FF), Color(0xFF2F8CE0), Color(0xFF1C5FB0), Color(0xFF14437F))
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.RESSAM -> RankChipLook(Color(0xFF72E2A2), Color(0xFF2BAE6A), Color(0xFF1A7D4A), Color(0xFF115A34))
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.USTA_RESSAM -> RankChipLook(Color(0xFFFFB46A), Color(0xFFF07A20), Color(0xFFC25410), Color(0xFF8F3A08))
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.SANATCI -> RankChipLook(Color(0xFF9D7EFF), Color(0xFF6B4CDA), Color(0xFF4A30AE), Color(0xFF3A2590))
    com.sualtikasifi.cizimhafiza.domain.model.PlayerRank.BUYUK_USTA -> RankChipLook(Color(0xFFFFE27A), Color(0xFFF2B518), Color(0xFFC98A0A), Color(0xFF946106))
}
