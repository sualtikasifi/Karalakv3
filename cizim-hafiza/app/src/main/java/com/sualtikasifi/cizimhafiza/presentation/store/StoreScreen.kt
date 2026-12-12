package com.sualtikasifi.cizimhafiza.presentation.store

import com.sualtikasifi.cizimhafiza.presentation.common.edgeFade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.sualtikasifi.cizimhafiza.presentation.common.dotGridBackground
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sunkenArt
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sinkWith
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import com.sualtikasifi.cizimhafiza.presentation.common.NinePatch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.sualtikasifi.cizimhafiza.presentation.common.pressable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.JokerType
import com.sualtikasifi.cizimhafiza.presentation.common.descRes
import com.sualtikasifi.cizimhafiza.presentation.common.icon
import com.sualtikasifi.cizimhafiza.presentation.common.labelRes
import com.sualtikasifi.cizimhafiza.presentation.common.tint
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.presentation.common.nameRes
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme
import com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

private val Ink = Color(0xFF3A2416)

// st_bg is this size: the workshop with an empty wooden sign; the title is lettered live on the sign.
private const val BgW = 841f
private const val BgH = 1870f

private sealed interface Pending {
    data class PenItem(val skin: PenSkin) : Pending
    data class FrameItem(val frame: AvatarFrame) : Pending
    data class JokerItem(val type: JokerType, val quantity: Int) : Pending
}

