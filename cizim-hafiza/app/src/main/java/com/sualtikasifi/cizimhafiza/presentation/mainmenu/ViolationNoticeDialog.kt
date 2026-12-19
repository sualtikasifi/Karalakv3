package com.sualtikasifi.cizimhafiza.presentation.mainmenu

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Penalty
import com.sualtikasifi.cizimhafiza.domain.model.PenaltyEvidence
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPillButton
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas

private val NoticeInk = Color(0xFF3B2314)
private val NoticeInkSoft = Color(0xFF7A5A40)
private val NoticeAlert = Color(0xFFB3261E)
private val NoticeCardEdge = Color(0xFFE2C28A)
private val NoticeAlertSoft = Color(0xFFFDECEA)
private val NoticeAlertEdge = Color(0xFFF2B8B5)
private val NoticeAlertPill = Color(0xFFC62F3E)
private val NoticePenaltyPill = Color(0xFF8E1B2C)

/** The sentence the player reads for each reason the reviewer can pick in the panel. */
fun violationReasonText(reason: ViolationReason): Int = when (reason) {
    ViolationReason.WRITTEN -> R.string.violation_reason_written
    ViolationReason.LETTERS -> R.string.violation_reason_letters
    ViolationReason.SEXUAL -> R.string.violation_reason_sexual
    ViolationReason.PROFANITY -> R.string.violation_reason_profanity
    ViolationReason.HATE -> R.string.violation_reason_hate
    ViolationReason.VIOLENCE -> R.string.violation_reason_violence
    ViolationReason.SCRIBBLE -> R.string.violation_reason_scribble
    ViolationReason.EMPTY -> R.string.violation_reason_empty
    ViolationReason.PERSONAL -> R.string.violation_reason_personal
    ViolationReason.NAME -> R.string.violation_reason_name
    ViolationReason.CHEAT -> R.string.violation_reason_cheat
}

/**
 * The one window a penalized player sees: why (the reviewer's reason, the drawings that broke the rules, the name), what it costs
 * (the XP and gold taken, a reset streak) and what comes next (the strike count, a lockout or the ban), all at once. [onDismiss] is
 * "Anladım" (or a tap outside): the penalty is applied then.
 */
@Composable
fun ViolationNoticeDialog(penalty: Penalty, onDismiss: () -> Unit) {
    AppWindowDialog(
        title = stringResource(R.string.violation_title),
        onDismiss = onDismiss,
        centerTitle = true,
        // the siren sits right under the ribbon instead of after the frame's usual gap
        contentPull = 105f,
        footer = {
            PaintedPillButton(
                text = stringResource(R.string.penalty_understood),
                onClick = onDismiss,
                height = 52.dp,
                textSize = 21.sp,
                attention = true,
                modifier = Modifier.fillMaxWidth(0.62f).padding(top = 6.dp, bottom = 2.dp).align(Alignment.CenterHorizontally)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            SirenHero()
            Text(
                stringResource(R.string.violation_intro),
                style = PaintedStyle(color = NoticeInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 19.sp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
            )
            if (penalty.reasons.isNotEmpty()) ReasonBox(penalty.reasons)
            PenaltyBox(penalty)
            if (penalty.evidence.isNotEmpty()) {
                BrushHeading(stringResource(if (penalty.evidence.size > 1) R.string.violation_drawings_many else R.string.violation_drawings))
                // two to a row: big enough to recognise the drawing, small enough that four fit without much scrolling
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    penalty.evidence.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { EvidenceCard(it, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            penalty.badName?.let { name ->
                BrushHeading(stringResource(R.string.violation_name))
                val shape = RoundedCornerShape(14.dp)
                Text(
                    name,
                    style = PaintedStyle(color = NoticeAlert, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFFFF6E4), shape).border(2.dp, NoticeCardEdge, shape).padding(vertical = 7.dp, horizontal = 12.dp)
                )
            }
        }
    }
}

/** The siren, big, on a soft red glow that breathes slowly behind it. */
@Composable
private fun SirenHero() {
    val glow = androidx.compose.animation.core.rememberInfiniteTransition(label = "siren").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900),
            androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "sirenGlow"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(88.dp)) {
        Box(
            Modifier.size(width = 190.dp, height = 88.dp)
                .graphicsLayer { alpha = glow.value }
                .background(Brush.radialGradient(listOf(Color(0x66FF4A3D), Color(0x22FF7A3D), Color.Transparent)))
        )
        Image(
            painter = painterResource(R.drawable.violation_siren),
            contentDescription = null,
            modifier = Modifier.height(80.dp).aspectRatio(360f / 241f)
        )
    }
}

/** A soft box with its caption pill sitting on the top edge (the reason, the penalty). */
@Composable
private fun CaptionedBox(caption: String, pill: Color, fill: Brush, edge: Color, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Box(Modifier.fillMaxWidth().background(fill, shape).border(1.5.dp, edge, shape).padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)) {
            content()
        }
        Text(
            caption.uppercase(),
            style = PaintedStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, letterSpacing = 1.4.sp),
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (-10).dp).background(pill, RoundedCornerShape(50)).border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 20.dp, vertical = 3.dp)
        )
    }
}

