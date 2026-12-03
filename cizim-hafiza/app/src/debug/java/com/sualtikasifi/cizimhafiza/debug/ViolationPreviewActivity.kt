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
import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.domain.model.Penalty
import com.sualtikasifi.cizimhafiza.domain.model.PenaltyEvidence
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.ViolationNoticeDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the violation window over the home picture (`--es state report|warn|locked|ban|name`, default report). */
class ViolationPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val now = System.currentTimeMillis()
        // a scrawled word, the kind of thing a reviewer attaches
        fun scrawl(seed: Int): List<List<DrawingPoint>> = List(3) { s ->
            List(14) { i -> DrawingPoint(40f + i * 22f + s * 30f, 120f + s * 70f + ((i * 37 + seed * 11 + s * 5) % 40) - 20f) }
        }
        val evidence = listOf("beyzbol sopası", "kepçe", "balina", "çadır").mapIndexed { i, w -> PenaltyEvidence(w, scrawl(i)) }
        val base = Penalty(id = "p", uid = "u", xpRevoked = 468, strike = 2, lockedUntilMillis = 0L, createdAtMillis = now,
            goldRevoked = 1080, reasons = listOf(ViolationReason.WRITTEN), evidence = evidence, doubled = true)
        val penalty = when (intent.getStringExtra("state")) {
            "warn" -> base.copy(xpRevoked = 0, goldRevoked = 0, doubled = false, strike = 0, evidence = evidence.take(1))
            "locked" -> base.copy(strike = 3, lockedUntilMillis = now + 24 * 3_600_000L, reasons = listOf(ViolationReason.PROFANITY), evidence = evidence.take(2))
            "ban" -> base.copy(strike = 6, lockedUntilMillis = 4_102_444_800_000L, reasons = listOf(ViolationReason.SEXUAL), evidence = evidence.take(1))
            "name" -> base.copy(xpRevoked = 0, goldRevoked = 0, doubled = false, strike = 1, reasons = listOf(ViolationReason.NAME), evidence = emptyList(), badName = "Kötü İsim 123")
            "daily" -> base.copy(xpRevoked = 120, goldRevoked = 0, doubled = false, strike = 0, breaksDailyStreak = true, rounds = 2, evidence = evidence.take(2))
            else -> base
        }
        setContent {
            CizimHafizaTheme {
                Image(painterResource(R.drawable.bg_home_scene), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                ViolationNoticeDialog(penalty = penalty, onDismiss = {})
            }
        }
    }
}