/** The gold store. Two tabs — pens and frames — of things that are bought, not levelled into. */
@Composable
fun StoreScreen(onBack: () -> Unit, onAccount: () -> Unit = {}, viewModel: StoreViewModel = hiltViewModel()) {
    val gold by viewModel.gold.collectAsState()
    val jokerDiscount by viewModel.jokerDiscountPercent.collectAsState()
    val isGuest by viewModel.isGuest.collectAsState()
    val owned by viewModel.owned.collectAsState()
    val selectedPen by viewModel.selectedPenId.collectAsState()
    val selectedFrame by viewModel.selectedFrameId.collectAsState()
    val jokerCounts by viewModel.jokerCounts.collectAsState()

    // 0 = jokers, 1 = pens, 2 = frames. Jokers first so the free daily one is
    // the first thing the store shows.
    var tab by remember { mutableIntStateOf(0) }
    // Which way the last tab change went (+1 towards the right, -1 towards the left): the new cards slide in from there.
    var tabDirection by remember { mutableIntStateOf(1) }
    var tabOpenedAt by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    val selectTab = { next: Int -> if (next != tab) { tabDirection = if (next > tab) 1 else -1; tab = next; tabOpenedAt = System.currentTimeMillis() } }
    val dailyJoker by viewModel.dailyJoker.collectAsState()
    val trialPen by viewModel.trialPen.collectAsState()
    // Whether a rewarded ad is loaded right now, looked at every couple of seconds: the "try this pen" buttons are only drawn when one is.
    val tryReady by androidx.compose.runtime.produceState(false) {
        while (true) {
            value = viewModel.penTrialAdReady()
            kotlinx.coroutines.delay(2_000)
        }
    }
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    var pending by remember { mutableStateOf<Pending?>(null) }
    // The joker just bought, while its celebration plays.
    var boughtJoker by remember { mutableStateOf<Pending.JokerItem?>(null) }
    // The toast's own id changes on every fire, even for the same message
    // twice in a row, so re-showing it (declined, tried again, still short)
    // restarts its animation and its timer instead of doing nothing.
    var toast by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    var toastId by remember { mutableIntStateOf(0) }
    fun showToast(res: Int, isError: Boolean) {
        toastId++
        toast = res to isError
    }
    LaunchedEffect(toastId) {
        if (toast != null) {
            delay(2_400)
            toast = null
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // The picture fills the screen from the top, cropped at the sides or foot when the phone is not quite its shape.
            val artScale = maxOf(maxWidth.value / BgW, maxHeight.value / BgH)
            val fontScale0 = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val artOffX = (maxWidth.value - BgW * artScale) / 2f
            Image(painterResource(R.drawable.st_bg), contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            LaunchedEffect(tab) { gridState.scrollToItem(0) }
            // The sign and the tabs stay where the picture puts them; only the shelf of cards below the tabs scrolls
            // (and is cut off at the tabs' foot), so nothing drawn live can ever sit in front of the cards.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding())
                    .statusBarsPadding()
                    .padding(top = 84.dp)
            ) {
                // the three tabs are close together with no gap between them, and keep a margin at both sides: the chosen one grows a little over its neighbours' leaves but never past the screen's edge
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    TabChip(stringResource(R.string.store_tab_jokers), R.drawable.st_tab_jokers, selected = tab == 0, modifier = Modifier.weight(1f)) { selectTab(0) }
                    TabChip(stringResource(R.string.store_tab_pens), R.drawable.st_tab_pens, selected = tab == 1, modifier = Modifier.weight(1f)) { selectTab(1) }
                    TabChip(stringResource(R.string.store_tab_frames), R.drawable.st_tab_frames, selected = tab == 2, modifier = Modifier.weight(1f)) { selectTab(2) }
                }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // the grid melts into the screen's lower edge instead of ending in a hard cut
                    .edgeFade(top = 14.dp, bottom = 40.dp, topActive = { gridState.canScrollBackward }, bottomActive = { gridState.canScrollForward })
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // A guest's purchases live on this phone only: say so once they own something.
                if (isGuest && (owned.isNotEmpty() || jokerCounts.values.any { it > 0 })) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFFFFE9C7))
                                .border(2.dp, Color(0xFFF0B24E), RoundedCornerShape(18.dp))
                                .pressable(pressedScale = 0.92f, onClick = onAccount)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "☁", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = stringResource(R.string.store_guest_warning),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (tab == 1) {
                    itemsIndexed(viewModel.pens) { index, skin ->
                        val id = StoreViewModel.penId(skin)
                        TabEntrance(tab, tabDirection, tabOpenedAt, index) { PenCard(
                            skin = skin,
                            owned = id in owned,
                            equipped = id in owned && selectedPen == skin.name,
                            canAfford = gold >= skin.storePrice,
                            onBuy = { pending = Pending.PenItem(skin) },
                            onEquip = { viewModel.equipPen(skin) }
                        ) }
                    }
                } else if (tab == 0) {
                    dailyJoker?.let { free ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            TabEntrance(tab, tabDirection, tabOpenedAt, 0) {
                                DailyJokerCard(
                                    type = free,
                                    onClaim = { activity?.let { viewModel.claimDailyJoker(it) { res, isError -> showToast(res, isError) } } }
                                )
                            }
                        }
                    }
                    itemsIndexed(JokerType.entries, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, type ->
                        TabEntrance(tab, tabDirection, tabOpenedAt, index + 1) {
                            JokerCard(
                                type = type,
                                owned = jokerCounts[type] ?: 0,
                                gold = gold,
                                discountPercent = jokerDiscount,
                                onBuy = { qty -> pending = Pending.JokerItem(type, qty) },
                                onCannotAfford = { showToast(R.string.store_not_enough, isError = true) }
                            )
                        }
                    }
                } else if (viewModel.frames.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.store_frames_soon),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(viewModel.frames) { index, frame ->
                        val id = StoreViewModel.frameId(frame)
                        TabEntrance(tab, tabDirection, tabOpenedAt, index) { FrameCard(
                            frame = frame,
                            name = stringResource(frame.nameRes()),
                            owned = id in owned,
                            equipped = id in owned && selectedFrame == frame.name,
                            canAfford = gold >= frame.storePrice,
                            onBuy = { pending = Pending.FrameItem(frame) },
                            onEquip = { viewModel.equipFrame(frame) },
                            onCannotAfford = { showToast(R.string.store_not_enough, isError = true) }
                        ) }
                    }
                }
            }
            }

            // The header is three independent parts, so no one of them can push another: the back button at the left, the
            // sign exactly in the middle of the SCREEN (its width fixed by the screen, never by the balance), and the balance at
            // the right in a zone as wide as the one the back button has, which keeps the sign's two sides equal.
            val zone = 88.dp
            val signWidth = minOf(214.dp, maxWidth - (14.dp + zone) * 2)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .height(62.dp)
            ) {
                com.sualtikasifi.cizimhafiza.presentation.common.WoodBackArrow(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(signWidth)
                        .aspectRatio(1000f / 311f)
                ) {
                    Image(painterResource(R.drawable.st_sign), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                    // the plank's face: x 9..91 %, y 31..90 % of the picture (the crown stands above it)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.80f)
                            .fillMaxHeight(0.52f)
                            .padding(bottom = 3.dp)
                    ) {
                        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                            text = stringResource(R.string.app_name) + " " + stringResource(R.string.store_title),
                            size = 24.sp,
                            fill = Color.White,
                            outline = Color(0xFF4E2406),
                            modifier = Modifier.fillMaxSize(),
                            minScale = 0.5f,
                            title = true
                        )
                    }
                }
                GoldPill(gold = gold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
            }

            // Anchored a third of the way up, not hugging the bottom edge —
            // the old placement sat almost off-screen under a thumb reaching
            // for the buy button, easy to miss entirely.
            AnimatedVisibility(
                visible = toast != null,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = 24.dp, end = 24.dp),
                enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 3 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 3 }
            ) {
                toast?.let { (res, isError) -> StoreToast(res = res, isError = isError) }
            }
        }
    }

    boughtJoker?.let { JokerBoughtCelebration(it.type, it.quantity) { boughtJoker = null } }

    pending?.let { item ->
        val name = when (item) {
            is Pending.PenItem -> stringResource(item.skin.labelRes)
            is Pending.FrameItem -> stringResource(item.frame.nameRes())
            is Pending.JokerItem -> stringResource(item.type.labelRes()) + " ×" + item.quantity
        }
        val price = when (item) {
            is Pending.PenItem -> item.skin.storePrice
            is Pending.FrameItem -> item.frame.storePrice
            is Pending.JokerItem -> item.type.priceFor(item.quantity, jokerDiscount)
        }
        if (item is Pending.JokerItem) {
            JokerPurchaseDialog(
                type = item.type,
                quantity = item.quantity,
                price = price,
                gold = gold,
                onConfirm = {
                    val ok = viewModel.buyJoker(item.type, item.quantity)
                    if (ok) boughtJoker = item else showToast(R.string.store_not_enough, isError = true)
                    pending = null
                },
                onDismiss = { pending = null }
            )
            return@let
        }
        CosmeticPurchaseDialog(
            name = name,
            price = price,
            gold = gold,
            // A pen: instead of "Vazgeç" (the window closes with its X), try it for one game by watching an ad.
            altCancel = if (item is Pending.PenItem) when {
                trialPen == item.skin.name -> AltCancel(stringResource(R.string.store_pen_trial_next), armed = true) {}
                tryReady && viewModel.canTryPen(item.skin) -> AltCancel(stringResource(R.string.store_pen_try), armed = false) {
                    activity?.let { act -> viewModel.tryPen(act, item.skin) { res, isError -> showToast(res, isError); if (!isError) pending = null } }
                }
                else -> null
            } else null,
            preview = { u ->
                when (item) {
                    // The painted card fills the whole preview slot.
                    is Pending.PenItem -> Image(
                        painterResource(item.skin.cardRes()),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    is Pending.FrameItem -> Image(painterResource(item.frame.drawableRes), contentDescription = null, modifier = Modifier.size(u * 380f))
                    is Pending.JokerItem -> Unit
                }
            },
            onConfirm = {
                val ok = when (item) {
                    is Pending.PenItem -> viewModel.buyPen(item.skin)
                    is Pending.FrameItem -> viewModel.buyFrame(item.frame)
                    is Pending.JokerItem -> viewModel.buyJoker(item.type, item.quantity)
                }
                if (ok && item is Pending.JokerItem) boughtJoker = item
                else showToast(if (ok) R.string.store_bought else R.string.store_not_enough, isError = !ok)
                pending = null
            },
            onDismiss = { pending = null }
        )
    }
}

