package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.LoginPopup
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.LoginStreakDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the "Giriş Serisi" window after a missed day (watch an ad / start again). */
class LoginMissedPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CizimHafizaTheme {
                LoginStreakDialog(popup = LoginPopup.Missed(lostStreak = 3), onClaim = {}, onRescue = {}, onRestart = { finish() }, onClose = { finish() })
            }
        }
    }
}
