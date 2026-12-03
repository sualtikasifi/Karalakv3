package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.domain.repository.XpEvent
import com.sualtikasifi.cizimhafiza.presentation.mainmenu.XpEventBanner
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the home event banners (`--es label "Hafta Sonu" --es mult 2.0 --es minutes 15`); with no extras, three examples. */
class XpBannerPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val now = System.currentTimeMillis()
        val events = if (intent.hasExtra("mult")) {
            listOf(XpEvent(true, (intent.getStringExtra("mult")?.toDoubleOrNull() ?: 2.0), now + (intent.getStringExtra("minutes")?.toLongOrNull() ?: 15L) * 60_000L, intent.getStringExtra("label")))
        } else listOf(
            XpEvent(true, 2.0, now + 15 * 60_000L + 42_000L, "Hafta Sonu Şöleni"),
            XpEvent(true, 1.5, now + 74 * 60_000L + 42_000L, null),
            XpEvent(true, 3.0, now + 3 * 3_600_000L, "Süper Çarşamba Gecesi Etkinliği")
        )
        setContent {
            CizimHafizaTheme {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF6B4A2E)).statusBarsPadding().padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    events.forEach { XpEventBanner(event = it, modifier = Modifier.fillMaxWidth(0.78f)) }
                }
            }
        }
    }
}