/**
 * What a bought joker does: the screen dims, the joker pops in with a bounce on a slowly turning burst of light, its
 * name and "+N" settle under it and a shower of confetti falls over all of it. It closes itself after a moment, or on a tap.
 */
@Composable
private fun JokerBoughtCelebration(type: JokerType, quantity: Int, onDone: () -> Unit) {
    // Everything fades out together at the end (after a moment, or on a tap) instead of vanishing.
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                fade.animateTo(0f, tween(260))
                onDone()
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(2_600)
        close()
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = close,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val pop = remember { androidx.compose.animation.core.Animatable(0.15f) }
        val label = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) {
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.38f, stiffness = 170f))
        }
        LaunchedEffect(Unit) {
            delay(350)
            label.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f))
        }
        val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "boughtSpin")
        val angle by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(9_000, easing = androidx.compose.animation.core.LinearEasing)),
            label = "boughtAngle"
        )
        val breathe by spin.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "boughtBreathe"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fade.value }
                .background(Color(0xCC1B0E04))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = close),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                        val c = center
                        val glow = Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = 0.85f), Color.Transparent), center = c, radius = size.minDimension / 2f)
                        drawCircle(glow, radius = size.minDimension / 2f * breathe, center = c)
                        rotate(angle, c) {
                            repeat(12) { i ->
                                rotate(i * 30f, c) {
                                    drawLine(
                                        color = Color(0xFFFFE9A8).copy(alpha = 0.55f),
                                        start = Offset(c.x, c.y - size.minDimension * 0.18f),
                                        end = Offset(c.x, c.y - size.minDimension * 0.5f),
                                        strokeWidth = 10.dp.toPx(),
                                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                    com.sualtikasifi.cizimhafiza.presentation.common.JokerArt(
                        type,
                        130.dp,
                        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value.coerceAtMost(1f)) * -25f }
                    )
                }
                Text(
                    text = stringResource(R.string.joker_bought_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    modifier = Modifier.graphicsLayer { alpha = label.value; translationY = (1f - label.value) * 40f }
                )
                Text(
                    text = stringResource(type.labelRes()) + "  +" + quantity,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color(0xFFFFD75E),
                    modifier = Modifier.padding(top = 6.dp).graphicsLayer { alpha = label.value; scaleX = 0.7f + 0.3f * label.value; scaleY = 0.7f + 0.3f * label.value }
                )
            }
            com.sualtikasifi.cizimhafiza.presentation.common.ConfettiExplosion(count = 70, durationMs = 1700, seed = 41 + quantity, originY = 0.42f)
            // A second, smaller pop a beat later.
            com.sualtikasifi.cizimhafiza.presentation.common.ConfettiExplosion(count = 45, durationMs = 1500, seed = 97 + quantity, originY = 0.42f, startDelayMs = 280)
        }
    }
}

/** A small floating card in the game's own voice — green for success, warm red for a failure — instead of a system snackbar. */
@Composable
private fun StoreToast(res: Int, isError: Boolean) {
    val bg = if (isError) Color(0xFF3A1B14) else Color(0xFF14321F)
    val accent = if (isError) Color(0xFFFF7A59) else Color(0xFF4ADE80)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = if (isError) "✕" else "✓", color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
        Text(
            text = stringResource(res),
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** The game's own popup for confirming a purchase, replacing the plain system AlertDialog. */
@Composable
private fun PurchaseConfirmDialog(
    preview: @Composable () -> Unit,
    name: String,
    price: Int,
    gold: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val canAfford = gold >= price
    AppWindowDialog(title = stringResource(R.string.store_buy_confirm_title), onDismiss = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.7f))
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) { preview() }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = name,
            fontFamily = DisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 19.sp,
            color = Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF2B1A12))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(painterResource(R.drawable.icon_gold_coin), contentDescription = null, modifier = Modifier.size(24.dp))
            Text(
                text = NumberFormat.getIntegerInstance().format(price),
                fontFamily = DisplayFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = Color.White
            )
        }
        if (!canAfford) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFFFE3D6))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = "⚠", fontSize = 16.sp)
                Text(
                    text = stringResource(R.string.store_missing_gold, price - gold),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB3401A)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton(text = stringResource(R.string.nickname_edit_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
            PrimaryButton(
                text = stringResource(R.string.store_buy),
                onClick = onConfirm,
                enabled = canAfford,
                modifier = Modifier.weight(1f)
            )
        }
    }
}


/**
 * The balance. It is shown short ("1,5 Mn") so it always fits the zone the header keeps for it, and a tap opens the exact
 * figure for a couple of seconds: the pill grows to the left over the sign's edge and closes again by itself.
 */
@Composable
private fun GoldPill(gold: Int, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(2_500)
            expanded = false
        }
    }
    Row(
        modifier = modifier
            .animateContentSize()
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF2B1A12))
            .pressable(pressedScale = 0.94f) { expanded = !expanded }
            .padding(start = 4.dp, end = 11.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Image(painterResource(R.drawable.icon_gold_coin), contentDescription = null, modifier = Modifier.size(22.dp))
        Text(
            text = if (expanded) NumberFormat.getIntegerInstance().format(gold) else compactGold(gold),
            fontFamily = DisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            maxLines = 1,
            softWrap = false,
            color = Color.White
        )
    }
}

/** 99.999 stays as it is; from 100 thousand it is "123 B" (Turkish) / "123K", from a million "1,5 Mn" / "1.5M". */
private fun compactGold(gold: Int): String {
    val tr = java.util.Locale.getDefault().language == "tr"
    fun number(v: Double) = java.text.DecimalFormat(if (v >= 100) "0" else "0.#").format(v)
    return when {
        gold >= 1_000_000 -> number(gold / 1_000_000.0) + if (tr) " Mn" else "M"
        gold >= 100_000 -> number(gold / 1_000.0) + if (tr) " B" else "K"
        else -> NumberFormat.getIntegerInstance().format(gold)
    }
}

