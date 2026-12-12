package com.sualtikasifi.cizimhafiza.presentation.game

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.util.GameConstants

/**
 * Dispatches to the right screen for the current [GamePhase]. Drawing/Break/
 * Guess/Result share one [GameViewModel] instance (scoped to this NavHost
 * destination) since they're really one continuous timed session — see the
 * comment on [com.sualtikasifi.cizimhafiza.presentation.navigation.Screen].
 *
 * [AnimatedContent]'s `contentKey` is set to the phase's class rather than
 * the phase value itself: [GamePhase.Drawing] changes every second as the
 * countdown ticks, and animating a full crossfade on every tick would
 * flicker — we only want to fade when the phase *kind* changes (e.g.
 * Drawing → Break), not on every field update within the same phase.
 */
@Composable
fun GameScreen(
    onMainMenu: () -> Unit,
    // Level-map mode only: lets the Result screen offer a "Sonraki Bölüm"
    // action next to the usual "Tekrar Oyna"/"Ana Menü" pair. null in free play.
    onLevelNextAction: (() -> Unit)? = null,
    nextActionLabel: String? = null,
    // Quick match only: the result screen offers "yeni rakip" instead of
    // "tekrar oyna" (see ResultScreen's ghost branch). null everywhere else.
    onFindAnotherOpponent: (() -> Unit)? = null,
    // Set only when this round just answered an incoming duel (see
    // ResultScreen's duelChallenger branch) — "Geri Meydan Oku" hands the
    // challenger's uid/name straight to CreateDuelScreen. null everywhere else.
    onRematchDuel: ((opponentUid: String, opponentName: String) -> Unit)? = null,
    viewModel: GameViewModel = hiltViewModel()
) {
    val phase by viewModel.phase.collectAsState()
    val musicEnabled by viewModel.musicEnabled.collectAsState()
    val jokerCounts by viewModel.jokerCounts.collectAsState()
    val adUnavailable by viewModel.adUnavailable.collectAsState()
    val xpDoubled by viewModel.resultXpDoubled.collectAsState()
    val ghostItems by viewModel.ghostItems.collectAsState()
    val reportState by viewModel.reportState.collectAsState()
    val levelProgress by viewModel.levelProgress.collectAsState()
    val selectedFrame by viewModel.selectedFrame.collectAsState()
    val selectedPen by viewModel.selectedPen.collectAsState()
    var showExitConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // The countdowns run on a deadline (see Countdown): they keep running when the app is backgrounded or closed, in
    // every mode, so there is nothing for the screen's lifecycle to pause.

    // The finished game is counted when the Result screen appears; its interstitial (if this game has one) only
    // opens as the player leaves it by a button — never over the result by itself (see GameViewModel.countResult).
    LaunchedEffect(phase is GamePhase.Result) {
        if (phase is GamePhase.Result) viewModel.countResult()
    }
    var leavingResult by remember { mutableStateOf(false) }
    LaunchedEffect(phase is GamePhase.Result) { if (phase !is GamePhase.Result) leavingResult = false }
    val leaveResult: (() -> Unit) -> Unit = { then ->
        if (!leavingResult) {
            leavingResult = true
            viewModel.leaveResult(context as? Activity, then)
        }
    }

    // Only guard against accidental back-press while a round is actually in
    // progress — Loading is instantaneous and Result has nothing left to lose.
    val isActivelyPlaying = phase is GamePhase.Drawing || phase is GamePhase.Break || phase is GamePhase.Guessing
    BackHandler(enabled = isActivelyPlaying) { showExitConfirm = true }

    if (showExitConfirm) {
        com.sualtikasifi.cizimhafiza.presentation.common.PaintedExitDialog(
            style = com.sualtikasifi.cizimhafiza.presentation.common.ExitDialogStyle.InGame,
            title = stringResource(if (viewModel.isDailyChallenge) R.string.daily_exit_title else R.string.exit_game_title),
            message = if (viewModel.isDailyChallenge) {
                stringResource(R.string.daily_exit_message_short)
            } else if (viewModel.isQuickMatch) {
                stringResource(R.string.quick_match_exit_message, GameConstants.QUICK_MATCH_ABANDON_PENALTY_XP)
            } else {
                stringResource(R.string.exit_game_message)
            },
            confirmText = stringResource(R.string.exit_game_confirm),
            dismissText = stringResource(R.string.exit_game_cancel),
            onConfirm = {
                showExitConfirm = false
                if (viewModel.isDailyChallenge) {
                    viewModel.forfeitDaily()
                } else {
                    viewModel.abandonQuickMatch()
                    onMainMenu()
                }
            },
            onDismiss = { showExitConfirm = false }
        )
    }

    AnimatedContent(
        targetState = phase,
        contentKey = { it::class },
        transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(200)) },
        label = "game-phase"
    ) { current ->
        when (current) {
            is GamePhase.Loading -> Box(Modifier.fillMaxSize()) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            is GamePhase.Drawing -> DrawingScreen(
                state = current,
                onStrokeFinished = viewModel::onStrokeFinished,
                onStrokeProgress = viewModel::onStrokeProgress,
                onClearCanvas = viewModel::onClearCanvas,
                onEraseStroke = viewModel::onEraseStroke,
                onUndoLastStroke = viewModel::onUndoLastStroke,
                onNextWord = viewModel::advanceRelaxedDrawing,
                onBackClick = { showExitConfirm = true },
                penSkin = selectedPen,
                onHintClick = { (context as? Activity)?.let { viewModel.useDrawingHint(it) } },
                timeJokerCount = jokerCounts[com.sualtikasifi.cizimhafiza.domain.model.JokerType.EXTRA_TIME] ?: 0,
                onTimeJoker = viewModel::useTimeJoker,
                musicEnabled = musicEnabled,
                onToggleMusic = viewModel::toggleMusic,
                adUnavailable = adUnavailable,
                onAdUnavailableShown = viewModel::consumeAdUnavailable
            )

            is GamePhase.Break -> BreakScreen(state = current)

            is GamePhase.Guessing -> GuessScreen(
                state = current,
                onSubmit = viewModel::submitGuess,
                onSkip = viewModel::skipGuess,
                onAnswerChanged = viewModel::onAnswerChanged,
                onHintClick = { (context as? Activity)?.let { viewModel.useHint(it) } },
                jokers = jokerCounts,
                onFirstLetterJoker = viewModel::useFirstLetterJoker,
                onLetterCountJoker = viewModel::useLetterCountJoker,
                levelProgress = levelProgress,
                selectedFrame = selectedFrame,
                musicEnabled = musicEnabled,
                onToggleMusic = viewModel::toggleMusic,
                adUnavailable = adUnavailable,
                onAdUnavailableShown = viewModel::consumeAdUnavailable,
                onBackClick = { showExitConfirm = true },
                penSkin = selectedPen
            )

            is GamePhase.Result -> ResultScreen(
                state = current,
                onClaimConsolation = if (current.consolationOffer) { cb: (com.sualtikasifi.cizimhafiza.domain.model.Chest?) -> Unit -> (context as? Activity)?.let { viewModel.claimConsolationChest(it, cb) } } else null,
                onWatchLostChestAd = remember(current.chestLostTier) {
                    val tier = current.chestLostTier
                    val act = context as? Activity
                    if (tier != null && act != null && viewModel.canOfferLostChestAd()) { cb: (com.sualtikasifi.cizimhafiza.domain.model.ChestReward?) -> Unit -> viewModel.openLostChestWithAd(act, tier, cb) } else null
                },
                onPlayAgain = { leaveResult(viewModel::restart) },
                onMainMenu = { leaveResult(onMainMenu) },
                onLevelNextAction = onLevelNextAction?.let { next -> { leaveResult(next) } },
                nextActionLabel = nextActionLabel,
                onDoubleXp = { (context as? Activity)?.let(viewModel::doubleResultXp) },
                xpDoubled = xpDoubled,
                ghostItems = ghostItems,
                onFindAnotherOpponent = onFindAnotherOpponent?.let { find -> { leaveResult(find) } },
                // A player who may be under 13 only ever meets approved recordings and the AI: nothing for them to report.
                onReportOpponentDrawing = if (com.sualtikasifi.cizimhafiza.presentation.common.LocalChildMode.current) null else viewModel::reportOpponentDrawing,
                reportState = reportState,
                onDismissReport = viewModel::dismissReport,
                onRematchDuel = onRematchDuel?.let { rematch -> { uid: String, name: String -> leaveResult { rematch(uid, name) } } },
                levelProgress = levelProgress,
                myName = viewModel.myNickname,
                myFrame = selectedFrame,
                myAvatarUrl = viewModel.myAvatarUrl
            )
        }
    }
}
