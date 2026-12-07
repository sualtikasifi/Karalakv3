package com.sualtikasifi.cizimhafiza.presentation.duel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.domain.model.Duel
import com.sualtikasifi.cizimhafiza.domain.model.DuelStatus
import com.sualtikasifi.cizimhafiza.domain.model.FriendRequest
import com.sualtikasifi.cizimhafiza.domain.repository.DuelRepository
import com.sualtikasifi.cizimhafiza.domain.repository.FriendRepository
import com.sualtikasifi.cizimhafiza.domain.repository.PublicBadge
import com.sualtikasifi.cizimhafiza.util.DuelHistoryEntry
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A finished duel seen from THIS player's side, whichever end of it they were on — read from the phone's own history. */
data class RecentDuel(private val entry: DuelHistoryEntry) {
    val id: String get() = entry.id
    val iAmChallenger: Boolean get() = entry.iAmChallenger
    val otherName: String get() = entry.otherName
    val myScore: Int get() = entry.myScore
    val otherScore: Int get() = entry.otherScore

    /** How many of [totalWords] each side actually guessed right — the "8/10" half of the story a bare score doesn't tell. */
    val myCorrectCount: Int get() = entry.myCorrect
    val otherCorrectCount: Int get() = entry.otherCorrect
    val totalWords: Int get() = entry.totalWords

    /** True/false for a win/loss for me, null for a tie. */
    val iWon: Boolean? get() = when {
        entry.myScore > entry.otherScore -> true
        entry.myScore < entry.otherScore -> false
        else -> null
    }

    /** The moment it finished — what "recent" is sorted on. */
    val finishedAt: Long get() = entry.finishedAt

    /** Only a result the challenger has not opened yet is "new"; the opponent played it themselves. */
    val isNew: Boolean get() = entry.iAmChallenger && !entry.seen
}

data class DuelListUiState(
    /** Challenges waiting for this player to play. */
    val incoming: List<Duel> = emptyList(),
    /** Friend requests waiting for an answer — shown alongside the challenges as "incoming". */
    val friendRequests: List<FriendRequest> = emptyList(),
    /** Challenges this player sent that nobody has played yet. */
    val pendingSent: List<Duel> = emptyList(),
    /** Finished duels from both directions, newest first. */
    val recent: List<RecentDuel> = emptyList(),
    /** True until the first snapshot of every source has arrived, so "empty" is never shown before it is known. */
    val isLoading: Boolean = true,
    val answeringRequestUid: String? = null
)