/** One tab of the store: the painted wooden plaque (orange when chosen, brown otherwise) with its little picture and word. */
@Composable
private fun TabChip(label: String, art: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // The painted pill (icon at its left end, an empty glossy middle for the label). The chosen tab is lit and a little
    // larger, with a warm glow around it; the others keep their colour but are darker and a little smaller, so all three
    // stay readable and the chosen one is the one that plainly shines.
    val lit by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "tabLit"
    )
    val tone = androidx.compose.ui.graphics.ColorFilter.colorMatrix(dimmed(0.9f + 0.1f * lit, 0.70f + 0.30f * lit))
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(TAB_ART_W / TAB_ART_H)
            // the chosen tab is drawn over its neighbours, not under them
            .zIndex(if (selected) 1f else 0f)
            .graphicsLayer {
                val size = 0.96f + 0.10f * lit
                scaleX = size
                scaleY = size
            }
            .pressable(pressedScale = 0.93f, onClick = onClick)
    ) {
        val w = maxWidth
        val h = maxHeight
        // a soft warm glow behind the chosen pill: a few rounded bars, each a little wider and fainter than the last
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (lit > 0.01f) {
                    val top = size.height * 0.20f
                    val barH = size.height - top
                    for (i in 1..6) {
                        val grow = i * 2.2.dp.toPx()
                        drawRoundRect(
                            color = Color(0xFFFFE27A).copy(alpha = 0.16f * lit * (1f - i / 7f)),
                            topLeft = Offset(-grow, top - grow),
                            size = androidx.compose.ui.geometry.Size(size.width + 2 * grow, barH + 2 * grow),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barH / 2f + grow)
                        )
                    }
                }
            }
        )
        Image(
            painterResource(art), contentDescription = null, contentScale = ContentScale.FillBounds,
            colorFilter = tone,
            modifier = Modifier.fillMaxSize()
        )
        // the label sits in the empty middle: right of the icon, left of the small splash, on the bar (below the leaves)
        Box(
            modifier = Modifier.offset(x = w * 0.37f, y = h * 0.27f).size(w * 0.50f, h * 0.58f),
            contentAlignment = Alignment.Center
        ) {
            LetteredText(label, (h.value * 0.31f).sp, outline = Color(0xFF2A1250), maxLines = 1, minScale = 0.5f)
        }
    }
}

/** A colour matrix with the given saturation (1 = unchanged), every colour then multiplied by [brightness]. */
private fun dimmed(saturation: Float, brightness: Float): androidx.compose.ui.graphics.ColorMatrix {
    val s = saturation
    val b = brightness
    val r = 0.213f; val g = 0.715f; val bl = 0.072f
    return androidx.compose.ui.graphics.ColorMatrix(
        floatArrayOf(
            b * (r + (1 - r) * s), b * (g - g * s), b * (bl - bl * s), 0f, 0f,
            b * (r - r * s), b * (g + (1 - g) * s), b * (bl - bl * s), 0f, 0f,
            b * (r - r * s), b * (g - g * s), b * (bl + (1 - bl) * s), 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

private const val TAB_ART_W = 600f
private const val TAB_ART_H = 236f

/** A painted glossy button (orange / blue / green) that stretches to any size without squashing its round ends. */
@Composable
private fun PaintedPill(
    res: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f }
            .then(if (onClick != null) Modifier.pressable(pressedScale = 0.92f, onClick = onClick) else Modifier)
    ) {
        NinePatch(res = res, slicePx = 72, edge = 18.dp, modifier = Modifier.matchParentSize())
        content()
    }
}

private val PillTextShadow = TextStyle(shadow = Shadow(color = Color(0xFF4A2200), offset = Offset(0f, 2f), blurRadius = 2f))

@Composable
private fun CoinPrice(price: Int, size: androidx.compose.ui.unit.TextUnit = 14.sp, coin: androidx.compose.ui.unit.Dp = 18.dp, longScale: Float = 0.82f) {
    val long = price >= 10_000
    val size = if (long) size * longScale else size
    val coin = if (long) coin * (0.85f + (longScale - 0.82f)) else coin
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(painterResource(R.drawable.icon_gold_coin), contentDescription = null, modifier = Modifier.size(coin))
        Text(
            text = NumberFormat.getIntegerInstance().format(price),
            fontFamily = DisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = size,
            color = Color.White,
            style = PillTextShadow,
            maxLines = 1
        )
    }
}

/** What a card's main button says once the item is bought: green "Kullanımda" while worn, orange "Kuşan" otherwise. */
@Composable
private fun OwnedPill(equipped: Boolean, onEquip: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    PaintedPill(
        res = if (equipped) R.drawable.st_pill_green else R.drawable.st_pill_orange,
        modifier = modifier,
        onClick = if (equipped) null else onEquip
    ) {
        // The same weight as the price on the card's other state ([size] is the price's size on that card), shrinking a little only
        // if the longer "Kullanımda" (or another language's word) would not fit.
        com.sualtikasifi.cizimhafiza.presentation.common.FitText(
            text = stringResource(if (equipped) R.string.store_equipped else R.string.store_equip),
            style = TextStyle(
                fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = size, color = Color.White,
                textAlign = TextAlign.Center, shadow = Shadow(color = Color(0xFF4A2200), offset = Offset(0f, 2f), blurRadius = 2f)
            ),
            maxLines = 1, minScale = 0.6f,
            modifier = Modifier.fillMaxWidth(0.86f)
        )
    }
}

