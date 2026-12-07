package com.sualtikasifi.cizimhafiza.presentation.gifts

import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sinkWith
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.sunkenArt
import com.sualtikasifi.cizimhafiza.presentation.common.springIn
import com.sualtikasifi.cizimhafiza.presentation.common.SparkleField
import com.sualtikasifi.cizimhafiza.presentation.common.SparkleSpot
import com.sualtikasifi.cizimhafiza.presentation.common.closeButtonShadow
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.GiftBlock
import com.sualtikasifi.cizimhafiza.domain.model.GiftKind
import com.sualtikasifi.cizimhafiza.domain.model.GiftOffer
import com.sualtikasifi.cizimhafiza.domain.model.GiftRules
import com.sualtikasifi.cizimhafiza.domain.model.GiftUsage
import com.sualtikasifi.cizimhafiza.domain.model.IncomingGift
import com.sualtikasifi.cizimhafiza.domain.model.JokerType
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.domain.repository.GiftRepository
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.ButtonLettering
import com.sualtikasifi.cizimhafiza.presentation.common.FitText
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.NoticeCard
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedCloseButton
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPress
import com.sualtikasifi.cizimhafiza.presentation.common.PressArt
import com.sualtikasifi.cizimhafiza.presentation.common.pressable
import com.sualtikasifi.cizimhafiza.presentation.common.pressSink
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPillButton
import com.sualtikasifi.cizimhafiza.presentation.common.softShadow
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.labelRes
import com.sualtikasifi.cizimhafiza.presentation.common.nameRes

private val Ink = Color(0xFF3B2314)
private val InkSoft = Color(0xFF7A5A40)

@StringRes
fun GiftBlock.messageRes(): Int = when (this) {
    GiftBlock.CHILD_MODE -> R.string.gift_block_child
    GiftBlock.NOT_LINKED -> R.string.gift_block_link
    GiftBlock.LEVEL -> R.string.gift_block_level
    GiftBlock.ACCOUNT_AGE -> R.string.gift_block_age
    GiftBlock.FRIENDSHIP_AGE -> R.string.gift_block_friendship
    GiftBlock.FRIEND_NOT_READY -> R.string.gift_block_friend
    GiftBlock.DISABLED -> R.string.gift_block_disabled
    GiftBlock.OFFLINE -> R.string.gift_block_offline
    GiftBlock.NO_GOLD -> R.string.gift_block_gold
    GiftBlock.LIMIT -> R.string.gift_block_limit
    GiftBlock.REFUSED -> R.string.gift_block_refused
}

@Composable
private fun giftName(kind: GiftKind, itemId: String, qty: Int): String = when (kind) {
    GiftKind.GOLD -> stringResource(R.string.gift_gold_name)
    GiftKind.PEN -> PenSkin.entries.firstOrNull { it.name == itemId }?.let { stringResource(it.labelRes) } ?: itemId
    GiftKind.FRAME -> AvatarFrame.entries.firstOrNull { it.name == itemId }?.let { stringResource(it.nameRes()) } ?: itemId
    GiftKind.JOKER -> (JokerType.entries.firstOrNull { it.name == itemId }?.let { stringResource(it.labelRes()) } ?: itemId) + " ×$qty"
}

/**
 * "Hediye gönder": one painted window (gift_send_window, 924 x 1467 px: the dog and the cat behind a purple banner, a bar
 * for today's allowance, four gold rows and three joker rows, each with an empty yellow price pill). Everything written
 * on it is lettered live in the picture's own proportions; the rows are the buttons. A message (checking, not allowed,
 * sent) takes the place of the rows on a cream panel inside the same frame.
 */
