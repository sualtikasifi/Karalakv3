package com.sualtikasifi.cizimhafiza.presentation.reports

import com.sualtikasifi.cizimhafiza.domain.model.GhostRuns
import com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.domain.model.DetectorEvent
import com.sualtikasifi.cizimhafiza.domain.model.BugReportEntry
import com.sualtikasifi.cizimhafiza.domain.model.DrawingReport
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.domain.model.Moderation
import com.sualtikasifi.cizimhafiza.domain.model.PendingDailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.PendingRun
import com.sualtikasifi.cizimhafiza.domain.model.ReviewerIdentity
import com.sualtikasifi.cizimhafiza.domain.model.RunPage
import com.sualtikasifi.cizimhafiza.domain.model.WrittenWordDetector
import com.sualtikasifi.cizimhafiza.domain.repository.BugReportRepository
import com.sualtikasifi.cizimhafiza.domain.repository.DetectorEventRepository
import com.sualtikasifi.cizimhafiza.domain.repository.GlobalLeagueRepository
import com.sualtikasifi.cizimhafiza.domain.repository.DrawingReportRepository
import com.sualtikasifi.cizimhafiza.domain.repository.ModerationRepository
import com.sualtikasifi.cizimhafiza.domain.repository.XpEvent
import com.sualtikasifi.cizimhafiza.domain.repository.XpEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * One report as the review screen shows it: the report itself, the drawing
 * decoded back into strokes, and what the detector made of it.
 */
/** A penalty the reviewer has started but not yet given its reason: a queued round ([run]) or a daily attempt ([daily]). */
data class RejectPrompt(
    val run: PendingRun? = null,
    val daily: PendingDailyChallenge? = null,
    val report: ReportedDrawing? = null,
    /** Started by an up-swipe on the deck: the card is already off the deck, and [onCancel] puts it back. */
    val fromSwipe: Boolean = false,
    val onCancel: () -> Unit = {}
)

data class ReportedDrawing(
    val report: DrawingReport,
    val strokes: List<DrawingStroke>,
    /**
     * [WrittenWordDetector]'s own score for this drawing, 0..1.
     *
     * Shown next to a human's verdict on purpose. A drawing somebody
     * reported as written that the detector scored low is exactly the case
     * worth looking at — it is the only way to find out where the thresholds
     * sit against real handwriting rather than the synthesised kind they
     * were calibrated on.
     */
    val writingScore: Float
)

/** One refused round, with its sample drawing decoded. */
data class RefusedRound(
    val event: DetectorEvent,
    val strokes: List<DrawingStroke>
)

/** Which section of the inbox is on screen. */
/** What a swipe on the review card means (see SwipeQueue). */
enum class SwipeAction { Approve, Dismiss, Reject }

enum class ReportsTab { Dashboard, Assistant, Tools, Studio, Queue, Pool, Feedback, Reports, Detector, League, XpEvent, DailyChallenge, Stats, Funnel, Coupons, Locks, Runes, TitleNudge, Update, PlayerReports, Players, Economy, EconWatch, Announce, Push, Jobs, Alerts, Audit, ApiKeys, PlayReviews, Vitals, Growth }

/**
 * One scrolling list of runs — the queue or the pool — and where it is up to.
 *
 * Paged rather than fetched whole: a row costs a second read for a document
 * holding ten drawings, so a screen that loaded everything up front spent
 * megabytes on rows nobody scrolled to.
 */
data class RunList(
    val runs: List<PendingRun> = emptyList(),
    val cursor: Long? = null,
    val endReached: Boolean = false,
    val loading: Boolean = false,
    /** True only before the first page has ever arrived. */
    val neverLoaded: Boolean = true,
    val failed: Boolean = false
) {
    fun appending(page: RunPage): RunList {
        val fresh = page.runs.filterNot { new -> runs.any { it.id == new.id } }
        val advanced = page.nextCursor != null && page.nextCursor != cursor
        return copy(
            runs = runs + fresh,
            cursor = page.nextCursor ?: cursor,
            // A page that added no row AND did not move the cursor cannot be
            // followed by a different one — a run stored without a createdAt
            // would otherwise leave the list asking for the same page
            // forever. Treat it as the end.
            endReached = page.endReached || (fresh.isEmpty() && !advanced),
            loading = false,
            neverLoaded = false,
            failed = false
        )
    }
}