/** The reviewer's reason(s): a big gavel on the left, the words beside it. */
@Composable
private fun ReasonBox(reasons: List<ViolationReason>) {
    CaptionedBox(stringResource(R.string.violation_reason_label), NoticeAlertPill, Brush.verticalGradient(listOf(Color(0xFFFFF1EF), NoticeAlertSoft)), NoticeAlertEdge) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Image(painterResource(R.drawable.violation_gavel), contentDescription = null, modifier = Modifier.width(78.dp).aspectRatio(360f / 235f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reasons.forEach { reason ->
                    Text(
                        stringResource(violationReasonText(reason)),
                        style = PaintedStyle(color = NoticeAlert, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start, lineHeight = 22.sp)
                    )
                }
            }
        }
    }
}

/** What it costs and what comes next: the amounts taken as two tiles, one line on how, and the warning strip. */
@Composable
private fun PenaltyBox(penalty: Penalty) {
    CaptionedBox(stringResource(R.string.violation_penalty_label), NoticePenaltyPill, Brush.verticalGradient(listOf(Color(0xFFFFF8EA), Color(0xFFFCEBCB))), NoticeCardEdge) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            if (penalty.xpRevoked > 0 || penalty.goldRevoked > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (penalty.xpRevoked > 0) StatTile(value = penalty.xpRevoked, label = "XP", modifier = Modifier.weight(1f)) { XpDisc() }
                    if (penalty.goldRevoked > 0) StatTile(value = penalty.goldRevoked, label = stringResource(R.string.chests_reward_gold_label), modifier = Modifier.weight(1f)) {
                        Image(painterResource(R.drawable.icon_gold_coin), contentDescription = null, modifier = Modifier.size(34.dp))
                    }
                }
            }
            penaltyCaption(penalty)?.let { caption ->
                Text(
                    caption,
                    style = PaintedStyle(color = NoticeInkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 17.sp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                )
            }
            WarningStrip(penaltyWarningText(penalty))
        }
    }
}

/** One line on how the amounts came about (taken back, doubled, several games, the daily streak); null when there is nothing to add. */
@Composable
private fun penaltyCaption(penalty: Penalty): String? {
    val lines = buildList {
        when {
            penalty.isWarningOnly -> add(stringResource(R.string.violation_penalty_warning_only))
            penalty.doubled -> add(stringResource(R.string.violation_penalty_doubled))
            penalty.xpRevoked > 0 || penalty.goldRevoked > 0 -> add(stringResource(R.string.violation_penalty_revoked))
        }
        if (penalty.rounds > 1) add(stringResource(R.string.violation_penalty_rounds, penalty.rounds))
        if (penalty.breaksDailyStreak) add(stringResource(R.string.violation_penalty_daily))
    }
    return lines.takeIf { it.isNotEmpty() }?.joinToString(" ")
}