@Composable
fun GiftSendDialog(state: GiftSendState, gold: Int, onSend: (GiftOffer) -> Unit, onClose: () -> Unit) {
    if (state.blocked == GiftBlock.LEVEL) {
        GiftLockedWindow(stringResource(state.blocked.messageRes()), onClose)
        return
    }
    val sent = state.sent
    // A tap on a row only asks; the gift goes out when it is confirmed in its own window (so a stray tap costs nothing).
    var pending by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<GiftOffer?>(null) }
    pending?.let { offer ->
        val offerName = if (offer.kind == GiftKind.GOLD) stringResource(R.string.gift_gold_amount, offer.receives) else giftName(offer.kind, offer.itemId, offer.qty)
        GiftConfirmWindow(
            message = stringResource(R.string.gift_confirm_message, state.friendName, offerName),
            cost = stringResource(R.string.gift_confirm_cost_title, offer.cost),
            onSend = { pending = null; onSend(offer) },
            onCancel = { pending = null }
        )
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(0.94f).widthIn(max = 400.dp).aspectRatio(SendW / SendH)) {
            val w = maxWidth
            val h = maxHeight
            Image(
                painter = painterResource(R.drawable.gift_send_window), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
            )
            // the purple banner: "send a gift", or that it has gone
            LetteredText(
                text = if (sent != null) stringResource(R.string.gift_sent_title) else stringResource(R.string.gift_send_title),
                size = 24.sp, fill = Color.White, outline = Color(0xFF3E0B66), title = true, minScale = 0.5f,
                // the title no longer carries the friend's name (a long one would not fit), so it is a fixed text
                tuneKey = if (sent != null) null else stringResource(R.string.gift_send_title),
                // Placed by measuring the letters' ink on a 1080 x 2400 screenshot against the purple panel (its middle x = 583, y = 705):
                // the ink sat 8 px right and 12 px below it, so the box moved by -0.0079 of the width and -0.0074 of the height.
                modifier = Modifier.offset(w * 0.2821f, h * 0.1446f).size(w * 0.52f, h * 0.062f)
            )
            // the red cross, drawn into the picture
            PaintedPress(R.drawable.gift_send_window, 0.89502f, 0.12952f, 0.09957f, 0.06271f, w, h, corner = 40.dp,
                art = PressArt(R.drawable.gift_press_7_cut, R.drawable.gift_press_7_patch, 0.89177f, 0.12747f, 0.10714f, 0.06748f), onClick = onClose)

            when {
                state.loading -> NoticeCard(
                    stringResource(R.string.gift_loading), "", Modifier.offset(w * 0.078f, h * 0.243f).size(w * 0.844f, h * 0.655f),
                    icon = { androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 3.5.dp, modifier = Modifier.size(34.dp)) }
                )
                state.blocked != null -> NoticeCard(
                    stringResource(R.string.gift_block_title), stringResource(state.blocked.messageRes()),
                    Modifier.offset(w * 0.078f, h * 0.243f).size(w * 0.844f, h * 0.655f)
                )
                sent != null -> MessagePanel(w, h) {
                    SentCard(sent, state.friendName, onClose)
                }
                else -> {
                    val usage = state.usage ?: GiftUsage(0, 0, 0)
                    // the bar under the banner: what is left today, or why the last try did not go
                    FitText(
                        text = state.error?.let { stringResource(it.messageRes()) }
                            ?: stringResource(R.string.gift_today_pill, usage.countLeft, usage.goldLeft.coerceAtMost(usage.friendLeft)),
                        style = PaintedStyle(
                            color = if (state.error != null) Color(0xFF9A2F12) else Ink, fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start, lineHeight = 17.sp
                        ),
                        maxLines = 2, minScale = 0.7f, contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.offset(w * 0.27f, h * 0.2475f).size(w * 0.55f, h * 0.046f)
                    )
                    // the gold plank
                    FitText(
                        text = stringResource(R.string.gift_section_gold),
                        style = PaintedStyle(color = Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start),
                        minScale = 0.6f, contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.offset(w * 0.505f, h * 0.317f).size(w * 0.2f, h * 0.041f)
                    )
                    GiftRules.goldOffers().forEachIndexed { i, o ->
                        SendRow(o, gold, usage, state.sending, { pending = it }, w, h, i)
                    }
                    FitText(
                        text = stringResource(R.string.gift_section_items),
                        style = PaintedStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                            shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF3E0B66), androidx.compose.ui.geometry.Offset(0f, 2f), 3f)),
                        minScale = 0.6f,
                        modifier = Modifier.offset(w * 0.34f, h * 0.658f).size(w * 0.33f, h * 0.034f)
                    )
                    // the three rows have their joker's picture painted in, in this order
                    val items = GiftRules.itemOffers()
                    listOf(JokerType.FIRST_LETTER, JokerType.LETTER_COUNT, JokerType.EXTRA_TIME).forEachIndexed { i, type ->
                        items.firstOrNull { it.kind == GiftKind.JOKER && it.itemId == type.name }?.let {
                            SendRow(it, gold, usage, state.sending, { pending = it }, w, h, 4 + i)
                        }
                    }
                }
            }
        }
    }
}

