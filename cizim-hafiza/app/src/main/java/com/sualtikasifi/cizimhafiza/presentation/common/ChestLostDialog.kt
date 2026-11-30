package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.R

/** Shown when a win earned a chest but all four slots were full — so the player is told, not silently robbed. */
@Composable
/**
 * [onWatchAd], when given, adds the choice "watch an ad and open it now": the chest that found no free slot is opened on the spot instead
 * of being lost. The dialog was going to be shown anyway, so it costs the player no extra interruption.
 */
fun ChestLostDialog(onDismiss: () -> Unit, onWatchAd: (() -> Unit)? = null) {
    PaintedDialog(
        title = stringResource(R.string.chest_lost_title),
        onDismiss = onDismiss,
        buttons = {
            if (onWatchAd != null) {
                PaintedPillButton(text = stringResource(R.string.chest_lost_watch), onClick = onWatchAd, modifier = Modifier.fillMaxWidth(), attention = true)
                PaintedPillButton(
                    text = stringResource(R.string.close), onClick = onDismiss, primary = false, height = 46.dp, textSize = 16.sp,
                    modifier = Modifier.fillMaxWidth().closeButtonShadow()
                )
            } else {
                PaintedPillButton(text = stringResource(R.string.chest_won_button), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.chest_surprise),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.height(110.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        PaintedDialogText(stringResource(R.string.chest_lost_body))
    }
}
