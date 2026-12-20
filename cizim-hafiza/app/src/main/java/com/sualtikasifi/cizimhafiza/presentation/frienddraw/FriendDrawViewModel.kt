package com.sualtikasifi.cizimhafiza.presentation.frienddraw

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.presentation.navigation.Screen
import com.sualtikasifi.cizimhafiza.util.GuessCodec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

data class FriendDrawState(
    /** The word the link asked for (empty: the friend picks their own). */
    val askedWord: String = "",
    val word: String = "",
    val author: String = "",
    val live: List<DrawingStroke> = emptyList(),
    val busy: Boolean = false,
    val sent: Boolean = false,
    val failed: Boolean = false,
    val startedAt: Long = 0L
) {
    val canSend: Boolean get() = !busy && word.isNotBlank() && live.isNotEmpty()
}

/** A drawing made for the developer's videos from his friend link (karalak.com/c/): drawn, then sent to the studio's "Arkadaşlarım". */
@HiltViewModel
class FriendDrawViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : ViewModel() {
    private val asked = handle.get<String>(Screen.ArgFriendWord).orEmpty().trim().take(40)
    private val _state = MutableStateFlow(FriendDrawState(askedWord = asked, word = asked))
    val state: StateFlow<FriendDrawState> = _state.asStateFlow()

    fun onWord(text: String) = _state.update { it.copy(word = text.take(40)) }
    fun onAuthor(text: String) = _state.update { it.copy(author = text.take(40)) }

    fun onStroke(stroke: DrawingStroke) {
        if (stroke.isEmpty()) return
        _state.update { it.copy(live = it.live + listOf(stroke), startedAt = if (it.startedAt == 0L) System.currentTimeMillis() else it.startedAt) }
    }

    fun undo() = _state.update { it.copy(live = it.live.dropLast(1)) }
    fun clear() = _state.update { it.copy(live = emptyList(), startedAt = 0L) }
    fun again() = _state.update { FriendDrawState(askedWord = asked, word = asked, author = it.author) }

    fun send() {
        val s = _state.value
        if (!s.canSend) return
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val ok = runCatching {
                val uid = auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid ?: error("auth")
                val seconds = if (s.startedAt == 0L) 0 else ((System.currentTimeMillis() - s.startedAt) / 1000L).toInt().coerceIn(1, 99)
                val data = mapOf(
                    "uid" to uid,
                    "word" to s.word.trim(),
                    "author" to s.author.trim(),
                    "strokesJson" to GuessCodec.encodeStrokes(s.live),
                    "seconds" to seconds,
                    "createdAt" to System.currentTimeMillis()
                )
                // the write is confirmed by the server, not just the offline cache
                withTimeout(20_000) { firestore.collection("friendDrawings").add(data).await() }
            }.isSuccess
            _state.update { it.copy(busy = false, sent = ok, failed = !ok) }
        }
    }
}