private const val SendW = 924f
private const val SendH = 1467f

/** The seven rows (four gold, three jokers): top and bottom of each painted row, in picture pixels; they run from x 100 to 835. */
private val SendRows = arrayOf(intArrayOf(549, 646), intArrayOf(644, 742), intArrayOf(740, 838), intArrayOf(836, 935), intArrayOf(1020, 1118), intArrayOf(1116, 1215), intArrayOf(1213, 1315))
/** Their cut-outs for the press (the coins sticking out above a row included). */
private val SendRowArt = listOf(
    PressArt(R.drawable.gift_press_0_cut, R.drawable.gift_press_0_patch, 0.10498f, 0.37219f, 0.80303f, 0.06885f),
    PressArt(R.drawable.gift_press_1_cut, R.drawable.gift_press_1_patch, 0.10498f, 0.43899f, 0.80303f, 0.06748f),
    PressArt(R.drawable.gift_press_2_cut, R.drawable.gift_press_2_patch, 0.10498f, 0.50443f, 0.80303f, 0.06748f),
    PressArt(R.drawable.gift_press_3_cut, R.drawable.gift_press_3_patch, 0.10498f, 0.56987f, 0.80303f, 0.07021f),
    PressArt(R.drawable.gift_press_4_cut, R.drawable.gift_press_4_patch, 0.10498f, 0.69325f, 0.80303f, 0.06953f),
    PressArt(R.drawable.gift_press_5_cut, R.drawable.gift_press_5_patch, 0.10498f, 0.76074f, 0.80303f, 0.06817f),
    PressArt(R.drawable.gift_press_6_cut, R.drawable.gift_press_6_patch, 0.10498f, 0.82686f, 0.80303f, 0.07226f)
)

/** The cream panel that takes the rows' place when there is something to say instead. */
@Composable
private fun MessagePanel(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.offset(w * 0.078f, h * 0.243f).size(w * 0.844f, h * 0.655f)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFFAEC), Color(0xFFFBE9C4))), shape)
            .border(2.dp, Color(0xFFE2C28A), shape)
            .padding(12.dp),
        content = content
    )
}

/** One of the picture's rows: its words on the left, its price in the yellow pill, the whole row one button. */
@Composable
private fun SendRow(
    offer: GiftOffer, gold: Int, usage: GiftUsage, sending: Boolean, onSend: (GiftOffer) -> Unit,
    w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, index: Int
) {
    val ok = gold >= offer.cost && usage.canAfford(offer) && !sending
    val ink = if (ok) Ink else Color(0xFFA8957F)
    val joker = offer.kind == GiftKind.JOKER
    val (t, b) = SendRows[index].let { it[0] to it[1] }
    // the whole row is one button: pressed, it sinks with its words
    PaintedPress(
        R.drawable.gift_send_window, 100f / SendW, t / SendH, 735f / SendW, (b - t) / SendH, w, h, corner = 22.dp, enabled = ok,
        art = SendRowArt[index],
        onClick = { onSend(offer) }
    ) {
        if (!ok) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(percent = 50)).background(Color(0x66F2E3C8)))
        // the row's face is the part above its darker bottom edge
        val face = maxHeight * 0.9f
        FitText(
            text = if (offer.kind == GiftKind.GOLD) stringResource(R.string.gift_gold_amount, offer.receives) else giftName(offer.kind, offer.itemId, offer.qty),
            style = PaintedStyle(
                color = ink, fontSize = if (joker) 16.sp else 20.sp, lineHeight = if (joker) 17.sp else 22.sp,
                fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start
            ),
            maxLines = if (joker) 2 else 1, minScale = 0.75f, contentAlignment = Alignment.CenterStart,
            modifier = Modifier.offset(maxWidth * 0.197f, 0.dp).size(maxWidth * 0.515f, face)
        )
        // the price on the yellow pill, right of its painted coin; a little smaller so 1000 fits too
        ButtonLettering(
            text = "${offer.cost}", sizeSp = 18f, fill = if (ok) Color.White else Color(0xFFEDE6D8),
            outline = if (ok) Color(0xFF7A3B00) else Color(0xFF8E7B66),
            modifier = Modifier.offset(maxWidth * 0.8256f, 0.dp).size(maxWidth * 0.150f, face)
        )
    }
}