data class DrawingReportsUiState(
    // Opens on the queue: it is the section with work waiting in it, and a
    // round sitting unreviewed is a round nobody can be matched against.
    val tab: ReportsTab = ReportsTab.Dashboard,
    val queue: RunList = RunList(),
    /** How many rounds wait in the queue in all (the badge's figure; [queue] only holds the pages read so far); null until counted. */
    val queueTotal: Long? = null,
    /** The pool's passive rounds (every round that is not switched on), and — read on its own, the first time it is asked for — the active ones. */
    val pool: RunList = RunList(),
    val poolActive: RunList = RunList(),
    /** How many rounds the pool holds in all and how many are on (the tab labels' figures); null until counted. */
    val poolTotal: Long? = null,
    val poolActiveTotal: Long? = null,
    /** Which of the two the Havuz tab is showing. */
    val poolShowsActive: Boolean = false,
    /** The row a decision is currently running for — its buttons go quiet. */
    val decidingId: String? = null,
    /** The run whose name is being edited, or null while no dialog is open. */
    val renaming: PendingRun? = null,
    /**
     * A decision that did not go through.
     *
     * Deliberately separate from a load failure. It used to share one flag,
     * and since a load failure replaces the whole list with an error message,
     * one refused write made every row on the screen appear to vanish — which
     * reads as "my rounds were deleted" rather than "that tap did nothing".
     */
    val decisionFailed: Boolean = false,
    /** What Firestore actually said — the difference between a diagnosis and a guess. */
    val decisionError: String? = null,
    /** Who this device is to the rules, so a refusal can be read rather than guessed at. */
    val identity: ReviewerIdentity? = null,
    val feedback: List<BugReportEntry> = emptyList(),
    val feedbackLoading: Boolean = false,
    val feedbackLoaded: Boolean = false,
    val feedbackFailed: Boolean = false,
    /** How many feedback reports there are in all, null until counted. */
    val feedbackTotal: Long? = null,
    /** The reports picked for a bulk action (a long press starts picking). */
    val feedbackSelection: Set<String> = emptySet(),
    val reports: List<ReportedDrawing> = emptyList(),
    /** The report whose verdict is being written right now (buttons off meanwhile). */
    val decidingReportId: String? = null,
    /** The drawing reports picked for a bulk "haksız" (a long press starts picking). */
    val reportSelection: Set<String> = emptySet(),
    val refusals: List<RefusedRound> = emptyList(),
    val evidenceLoading: Boolean = false,
    val evidenceLoaded: Boolean = false,
    /** Which of the two lists could not be read: a failed read must show as a failure, never as an empty list. */
    val reportsFailed: Boolean = false,
    val detectorFailed: Boolean = false,
    /** The cosmetic currently set as this month's league prize, if any. */
    val weekRewardId: String? = null,
    val leagueLoading: Boolean = false,
    val leagueLoaded: Boolean = false,
    val leagueFailed: Boolean = false,
    /** The currently running (or last-seen) app-wide XP event, if any. */
    val xpEvent: XpEvent? = null,
    val xpEventLoading: Boolean = false,
    val xpEventLoaded: Boolean = false,
    val xpEventFailed: Boolean = false,
    // --- Günlük Meydan Okuma review — see ModerationRepository's daily-challenge methods. ---
    val dailyChallengeQueue: List<PendingDailyChallenge> = emptyList(),
    val dailyChallengeLoading: Boolean = false,
    val dailyChallengeLoaded: Boolean = false,
    val dailyChallengeFailed: Boolean = false,
    /** The row a daily-challenge decision is running for — separate from [decidingId], which is Queue/Pool's own. */
    val decidingDailyChallengeId: String? = null,
    /** Decisions made from the swipe deck this session, and how many of them were refused. */
    val swipeDone: Int = 0,
    val swipeFailures: Int = 0,
    /** Swipe-deck runs whose last write was refused and that have not been decided again since. */
    val swipeFailedIds: Set<String> = emptySet()
) {
    /**
     * The queue's rounds in the order they are worked through: rooms played with a friend first, then everything else, each
     * group oldest first. The paged list holds them in the order they were read, so the order is made here.
     */
    fun queueOrdered(): List<PendingRun> = queue.runs.sortedWith(
        compareBy<PendingRun>({ if (it.source == GhostRuns.SOURCE_ROOM) 0 else 1 }, { it.createdAtMillis })
    )

    /** The deck, in priority order: reports first, then daily attempts, then rooms played with a friend, then the rest; each oldest first. */
    fun queueCards(): List<QueueCard> =
        reports.sortedBy { it.report.submittedAtMillis }.map { QueueCard.of(it) } +
            dailyChallengeQueue.sortedBy { it.createdAtMillis }.map { QueueCard.of(it) } +
            queueOrdered().map { QueueCard.of(it) }

    /** Everything that waits in the one queue: reports, daily attempts and rounds. */
    fun queueRowCount(): Int = reports.size + dailyChallengeQueue.size + queue.runs.size

    /** The badge on the Kuyruk tab: the rounds counted on the server (the list only holds the pages read so far) plus the reports and daily attempts. */
    fun queueBadge(): Int = ((queueTotal ?: queue.runs.size.toLong()) + reports.size + dailyChallengeQueue.size).toInt()

    fun listFor(tab: ReportsTab): RunList? = when (tab) {
        ReportsTab.Queue -> queue
        ReportsTab.Pool -> if (poolShowsActive) poolActive else pool
        else -> null
    }
}

/**
 * The reviewer's inbox: the approval queue, the live pool, player reports and
 * the detector's own refusals.
 *
 * Each section loads only when it is opened, and only three runs at a time.
 * Loading all four up front cost several megabytes of Firestore reads every
 * time the screen was opened, nearly all of it for rows never looked at.
 */