private fun PenSkin.cardRes(): Int = when (this) {
    PenSkin.COPPER -> R.drawable.st_pen_copper
    PenSkin.EMERALD -> R.drawable.st_pen_emerald
    PenSkin.RUBY -> R.drawable.st_pen_ruby
    PenSkin.SAPPHIRE -> R.drawable.st_pen_sapphire
    PenSkin.CANDY -> R.drawable.st_pen_candy
    PenSkin.ICE -> R.drawable.st_pen_ice
    PenSkin.SAKURA -> R.drawable.st_pen_sakura
    PenSkin.SUNRISE -> R.drawable.st_pen_sunrise
    PenSkin.NIGHT -> R.drawable.st_pen_night
    PenSkin.DIAMOND -> R.drawable.st_pen_diamond
    PenSkin.AURUM -> R.drawable.st_pen_aurum
    PenSkin.PRISM -> R.drawable.st_pen_prism
    PenSkin.EMBER -> R.drawable.st_pen_ember
    PenSkin.STORM -> R.drawable.st_pen_storm
    PenSkin.COSMOS -> R.drawable.st_pen_cosmos
    PenSkin.SPECTER -> R.drawable.st_pen_specter
    PenSkin.LION -> R.drawable.st_pen_lion
    else -> R.drawable.st_pen_copper
}

/** Each store pen's one-line flavour text under its name — see values(-tr)/strings.xml's pen_*_tagline entries. Null for every non-store pen, which this screen never shows. */
private fun PenSkin.taglineRes(): Int? = when (this) {
    PenSkin.COPPER -> R.string.pen_copper_tagline
    PenSkin.EMERALD -> R.string.pen_emerald_tagline
    PenSkin.RUBY -> R.string.pen_ruby_tagline
    PenSkin.SAPPHIRE -> R.string.pen_sapphire_tagline
    PenSkin.CANDY -> R.string.pen_candy_tagline
    PenSkin.ICE -> R.string.pen_ice_tagline
    PenSkin.SAKURA -> R.string.pen_sakura_tagline
    PenSkin.SUNRISE -> R.string.pen_sunrise_tagline
    PenSkin.NIGHT -> R.string.pen_night_tagline
    PenSkin.DIAMOND -> R.string.pen_diamond_tagline
    PenSkin.AURUM -> R.string.pen_aurum_tagline
    PenSkin.PRISM -> R.string.pen_prism_tagline
    PenSkin.EMBER -> R.string.pen_ember_tagline
    PenSkin.STORM -> R.string.pen_storm_tagline
    PenSkin.COSMOS -> R.string.pen_cosmos_tagline
    PenSkin.SPECTER -> R.string.pen_specter_tagline
    PenSkin.LION -> R.string.pen_lion_tagline
    else -> null
}

/**
 * One pen on the rack: the painted card already holds the pen and its stroke; the name, the one-line
 * flavour text and the two buttons (price or "Kuşan", and "Dene") are drawn live on top of it.
 */
@Composable
private fun PenCard(
    skin: PenSkin,
    owned: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    onBuy: () -> Unit,
    onEquip: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(860f / 540f)) {
        val w = maxWidth
        val h = maxHeight
        Image(painterResource(skin.cardRes()), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        // Name and tagline hug each other; the button sits clear of the card's lower frame.
        // Name and tagline are right-aligned, ending where the button ends: the pen (and its charm, like Buz's snowflake)
        // fills the card's left side, so text growing from the left used to run into it. The text clips at its own
        // line box, so each line has room for its descenders and the tagline is pulled up to the name by an offset.
        Column(Modifier.offset(w * 0.42f, h * 0.49f).size(w * 0.48f, h * 0.19f), horizontalAlignment = Alignment.End) {
            com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                text = stringResource(skin.labelRes),
                style = com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 18.sp, textAlign = TextAlign.End),
                maxLines = 1, minScale = 0.65f, contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.fillMaxWidth().height(20.dp)
            )
            skin.taglineRes()?.let {
                com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                    text = stringResource(it),
                    style = com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle(color = Ink.copy(alpha = 0.7f), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp, textAlign = TextAlign.End),
                    maxLines = 1, minScale = 0.7f, contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier.fillMaxWidth().height(15.dp).offset(y = (-3).dp)
                )
            }
        }
        // One wide button: buy (price) or wear. Trying a pen for one game through a rewarded ad is offered in the purchase window.
        val m = Modifier.offset(w * 0.45f, h * 0.665f).size(w * 0.46f, h * 0.235f)
        when {
            owned -> OwnedPill(equipped, onEquip, m, size = 14.sp)
            // Always opens the purchase window, even with too little gold: the window is also where the pen is tried for a game
            // (by an ad); there, "Satın Al" answers with the missing gold.
            else -> PaintedPill(R.drawable.st_pill_orange, m, onClick = onBuy) {
                CoinPrice(skin.storePrice, size = 14.sp, coin = 18.dp)
            }
        }
    }
}