@Composable
private fun Note(text: String) {
    androidx.compose.material3.Text(
        text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
    )
}

@Composable
private fun ErrorCard(text: String) {
    val shape = RoundedCornerShape(14.dp)
    androidx.compose.material3.Text(
        text, color = Color(0xFF9A2F12), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
            .background(Color(0x26D9483B), shape).border(1.5.dp, Color(0x66D9483B), shape).padding(horizontal = 12.dp, vertical = 9.dp)
    )
}

/**
 * After a gift has gone: a glowing gift badge that pops in over slowly turning rays and glitter, "Hediyen yola çıktı!" lettered
 * under it, a small receipt (what was sent and what it cost, divided by a dashed line like a ticket), a note on how it
 * arrives and the button to close. Each part springs in a little after the one above, so it arrives as a small celebration.
 */
@Composable
private fun SentCard(offer: GiftOffer, friendName: String, onClose: () -> Unit) {
    val loop = androidx.compose.animation.core.rememberInfiniteTransition(label = "gift_sent")
    val spin by loop.animateFloat(
        0f, 360f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(16000, easing = androidx.compose.animation.core.LinearEasing)),
        label = "rays"
    )
    val glow by loop.animateFloat(
        0.55f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "halo"
    )
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        // the badge, over its rays
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center, modifier = Modifier.size(104.dp)) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val c = center
                val r = size.minDimension / 2f
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFD36B).copy(alpha = 0.55f * glow), Color.Transparent), center = c, radius = r),
                    radius = r, center = c
                )
                rotate(spin, c) {
                    for (k in 0 until 12) {
                        val a0 = Math.toRadians(k * 30.0).toFloat()
                        val w = Math.toRadians(6.5).toFloat()
                        val ray = androidx.compose.ui.graphics.Path().apply {
                            moveTo(c.x, c.y)
                            lineTo(c.x + kotlin.math.cos(a0 - w) * r, c.y + kotlin.math.sin(a0 - w) * r)
                            lineTo(c.x + kotlin.math.cos(a0 + w) * r, c.y + kotlin.math.sin(a0 + w) * r)
                            close()
                        }
                        drawPath(ray, Brush.radialGradient(listOf(Color(0xFFFFC94D).copy(alpha = 0.55f), Color.Transparent), center = c, radius = r))
                    }
                }
            }
            SparkleField(spots = SentSparkles, modifier = Modifier.fillMaxSize(), periodMs = 1800)
            androidx.compose.foundation.layout.Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(74.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .softShadow()
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFB14E), Color(0xFFF47A16))), androidx.compose.foundation.shape.CircleShape)
                    .border(3.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
            ) {
                androidx.compose.material3.Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
        }
        LetteredText(
            text = stringResource(R.string.gift_sent_headline), size = 25.sp, fill = Color.White, outline = Color(0xFF8A3A00),
            minScale = 0.6f, modifier = Modifier.fillMaxWidth().height(34.dp).springIn(index = 1, stepMs = 90, fromY = 18)
        )
        androidx.compose.material3.Text(
            stringResource(R.string.gift_sent_for, friendName), color = InkSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().springIn(index = 2, stepMs = 90, fromY = 16)
        )
        // the receipt
        val card = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier.fillMaxWidth().springIn(index = 3, stepMs = 90, fromY = 20)
                .softShadow()
                .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFF6E0))), card)
                .border(1.5.dp, Color(0xFFE2C28A), card)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            ReceiptRow(stringResource(R.string.gift_receipt_sent)) {
                androidx.compose.material3.Text(
                    if (offer.kind == GiftKind.GOLD) stringResource(R.string.gift_gold_amount, offer.receives) else giftName(offer.kind, offer.itemId, offer.qty),
                    color = Ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth().height(1.dp).drawBehind {
                    drawLine(
                        Color(0xFFD9BC86), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f),
                        strokeWidth = 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
                    )
                }
            )
            ReceiptRow(stringResource(R.string.gift_receipt_cost)) {
                Image(painterResource(R.drawable.icon_gold_coin), null, Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp))
                androidx.compose.material3.Text("−${offer.cost}", color = Color(0xFFB3261E), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        // how it arrives
        val strip = RoundedCornerShape(16.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().springIn(index = 4, stepMs = 90, fromY = 20)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFF6DC), Color(0xFFFCE7B8))), strip)
                .border(1.5.dp, Color(0xFFE2B866), strip)
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            androidx.compose.foundation.layout.Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(28.dp).background(Brush.verticalGradient(listOf(Color(0xFFFFC95A), Color(0xFFF08A14))), androidx.compose.foundation.shape.CircleShape)
            ) { androidx.compose.material3.Icon(Icons.Filled.CardGiftcard, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(9.dp))
            androidx.compose.material3.Text(
                stringResource(R.string.gift_sent_note), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp,
                modifier = Modifier.weight(1f)
            )
        }
        PaintedPillButton(
            text = stringResource(R.string.gift_sent_ok), onClick = onClose, height = 46.dp, textSize = 18.sp, attention = true,
            modifier = Modifier.fillMaxWidth(0.62f).padding(top = 2.dp).springIn(index = 5, stepMs = 90, fromY = 20).closeButtonShadow()
        )
    }
}

