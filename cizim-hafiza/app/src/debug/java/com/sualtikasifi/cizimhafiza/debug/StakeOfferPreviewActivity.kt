package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.sualtikasifi.cizimhafiza.presentation.duel.StakeArtDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the gold-duel offer window on its own. */
class StakeOfferPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CizimHafizaTheme {
                StakeArtDialog(
                    title = "Altın Düellosu",
                    message = "liliput 500 altınlık düello teklif etti. Kabul edersen 500 altın hemen cüzdanından düşer ve 10 dakika içinde bitirmen gerekir. Kazanırsan toplam 950 altın alırsın, kaybedersen koyduğun altını kaybedersin.",
                    cancelText = "Vazgeç", confirmText = "Kabul et ve oyna",
                    onCancel = {}, onConfirm = {}, onDismiss = { finish() }
                )
            }
        }
    }
}
