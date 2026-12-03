package com.sualtikasifi.cizimhafiza.presentation.mainmenu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Penalty
import com.sualtikasifi.cizimhafiza.domain.model.PenaltyEvidence
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPillButton
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas

private val NoticeInk = Color(0xFF3B2314)
private val NoticeInkSoft = Color(0xFF7A5A40)
private val NoticeAlert = Color(0xFFB3261E)
private val NoticeCardEdge = Color(0xFFE2C28A)
private val NoticeAlertSoft = Color(0xFFFDECEA)
private val NoticeAlertEdge = Color(0xFFF2B8B5)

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
}

/**
 * Why the player is being penalized, shown before the penalty card when the reviewer attached a reason: the reason in
 * words, the drawings that broke the rules (each with its word) and the name, if the name was the problem.
 * [onContinue] leads on to the penalty card (or, for a warning that takes nothing, closes it all).
 */
@Composable
fun ViolationNoticeDialog(penalty: Penalty, onContinue: () -> Unit) {
    AppWindowDialog(
        title = stringResource(R.string.violation_title),
        onDismiss = onContinue,
        centerTitle = true,
        footer = {
            PaintedPillButton(
                text = stringResource(R.string.violation_continue),
                onClick = onContinue,
                height = 50.dp,
                textSize = 21.sp,
                attention = true,
                modifier = Modifier.fillMaxWidth(0.62f).padding(top = 14.dp, bottom = 8.dp).align(Alignment.CenterHorizontally)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                stringResource(R.string.violation_intro),
                style = PaintedStyle(color = NoticeInkSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 21.sp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
            if (penalty.reasons.isNotEmpty()) {
                // the reviewer's reason in its own soft red box, under a small caption
                val shape = RoundedCornerShape(16.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().background(NoticeAlertSoft, shape).border(1.5.dp, NoticeAlertEdge, shape).padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        stringResource(R.string.violation_reason_label).uppercase(),
                        style = PaintedStyle(color = NoticeAlert.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, letterSpacing = 1.2.sp)
                    )
                    penalty.reasons.forEach { reason ->
                        Text(
                            stringResource(violationReasonText(reason)),
                            style = PaintedStyle(color = NoticeAlert, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 22.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (penalty.evidence.isNotEmpty()) {
                NoticeSectionLabel(stringResource(if (penalty.evidence.size > 1) R.string.violation_drawings_many else R.string.violation_drawings))
                // two to a row: big enough to recognise the drawing, small enough that four fit without much scrolling
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    penalty.evidence.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { EvidenceCard(it, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            penalty.badName?.let { name ->
                NoticeSectionLabel(stringResource(R.string.violation_name))
                val shape = RoundedCornerShape(14.dp)
                Text(
                    name,
                    style = PaintedStyle(color = NoticeAlert, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFFFF6E4), shape).border(2.dp, NoticeCardEdge, shape).padding(vertical = 10.dp, horizontal = 12.dp)
                )
            }
        }
    }
}

/** A centred section heading between two thin rules. */
@Composable
private fun NoticeSectionLabel(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(NoticeCardEdge))
        Text(
            text,
            style = PaintedStyle(color = NoticeInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
            maxLines = 2
        )
        Box(Modifier.weight(1f).height(1.dp).background(NoticeCardEdge))
    }
}

/** One offending drawing on white paper, with the word it was meant to be underneath. */
@Composable
private fun EvidenceCard(item: PenaltyEvidence, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.background(Color(0xFFFFF6E4), shape).border(2.dp, NoticeCardEdge, shape).padding(6.dp)) {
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