/** One line of the receipt: its name on the left, its value (any content) on the right. */
@Composable
private fun ReceiptRow(label: String, value: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        androidx.compose.material3.Text(label, color = InkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        value()
    }
}

private val SentSparkles = listOf(
    SparkleSpot(0.12f, 0.20f, 0.060f), SparkleSpot(0.88f, 0.26f, 0.050f), SparkleSpot(0.10f, 0.78f, 0.045f),
    SparkleSpot(0.90f, 0.74f, 0.058f), SparkleSpot(0.50f, 0.03f, 0.040f)
)

/**
 * The gift window: one painted picture (gift_window, 900 x 943 px: the dog and the cat handing over a present, an empty
 * ribbon, an empty cream bar and an empty orange button). The title, the words and the button's label are lettered
 * live on it in the picture's own proportions, and the orange button is the button.
 */
@Composable
private fun GiftArtWindow(title: String, lines: List<String>, button: String, onClick: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 380.dp)
                .aspectRatio(GiftW / GiftH)
        ) {
            val w = maxWidth
            val h = maxHeight
            Image(
                painter = painterResource(R.drawable.gift_window),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            // the pink ribbon
            LetteredText(
                text = title, size = 26.sp, fill = Color.White, outline = Color(0xFF8A0F4B), title = true, minScale = 0.5f,
                modifier = Modifier.offset(w * 0.26f, h * 0.12f).size(w * 0.48f, h * 0.09f)
            )
            // the cream bar
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset(w * 0.12f, h * 0.625f).size(w * 0.76f, h * 0.135f)
            ) {
                lines.take(3).forEachIndexed { i, line ->
                    FitText(
                        text = line,
                        style = PaintedStyle(
                            color = if (i == 0) Ink else Color(0xFF8A5A24), fontSize = if (i == 0) 20.sp else 22.sp,
                            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 25.sp
                        ),
                        minScale = 0.6f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            // the orange button: it caves in with its label
            PaintedPress(
                R.drawable.gift_window, 0.211f, 0.785f, 0.561f, 0.138f, w, h, corner = 28.dp,
                art = PressArt(R.drawable.giftbtn_0_cut, R.drawable.giftbtn_0_patch, 0.18333f, 0.75822f, 0.61667f, 0.19088f, shrink = 0.04f, dropDp = 2f),
                onClick = onClick
            ) {
                LetteredText(
                    text = button, size = 24.sp, fill = Color.White, outline = Color(0xFF9A3B00), minScale = 0.55f,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)
                )
            }
        }
    }
}

