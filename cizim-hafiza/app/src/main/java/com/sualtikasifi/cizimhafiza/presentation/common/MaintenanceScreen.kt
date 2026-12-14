package com.sualtikasifi.cizimhafiza.presentation.common

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Moderation
import com.sualtikasifi.cizimhafiza.util.MaintenanceGate
import java.text.DateFormat
import java.util.Date

/**
 * The maintenance card over the whole app while `config/maintenance` is on (see [MaintenanceGate]). A live listener,
 * so switching it on or off reaches every open app within seconds. The developer's own account plays on and gets a
 * red strip at the top instead, so it is never forgotten that players are locked out.
 */
@Composable
fun MaintenanceHost() {
    DisposableEffect(Unit) {
        val reg = runCatching {
            FirebaseFirestore.getInstance().document("config/maintenance")
                .addSnapshotListener { snap, err ->
                    if (err == null) {
                        com.sualtikasifi.cizimhafiza.util.ReadMeter.doc(com.sualtikasifi.cizimhafiza.util.ReadMeter.Source.MAINTENANCE, snap)
                        MaintenanceGate.apply(snap?.takeIf { it.exists() }?.data)
                    }
                }
        }.getOrNull()
        onDispose { reg?.remove() }
    }
    val state by MaintenanceGate.state.collectAsState()
    if (!state.on) return

    var isReviewer by remember { mutableStateOf(currentIsReviewer()) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { isReviewer = currentIsReviewer() }
        runCatching { FirebaseAuth.getInstance().addAuthStateListener(listener) }
        onDispose { runCatching { FirebaseAuth.getInstance().removeAuthStateListener(listener) } }
    }

    if (!MaintenanceGate.blocks(state, isReviewer)) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().background(Color(0xE6B3261E)), contentAlignment = Alignment.Center) {
            Text(
                "BAKIM MODU AÇIK — oyuncular giremiyor",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 3.dp)
            )
        }
        return
    }

    val context = LocalContext.current
    val base = stringResource(R.string.maintenance_message)
    val message = if (state.untilMillis > System.currentTimeMillis()) {
        base + "\n" + stringResource(R.string.maintenance_until, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(state.untilMillis)))
    } else base
    ForcedUpdateScreen(
        title = stringResource(R.string.maintenance_title),
        message = message,
        buttonText = stringResource(R.string.maintenance_retry),
        // The listener already follows the document; this read only makes "Tekrar dene" feel answered on a flaky line.
        onUpdate = {
            runCatching {
                FirebaseFirestore.getInstance().document("config/maintenance").get(Source.SERVER)
                    .addOnSuccessListener { MaintenanceGate.apply(it.takeIf { s -> s.exists() }?.data) }
            }
        },
        onExit = { (context as? Activity)?.finish() }
    )
}

private fun currentIsReviewer(): Boolean = runCatching {
    FirebaseAuth.getInstance().currentUser?.let { it.email == Moderation.REVIEWER_EMAIL && it.isEmailVerified } == true
}.getOrDefault(false)