/** What happens next — the part that changes behaviour: the strike count, a lockout with its length, or the ban. */
@Composable
private fun penaltyWarningText(penalty: Penalty): String = when {
    com.sualtikasifi.cizimhafiza.domain.model.Moderation.isPermanent(penalty.lockedUntilMillis) -> stringResource(R.string.penalty_banned_warning)
    penalty.lockedUntilMillis > 0L -> {
        val lockMillis = (penalty.lockedUntilMillis - penalty.createdAtMillis).coerceAtLeast(0L)
        val minutes = ((lockMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val duration = when {
            minutes < 60 -> stringResource(if (minutes == 1) R.string.lock_duration_minutes_one else R.string.lock_duration_minutes, minutes)
            minutes >= 24 * 60 && minutes % (24 * 60) == 0 -> (minutes / (24 * 60)).let { stringResource(if (it == 1) R.string.lock_duration_days_one else R.string.lock_duration_days, it) }
            else -> ((minutes + 59) / 60).let { stringResource(if (it == 1) R.string.lock_duration_hours_one else R.string.lock_duration_hours, it) }
        }
        stringResource(R.string.penalty_locked, penalty.strike, duration)
    }
    penalty.strike > 0 -> stringResource(R.string.penalty_strikes, penalty.strike)
    // a daily-challenge penalty is not counted as an offence, so there is no number to give
    else -> stringResource(R.string.penalty_warn_next)
}

/** One amount taken: its icon and the number with a minus, centred against the icon (the icon says what it is). */
@Composable
private fun StatTile(value: Int, label: String, modifier: Modifier, icon: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .background(Color.White.copy(alpha = 0.85f), shape)
            .border(1.5.dp, NoticeCardEdge, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "−" + "%,d".format(value) + " " + label }
    ) {
        icon()
        Text(
            "−" + "%,d".format(value),
            style = PaintedStyle(color = NoticeAlert, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp, textAlign = TextAlign.Center)
                .copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A small purple "XP" disc, the XP tile's icon. */
@Composable
private fun XpDisc() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(34.dp).background(Brush.verticalGradient(listOf(Color(0xFFA35BFF), Color(0xFF5B1FA8))), CircleShape).border(2.dp, Color(0xFFFFE08A), CircleShape)
    ) {
        // the line box is trimmed to the letters themselves, so "XP" sits exactly in the middle of the ring
        Text(
            "XP",
            style = PaintedStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                .copy(lineHeight = 13.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)),
            maxLines = 1,
            softWrap = false
        )
    }
}

/** The warning on a red strip with an exclamation badge, so it is the last thing read before "Anladım". */
@Composable
private fun WarningStrip(text: String) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFFD23A48), Color(0xFFA3172A))), shape).padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp).background(Color.White, CircleShape)) {
            Text("!", style = PaintedStyle(color = Color(0xFFB3261E), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold))
        }
        Text(
            text,
            style = PaintedStyle(color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp),
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * A section heading lettered over the purple brush stroke. The stroke's solid body is only the middle of the picture (its ends are
 * ragged), so the words keep 14 percent clear on each side and shrink to fit there.
 */
@Composable
private fun BrushHeading(text: String) {
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth(0.98f).height(46.dp)) {
        Image(
            painter = painterResource(R.drawable.violation_brush),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        LetteredText(
            text = text,
            size = 17.sp,
            outline = Color(0xFF3F0F5A),
            maxLines = 1,
            minScale = 0.5f,
            modifier = Modifier.fillMaxWidth().padding(horizontal = maxWidth * 0.14f).offset(y = (-1).dp)
        )
    }
}

/** One offending drawing on white paper, with the word it was meant to be underneath. */
@Composable
private fun EvidenceCard(item: PenaltyEvidence, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFF9EC), Color(0xFFFCEBCB))), shape).border(2.dp, NoticeCardEdge, shape).padding(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
            StrokeCanvas(strokes = item.strokes, modifier = Modifier.fillMaxSize().padding(8.dp), strokeWidthPx = 6f)
        }
        if (item.word.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.violation_word, item.word),
                style = PaintedStyle(color = NoticeInkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 17.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