private const val GiftW = 900f
private const val GiftH = 943f

/** What arrived: the sender (or the count) and one button to take everything. */
@Composable
fun GiftInboxDialog(gifts: List<IncomingGift>, onClaim: () -> Unit) {
    val first = gifts.firstOrNull()
    val lines = if (gifts.size <= 1 && first != null) listOf(
        stringResource(R.string.gift_from, first.fromName),
        if (first.kind == GiftKind.GOLD) stringResource(R.string.gift_gold_amount, first.gold) else giftName(first.kind, first.itemId, first.qty)
    ) else listOf(
        stringResource(R.string.gift_inbox_several, gifts.size),
        stringResource(R.string.gift_from, gifts.map { it.fromName }.distinct().take(2).joinToString(", "))
    )
    GiftArtWindow(
        title = stringResource(R.string.gift_inbox_title), lines = lines,
        button = stringResource(if (gifts.size > 1) R.string.gift_take_all else R.string.gift_take_one),
        onClick = onClaim, onDismiss = onClaim
    )
}

/** What each gift turned into, shown after taking them (an owned item pays out gold instead). */
@Composable
fun GiftResultDialog(results: List<Pair<IncomingGift, GiftRepository.ClaimResult>>, onClose: () -> Unit) {
    val lines = results.map { (g, r) ->
        when (r) {
            is GiftRepository.ClaimResult.Gold -> stringResource(R.string.gift_got_gold, r.amount)
            is GiftRepository.ClaimResult.Converted -> stringResource(R.string.gift_got_converted, r.amount)
            is GiftRepository.ClaimResult.Item -> giftName(g.kind, g.itemId, g.qty)
        }
    }
    GiftArtWindow(
        title = stringResource(R.string.gift_result_title), lines = lines,
        button = stringResource(R.string.gift_great), onClick = onClose, onDismiss = onClose
    )
}

/**
 * The window a player under level 10 sees: one painted picture (gift_locked_window, 913 x 1471 px: the dog and the cat
 * wondering over a locked present, a purple banner, a cream bar and the road from level 9 to level 10 to the gift).
 * The banner and the bar are lettered live; the red cross closes it.
 */
@Composable
private fun GiftLockedWindow(message: String, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(0.94f).widthIn(max = 400.dp).aspectRatio(LockedW / LockedH)) {
            val w = maxWidth
            val h = maxHeight
            Image(
                painter = painterResource(R.drawable.gift_locked_window), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
            )
            LetteredText(
                text = stringResource(R.string.gift_locked_title), size = 26.sp, fill = Color.White, outline = Color(0xFF3E0B66),
                title = true, minScale = 0.5f,
                modifier = Modifier.offset(w * 0.268f, h * 0.146f).size(w * 0.52f, h * 0.056f)
            )
            PaintedPress(R.drawable.gift_locked_window, 0.887f, 0.126f, 0.110f, 0.068f, w, h, corner = 40.dp, onClick = onClose)
            FitText(
                text = message,
                style = PaintedStyle(color = Ink, fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                maxLines = 2, minScale = 0.75f,
                modifier = Modifier.offset(w * 0.164f, h * 0.556f).size(w * 0.679f, h * 0.059f)
            )
        }
    }
}

private const val LockedW = 913f
private const val LockedH = 1471f

private const val ConfirmW = 1175f
private const val ConfirmH = 1338f

/**
 * "Hediye gönderilsin mi?": one painted window (gift_confirm_window, 1175 x 1338 px: a wooden plaque for the title, the gift,
 * an empty strip with an "i", a pile of gold and two empty buttons). The words are lettered live in the picture's own
 * proportions; the cross and the two buttons are tap areas over what is painted (a press darkens and sinks them).
 */
