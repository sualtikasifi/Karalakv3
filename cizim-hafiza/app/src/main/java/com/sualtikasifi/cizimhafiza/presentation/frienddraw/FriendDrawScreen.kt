package com.sualtikasifi.cizimhafiza.presentation.frienddraw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.DrawableCanvas
import com.sualtikasifi.cizimhafiza.presentation.common.PaintedPage
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.RaisedCard
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme

/** Opened from the developer's friend link: draw anything (or the word the link asks for) and send it to him. */
@Composable
fun FriendDrawScreen(onBack: () -> Unit, viewModel: FriendDrawViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    PaintedPage(title = stringResource(R.string.friend_draw_page), onBack = onBack, bodyScroll = state.sent) {
        RaisedCard(corner = 24.dp, face = AppTheme.tokens.cardWarm, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.sent) Sent(state, viewModel, onBack) else Drawing(state, viewModel)
            }
        }
    }
}

@Composable
private fun Drawing(state: FriendDrawState, vm: FriendDrawViewModel) {
    Text(
        if (state.askedWord.isNotBlank()) stringResource(R.string.friend_draw_title_word, state.askedWord.uppercase()) else stringResource(R.string.friend_draw_title),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(10.dp))
    if (state.askedWord.isBlank()) {
        OutlinedTextField(
            value = state.word, onValueChange = vm::onWord, singleLine = true, label = { Text(stringResource(R.string.friend_draw_word)) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(AppTheme.tokens.canvasPaper)) {
        DrawableCanvas(liveStrokes = state.live, onStrokeFinished = vm::onStroke, modifier = Modifier.fillMaxSize())
    }
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = state.author, onValueChange = vm::onAuthor, singleLine = true, label = { Text(stringResource(R.string.friend_draw_name)) },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SecondaryButton(text = stringResource(R.string.guess_undo), onClick = vm::undo, enabled = state.live.isNotEmpty() && !state.busy, modifier = Modifier.weight(1f))
        PrimaryButton(text = stringResource(R.string.friend_draw_send), onClick = vm::send, enabled = state.canSend, modifier = Modifier.weight(1f))
    }
    if (state.busy) {
        Spacer(Modifier.height(10.dp))
        CircularProgressIndicator(modifier = Modifier.size(28.dp))
    }
    if (state.failed) {
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.friend_draw_failed), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Sent(state: FriendDrawState, vm: FriendDrawViewModel, onClose: () -> Unit) {
    Text(stringResource(R.string.friend_draw_sent_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.friend_draw_sent_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(AppTheme.tokens.canvasPaper), contentAlignment = Alignment.Center) {
        StrokeCanvas(strokes = state.live, modifier = Modifier.fillMaxSize())
    }
    Spacer(Modifier.height(16.dp))
    PrimaryButton(text = stringResource(R.string.friend_draw_again), onClick = vm::again, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    SecondaryButton(text = stringResource(R.string.close), onClick = onClose, modifier = Modifier.fillMaxWidth())
}
