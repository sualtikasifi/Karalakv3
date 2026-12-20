package com.sualtikasifi.cizimhafiza.presentation.frienddraw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Difficulty
import com.sualtikasifi.cizimhafiza.domain.model.Word
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.game.DrawingScreen
import com.sualtikasifi.cizimhafiza.presentation.game.GamePhase
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme

/**
 * Opened from the developer's friend link: the game's own drawing screen (no clock), with the game's window on top for the
 * word (when the link gave none), for the name and "Gönder", and for the thank-you.
 */
@Composable
fun FriendDrawScreen(onBack: () -> Unit, viewModel: FriendDrawViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val drawing = remember(state.word, state.live, state.round) {
        GamePhase.Drawing(
            word = Word(id = state.round, text = state.word, category = "", difficulty = Difficulty.EASY),
            wordNumber = 1, totalWords = 1, secondsLeft = 0, totalSeconds = 0, isWarning = false,
            strokes = state.live, isUntimed = true
        )
    }
    DrawingScreen(
        state = drawing,
        onStrokeFinished = { _, stroke -> viewModel.onStroke(stroke) },
        onStrokeProgress = { _, _ -> viewModel.onProgress() },
        onClearCanvas = viewModel::clear,
        onEraseStroke = viewModel::erase,
        onUndoLastStroke = viewModel::undo,
        onNextWord = viewModel::finish,
        onBackClick = onBack,
        nextWordButton = true,
        lastWord = true
    )
    when (state.phase) {
        FriendDrawPhase.Word -> WordWindow(state, viewModel, onBack)
        FriendDrawPhase.Send -> SendWindow(state, viewModel)
        FriendDrawPhase.Sent -> SentWindow(viewModel, onBack)
        FriendDrawPhase.Drawing -> Unit
    }
}

@Composable
private fun WordWindow(state: FriendDrawState, vm: FriendDrawViewModel, onBack: () -> Unit) {
    AppWindowDialog(title = stringResource(R.string.friend_draw_word_title), onDismiss = onBack, centerTitle = true, scrollBody = false) {
        OutlinedTextField(
            value = state.word, onValueChange = vm::onWord, singleLine = true, label = { Text(stringResource(R.string.friend_draw_word)) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton(text = stringResource(R.string.friend_draw_start), onClick = vm::startDrawing, enabled = state.word.isNotBlank(), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SendWindow(state: FriendDrawState, vm: FriendDrawViewModel) {
    AppWindowDialog(title = stringResource(R.string.friend_draw_send), onDismiss = vm::backToDrawing, centerTitle = true, scrollBody = false) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(16.dp)).background(AppTheme.tokens.canvasPaper)) {
                StrokeCanvas(strokes = state.live, modifier = Modifier.fillMaxWidth().height(150.dp).padding(6.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(state.word.uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.author, onValueChange = vm::onAuthor, singleLine = true, label = { Text(stringResource(R.string.friend_draw_name)) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            if (state.failed) {
                Text(stringResource(R.string.friend_draw_failed), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
            }
            if (state.busy) CircularProgressIndicator(modifier = Modifier.size(32.dp))
            else PrimaryButton(text = stringResource(R.string.friend_draw_send), onClick = vm::send, enabled = state.canSend, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SentWindow(vm: FriendDrawViewModel, onBack: () -> Unit) {
    AppWindowDialog(title = stringResource(R.string.friend_draw_sent_title), onDismiss = onBack, centerTitle = true, scrollBody = false) {
        Text(
            stringResource(R.string.friend_draw_sent_sub), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton(text = stringResource(R.string.friend_draw_again), onClick = vm::again, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = stringResource(R.string.close), onClick = onBack, modifier = Modifier.fillMaxWidth())
    }
}
