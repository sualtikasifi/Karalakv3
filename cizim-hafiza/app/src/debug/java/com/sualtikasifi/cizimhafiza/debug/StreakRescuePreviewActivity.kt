package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStreakRescueDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the streak-rescue window over a plain backdrop (`--ei days 1`, default 1). */
class StreakRescuePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val days = intent.getIntExtra("days", 1)
        setContent {
            CizimHafizaTheme {
                Image(painterResource(R.drawable.du_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                PaintedStreakRescueDialog(
                    title = getString(R.string.streak_rescue_title, days),
                    message = getString(R.string.streak_rescue_message),
                    rescueText = getString(R.string.streak_rescue_action),
                    dismissText = getString(R.string.streak_rescue_dismiss),
                    onRescue = {},
                    onDismiss = {}
                )
            }
        }
    }
}
