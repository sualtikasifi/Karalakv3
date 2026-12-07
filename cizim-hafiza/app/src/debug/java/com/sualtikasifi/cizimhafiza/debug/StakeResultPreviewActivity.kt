package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.sualtikasifi.cizimhafiza.domain.model.DuelStatus
import com.sualtikasifi.cizimhafiza.domain.repository.StakeSettlement
import com.sualtikasifi.cizimhafiza.presentation.duel.StakeResultDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the "Düello sonuçları" window with one settled wager of every kind. */
class StakeResultPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val all = listOf(
            StakeSettlement("Avcution", 500, 500, DuelStatus.COMPLETE),
            StakeSettlement("Mavi Kalem", 250, 475, DuelStatus.COMPLETE),
            StakeSettlement("Boyacı", 1000, 0, DuelStatus.COMPLETE)
        )
        setContent { CizimHafizaTheme { StakeResultDialog(results = if (intent.getBooleanExtra("one", false)) all.take(1) else all, onClose = { finish() }) } }
    }
}
