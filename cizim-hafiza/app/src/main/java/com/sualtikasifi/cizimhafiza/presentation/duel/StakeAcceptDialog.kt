package com.sualtikasifi.cizimhafiza.presentation.duel

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.FitText
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPress
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedStyle
import com.sualtikasifi.cizimhafiza.presentation.common.PressArt

private const val WinW = 1000f
private const val WinH = 1150f
private val WinInk = Color(0xFF4A2A12)
private val WinLabelInk = Color(0xFF6B3A12)

/**
 * The gold-duel offer window: one painted picture (stake_offer_window, 1000 x 1150 px: a purple ribbon, the coin bag between the
 * pencil and the brush, a cream field and two pills, cream and orange). The title, the words and both labels are lettered
 * live in the picture's own proportions, and each pill is the button — it caves in whole (rim and all) under the finger.
 */
@Composable
fun StakeArtDialog(
    title: String,
    message: String,
    cancelText: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth(0.94f).widthIn(max = 400.dp).aspectRatio(WinW / WinH)) {
            val w = maxWidth
            val h = maxHeight
            Image(
                painter = painterResource(R.drawable.stake_offer_window), contentDescription = null,
                contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
            )
            // the purple ribbon (it is arched, so the lettering follows it)
            LetteredText(
                text = title, size = 27.sp, fill = Color.White, outline = Color(0xFF3E0B66), title = true, minScale = 0.5f,
                tuneKey = "stake_accept_title",
                modifier = Modifier.offset(w * 0.22f, h * 0.112f).size(w * 0.56f, h * 0.118f)
            )
            // the words, in the cream field under the coin bag
            FitText(
                text = message,
                style = PaintedStyle(color = WinInk, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                maxLines = 7, minScale = 0.7f,
                modifier = Modifier.offset(w * 0.10f, h * 0.465f).size(w * 0.80f, h * 0.235f)
            )
            // the two pills
            PaintedPress(
                R.drawable.stake_offer_window, 0.056f, 0.719f, 0.360f, 0.1139f, w, h, corner = 30.dp,
                art = PressArt(R.drawable.stakebtn_0_cut, R.drawable.stakebtn_0_patch, 0.037f, 0.70261f, 0.398f, 0.14696f, shrink = 0.04f, dropDp = 2f),
                onClick = onCancel
            ) {
                LetteredText(
                    text = cancelText, size = 22.sp, fill = Color(0xFF7A3E0C), outline = null, minScale = 0.55f,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
                )
            }
            PaintedPress(
                R.drawable.stake_offer_window, 0.425f, 0.719f, 0.523f, 0.1139f, w, h, corner = 30.dp,
                art = PressArt(R.drawable.stakebtn_1_cut, R.drawable.stakebtn_1_patch, 0.406f, 0.70261f, 0.561f, 0.14696f, shrink = 0.04f, dropDp = 2f),
                onClick = onConfirm
            ) {
                // the crossed brush and pencil sit at the left end of the pill, so the words start after them
                LetteredText(
                    text = confirmText, size = 22.sp, fill = Color.White, outline = Color(0xFF9A3B00), minScale = 0.5f,
                    modifier = Modifier.fillMaxSize().padding(start = w * 0.17f, end = 8.dp)
                )
            }
        }
    }
}
