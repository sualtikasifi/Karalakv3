package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Intent
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.Query
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import com.sualtikasifi.cizimhafiza.util.GuessCodec
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** A drawing a friend sent from the friend link (karalak.com/c/): the studio's "Arkadaşlarım" tab. */
data class FriendDrawing(
    val id: String,
    val word: String,
    val author: String,
    val seconds: Int,
    val createdAt: Long,
    val seen: Boolean,
    val strokes: List<DrawingStroke>
)

/** The prefix of the id a friend's drawing gets in the video's project. */
internal const val FRIEND_DRAWING_PREFIX = "arkadas-"

/** The friend link, with the word it asks for when one is given ("tavus kuşu" → …/c/?w=tavus%20ku%C5%9Fu). */
fun friendLink(word: String): String {
    val w = word.trim().take(40)
    return if (w.isEmpty()) "https://karalak.com/c/" else "https://karalak.com/c/?w=" + java.net.URLEncoder.encode(w, "UTF-8").replace("+", "%20")
}

fun StudioViewModel.setFriendWord(text: String) = updateReal { it.copy(friendWord = text.take(40)) }

/** Shows the "Arkadaşlarım" tab; the first time it opens it reads what friends sent. */
fun StudioViewModel.setRealFriendTab() {
    updateReal { it.copy(friendTab = true, drawTab = false, ownTab = false, doodleTab = false) }
    if (_state.value.real.friends.isEmpty() && !_state.value.real.friendsBusy) refreshFriends()
}

fun StudioViewModel.refreshFriends() {
    if (_state.value.real.friendsBusy) return
    updateReal { it.copy(friendsBusy = true, friendsError = null) }
    viewModelScope.launch {
        val read = runCatching {
            firestore.collection("friendDrawings").orderBy("createdAt", Query.Direction.DESCENDING).limit(60).get().await().documents.mapNotNull { d ->
                val strokes = GuessCodec.decodeStrokes(d.getString("strokesJson").orEmpty())
                if (strokes.isEmpty()) return@mapNotNull null
                FriendDrawing(
                    id = d.id,
                    word = d.getString("word").orEmpty(),
                    author = d.getString("author").orEmpty(),
                    seconds = (d.getLong("seconds") ?: 0L).toInt(),
                    createdAt = d.getLong("createdAt") ?: 0L,
                    seen = d.getLong("seenAtMillis") != null,
                    strokes = strokes
                )
            }
        }
        read.onSuccess { list -> updateReal { it.copy(friends = list, friendsBusy = false) } }
            .onFailure { e -> updateReal { it.copy(friendsBusy = false, friendsError = "Okunamadı: " + (e.message ?: "bağlantı hatası")) } }
    }
}

/** Puts a friend's drawing in the video (or takes it out again) and marks it seen. */
fun StudioViewModel.toggleFriendDrawing(item: FriendDrawing) {
    toggleReveal(RecentDrawing(FRIEND_DRAWING_PREFIX + item.id, item.word, item.seconds.coerceIn(1, 99), item.author, 0, "", item.strokes))
    if (!item.seen) {
        updateReal { r -> r.copy(friends = r.friends.map { if (it.id == item.id) it.copy(seen = true) else it }) }
        viewModelScope.launch { runCatching { firestore.collection("friendDrawings").document(item.id).update("seenAtMillis", System.currentTimeMillis()).await() } }
    }
}

fun StudioViewModel.deleteFriendDrawing(id: String) {
    updateReal { r -> r.copy(friends = r.friends.filterNot { it.id == id }) }
    viewModelScope.launch { runCatching { firestore.collection("friendDrawings").document(id).delete().await() } }
}

/** Opens the phone's share sheet with the friend link. */
fun StudioViewModel.shareFriendLink(word: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, (if (word.isBlank()) "Karalak'ta benim için bir şey çizer misin? " else "Karalak'ta benim için “${word.trim()}” çizer misin? ") + friendLink(word))
    }
    context.startActivity(Intent.createChooser(send, "Bağlantıyı gönder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
