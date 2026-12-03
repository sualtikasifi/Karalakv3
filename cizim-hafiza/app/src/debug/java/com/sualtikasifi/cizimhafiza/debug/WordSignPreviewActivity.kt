package com.sualtikasifi.cizimhafiza.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.CenteredInkText
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/** Debug builds only: the drawing screen's word sign (the top of bg_draw) with a word set the way DrawingScreen sets it. Extra "word" is the text; "\n" breaks a line. */
class WordSignPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val word = (intent.getStringExtra("word") ?: "Salyangoz\nkabuğu").replace("\\n", "\n")
        setContent {
            CizimHafizaTheme {
                BoxWithConstraints(Modifier.fillMaxSize().offset(y = androidx.compose.ui.unit.Dp(0f))) {
                    val unit = maxWidth / 841f
                    Image(painterResource(R.drawable.bg_draw), null, contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxWidth())
                    val longest = word.split('\n').maxOf { it.length }
                    val size = (if (longest <= 9) 34f else if (longest <= 13) 30f else 26f) * (maxWidth.value / 411f).coerceIn(0.85f, 1.25f)
                    Box(Modifier.offset(unit * 139.8f, unit * 250.5f).size(unit * 421f, unit * 152.3f)) {
                        CenteredInkText(text = word, sizeSp = size, color = Color(0xFF3A2A22), maxLines = 2, minScale = 0.55f, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