@HiltViewModel
class DrawingReportsViewModel @Inject constructor(
    private val drawingReportRepository: DrawingReportRepository,
    private val detectorEventRepository: DetectorEventRepository,
    private val moderationRepository: ModerationRepository,
    private val bugReportRepository: BugReportRepository,
    private val globalLeagueRepository: GlobalLeagueRepository,
    private val xpEventRepository: XpEventRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DrawingReportsUiState())
    val uiState: StateFlow<DrawingReportsUiState> = _uiState.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }

    init {
        _uiState.value = _uiState.value.copy(identity = moderationRepository.identity())
        loadMore(ReportsTab.Queue)
        loadQueueTotal()
        // the queue is one list: its reports and daily attempts are read along with the rounds
        loadRoomRuns()
        loadEvidence()
        loadDailyChallengeQueue()
    }

    /** Reads the rounds played in a room and puts them into the queue list, so they come before the quick-match ones whatever page the list is on. */
    private fun loadRoomRuns() {
        viewModelScope.launch {
            moderationRepository.pendingRoomRuns().onSuccess { rooms ->
                _uiState.value = _uiState.value.let { s ->
                    val have = s.queue.runs.mapTo(HashSet()) { it.id }
                    s.copy(queue = s.queue.copy(runs = s.queue.runs + rooms.filter { it.id !in have }))
                }
            }
        }
    }

    /** Looks at who this phone is signed in as again (after signing in elsewhere, or the e-mail address was verified). */
    fun recheckIdentity() {
        _uiState.value = _uiState.value.copy(identity = moderationRepository.identity())
    }

    /** Counts the whole queue (one aggregate read), for the badge. */
    private fun loadQueueTotal() {
        viewModelScope.launch {
            moderationRepository.pendingRunCount().onSuccess { n -> _uiState.value = _uiState.value.copy(queueTotal = n) }
        }
    }

    /** The badge's figure after a decision moved a round into or out of the queue list, [delta] being +1, 0 or -1. */
    private fun DrawingReportsUiState.queueTotalAfter(delta: Int): Long? = queueTotal?.plus(delta)?.coerceAtLeast(0L)

    fun selectTab(tab: ReportsTab) {
        _uiState.value = _uiState.value.copy(tab = tab, decisionFailed = false)
        when (tab) {
            ReportsTab.Queue, ReportsTab.Pool -> {
                if (tab == ReportsTab.Queue) {
                    if (!_uiState.value.evidenceLoaded && !_uiState.value.evidenceLoading) loadEvidence()
                    if (!_uiState.value.dailyChallengeLoaded && !_uiState.value.dailyChallengeLoading) loadDailyChallengeQueue()
                }
                if (_uiState.value.listFor(tab)?.neverLoaded == true) loadMore(tab)
                if (tab == ReportsTab.Pool && _uiState.value.poolTotal == null) loadPoolCounts()
            }
            ReportsTab.Feedback -> if (!_uiState.value.feedbackLoaded) loadFeedback()
            ReportsTab.League -> if (!_uiState.value.leagueLoaded) loadLeagueConfig()
            ReportsTab.XpEvent -> loadXpEvent()
            ReportsTab.Stats, ReportsTab.Funnel, ReportsTab.Coupons, ReportsTab.Locks, ReportsTab.Runes, ReportsTab.TitleNudge, ReportsTab.Update,
            ReportsTab.PlayerReports, ReportsTab.Players, ReportsTab.Economy, ReportsTab.EconWatch, ReportsTab.Announce, ReportsTab.Push, ReportsTab.Jobs, ReportsTab.Alerts, ReportsTab.Audit, ReportsTab.ApiKeys,
            ReportsTab.PlayReviews, ReportsTab.Vitals, ReportsTab.Growth,
            ReportsTab.Dashboard, ReportsTab.Assistant, ReportsTab.Tools, ReportsTab.Studio -> Unit // these panels load themselves
            ReportsTab.DailyChallenge -> if (!_uiState.value.dailyChallengeLoaded) loadDailyChallengeQueue()
            else -> if (!_uiState.value.evidenceLoaded) loadEvidence()
        }
    }

    /**
     * Reads which cosmetic is currently set as the week's prize.
     *
     * Taken from the published table rather than the config document: the
     * table is what players actually see, so showing anything else here
     * would be showing the panel a value nobody is playing for. It lags a
     * config change by up to one rebuild, which is why [setWeekReward]
     * reports the pending state rather than re-reading.
     */
    private fun loadLeagueConfig() {
        _uiState.value = _uiState.value.copy(leagueLoading = true, leagueFailed = false)
        viewModelScope.launch {
            globalLeagueRepository.table(forceRefresh = true)
                .onSuccess { table ->
                    _uiState.value = _uiState.value.copy(
                        weekRewardId = table.rewardId,
                        leagueLoading = false,
                        leagueLoaded = true
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(leagueLoading = false, leagueFailed = true)
                }
        }
    }

    /**
     * Sets the prize for the weeks from here on.
     *
     * The published table keeps the old value until the scheduled function
     * next rebuilds it (up to an hour), so the panel shows the new pick
     * immediately and says so — a picker that appeared to ignore the tap for
     * an hour would be indistinguishable from a broken one.
     */
    fun setWeekReward(rewardId: String) {
        _uiState.value = _uiState.value.copy(leagueLoading = true, leagueFailed = false)
        viewModelScope.launch {
            globalLeagueRepository.setWeekReward(rewardId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(weekRewardId = rewardId, leagueLoading = false)
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(leagueLoading = false, leagueFailed = true)
                }
        }
    }

    /** Always re-reads (not gated on a "loaded" flag) — an event could have expired since last opened. */
    private fun loadXpEvent() {
        _uiState.value = _uiState.value.copy(xpEventLoading = true, xpEventFailed = false)
        viewModelScope.launch {
            xpEventRepository.current()
                .onSuccess {
                    _uiState.value = _uiState.value.copy(xpEvent = it, xpEventLoading = false, xpEventLoaded = true)
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(xpEventLoading = false, xpEventFailed = true)
                }
        }
    }

    /** Starts (or replaces) the live XP event at [multiplier] (1.3 = 30 percent more, 2.0 = double) for [durationMillis] from now. */
    fun startXpEvent(multiplier: Double, durationMillis: Long, label: String?) {
        _uiState.value = _uiState.value.copy(xpEventLoading = true, xpEventFailed = false)
        viewModelScope.launch {
            xpEventRepository.startEvent(multiplier = multiplier, durationMillis = durationMillis, label = label)
                .onSuccess { loadXpEvent() }
                .onFailure { _uiState.value = _uiState.value.copy(xpEventLoading = false, xpEventFailed = true) }
        }
    }

    /** Ends the running event immediately, before its own expiry. */
    fun stopXpEvent() {
        _uiState.value = _uiState.value.copy(xpEventLoading = true, xpEventFailed = false)
        viewModelScope.launch {
            xpEventRepository.stopEvent()
                .onSuccess { loadXpEvent() }
                .onFailure { _uiState.value = _uiState.value.copy(xpEventLoading = false, xpEventFailed = true) }
        }
    }

    /** Throws the current section away and reads it again from the top. */
    fun refresh() {
        when (val tab = _uiState.value.tab) {
            ReportsTab.Queue -> {
                _uiState.value = _uiState.value.copy(queue = RunList(), evidenceLoaded = false, dailyChallengeLoaded = false)
                loadMore(tab)
                loadQueueTotal()
                loadRoomRuns()
                loadEvidence()
                loadDailyChallengeQueue()
            }
            ReportsTab.Pool -> {
                _uiState.value = if (_uiState.value.poolShowsActive) _uiState.value.copy(poolActive = RunList()) else _uiState.value.copy(pool = RunList())
                loadMore(tab)
                loadPoolCounts()
            }
            ReportsTab.Feedback -> {
                _uiState.value = _uiState.value.copy(feedbackLoaded = false)
                loadFeedback()
            }
            ReportsTab.XpEvent -> loadXpEvent()
            ReportsTab.DailyChallenge -> {
                _uiState.value = _uiState.value.copy(dailyChallengeLoaded = false)
                loadDailyChallengeQueue()
            }
            ReportsTab.League -> loadLeagueConfig()
            else -> {
                _uiState.value = _uiState.value.copy(evidenceLoaded = false)
                loadEvidence()
            }
        }
    }

    /**
     * Reads the next page of a run list.
     *
     * Called from the list itself when the reviewer reaches the last row, so
     * scrolling is what pays for the next three rows and nothing else does.
     */
    fun loadMore(tab: ReportsTab) {
        val current = _uiState.value.listFor(tab) ?: return
        if (current.loading || current.endReached) return
        // which pool list this read is for is fixed now: the reviewer may switch lists while it runs
        val showsActive = _uiState.value.poolShowsActive
        update(tab) { it.copy(loading = true) }
        viewModelScope.launch {
            val result = when (tab) {
                ReportsTab.Pool ->
                    moderationRepository.poolRuns(Moderation.POOL_PAGE_SIZE, current.cursor, active = showsActive)
                else ->
                    moderationRepository.pendingRuns(Moderation.REVIEW_PAGE_SIZE, current.cursor)
            }
            val apply = { list: RunList ->
                result.fold(
                    onSuccess = { list.appending(it) },
                    onFailure = { list.copy(loading = false, neverLoaded = false, failed = true) }
                )
            }
            _uiState.value = _uiState.value.let { s ->
                when {
                    tab != ReportsTab.Pool -> s.copy(queue = apply(s.queue))
                    showsActive -> s.copy(poolActive = apply(s.poolActive))
                    else -> s.copy(pool = apply(s.pool))
                }
            }
        }
    }

    /** Counts the pool (two aggregate reads); after that the figures follow each decision locally, see [poolCountsAfter]. */
    private fun loadPoolCounts() {
        viewModelScope.launch {
            moderationRepository.poolCounts().onSuccess { c ->
                _uiState.value = _uiState.value.copy(poolTotal = c.total, poolActiveTotal = c.active)
            }
        }
    }

    /** The tab figures after a decision moved a round [totalDelta] in or out of the pool and switched [activeDelta] rounds on (or off). */
    private fun DrawingReportsUiState.poolCountsAfter(totalDelta: Int, activeDelta: Int): DrawingReportsUiState =
        if (poolTotal == null || poolActiveTotal == null) this
        else copy(
            poolTotal = (poolTotal + totalDelta).coerceAtLeast(0L),
            poolActiveTotal = (poolActiveTotal + activeDelta).coerceAtLeast(0L)
        )

    /** Switches the Havuz tab between the passive and the active rounds; a list is read the first time it is shown, then kept. */
    fun showPool(active: Boolean) {
        if (_uiState.value.poolShowsActive == active) return
        _uiState.value = _uiState.value.copy(poolShowsActive = active, decisionFailed = false)
        if (_uiState.value.listFor(ReportsTab.Pool)?.neverLoaded == true) loadMore(ReportsTab.Pool)
    }

    /**
     * Switches a pool round on or off for Hızlı Eşleş. The row moves to the other list in place (no reload), so a
     * reviewer can go through the passive rounds one after another.
     */
    fun setActive(run: PendingRun, active: Boolean) {
        if (_uiState.value.decidingId != null) return
        _uiState.value = _uiState.value.copy(decidingId = run.id, decisionFailed = false, decisionError = null)
        viewModelScope.launch {
            val result = moderationRepository.setRunActive(run.id, active)
            val state = _uiState.value
            if (result.isFailure) {
                _uiState.value = state.copy(decidingId = null, decisionFailed = true, decisionError = result.exceptionOrNull()?.describe())
                return@launch
            }
            val moved = run.copy(active = active)
            val without = { list: RunList -> list.copy(runs = list.runs.filterNot { it.id == run.id }) }
            // the other list takes it at the right place by date, but only if it has been read: otherwise it is read when opened
            val into = { list: RunList ->
                if (list.neverLoaded || list.runs.any { it.id == run.id }) list
                else list.copy(runs = (list.runs + moved).sortedByDescending { it.createdAtMillis })
            }
            _uiState.value = state.copy(
                pool = if (active) without(state.pool) else into(state.pool),
                poolActive = if (active) into(state.poolActive) else without(state.poolActive),
                decidingId = null
            ).poolCountsAfter(0, if (active) 1 else -1)
        }
    }

    /**
     * Marks one report seen from the panel. Updated in place rather than by
     * re-running [loadFeedback]: a full reload would cost another
     * [FEEDBACK_SHOWN]-document read for a change to a single field the
     * panel already knows. A refused write raises the banner, never nothing.
     */
    fun markSeen(reportId: String) {
        viewModelScope.launch {
            bugReportRepository.markSeen(reportId)
                .onSuccess { markSeenLocally(setOf(reportId)) }
                .onFailure { e -> failDecision(e) }
        }
    }

    private fun markSeenLocally(ids: Set<String>) {
        val now = System.currentTimeMillis()
        _uiState.value = _uiState.value.copy(
            feedback = _uiState.value.feedback.map { entry ->
                if (entry.report.id in ids) entry.copy(report = entry.report.copy(seenAtMillis = now)) else entry
            }
        )
    }

    /** Removes one report from the panel's inbox: updated in place (same reasoning as [markSeen]), audited, and a refusal is shown. */
    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            bugReportRepository.deleteReportsAudited(listOf(reportId))
                .onSuccess { removeFeedbackLocally(setOf(reportId)) }
                .onFailure { e -> failDecision(e) }
        }
    }

    private fun removeFeedbackLocally(ids: Set<String>) {
        val s0 = _uiState.value
        _uiState.value = s0.copy(
            feedback = s0.feedback.filterNot { it.report.id in ids },
            feedbackTotal = s0.feedbackTotal?.minus(ids.size)?.coerceAtLeast(0L),
            feedbackSelection = s0.feedbackSelection - ids
        )
    }

    // ---- picking several feedback reports

    fun toggleFeedbackSelect(id: String) {
        val sel = _uiState.value.feedbackSelection
        _uiState.value = _uiState.value.copy(feedbackSelection = if (id in sel) sel - id else sel + id)
    }
    fun selectAllFeedback() { _uiState.value = _uiState.value.copy(feedbackSelection = _uiState.value.feedback.map { it.report.id }.toSet()) }
    fun clearFeedbackSelection() { _uiState.value = _uiState.value.copy(feedbackSelection = emptySet()) }

    /** Marks every picked report seen in one write. */
    fun markSelectedFeedbackSeen() {
        val ids = _uiState.value.feedbackSelection
        if (ids.isEmpty()) return
        viewModelScope.launch {
            bugReportRepository.markSeenMany(ids.toList())
                .onSuccess { markSeenLocally(ids); clearFeedbackSelection() }
                .onFailure { e -> failDecision(e) }
        }
    }

    /** Deletes every picked report (the screen asks first), audited in the same write. */
    fun deleteSelectedFeedback() {
        val ids = _uiState.value.feedbackSelection
        if (ids.isEmpty()) return
        viewModelScope.launch {
            bugReportRepository.deleteReportsAudited(ids.toList())
                .onSuccess { removeFeedbackLocally(ids) }
                .onFailure { e -> failDecision(e) }
        }
    }

    /** Picks or drops a whole card of the inbox (a report and its look-alikes) with one long press. */
    fun toggleFeedbackGroup(ids: Set<String>) {
        val sel = _uiState.value.feedbackSelection
        _uiState.value = _uiState.value.copy(feedbackSelection = if (sel.containsAll(ids)) sel - ids else sel + ids)
    }

    /** Marks a card's reports seen: those not seen yet, in one write. */
    fun markFeedbackSeen(ids: Set<String>) {
        val unseen = _uiState.value.feedback.filter { it.report.id in ids && !it.report.isSeen }.map { it.report.id }
        if (unseen.isEmpty()) return
        viewModelScope.launch {
            bugReportRepository.markSeenMany(unseen)
                .onSuccess { markSeenLocally(unseen.toSet()) }
                .onFailure { e -> failDecision(e) }
        }
    }

    /** Deletes a card's reports, a report and its look-alikes (the screen asks first), audited in the same write. */
    fun deleteFeedback(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            bugReportRepository.deleteReportsAudited(ids.toList())
                .onSuccess { removeFeedbackLocally(ids) }
                .onFailure { e -> failDecision(e) }
        }
    }

    // ---- picking several drawing reports

    fun toggleReportSelect(id: String) {
        val sel = _uiState.value.reportSelection
        _uiState.value = _uiState.value.copy(reportSelection = if (id in sel) sel - id else sel + id)
    }
    fun selectAllReports() { _uiState.value = _uiState.value.copy(reportSelection = _uiState.value.reports.map { it.report.id }.toSet()) }
    fun clearReportSelection() { _uiState.value = _uiState.value.copy(reportSelection = emptySet()) }

    /**
     * Throws every picked report out as unfounded in one write. Only this, never "uphold": punishing a drawer is decided one
     * report at a time, looking at the drawing.
     */
    fun dismissSelectedReports() {
        val ids = _uiState.value.reportSelection
        if (ids.isEmpty() || _uiState.value.decidingReportId != null) return
        _uiState.value = _uiState.value.copy(decidingReportId = "bulk", decisionFailed = false, decisionError = null)
        viewModelScope.launch {
            moderationRepository.dismissReports(ids.toList())
                .onSuccess {
                    val s0 = _uiState.value
                    _uiState.value = s0.copy(reports = s0.reports.filterNot { it.report.id in ids }, reportSelection = emptySet(), decidingReportId = null)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(decidingReportId = null, decisionFailed = true, decisionError = e.describe())
                }
        }
    }

    /** Clears EVERY feedback report there is, in pages of 400, not only the ones the panel has loaded. */
    fun deleteAllFeedback() {
        viewModelScope.launch {
            bugReportRepository.deleteAllReports()
                .onSuccess { _uiState.value = _uiState.value.copy(feedback = emptyList(), feedbackTotal = 0L) }
                .onFailure { e -> failDecision(e) }
        }
    }

    /** Shows a refused write on the banner above the lists. */
    private fun failDecision(e: Throwable) {
        _uiState.value = _uiState.value.copy(decisionFailed = true, decisionError = e.describe())
    }

    private fun loadFeedback() {
        if (_uiState.value.feedbackLoading) return
        _uiState.value = _uiState.value.copy(feedbackLoading = true)
        viewModelScope.launch {
            val result = bugReportRepository.allReports(FEEDBACK_SHOWN)
            val total = bugReportRepository.reportCount().getOrNull()
            _uiState.value = _uiState.value.copy(
                feedback = result.getOrNull().orEmpty(),
                feedbackTotal = total ?: result.getOrNull()?.size?.toLong(),
                feedbackLoading = false,
                feedbackLoaded = true,
                feedbackFailed = result.isFailure
            )
        }
    }

    private fun loadEvidence() {
        if (_uiState.value.evidenceLoading) return
        _uiState.value = _uiState.value.copy(evidenceLoading = true)
        viewModelScope.launch {
            // These two together: the point of the pair is to compare them —
            // a human's verdict against the detector's — so loading them apart
            // would only mean two waits to see one picture.
            val reports = drawingReportRepository.recentReports(REPORTS_SHOWN)
            val refusals = detectorEventRepository.recentEvents(REPORTS_SHOWN)
            val before = _uiState.value
            _uiState.value = before.copy(
                // a list that could not be read keeps what it showed before, and says so; it never turns into "nothing here"
                reports = reports.getOrNull()?.map { it.withDrawing() } ?: before.reports,
                refusals = refusals.getOrNull()?.map { it.withDrawing() } ?: before.refusals,
                evidenceLoading = false,
                evidenceLoaded = true,
                reportsFailed = reports.isFailure,
                detectorFailed = refusals.isFailure
            )
        }
    }

    /** Deletes a pool round for good (no penalty): the row leaves whichever list it is in. */
    fun deleteFromPool(run: PendingRun) = decide(run, movesToPool = false, keepsRun = false) {
        moderationRepository.deletePoolRun(run.id)
    }

    fun approve(run: PendingRun) = decide(run, movesToPool = true) {
        moderationRepository.approve(run.id)
    }

    /**
     * Pulls an approved round back out of the pool.
     *
     * The row moves to the queue rather than disappearing, so a mistaken
     * approval can be redecided in the same sitting.
     */
    fun sendBackToQueue(run: PendingRun) = decide(run, movesToPool = false) {
        moderationRepository.sendBackToQueue(run.id)
    }

    /**
     * Rejects the round and takes back exactly the XP it paid — the figure
     * stored with the round, not a guess.
     */
    fun reject(run: PendingRun, notice: ViolationNotice? = null) = decide(run, movesToPool = false, keepsRun = false) {
        moderationRepository.reject(run.id, run.xpEarned, run.goldEarned, notice)
    }

    private val _rejectPrompt = MutableStateFlow<RejectPrompt?>(null)

    /** A penalty waiting for its reason and drawings (see ViolationPickerDialog), or null. */
    val rejectPrompt: StateFlow<RejectPrompt?> = _rejectPrompt.asStateFlow()

    fun askReject(run: PendingRun, fromSwipe: Boolean = false, onCancel: () -> Unit = {}) {
        _rejectPrompt.value = RejectPrompt(run = run, fromSwipe = fromSwipe, onCancel = onCancel)
    }

    fun askRejectDaily(item: PendingDailyChallenge) {
        _rejectPrompt.value = RejectPrompt(daily = item)
    }

    /** An up-swipe on any card: opens the reason picker for that kind of card (the card is already off the deck; [onCancel] puts it back). */
    fun askPunish(card: QueueCard, onCancel: () -> Unit) {
        _rejectPrompt.value = RejectPrompt(run = card.run, daily = card.daily, report = card.report, fromSwipe = true, onCancel = onCancel)
    }

    fun cancelRejectPrompt() {
        val p = _rejectPrompt.value ?: return
        _rejectPrompt.value = null
        p.onCancel()
    }

    fun confirmRejectPrompt(notice: ViolationNotice?) {
        val p = _rejectPrompt.value ?: return
        _rejectPrompt.value = null
        when {
            p.fromSwipe && p.daily != null -> swipeDecideCard(QueueCard.of(p.daily), SwipeAction.Reject, notice)
            p.fromSwipe && p.report != null -> swipeDecideCard(QueueCard.of(p.report), SwipeAction.Reject, notice)
            p.daily != null -> rejectDailyChallenge(p.daily, notice)
            p.run != null && p.fromSwipe -> swipeDecide(p.run, SwipeAction.Reject, notice)
            p.run != null -> reject(p.run, notice)
        }
    }

    /**
     * Turns the round down without a penalty and without letting it into the
     * pool — it just leaves the queue. See [ModerationRepository.dismiss].
     */
    fun dismiss(run: PendingRun) = decide(run, movesToPool = false, keepsRun = false) {
        moderationRepository.dismiss(run.id)
    }

    private val swipeLock = Mutex()

    /**
     * A decision from the swipe deck. Unlike [decide], never dropped while another is running:
     * the deck lets the reviewer move on at once, so decisions line up and run one after another.
     * The run leaves the queue only once its write went through; a refused one stays, and the deck
     * shows it again along with the banner.
     */
    fun swipeDecide(run: PendingRun, action: SwipeAction, notice: ViolationNotice? = null) {
        _uiState.value = _uiState.value.let { it.copy(swipeFailedIds = it.swipeFailedIds - run.id) }
        viewModelScope.launch {
            swipeLock.withLock {
                val result = when (action) {
                    SwipeAction.Approve -> moderationRepository.approve(run.id)
                    SwipeAction.Dismiss -> moderationRepository.dismiss(run.id)
                    SwipeAction.Reject -> moderationRepository.reject(run.id, run.xpEarned, run.goldEarned, notice)
                }
                val state = _uiState.value
                _uiState.value = if (result.isFailure) {
                    state.copy(
                        decisionFailed = true,
                        decisionError = result.exceptionOrNull()?.describe(),
                        swipeFailures = state.swipeFailures + 1,
                        swipeFailedIds = state.swipeFailedIds + run.id
                    )
                } else {
                    state.copy(
                        queueTotal = state.queueTotalAfter(if (state.queue.runs.any { it.id == run.id }) -1 else 0),
                        queue = state.queue.copy(runs = state.queue.runs.filterNot { it.id == run.id }),
                        pool = if (action == SwipeAction.Approve && state.pool.runs.none { it.id == run.id } && !state.pool.neverLoaded) {
                            state.pool.copy(runs = listOf(run) + state.pool.runs)
                        } else state.pool,
                        swipeDone = state.swipeDone + 1
                    ).poolCountsAfter(if (action == SwipeAction.Approve) 1 else 0, 0)
                }
            }
        }
    }

    /**
     * A decision on a deck card of any kind. A round goes the way it always did; a report or a daily attempt is written
     * here under the same lock, with the same "put the card back if the write is refused" bookkeeping.
     * Right and left both clear a report as unfounded and a daily attempt as honest (neither has a separate dismissal); up is the penalty.
     */
    fun swipeDecideCard(card: QueueCard, action: SwipeAction, notice: ViolationNotice? = null) {
        card.run?.let { return swipeDecide(it, action, notice) }
        _uiState.value = _uiState.value.let { it.copy(swipeFailedIds = it.swipeFailedIds - card.id) }
        viewModelScope.launch {
            swipeLock.withLock {
                val daily = card.daily
                val entry = card.report
                val result = when {
                    daily != null -> if (action == SwipeAction.Reject) moderationRepository.rejectDailyChallenge(daily.id, daily.xpEarned, daily.goldEarned, notice)
                        else moderationRepository.approveDailyChallenge(daily.id)
                    entry != null -> if (action == SwipeAction.Reject) moderationRepository.upholdReport(entry.report, notice)
                        else moderationRepository.dismissReport(entry.report.id)
                    else -> return@withLock
                }
                val state = _uiState.value
                _uiState.value = if (result.isFailure) {
                    state.copy(
                        decisionFailed = true,
                        decisionError = result.exceptionOrNull()?.describe(),
                        swipeFailures = state.swipeFailures + 1,
                        swipeFailedIds = state.swipeFailedIds + card.id
                    )
                } else {
                    val upheld = action == SwipeAction.Reject
                    val gone = if (entry == null) emptySet() else state.reports.filter {
                        it.report.id == entry.report.id ||
                            (upheld && it.report.reportedUid == entry.report.reportedUid && it.report.word == entry.report.word && it.report.runId == entry.report.runId)
                    }.map { it.report.id }.toSet()
                    state.copy(
                        reports = state.reports.filterNot { it.report.id in gone },
                        reportSelection = state.reportSelection - gone,
                        dailyChallengeQueue = state.dailyChallengeQueue.filterNot { it.id == daily?.id },
                        swipeDone = state.swipeDone + 1
                    )
                }
            }
        }
    }

    fun startRename(run: PendingRun) {
        _uiState.value = _uiState.value.copy(renaming = run, decisionFailed = false)
    }

    fun cancelRename() {
        _uiState.value = _uiState.value.copy(renaming = null)
    }

    /**
     * Renames a run in place, in whichever list it is showing in.
     *
     * The row is rewritten locally on success for the same reason decisions
     * are: the reviewer is going to rename several in a row, and a reload
     * between each would lose their place in the list.
     */
    fun rename(run: PendingRun, nickname: String) {
        val trimmed = nickname.trim()
        if (trimmed.isEmpty()) return
        val inPool = _uiState.value.let { s -> s.pool.runs.any { it.id == run.id } || s.poolActive.runs.any { it.id == run.id } }
        _uiState.value = _uiState.value.copy(renaming = null, decidingId = run.id)
        viewModelScope.launch {
            val result = moderationRepository.rename(run.id, trimmed, inPool)
            val state = _uiState.value
            if (result.isFailure) {
                _uiState.value = state.copy(
                    decidingId = null,
                    decisionFailed = true,
                    decisionError = result.exceptionOrNull()?.describe()
                )
                return@launch
            }
            val renamed = { list: RunList ->
                list.copy(
                    runs = list.runs.map {
                        if (it.id == run.id) it.copy(nickname = trimmed) else it
                    }
                )
            }
            _uiState.value = state.copy(
                queue = renamed(state.queue),
                pool = renamed(state.pool),
                poolActive = renamed(state.poolActive),
                decidingId = null
            )
        }
    }

    /**
     * Rewrites how a round is presented — name, level, ring, picture — in whichever list it is showing in. The level's
     * band moves with it (see ModerationRepository.updateIdentity). Like [rename], the row is updated in place.
     */
    fun editIdentity(run: PendingRun, nickname: String, level: Int, frameId: String, photoKey: String?) {
        val trimmed = nickname.trim()
        if (trimmed.isEmpty()) return
        val lvl = level.coerceIn(1, com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel.MAX_LEVEL)
        val inPool = _uiState.value.let { s -> s.pool.runs.any { it.id == run.id } || s.poolActive.runs.any { it.id == run.id } }
        _uiState.value = _uiState.value.copy(renaming = null, decidingId = run.id)
        viewModelScope.launch {
            val result = moderationRepository.updateIdentity(run.id, trimmed, lvl, frameId, photoKey, inPool)
            val state = _uiState.value
            if (result.isFailure) {
                _uiState.value = state.copy(
                    decidingId = null,
                    decisionFailed = true,
                    decisionError = result.exceptionOrNull()?.describe()
                )
                return@launch
            }
            val edited = { list: RunList ->
                list.copy(
                    runs = list.runs.map {
                        if (it.id == run.id) it.copy(nickname = trimmed, level = lvl, frameId = frameId, photoKey = photoKey) else it
                    }
                )
            }
            _uiState.value = state.copy(queue = edited(state.queue), pool = edited(state.pool), poolActive = edited(state.poolActive), decidingId = null)
        }
    }

    private fun loadDailyChallengeQueue() {
        if (_uiState.value.dailyChallengeLoading) return
        _uiState.value = _uiState.value.copy(dailyChallengeLoading = true)
        viewModelScope.launch {
            val result = moderationRepository.pendingDailyChallenges(DAILY_CHALLENGE_SHOWN)
            _uiState.value = _uiState.value.copy(
                dailyChallengeQueue = result.getOrNull().orEmpty(),
                dailyChallengeLoading = false,
                dailyChallengeLoaded = true,
                dailyChallengeFailed = result.isFailure
            )
        }
    }

    /** The word was drawn honestly — just clears the row, no penalty. */
    /** Upholds a player report: XP and gold taken back from the drawer, a strike, and the drawing's reports cleared. */
    fun upholdReport(entry: ReportedDrawing, notice: ViolationNotice? = null) {
        decideReport(entry, upheld = true) { moderationRepository.upholdReport(entry.report, notice) }
    }

    /** Throws a report out as unfounded; nothing happens to the drawer. */
    fun dismissReport(entry: ReportedDrawing) =
        decideReport(entry, upheld = false) { moderationRepository.dismissReport(entry.report.id) }

    private fun decideReport(entry: ReportedDrawing, upheld: Boolean, action: suspend () -> Result<Unit>) {
        if (_uiState.value.decidingReportId != null) return
        _uiState.value = _uiState.value.copy(decidingReportId = entry.report.id, decisionFailed = false, decisionError = null)
        viewModelScope.launch {
            val result = action()
            _uiState.value = if (result.isFailure) {
                _uiState.value.copy(
                    decidingReportId = null,
                    decisionFailed = true,
                    decisionError = result.exceptionOrNull()?.describe()
                )
            } else {
                // The drawer's other reports of the same drawing went too when upholding — drop them from the list as well.
                val gone = _uiState.value.reports.filter {
                    it.report.id == entry.report.id ||
                        (it.report.reportedUid == entry.report.reportedUid && it.report.word == entry.report.word &&
                            it.report.runId == entry.report.runId && upheld)
                }.map { it.report.id }.toSet()
                _uiState.value.copy(
                    reports = _uiState.value.reports.filterNot { it.report.id in gone },
                    reportSelection = _uiState.value.reportSelection - gone,
                    decidingReportId = null
                )
            }
        }
    }

    fun approveDailyChallenge(item: PendingDailyChallenge) =
        decideDailyChallenge(item) { moderationRepository.approveDailyChallenge(item.id) }

    /** The word was typed, not drawn — takes back its XP and breaks the streak (see ModerationRepository.rejectDailyChallenge). */
    fun rejectDailyChallenge(item: PendingDailyChallenge, notice: ViolationNotice? = null) =
        decideDailyChallenge(item) { moderationRepository.rejectDailyChallenge(item.id, item.xpEarned, item.goldEarned, notice) }

    private fun decideDailyChallenge(item: PendingDailyChallenge, action: suspend () -> Result<Unit>) {
        if (_uiState.value.decidingDailyChallengeId != null) return
        _uiState.value = _uiState.value.copy(
            decidingDailyChallengeId = item.id,
            decisionFailed = false,
            decisionError = null
        )
        viewModelScope.launch {
            val result = action()
            _uiState.value = if (result.isFailure) {
                _uiState.value.copy(
                    decidingDailyChallengeId = null,
                    decisionFailed = true,
                    decisionError = result.exceptionOrNull()?.describe()
                )
            } else {
                _uiState.value.copy(
                    dailyChallengeQueue = _uiState.value.dailyChallengeQueue.filterNot { it.id == item.id },
                    decidingDailyChallengeId = null
                )
            }
        }
    }

    fun dismissDecisionFailure() {
        _uiState.value = _uiState.value.copy(decisionFailed = false, decisionError = null)
    }

    /**
     * The short form of a failure, for a one-line banner.
     *
     * The class name is kept alongside the message because Firestore's own
     * message for a refused write is a sentence about permissions that reads
     * the same whether the rules are missing, stale, or simply not about this
     * account — while the type tells them apart at a glance.
     */
    private fun Throwable.describe(): String =
        listOfNotNull(this::class.simpleName, message).joinToString(": ").take(240)

    /**
     * Runs one decision and moves the row to wherever it now belongs.
     *
     * Moved locally rather than by reloading: a reviewer works through these
     * one after another, and a round trip between every tap would make the
     * screen unusable. A refused write leaves both lists exactly as they were
     * and raises a banner — never a blank screen.
     */
    private fun decide(
        run: PendingRun,
        movesToPool: Boolean,
        keepsRun: Boolean = true,
        action: suspend () -> Result<Unit>
    ) {
        if (_uiState.value.decidingId != null) return
        _uiState.value = _uiState.value.copy(
            decidingId = run.id,
            decisionFailed = false,
            decisionError = null
        )
        viewModelScope.launch {
            val result = action()
            val state = _uiState.value
            if (result.isFailure) {
                _uiState.value = state.copy(
                    decidingId = null,
                    decisionFailed = true,
                    decisionError = result.exceptionOrNull()?.describe()
                )
                return@launch
            }
            val without = { list: RunList ->
                list.copy(runs = list.runs.filterNot { it.id == run.id })
            }
            val with = { list: RunList ->
                if (list.runs.any { it.id == run.id }) list
                else list.copy(runs = listOf(run) + list.runs)
            }
            // a decision on a pool row can only be made from the list that shows it
            val wasActive = state.poolActive.runs.any { it.id == run.id }
            val wasInPool = wasActive || state.pool.runs.any { it.id == run.id }
            val nowInPool = keepsRun && movesToPool
            val queueAfter = if (keepsRun && !movesToPool) with(without(state.queue)) else without(state.queue)
            // the badge follows the round into or out of the queue (the list holds only the pages read so far)
            val delta = (if (queueAfter.runs.any { it.id == run.id }) 1 else 0) - (if (state.queue.runs.any { it.id == run.id }) 1 else 0)
            _uiState.value = state.copy(
                queue = queueAfter,
                queueTotal = state.queueTotalAfter(delta),
                pool = if (keepsRun && movesToPool) with(without(state.pool)) else without(state.pool),
                poolActive = without(state.poolActive),
                decidingId = null
            ).poolCountsAfter((if (nowInPool) 1 else 0) - (if (wasInPool) 1 else 0), if (wasActive) -1 else 0)
        }
    }

    private fun update(tab: ReportsTab, transform: (RunList) -> RunList) {
        val state = _uiState.value
        _uiState.value = when (tab) {
            ReportsTab.Pool -> if (state.poolShowsActive) state.copy(poolActive = transform(state.poolActive)) else state.copy(pool = transform(state.pool))
            else -> state.copy(queue = transform(state.queue))
        }
    }

    private fun DetectorEvent.withDrawing(): RefusedRound =
        RefusedRound(event = this, strokes = decodeStrokes(sampleStrokesJson))

    /**
     * A report whose evidence would not decode still gets a row.
     *
     * The drawing is dropped at write time when it is too large to store
     * (DrawingReportRepositoryImpl), and an older report may predate the
     * field entirely — in both cases the reason and the reported player are
     * still worth seeing, so an empty drawing is a blank canvas rather than
     * a missing row.
     */
    private fun DrawingReport.withDrawing(): ReportedDrawing {
        val strokes = decodeStrokes(strokesJson)
        return ReportedDrawing(
            report = this,
            strokes = strokes,
            writingScore = WrittenWordDetector.writingScore(strokes, word.count { it.isLetter() })
        )
    }

    private fun decodeStrokes(raw: String): List<DrawingStroke> = runCatching {
        if (raw.isBlank()) emptyList() else json.decodeFromString<List<List<DrawingPoint>>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        /** Enough to see a pattern, few enough to stay one cheap read. */
        private const val REPORTS_SHOWN = 60

        /** One attempt per player per day — this is never going to be a deep backlog. */
        private const val DAILY_CHALLENGE_SHOWN = 100

        /**
         * Plain text, no drawings — a page of these is cheap. Enough for a week's inbox, so the panel's sorting (look-alikes
         * folded together, the week's top subjects: FeedbackTriage) sees the whole week rather than its last day.
         */
        const val FEEDBACK_SHOWN = 150
    }
}