/** One avatar ring on the shelf: the live ring picture on the painted card, its name, and the buy / wear button. */
@Composable
private fun FrameCard(
    frame: AvatarFrame,
    name: String,
    owned: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    onBuy: () -> Unit,
    onEquip: () -> Unit,
    onCannotAfford: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.18f)) {
        val w = maxWidth
        val h = maxHeight
        Image(painterResource(R.drawable.st_card_frame), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        Image(
            painter = painterResource(frame.drawableRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.offset(w * 0.2f, h * 0.09f).size(w * 0.6f, h * 0.5f)
        )
        Text(
            text = name,
            fontFamily = DisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            color = Ink,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.offset(w * 0.08f, h * 0.60f).size(w * 0.84f, h * 0.14f)
        )
        val m = Modifier.offset(w * 0.14f, h * 0.745f).size(w * 0.72f, h * 0.18f)
        when {
            owned -> OwnedPill(equipped, onEquip, m, size = 18.sp)
            else -> PaintedPill(R.drawable.st_pill_orange, m, onClick = { if (canAfford) onBuy() else onCannotAfford() }) {
                CoinPrice(frame.storePrice, size = 18.sp, coin = 22.dp, longScale = 0.9f)
            }
        }
    }
}

/**
 * Today's free joker, all in one painted picture (st_daily_full, 1300 x 665 px): the wooden plank with the crown, the
 * paper with the gift, and the green button underneath, all inside one frame. The title is lettered on the plank, the
 * joker's own tile and its name and description on the paper, and the button's words on the button. Shown only while
 * unclaimed — once taken the card is simply gone until tomorrow's.
 */
@Composable
private fun DailyJokerCard(type: JokerType, onClaim: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1300f / 665f)) {
        val u = maxWidth / 1300f
        val fontScale0 = androidx.compose.ui.platform.LocalDensity.current.fontScale
        fun fs(px: Float) = (px * u.value / fontScale0).sp
        Image(painterResource(R.drawable.st_daily_full), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        // The title on the plank, to the right of the crown: white lettering on a dark brown edge so it reads on the wood.
        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
            text = stringResource(R.string.store_daily_joker_tag),
            size = fs(66f),
            fill = Color.White,
            outline = Color(0xFF5A2410),
            minScale = 0.5f,
            title = true,
            modifier = Modifier.offset(u * 430f, u * 70f).size(u * 580f, u * 92f)
        )
        // The joker's tile on the paper's left, its name and description beside it.
        com.sualtikasifi.cizimhafiza.presentation.common.JokerArt(type, u * 220f, Modifier.offset(u * 135f, u * 242f))
        Column(Modifier.offset(u * 400f, u * 250f).size(u * 470f, u * 230f), verticalArrangement = Arrangement.Center) {
            com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                text = stringResource(type.labelRes()),
                style = androidx.compose.ui.text.TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(46f), color = Ink, textAlign = TextAlign.Start),
                // "Extra Drawing Time Joker" is the longest name in any language: it shrinks rather than run into the gift.
                maxLines = 1, minScale = 0.5f, contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth().height(u * 60f)
            )
            Text(
                text = stringResource(type.descRes()),
                style = androidx.compose.ui.text.TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = fs(36f), lineHeight = fs(44f), color = Ink.copy(alpha = 0.85f)),
                maxLines = 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        // The green button (x 309..994, y 509..616 of the picture): the whole button caves in under the finger,
        // not just its words (the picture's own pixels are drawn again, shrunk, over a darker recess).
        val context = androidx.compose.ui.platform.LocalContext.current
        val sheet = remember { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(context.resources, R.drawable.st_daily_full) }.getOrNull() }
        val sink = com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink(0.93f)
        val pxK = (sheet?.width ?: 1300) / 1300f
        Box(
            modifier = Modifier
                .offset(u * 309f, u * 509f)
                .size(u * 685f, u * 107f)
                .sunkenArt(sink, sheet, 309f * pxK, 509f * pxK, 685f * pxK, 107f * pxK, u * 53f)
                .clickable(interactionSource = sink.source, indication = null, onClick = onClaim)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().sinkWith(sink, 0.5f, 0.5f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(u * 62f)
                )
                Spacer(Modifier.width(u * 16f))
                com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                    text = stringResource(R.string.store_daily_joker_action),
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(52f), color = Color.White,
                        shadow = Shadow(Color(0xFF0E3A06), Offset(0f, 3f), 3f)
                    ),
                    maxLines = 1, minScale = 0.5f,
                    modifier = Modifier.width(u * 470f).height(u * 76f)
                )
            }
        }
    }
}

