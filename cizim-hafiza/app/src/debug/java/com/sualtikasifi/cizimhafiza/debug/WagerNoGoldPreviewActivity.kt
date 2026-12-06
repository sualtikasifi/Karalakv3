package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.res.stringResource
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.StakeBlock
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedConfirmDialog
import com.sualtikasifi.cizimhafiza.presentation.duel.stakeMessageRes
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the window a player sees when they accept a gold duel without enough gold. */
class WagerNoGoldPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CizimHafizaTheme {
                PaintedConfirmDialog(
                    title = stringResource(R.string.stake_accept_title),
                    message = stringResource(stakeMessageRes(StakeBlock.NO_GOLD)),
                    confirmText = stringResource(R.string.close),
                    dismissText = stringResource(R.string.close),
                    destructive = false,
                    onConfirm = { finish() },
                    onDismiss = { finish() }
                )
            }
        }
    }
}
