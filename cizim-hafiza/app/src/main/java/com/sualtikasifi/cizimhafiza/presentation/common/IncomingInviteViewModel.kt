package com.sualtikasifi.cizimhafiza.presentation.common

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.domain.model.MatchInvite
import com.sualtikasifi.cizimhafiza.domain.repository.FriendRepository
import com.sualtikasifi.cizimhafiza.domain.repository.OnlineGameRepository
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class IncomingInviteUiState(
    val invite: MatchInvite? = null,
    val isResponding: Boolean = false,
    val navigateToWaitingRoomCode: String? = null
)

/**
 * Owns the app-wide "someone invited you to a match" banner — a single
 * instance is created once, scoped to CizimHafizaNavGraph (see hiltViewModel()
 * there), so it keeps listening for invites and can show the banner over
 * whatever screen the player is currently on, not just while the Friends
 * screen is open.
 */
@HiltViewModel
class IncomingInviteViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val friendRepository: FriendRepository,
    private val onlineGameRepository: OnlineGameRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(IncomingInviteUiState())
    val uiState: StateFlow<IncomingInviteUiState> = _uiState.asStateFlow()

    private var pendingInvites: List<MatchInvite> = emptyList()
    private var dismissJob: Job? = null

    // Invites the banner has already shown (kept across app starts): an invite stays in Firestore until it is answered,
    // so without this the same banner came back every time the app was opened.
    private val prefs = context.getSharedPreferences("invite_banner", Context.MODE_PRIVATE)
    private val shownIds: MutableSet<String> = prefs.getStringSet("shown", emptySet())!!.toMutableSet()

    init {
        viewModelScope.launch {
            // The listener is started again whenever it ends or fails (e.g. it began before the sign-in was ready),
            // otherwise a single early failure left the banner dead until the next app start.
            while (true) {
                runCatching {
                    friendRepository.observeIncomingInvites().collect { invites ->
                        pendingInvites = invites
                        if (_uiState.value.invite == null) showNext()
                    }
                }.onFailure { com.sualtikasifi.cizimhafiza.util.NonFatal.report("IncomingInviteViewModel", "listener failed", it) }
                delay(3_000)
            }
        }
    }

    /** Puts the next invite that was not shown yet (and is still fresh) on screen for [SHOW_MILLIS], then slides it away. */
    private fun showNext() {
        val now = System.currentTimeMillis()
        val next = pendingInvites.firstOrNull { it.id !in shownIds && (it.sentAtMillis <= 0L || now - it.sentAtMillis < FRESH_MILLIS) } ?: return
        shownIds.add(next.id)
        prefs.edit().putStringSet("shown", shownIds.toList().takeLast(60).toSet()).apply()
        _uiState.update { it.copy(invite = next) }
        dismissJob?.cancel()
        dismissJob = viewModelScope.launch {
            delay(SHOW_MILLIS)
            // No answer: the banner leaves by itself; the invite is left alone in Firestore.
            if (_uiState.value.invite?.id == next.id && !_uiState.value.isResponding) {
                _uiState.update { it.copy(invite = null) }
                delay(400)
                showNext()
            }
        }
    }

    fun accept() {
        val invite = _uiState.value.invite ?: return
        if (_uiState.value.isResponding) return
        val nickname = settingsRepository.nicknameOrDefault
        dismissJob?.cancel()
        _uiState.update { it.copy(isResponding = true) }
        viewModelScope.launch {
            val result = onlineGameRepository.joinRoom(invite.roomCode, nickname)
            // Best-effort cleanup — must not crash on a network blip right
            // between successfully joining and reporting that back below.
            runCatching { friendRepository.consumeInvite(invite.id) }
            result.onSuccess {
                _uiState.update { it.copy(isResponding = false, invite = null, navigateToWaitingRoomCode = invite.roomCode) }
            }.onFailure {
                _uiState.update { it.copy(isResponding = false, invite = null) }
            }
        }
    }

    fun decline() {
        val invite = _uiState.value.invite ?: return
        dismissJob?.cancel()
        _uiState.update { it.copy(invite = null) }
        // declineInvite (not consumeInvite) also starts a cooldown so this
        // sender can't immediately re-invite — see FriendRepository.
        viewModelScope.launch { friendRepository.declineInvite(invite) }
    }

    fun onNavigatedToWaitingRoom() = _uiState.update { it.copy(navigateToWaitingRoomCode = null) }

    private companion object {
        const val SHOW_MILLIS = 10_000L
        const val FRESH_MILLIS = 10 * 60_000L
    }
}