/** One joker row on its painted card: its tile, name, what it does, how many you have, and two ways to buy (1, or a discounted bundle of 5). */
@Composable
private fun JokerCard(
    type: JokerType,
    owned: Int,
    gold: Int,
    discountPercent: Int,
    onBuy: (Int) -> Unit,
    onCannotAfford: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(2.416f)) {
        val w = maxWidth
        val h = maxHeight
        Image(painterResource(R.drawable.st_card_joker), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
        com.sualtikasifi.cizimhafiza.presentation.common.JokerArt(type, h * 0.42f, Modifier.offset(w * 0.1f, h * 0.3f))
        // Title and description keep to the left part of the card.
        com.sualtikasifi.cizimhafiza.presentation.common.FitText(
            text = stringResource(type.labelRes()),
            style = androidx.compose.ui.text.TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 18.sp, color = Ink, textAlign = TextAlign.Start),
            maxLines = 2, minScale = 0.75f, contentAlignment = Alignment.CenterStart,
            modifier = Modifier.offset(w * 0.34f, h * 0.08f).size(w * 0.35f, h * 0.23f)
        )
        // "Sende: n" sits straight under the joker's tile, centred on it, with no plate behind it.
        Box(Modifier.offset(w * 0.1f, h * 0.74f).width(h * 0.42f), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.joker_owned, owned),
                style = com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle(
                    color = Color(0xFF9A3412), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        }
        com.sualtikasifi.cizimhafiza.presentation.common.FitText(
            text = stringResource(type.descRes()),
            style = androidx.compose.ui.text.TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 14.sp, color = Ink.copy(alpha = 0.9f), textAlign = TextAlign.Start),
            maxLines = 3, minScale = 0.8f, contentAlignment = Alignment.TopStart,
            modifier = Modifier.offset(w * 0.34f, h * 0.31f).size(w * 0.35f, h * 0.28f)
        )
        Row(
            Modifier.offset(w * 0.34f, h * 0.58f).size(w * 0.56f, h * 0.27f),
            horizontalArrangement = Arrangement.spacedBy(w * 0.02f)
        ) {
            listOf(1, JokerType.BULK_QUANTITY).forEach { qty ->
                val price = type.priceFor(qty, discountPercent)
                val canAfford = gold >= price
                PaintedPill(
                    res = if (qty == 1) R.drawable.st_pill_orange else R.drawable.st_pill_blue,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { if (canAfford) onBuy(qty) else onCannotAfford() }
                ) {
                    if (qty == 1) {
                        CoinPrice(price)
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((-2).dp), modifier = Modifier.offset(y = 4.dp)) {
                            com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                                text = stringResource(R.string.joker_buy_bulk, qty, JokerType.BULK_DISCOUNT_PERCENT),
                                style = PillTextShadow.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.95f), textAlign = TextAlign.Center),
                                maxLines = 1, minScale = 0.6f,
                                modifier = Modifier.fillMaxWidth(0.82f).height(11.dp)
                            )
                            CoinPrice(price, size = 13.sp, coin = 14.dp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slides and fades one card in when its tab opens — from the side the tab came from, one card after another —
 * so switching tabs reads as the shelf being swapped rather than as the contents blinking over. Cards far
 * down the list, or scrolled into view later, skip it.
 */
@Composable
private fun TabEntrance(tab: Int, direction: Int, openedAt: Long, index: Int, content: @Composable () -> Unit) {
    // Only cards that appear together with the tab itself; one scrolled back into view later (the grid recomposes
    // it from scratch) must show at once, not slide in again.
    val animate = remember(tab) { index < 9 && System.currentTimeMillis() - openedAt < 700L }
    val progress = remember(tab) { androidx.compose.animation.core.Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(tab) {
        if (!animate) return@LaunchedEffect
        delay(index * 55L)
        progress.animateTo(
            1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 260f)
        )
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val p = progress.value
            alpha = (p * 1.6f).coerceIn(0f, 1f)
            translationX = (1f - p) * direction * 64.dp.toPx()
            translationY = (1f - p) * 10.dp.toPx()
            val scale = 0.94f + 0.06f * p.coerceAtMost(1f)
            scaleX = scale
            scaleY = scale
        }
    ) { content() }
}


private const val BuyArtW = 1086f
private const val BuyArtH = 1448f

/** Where the painted pieces sit on one purchase picture, in the picture's own pixels (1086 x 1448). */
private class BuyArtSpec(
    val close: FloatArray,
    val cancel: FloatArray,
    val confirm: FloatArray,
    /** x, y, width, height of the price on the dark plank. */
    val price: FloatArray,
    /** x, y, size of the coin to draw on the plank, or null when the picture already has one. */
    val coin: FloatArray?,
    /** x, y, width, height of the "not enough gold" note. */
    val warn: FloatArray
)

private val JokerBuySpec = BuyArtSpec(
    close = floatArrayOf(865f, 150f, 1020f, 310f),
    cancel = floatArrayOf(102f, 1064f, 541f, 1234f),
    confirm = floatArrayOf(545f, 1064f, 996f, 1236f),
    price = floatArrayOf(485f, 938f, 260f, 104f),
    coin = null,
    warn = floatArrayOf(300f, 868f, 490f, 56f)
)

/** The empty frame (buy_frame): paper for a preview, the dark plank for the price, the same three buttons. */
private val FrameBuySpec = BuyArtSpec(
    close = floatArrayOf(895f, 150f, 1060f, 320f),
    cancel = floatArrayOf(86f, 1050f, 543f, 1236f),
    confirm = floatArrayOf(545f, 1050f, 1005f, 1236f),
    price = floatArrayOf(465f, 912f, 290f, 108f),
    coin = floatArrayOf(335f, 912f, 108f),
    warn = floatArrayOf(300f, 838f, 490f, 50f)
)

/**
 * A painted purchase window: the picture ([art]) carries the title, the close button, the plank and both buttons;
 * only the price, a "not enough gold" note and whatever [content] adds (a "×N" badge, a preview, a name) are written
 * over it. The three painted buttons cave in under the finger like the rest of the game's painted buttons (the
 * picture's own pixels are drawn again, shrunk, over a darker recess — see sunkenArt).
 */
@Composable
private fun PaintedPurchaseDialog(
    art: Int,
    spec: BuyArtSpec,
    price: Int,
    gold: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** Takes the place of the painted "Vazgeç" button (the window still closes with its X and by a tap outside). */
    altCancel: AltCancel? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(u: androidx.compose.ui.unit.Dp, fs: (Float) -> androidx.compose.ui.unit.TextUnit) -> Unit = { _, _ -> }
) {
    val canAfford = gold >= price
    // Bumped by a tap on "Satın Al" without the gold: the missing-gold strip answers for a moment.
    var shortTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var shortFlash by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(shortTick) {
        if (shortTick > 0) { shortFlash = true; kotlinx.coroutines.delay(2000); shortFlash = false }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            val frameW = minOf(maxWidth - 16.dp, (maxHeight - 24.dp) * (BuyArtW / BuyArtH))
            val u = frameW / BuyArtW
            val fontScale0 = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val fs: (Float) -> androidx.compose.ui.unit.TextUnit = { px -> (px * u.value / fontScale0).sp }
            val context = androidx.compose.ui.platform.LocalContext.current
            val sheet = remember(art) { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(context.resources, art) }.getOrNull() }
            val pxK = (sheet?.width ?: BuyArtW.toInt()) / BuyArtW
            // The clean parchment behind both buttons (cancel strip on top, confirm under it), so a pressed one dips onto paper.
            val socketRes = when (art) {
                R.drawable.joker_buy_first -> R.drawable.joker_buy_first_socket
                R.drawable.joker_buy_time -> R.drawable.joker_buy_time_socket
                R.drawable.joker_buy_count -> R.drawable.joker_buy_count_socket
                else -> R.drawable.buy_frame_socket
            }
            val socketBmp = remember(socketRes) { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(context.resources, socketRes) }.getOrNull() }
            val cancelH = (spec.cancel[3] - spec.cancel[1]).toInt()

            @Composable
            fun PaintedButton(r: FloatArray, corner: Float, enabled: Boolean, onClick: () -> Unit, socketTop: Int = -1) {
                val (x0, y0, x1, y1) = r
                val sink = com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink(0.92f)
                Box(
                    modifier = Modifier
                        .offset(u * x0, u * y0)
                        .size(u * (x1 - x0), u * (y1 - y0))
                        .sunkenArt(
                            sink, sheet, x0 * pxK, y0 * pxK, (x1 - x0) * pxK, (y1 - y0) * pxK, u * corner,
                            socket = if (socketTop >= 0) socketBmp else null, socketTop = socketTop.toFloat(),
                            socketSize = androidx.compose.ui.unit.IntSize((x1 - x0).toInt(), (y1 - y0).toInt())
                        )
                        .clickable(enabled = enabled, interactionSource = sink.source, indication = null, onClick = onClick)
                ) {
                    // Not affordable: the painted button is veiled, so it reads as unavailable.
                    if (!enabled) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(u * corner)).background(Color.White.copy(alpha = 0.45f)))
                    }
                }
            }

            // Rises from the bottom of the screen, fast.
            val enter = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
            Box(
                Modifier
                    .size(frameW, frameW * (BuyArtH / BuyArtW))
                    .graphicsLayer {
                        translationY = (1f - enter.value) * (size.height * 0.5f + 160.dp.toPx())
                        alpha = (enter.value * 2.5f).coerceIn(0f, 1f)
                    }
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
            ) {
                Image(
                    painter = painterResource(art),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                content(u, fs)
                // The price, on the dark plank (with its own coin when the picture has none).
                spec.coin?.let { c ->
                    Image(
                        painter = painterResource(R.drawable.icon_gold_coin),
                        contentDescription = null,
                        modifier = Modifier.offset(u * c[0], u * c[1]).size(u * c[2])
                    )
                }
                com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                    text = NumberFormat.getIntegerInstance().format(price),
                    size = fs(76f),
                    outline = Color(0xFF1A0E08),
                    maxLines = 1,
                    modifier = Modifier.offset(u * spec.price[0], u * spec.price[1]).size(u * spec.price[2], u * spec.price[3])
                )
                if (!canAfford) {
                    // How much is missing, just above the plank; for a moment after a tap on "Satın Al" it says so outright.
                    com.sualtikasifi.cizimhafiza.presentation.common.FitText(
                        text = if (shortFlash) "⚠ " + stringResource(R.string.store_not_enough) else "⚠ " + stringResource(R.string.store_missing_gold, price - gold),
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(34f),
                            color = Color(0xFFB3401A), textAlign = TextAlign.Center
                        ),
                        maxLines = 1, minScale = 0.6f,
                        modifier = Modifier
                            .offset(u * spec.warn[0], u * spec.warn[1])
                            .size(u * spec.warn[2], u * spec.warn[3])
                            .clip(RoundedCornerShape(u * 25f))
                            .background(if (shortFlash) Color(0xFFFFB8A3) else Color(0xFFFFE3D6))
                    )
                }
                PaintedButton(spec.close, 78f, true, onDismiss)
                if (altCancel == null) PaintedButton(spec.cancel, (spec.cancel[3] - spec.cancel[1]) / 2f, true, onDismiss, socketTop = 0) else {
                    // The painted "Vazgeç" is covered whole by a live button of the same footprint (a little larger, for the picture's edge).
                    val (x0, y0, x1, y1) = spec.cancel
                    // The green painted pill; the label and the arrow (or the tick, once armed) are lettered like "Satın Al": white, with a dark rim and a soft shadow.
                    val rim = Color(0xFF14602A)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset(u * (x0 - 8f), u * (y0 - 8f))
                            .size(u * (x1 - x0 + 16f), u * (y1 - y0 + 16f))
                            .then(if (altCancel.armed) Modifier else Modifier.clickable(onClick = altCancel.onClick))
                    ) {
                        Image(
                            painter = painterResource(R.drawable.btn_green),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(horizontal = u * 40f)
                        ) {
                            com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                                text = if (altCancel.armed) "✓" else "▶", size = fs(52f), outline = rim, maxLines = 1,
                                modifier = Modifier.width(u * 60f)
                            )
                            Spacer(Modifier.width(u * 14f))
                            com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                                text = altCancel.label, size = fs(50f), outline = rim, maxLines = 2, minScale = 0.55f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                // Always the normal colour and always pressable: when the gold is short, onConfirm answers with the "not enough gold" warning
                PaintedButton(spec.confirm, (spec.confirm[3] - spec.confirm[1]) / 2f, true, socketTop = cancelH, onClick = {
                    // Too little gold: the window stays (a toast would hide behind it, and the ad trial is still on offer).
                    if (canAfford) onConfirm() else shortTick++
                })
            }
        }
    }
}

