package com.sualtikasifi.cizimhafiza.presentation.frienddraw

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Difficulty
import com.sualtikasifi.cizimhafiza.domain.model.Word
import com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.game.DrawingScreen
import com.sualtikasifi.cizimhafiza.presentation.game.GamePhase
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme

private val Ink = Color(0xFF3A2A22)

/**
 * Opened from the developer's friend link: the game's own drawing screen (no clock). When the link gave no word, the notepad sign
 * on top is a field: tap it, the keyboard opens, and the drawing's name is written there. "Çizimi Bitir" opens the game's window
 * for the name and Gönder; a sent drawing leaves a blank drawing screen, ready for the next one.
 */
@Composable
fun FriendDrawScreen(onBack: () -> Unit, viewModel: FriendDrawViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val sentNote = stringResource(R.string.friend_draw_sent_title)
    LaunchedEffect(state.sentCount) { if (state.sentCount > 0) Toast.makeText(context, sentNote, Toast.LENGTH_SHORT).show() }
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
        lastWord = true,
        wordContent = if (state.askedWord.isBlank()) ({ WordField(state, viewModel) }) else null
    )
    if (state.phase == FriendDrawPhase.Send) SendWindow(state, viewModel)
}

/** The notepad sign as a field: the hint on it until a name is written. */
@Composable
private fun WordField(state: FriendDrawState, vm: FriendDrawViewModel) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.wordMissing) { if (state.wordMissing > 0) focus.requestFocus() }
    val style = TextStyle(color = Ink, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 34.sp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = state.word,
            onValueChange = vm::onWord,
            textStyle = style,
            cursorBrush = SolidColor(Ink),
            maxLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).focusRequester(focus),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (state.word.isEmpty()) Text(
                        stringResource(R.string.friend_draw_word_hint),
                        style = style.copy(color = Ink.copy(alpha = 0.5f), fontSize = 22.sp, lineHeight = 26.sp)
                    )
                    inner()
                }
            }
        )
    }
}

@Composable
private fun SendWindow(state: FriendDrawState, vm: FriendDrawViewModel) {
    AppWindowDialog(title = stringResource(R.string.friend_draw_send), onDismiss = vm::backToDrawing, centerTitle = true, scrollBody = false) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(140.dp).clip(RoundedCornerShape(16.dp)).background(AppTheme.tokens.canvasPaper)) {
                StrokeCanvas(strokes = state.live, modifier = Modifier.fillMaxSize().padding(6.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(state.word.uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.author, onValueChange = vm::onAuthor, singleLine = true, enabled = !state.busy,
                label = { Text(stringResource(R.string.friend_draw_name)) }, modifier = Modifier.fillMaxWidth()
            )
            if (state.failed) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.friend_draw_failed), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            SendButton(
                text = stringResource(if (state.busy) R.string.friend_draw_sending else R.string.friend_draw_send),
                enabled = state.canSend, busy = state.busy, onClick = vm::send
            )
            // keeps the button clear of the paint splashes in the window's lower corners
            Spacer(Modifier.height(26.dp))
        }
    }
}

/** A raised orange button: a light-to-deep orange face, a darker lip under it, a thin edge and a soft shadow. */
@Composable
private fun SendButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val face = if (enabled || busy) listOf(Color(0xFFFFB45C), Color(0xFFF58A1F)) else listOf(Color(0xFFE9CBA6), Color(0xFFDDB88C))
    val lip = if (enabled || busy) Color(0xFFC25E0D) else Color(0xFFB8976E)
    Box(
        Modifier.width(190.dp).height(50.dp)
            .shadow(8.dp, shape, ambientColor = Color(0x66402000), spotColor = Color(0x99402000))
            .clip(shape).background(lip)
            .padding(bottom = 4.dp)
            .clip(shape).background(Brush.verticalGradient(face))
            .border(1.5.dp, Color(0xFFE5701A).copy(alpha = if (enabled || busy) 1f else 0.4f), shape)
            .clickable(enabled = enabled && !busy, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}
