package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.sp
import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme
import com.sualtikasifi.cizimhafiza.util.AppReviewLauncher

/**
 * Shown on the menu after a WON Quick Match round: first from the 3rd round
 * on, once more from the 15th if the first was put off, never again after
 * "Puanla" (see util/PostMatchPrompts.ratingDue) — a happy moment, never
 * right after a loss. "Önerin mi var?" is offered to everyone alike.
 *
 * "Puanla" opens the Play Store listing and nothing else. There is no reward
 * of any kind for rating and the text never asks for a particular score:
 * Google Play's Ratings & Reviews policy forbids both, and an app that pays
 * for ratings can be removed from the store.
 */
@Composable
fun RatingPromptDialog(onRate: () -> Unit, onDismiss: () -> Unit, onFeedback: (() -> Unit)? = null) {
    val context = LocalContext.current
    val activity = context as? Activity

    PaintedDialog(
        title = stringResource(R.string.rating_prompt_title),
        onDismiss = onDismiss,
        buttons = {
            PaintedPillButton(
                text = stringResource(R.string.rating_prompt_rate_button),
                onClick = {
                    activity?.let(AppReviewLauncher::openStoreListing)
                    onRate()
                },
                modifier = Modifier.fillMaxWidth(),
                attention = true
            )
            PaintedPillButton(
                text = stringResource(R.string.rating_prompt_later_button),
                onClick = onDismiss,
                primary = false,
                height = 46.dp,
                textSize = 16.sp,
                modifier = Modifier.fillMaxWidth().closeButtonShadow()
            )
            // Always offered, whatever the player thinks of the game: it never depends on a score, so it is not the
            // "happy players to the store, unhappy ones to a form" steering the store's policy forbids.
            if (onFeedback != null) {
                Text(
                    text = stringResource(R.string.rating_prompt_feedback_button),
                    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                    color = androidx.compose.ui.graphics.Color(0xFF8A4B12),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onFeedback).padding(vertical = 8.dp)
                )
            }
        }
    ) {
        // five stars in a row, the middle one the biggest
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(30.dp, 38.dp, 48.dp, 38.dp, 30.dp).forEach { sz ->
                Icon(Icons.Filled.Star, contentDescription = null, tint = AppTheme.tokens.gold, modifier = Modifier.size(sz))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PaintedDialogText(stringResource(R.string.rating_prompt_body))
    }
}