/** What replaces "Vazgeç" in a pen's purchase window: [label] on a live button, or [armed] (already waiting for the next game). */
private class AltCancel(val label: String, val armed: Boolean, val onClick: () -> Unit)

/** The joker purchase window: one painted picture per joker, with a "×N" badge when several are bought. */
@Composable
private fun JokerPurchaseDialog(
    type: JokerType,
    quantity: Int,
    price: Int,
    gold: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val art = when (type) {
        JokerType.FIRST_LETTER -> R.drawable.joker_buy_first
        JokerType.EXTRA_TIME -> R.drawable.joker_buy_time
        JokerType.LETTER_COUNT -> R.drawable.joker_buy_count
    }
    PaintedPurchaseDialog(art, JokerBuySpec, price, gold, onConfirm, onDismiss) { u, fs ->
        if (quantity > 1) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(u * 120f, u * 330f)
                    .size(u * 150f, u * 150f)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFB14E), Color(0xFFF47A16))))
                    .border(u * 7f, Color.White, CircleShape)
            ) {
                com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                    text = "×$quantity",
                    size = fs(62f),
                    outline = Color(0xFF8A3A06),
                    maxLines = 1,
                    modifier = Modifier.size(u * 120f, u * 90f)
                )
            }
        }
    }
}

/**
 * The pen / avatar-frame purchase window, on the empty painted frame: the thing being bought is shown big on the
 * paper (on a dark showcase board for a pen, so every colour reads) with its name under it.
 */
@Composable
private fun CosmeticPurchaseDialog(
    name: String,
    price: Int,
    gold: Int,
    altCancel: AltCancel? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    preview: @Composable (u: androidx.compose.ui.unit.Dp) -> Unit
) {
    PaintedPurchaseDialog(R.drawable.buy_frame, FrameBuySpec, price, gold, onConfirm, onDismiss, altCancel) { u, fs ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.offset(u * 150f, u * 330f).size(u * 790f, u * 400f)
        ) { preview(u) }
        com.sualtikasifi.cizimhafiza.presentation.common.FitText(
            text = name,
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = fs(64f), color = Ink, textAlign = TextAlign.Center
            ),
            maxLines = 1, minScale = 0.5f,
            modifier = Modifier.offset(u * 150f, u * 745f).size(u * 790f, u * 90f)
        )
    }
}