@HiltViewModel
class DuelListViewModel @Inject constructor(
    private val duelRepository: DuelRepository,
    private val friendRepository: FriendRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    /** The player's own username, shown on their bar of a result. */
    val myNickname: String get() = settingsRepository.nicknameOrDefault

    val myUid: String? get() = duelRepository.currentUid

    private val answeringUid = MutableStateFlow<String?>(null)

    /** This player's own ring and picture, as other players see them. */
    val myLevel: Int get() = settingsRepository.playerLevelNow()
    val myFrameId: String get() = settingsRepository.selectedAvatarFrameId.value
    val myAvatarSource: String get() = settingsRepository.avatarSource.value

    private val _badges = MutableStateFlow<Map<String, PublicBadge>>(emptyMap())
    /** Other players' published level, frame and picture — read from their profile, never guessed. Keyed by uid; a finished duel's other side by [recentKey]. */
    val badges: StateFlow<Map<String, PublicBadge>> = _badges.asStateFlow()

    init {
        // Duels this player answered on an older version have no on-phone copy yet; listening here copies them
        // in once (the repository archives whatever a snapshot carries). Nothing is shown from this stream.
        viewModelScope.launch { runCatching { duelRepository.settleWagers() } }
        viewModelScope.launch { duelRepository.history.collect { loadBadges(it) } }
        duelRepository.observeCompletedReceivedDuels().catch { com.sualtikasifi.cizimhafiza.util.NonFatal.report("DuelListViewModel", "listener failed", it) }.launchIn(viewModelScope)
    }

    // Finished duels come from the phone's own history; the server listeners below only feed that history
    // (see DuelRepositoryImpl) and drive the "waiting for you" and "waiting for them" lists.
    private val sources = combine(
        duelRepository.observeIncomingDuels().catch { emit(emptyList()) },
        duelRepository.observeSentDuels().catch { emit(emptyList()) },
        friendRepository.observeFriendRequests().catch { emit(emptyList()) },
        duelRepository.history
    ) { incoming, sent, requests, history ->
        DuelListUiState(
            incoming = incoming.filter { !it.isWager || System.currentTimeMillis() - it.stakeAtMillis < com.sualtikasifi.cizimhafiza.domain.model.StakeRules.ACCEPT_MILLIS },
            friendRequests = requests,
            pendingSent = sent.filter { it.status == DuelStatus.AWAITING_OPPONENT },
            recent = history.map { RecentDuel(it) }.sortedByDescending { it.finishedAt }.take(RECENT_LIMIT),
            isLoading = false
        )
    }

    val uiState: StateFlow<DuelListUiState> = combine(sources, answeringUid) { state, answering ->
        state.copy(answeringRequestUid = answering)
    }.stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5_000), initialValue = DuelListUiState())

    init {
        viewModelScope.launch {
            sources.collect { s ->
                loadPeople(s.incoming.map { it.challengerUid } + s.pendingSent.map { it.opponentUid } + s.friendRequests.map { it.uid })
            }
        }
    }

    private suspend fun loadBadges(history: List<DuelHistoryEntry>) {
        var friends: List<com.sualtikasifi.cizimhafiza.domain.model.Friend>? = null
        for (e in history.sortedByDescending { it.finishedAt }.take(RECENT_LIMIT)) {
            if (e.id in _badges.value) continue
            // Results saved before the other player's account was kept are matched to a friend by name — only when that is unambiguous.
            val uid = e.otherUid.ifBlank {
                val list = friends ?: runCatching { friendRepository.observeFriends().first() }.getOrDefault(emptyList()).also { friends = it }
                list.filter { it.nickname == e.otherName }.singleOrNull()?.uid.orEmpty()
            }
            if (uid.isBlank()) continue
            val badge = friendRepository.publicBadge(uid) ?: continue
            _badges.value = _badges.value + (recentKey(e.id) to badge) + (uid to badge)
        }
    }

    /** Reads the badges of everyone waiting in the lists (challengers, people challenged, friend requests) once each. */
    private suspend fun loadPeople(uids: List<String>) {
        for (uid in uids.filter { it.isNotBlank() }.distinct()) {
            if (uid in _badges.value) continue
            val badge = friendRepository.publicBadge(uid) ?: continue
            _badges.value = _badges.value + (uid to badge)
        }
    }

    /** Marks a completed sent duel as seen — call when its result card is opened. */
    fun markSeen(duelId: String) {
        duelRepository.markHistorySeen(duelId)
        viewModelScope.launch { runCatching { duelRepository.markSeenByChallenger(duelId) } }
    }

    /** Wagers (and only wagers) are taken on or turned down with a status; the plain duel keeps its old paths. */
    fun acceptWager(duel: Duel, onAccepted: () -> Unit, onFailed: (com.sualtikasifi.cizimhafiza.domain.model.StakeBlock) -> Unit) {
        viewModelScope.launch {
            duelRepository.acceptWager(duel)
                .onSuccess { onAccepted() }
                .onFailure { onFailed((it as? com.sualtikasifi.cizimhafiza.domain.model.StakeException)?.block ?: com.sualtikasifi.cizimhafiza.domain.model.StakeBlock.OFFLINE) }
        }
    }

    fun declineWager(duelId: String) {
        viewModelScope.launch { runCatching { duelRepository.declineWager(duelId) } }
    }

    fun deleteDuel(duelId: String) {
        viewModelScope.launch { runCatching { duelRepository.deleteDuel(duelId) } }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        if (answeringUid.value != null) return
        answeringUid.value = request.uid
        viewModelScope.launch {
            friendRepository.acceptFriendRequest(request, settingsRepository.nicknameOrDefault)
            answeringUid.value = null
        }
    }

    fun declineFriendRequest(request: FriendRequest) {
        if (answeringUid.value != null) return
        answeringUid.value = request.uid
        viewModelScope.launch {
            friendRepository.declineFriendRequest(request.uid)
            answeringUid.value = null
        }
    }

    private companion object {
        const val RECENT_LIMIT = 20

        /** The badge map's key for the other side of a finished duel. */
        fun recentKey(duelId: String) = "recent:$duelId"
    }
}