@Composable
private fun GiftConfirmWindow(message: String, cost: String, onSend: () -> Unit, onCancel: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(0.94f).widthIn(max = 400.dp).aspectRatio(ConfirmW / ConfirmH).springIn(fromY = 40, stepMs = 0)) {
            val w = maxWidth
            val h = maxHeight
            Image(
                painter = painterResource(R.drawable.gift_confirm_window), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
            )
            LetteredText(
                text = stringResource(R.string.gift_confirm_title),
                size = 25.sp, fill = Color.White, outline = Color(0xFF7A3300), title = true, minScale = 0.5f,
                modifier = Modifier.offset(w * 0.275f, h * 0.066f).size(w * 0.45f, h * 0.1f)
            )
            // who the gift is for and what it is
            FitText(
                text = message,
                style = PaintedStyle(color = Ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 21.sp),
                maxLines = 3, minScale = 0.6f,
                modifier = Modifier.offset(w * 0.245f, h * 0.472f).size(w * 0.64f, h * 0.099f)
            )
            // what it costs, beside the pile of gold
            FitText(
                text = cost,
                style = PaintedStyle(color = Color(0xFF8A3A00), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 18.sp),
                maxLines = 2, minScale = 0.6f,
                modifier = Modifier.offset(w * 0.69f, h * 0.632f).size(w * 0.21f, h * 0.087f)
            )
            // the red cross
            ConfirmCrossTap(0.83f, 0.095f, 0.125f, 0.112f, w, h, 40.dp, onCancel)
            // the two buttons
            ConfirmTap(98f, 1006f, 573f, 1200f, 0, w, h, onCancel) {
                FitText(
                    text = stringResource(R.string.gift_confirm_cancel),
                    style = PaintedStyle(color = Color(0xFF6B2A0A), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                    minScale = 0.6f, modifier = Modifier.fillMaxWidth(0.84f).height(h * 0.07f)
                )
            }
            ConfirmTap(574f, 1006f, 1074f, 1200f, 194, w, h, onSend) {
                LetteredText(
                    text = stringResource(R.string.gift_confirm_send),
                    size = 25.sp, fill = Color.White, outline = Color(0xFF8A3A00), minScale = 0.6f,
                    modifier = Modifier.fillMaxWidth(0.84f).height(h * 0.07f)
                )
            }
        }
    }
}

/**
 * A tap area over a painted button of the confirm window (rect in the picture's own pixels): while held the button
 * caves in onto the clean paper behind it (gift_confirm_socket, one strip per button) and its words go with it.
 */
@Composable
private fun ConfirmTap(
    x0: Float, y0: Float, x1: Float, y1: Float, socketTop: Int,
    w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit, content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheet = remember { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(context.resources, R.drawable.gift_confirm_window) }.getOrNull() }
    val socket = remember { runCatching { com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.get(context.resources, R.drawable.gift_confirm_socket) }.getOrNull() }
    val sink = com.sualtikasifi.cizimhafiza.presentation.mainmenu.rememberSink(0.93f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.offset(w * (x0 / ConfirmW), h * (y0 / ConfirmH)).size(w * ((x1 - x0) / ConfirmW), h * ((y1 - y0) / ConfirmH))
            .sunkenArt(
                sink, sheet, x0, y0, x1 - x0, y1 - y0, w * ((y1 - y0) / ConfirmW) / 2,
                socket = socket, socketTop = socketTop.toFloat(),
                socketSize = androidx.compose.ui.unit.IntSize((x1 - x0).toInt(), (y1 - y0).toInt())
            )
            .clickable(interactionSource = sink.source, indication = null, onClick = onClick)
    ) {
        Box(Modifier.sinkWith(sink, 0.5f, 0.5f), contentAlignment = Alignment.Center) { content() }
    }
}

/** The red cross of the confirm window: it sits over leaves, so a press darkens and sinks it in place. */
@Composable
private fun ConfirmCrossTap(
    left: Float, top: Float, width: Float, height: Float,
    w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = com.sualtikasifi.cizimhafiza.presentation.common.rememberPressProgress(source)
    Box(
        modifier = Modifier.offset(w * left, h * top).size(w * width, h * height)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
    ) {
        com.sualtikasifi.cizimhafiza.presentation.common.PressShade(corner, press, Modifier.fillMaxSize())
    }
}
