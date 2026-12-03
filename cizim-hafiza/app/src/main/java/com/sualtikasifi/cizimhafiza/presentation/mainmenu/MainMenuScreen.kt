package com.sualtikasifi.cizimhafiza.presentation.mainmenu

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.paint
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.util.DailyChallengeState
import kotlinx.coroutines.delay
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.common.IconWell
import com.sualtikasifi.cizimhafiza.presentation.common.SecondaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.PrimaryButton
import com.sualtikasifi.cizimhafiza.presentation.common.RaisedCard
import com.sualtikasifi.cizimhafiza.presentation.common.TintedBadge
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.Chest
import com.sualtikasifi.cizimhafiza.domain.model.ChestSlots
import com.sualtikasifi.cizimhafiza.domain.model.Moderation
import com.sualtikasifi.cizimhafiza.domain.model.Penalty
import com.sualtikasifi.cizimhafiza.domain.model.DailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.LevelProgressState
import com.sualtikasifi.cizimhafiza.domain.model.XpAwards
import com.sualtikasifi.cizimhafiza.domain.model.LevelTier
import com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel
import com.sualtikasifi.cizimhafiza.presentation.chests.ChestsViewModel
import com.sualtikasifi.cizimhafiza.presentation.common.LevelAvatar
import com.sualtikasifi.cizimhafiza.presentation.common.artRes
import com.sualtikasifi.cizimhafiza.presentation.common.labelRes
import com.sualtikasifi.cizimhafiza.presentation.common.screenBackground
import com.sualtikasifi.cizimhafiza.presentation.theme.AppTheme
import com.sualtikasifi.cizimhafiza.util.GameConstants

/** The one gap used between every major section of the menu, so the page reads as evenly spaced top to bottom. */
private val SECTION_GAP = 9.dp

/** The daily challenge card once today's is done — see [DailyChallengeCard]. */
private val DailyDoneGreen = Color(0xFFD9EFDC)

@Composable
fun MainMenuScreen(
    onPlay: () -> Unit,
    onQuickMatch: () -> Unit,
    onPlayOnline: () -> Unit,
    onLevels: () -> Unit,
    onAchievements: () -> Unit,
    onFriends: () -> Unit,
    onSettings: () -> Unit,
    onDailyChallenge: () -> Unit,
    onChests: () -> Unit,
    onStore: () -> Unit,
    onLeague: () -> Unit,
    /** Opens the rune map; [guide] when the mascot's first-rune offer leads there (the map then points at that rune). */
    onRunes: (guide: Boolean) -> Unit = {},
    viewModel: MainMenuViewModel = hiltViewModel()
) {
    val hasUnseenAchievement by viewModel.hasUnseenAchievement.collectAsState()
    val accountNotLinked by viewModel.accountNotLinked.collectAsState()
    val xpEvent by viewModel.xpEvent.collectAsState()
    // The 30-minute double-XP question, asked on a tap on "Hızlı Eşleş" (see MainMenuViewModel.shouldOfferXpBoost).
    var xpOffer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<XpOfferStep?>(null) }
    val adGoldNextAt by viewModel.adGoldNextAtMillis.collectAsState()
    val adChestNextAt by viewModel.adChestNextAtMillis.collectAsState()
    val freeChestReward by viewModel.freeChestReward.collectAsState()
    val pendingFriendRequests by viewModel.pendingFriendRequests.collectAsStateWithLifecycle()
    val nickname by viewModel.nickname.collectAsState()
    val dailyState by viewModel.dailyState.collectAsState()
    val penaltyWarning by viewModel.penaltyWarning.collectAsState()
    // A dialog is a window of its own, above the opening scene too: it waits until the scene has lifted.
    val splashDone by com.sualtikasifi.cizimhafiza.presentation.splash.SplashHandOff.brandSplashDone
    val levelProgress by viewModel.levelProgress.collectAsState()
    val xpFly by com.sualtikasifi.cizimhafiza.presentation.common.XpFlyBus.active.collectAsState()
    val xpFlyArrived by com.sualtikasifi.cizimhafiza.presentation.common.XpFlyBus.arrivedId.collectAsState()
    val selectedFrame by viewModel.selectedFrame.collectAsState()
    val selectedPen by viewModel.selectedPen.collectAsState()
    val gold by viewModel.goldBalance.collectAsState()
    val runeHint by viewModel.runeHint.collectAsState()
    val runePrompt by viewModel.runePrompt.collectAsState()
    // The mascot's offer waits for a quiet screen: no opening window, no reward, no picker (set further down, where
    // those are known).
    var homeQuiet by remember { mutableStateOf(false) }
    val avatarFrameItems by viewModel.avatarFrameItems.collectAsState()
    val avatarPhoto by viewModel.avatarPhoto.collectAsState()
    val avatarSource by viewModel.avatarSource.collectAsState()
    var framePickerOpen by remember { mutableStateOf(false) }
    var penPickerOpen by remember { mutableStateOf(false) }
    // The whole tour for a player who has never seen it; just its new rune page for one who saw it before that page existed.
    val runesTourOnly = remember { viewModel.featureTourSeen && !viewModel.runesTourSeen }
    var featureTourOpen by remember { mutableStateOf(!viewModel.featureTourSeen || !viewModel.runesTourSeen) }
    val nicknameRenameUsed by viewModel.nicknameRenameUsed.collectAsState()
    val penSkinItems by viewModel.penSkinItems.collectAsState()
    var rankLadderOpen by remember { mutableStateOf(false) }
    val streakToast by viewModel.streakToast.collectAsState()
    val referralRewardXp by viewModel.referralRewardXp.collectAsState()
    val referralRewardGold by viewModel.referralRewardGold.collectAsState()
    val giftRewardXp by viewModel.giftRewardXp.collectAsState()
    val giftRewardGold by viewModel.giftRewardGold.collectAsState()
    // The system back gesture on the menu used to close the app outright,
    // with no way to take it back — easy to trigger by accident mid-swipe
    // and, on a game, more destructive than it looks.
    var exitPromptOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = !exitPromptOpen) { exitPromptOpen = true }
    val context = LocalContext.current
    val activity = context as? Activity
    // The opening prompts come one at a time (see StartupPrompts): none of the home screen's own windows opens before
    // the date-of-birth prompt and the ad consent form are through, and "Yenilikler" comes first among them.
    val legalPending by viewModel.legalPending.collectAsState()
    val consentSettled by com.sualtikasifi.cizimhafiza.presentation.common.StartupPrompts.consentSettled.collectAsState()
    val openingClear = splashDone && !legalPending && consentSettled

    // Midnight while the menu is open: nothing else re-reads the day, so without this the daily
    // challenge and the free chest stayed "done" until the player left and came back.
    var today by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()) }
    LaunchedEffect(today) {
        val now = com.sualtikasifi.cizimhafiza.util.TurkeyTime.now()
        val untilMidnight = java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis()
        delay(untilMidnight + 1_000)
        today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        viewModel.refreshDaily()
    }

    // The app can sit in the background across midnight; without this the
    // menu would still be showing "done for today" on a day whose challenge
    // is actually waiting to be played.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDaily()
                viewModel.checkRatingPrompt()
                viewModel.syncAchievements()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A fixed screen, not a scrolling one: the menu is the app's home base,
    // opened dozens of times a session, and every scroll gesture on it is a
    // small tax on getting to "Oyna". Fitting the daily-challenge card and
    // level badge in without scrolling meant trimming sizes throughout
    // rather than letting any one element claim its old, roomier size.
    // While the home screen sits idle, decode the pictures of the screens a player is most likely to open next, so
    // their slide-in does not stop to do it. Held back a moment so it never competes with the first frames.
    val appContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(900)
        com.sualtikasifi.cizimhafiza.presentation.common.BackdropCache.preload(
            appContext,
            listOf(
                R.drawable.bg_race2, R.drawable.bg_offline, R.drawable.bg_break, R.drawable.bg_result_wood, R.drawable.bg_draw,
                R.drawable.bg_guess,
                // The pages the home tiles open: their backdrop decoding on the main thread, right as the page slides
                // in, was a visible hitch after the press animation.
                R.drawable.bg_friends, R.drawable.bg_achievements, R.drawable.bg_league, R.drawable.bg_worlds
            )
        )        // The profile-picture window: its pictures and frames, at the size it draws them, so scrolling it never decodes.
        com.sualtikasifi.cizimhafiza.presentation.common.ArtCache.preload(
            appContext,
            listOf(R.drawable.avatar_dino) +
                com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.entries.map { it.res } +
                com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame.entries.map { it.drawableRes }
        )
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        com.sualtikasifi.cizimhafiza.presentation.common.CappedFontScale {
        PaintedHome(
            nickname = nickname,
            progress = com.sualtikasifi.cizimhafiza.presentation.common.XpFlyBus.displayProgress(levelProgress, xpFly, xpFlyArrived),
            frame = selectedFrame,
            photo = avatarPhoto,
            pen = selectedPen,
            gold = gold,
            xpEvent = xpEvent,
            dailyState = dailyState,
            adGoldNextAt = adGoldNextAt,
            adChestNextAt = adChestNextAt,
            pendingFriendRequests = pendingFriendRequests,
            hasUnseenAchievement = hasUnseenAchievement,
            accountNotLinked = accountNotLinked,
            onFrameClick = { framePickerOpen = true },
            onPenClick = { penPickerOpen = true },
            onRankClick = { rankLadderOpen = true },
            onGoldClick = onStore,
            onWatchGold = { activity?.let(viewModel::watchAdForGold) },
            onWatchChest = { activity?.let(viewModel::watchAdForChest) },
            onDaily = onDailyChallenge,
            onPlayOnline = onPlayOnline,
            onQuickMatch = { if (viewModel.shouldOfferXpBoost()) xpOffer = XpOfferStep.Ask else onQuickMatch() },
            onPlay = onPlay,
            onLevels = onLevels,
            onFriends = onFriends,
            onAchievements = onAchievements,
            onLeague = onLeague,
            onStore = onStore,
            onSettings = onSettings,
            runeHint = runeHint,
            runePrompt = runePrompt && homeQuiet,
            onRunePromptShow = viewModel::runePromptShown,
            onRunePromptClose = viewModel::runePromptDismissed,
            onRunes = { source ->
                if (source == "prompt") viewModel.runePromptTapped() else viewModel.runeMapOpened(source)
                onRunes(source == "prompt")
            }
        )
        }

        if (exitPromptOpen) {
            com.sualtikasifi.cizimhafiza.presentation.common.PaintedExitDialog(
                title = stringResource(R.string.exit_confirm_title),
                message = stringResource(R.string.exit_confirm_message),
                confirmText = stringResource(R.string.exit_confirm_yes),
                dismissText = stringResource(R.string.exit_confirm_no),
                onConfirm = { exitPromptOpen = false; activity?.finish() },
                onDismiss = { exitPromptOpen = false }
            )
        }

        xpOffer?.let { step ->
            XpBoostOfferDialog(
                step = step,
                onWatch = {
                    activity?.let { act ->
                        viewModel.watchAdForXpBoost(
                            act,
                            onEarned = { xpOffer = XpOfferStep.Started },
                            onUnavailable = { xpOffer = null; onQuickMatch() }
                        )
                    } ?: run { xpOffer = null; onQuickMatch() }
                },
                onSkip = { xpOffer = null; onQuickMatch() },
                onPlay = { xpOffer = null; onQuickMatch() }
            )
        }

        // The streak the player just lost, offered back for an ad. Shown the
        // moment the menu opens, because that is exactly when they find out
        // it broke — see DailyChallengeRepository.repairStreak.
        // Gated on ads: the rescue IS watching an ad, so with ads off the
        // streak simply breaks rather than opening a dialog whose only
        // button cannot work.
        if (openingClear && !featureTourOpen && dailyState.rescuableStreak > 0 && GameConstants.ADMOB_ENABLED) {
            StreakRescueDialog(
                lostStreak = dailyState.rescuableStreak,
                onRescue = { activity?.let(viewModel::rescueStreak) },
                onDismiss = viewModel::dismissRescuePrompt
            )
        }

        streakToast?.let { toast ->
            LaunchedEffect(toast) {
                delay(2_500)
                viewModel.consumeStreakToast()
            }
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 40.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                TintedBadge(
                    text = stringResource(
                        when (toast) {
                            StreakToast.Rescued -> R.string.streak_rescue_done
                            StreakToast.AdGoldEarned -> R.string.home_ad_gold_earned
                            StreakToast.AdUnavailable -> R.string.home_ad_unavailable
                        }
                    ),
                    container = MaterialTheme.colorScheme.surface,
                    content = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (referralRewardXp > 0 || referralRewardGold > 0 || giftRewardXp > 0 || giftRewardGold > 0) {
            LaunchedEffect(referralRewardXp, referralRewardGold, giftRewardXp, giftRewardGold) {
                delay(3_500)
                viewModel.consumeReferralRewardNotice()
            }
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 40.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                TintedBadge(
                    text = when {
                        giftRewardGold > 0 -> stringResource(R.string.gift_reward_gold_format, giftRewardGold)
                        giftRewardXp > 0 -> stringResource(R.string.gift_reward_xp_format, giftRewardXp)
                        referralRewardGold > 0 -> stringResource(R.string.referral_reward_gold_earned_format, referralRewardGold)
                        else -> stringResource(R.string.referral_reward_earned_format, referralRewardXp)
                    },
                    container = MaterialTheme.colorScheme.surface,
                    content = MaterialTheme.colorScheme.primary
                )
            }
        }

        val ratingPrompt by viewModel.ratingPrompt.collectAsState()
        if (openingClear && !featureTourOpen && ratingPrompt && freeChestReward == null) {
            com.sualtikasifi.cizimhafiza.presentation.common.RatingPromptDialog(
                onRate = viewModel::dismissRatingPrompt,
                onDismiss = viewModel::dismissRatingPrompt
            )
        }

        // A notice from the developer panel: after the opening windows, once per notice.
        val announcement by viewModel.announcement.collectAsState()
        val announcementOnScreen = openingClear && !featureTourOpen && !ratingPrompt && freeChestReward == null &&
            announcement != null && dailyState.rescuableStreak == 0
        if (announcementOnScreen) {
            announcement?.let { a ->
                LaunchedEffect(Unit) { com.sualtikasifi.cizimhafiza.presentation.common.StartupPrompts.openingShownThisLaunch = true }
                com.sualtikasifi.cizimhafiza.presentation.common.AnnouncementDialog(a.title, a.body, onClose = viewModel::dismissAnnouncement)
            }
        }

        freeChestReward?.takeIf { splashDone }?.let { reward ->
            com.sualtikasifi.cizimhafiza.presentation.chests.ChestOpeningDialog(reward = reward, onDismiss = viewModel::consumeFreeChestReward)
        }

        // Giriş Serisi: once a day, after the first game played in a visit (not when the app is opened), over everything
        // else. It needs the internet (today comes from the server), so the check runs once the connection is there.
        // Held back while the daily-streak rescue is on screen.
        val loginPopup by viewModel.loginPopup.collectAsState()
        val loginChests by viewModel.loginChests.collectAsState()
        val onlineNow = com.sualtikasifi.cizimhafiza.presentation.common.LocalOnline.current
        val gamePlayed by viewModel.gamePlayedThisRun.collectAsState()
        LaunchedEffect(onlineNow, gamePlayed) { if (onlineNow && gamePlayed) viewModel.checkLoginStreak() }
        val rescueOnScreen = dailyState.rescuableStreak > 0 && GameConstants.ADMOB_ENABLED
        if (openingClear && !featureTourOpen && !rescueOnScreen && freeChestReward == null) {
            loginPopup?.let { popup ->
                LoginStreakDialog(
                    popup = popup,
                    onClaim = viewModel::claimLoginReward,
                    onRescue = { activity?.let(viewModel::rescueLoginStreak) },
                    onRestart = viewModel::restartLoginStreak,
                    onClose = viewModel::consumeLoginPopup
                )
            }
        }
        // The chests a login reward gave open on the spot, one after another, once its window is closed.
        if (loginPopup == null) {
            loginChests.firstOrNull()?.let { reward ->
                androidx.compose.runtime.key(loginChests.size) {
                    com.sualtikasifi.cizimhafiza.presentation.chests.ChestOpeningDialog(reward = reward, onDismiss = viewModel::consumeLoginChest)
                }
            }
        }

        if (rankLadderOpen) {
            RankLadderDialog(progress = levelProgress, onDismiss = { rankLadderOpen = false })
        }

        if (openingClear && featureTourOpen) {
            LaunchedEffect(Unit) { com.sualtikasifi.cizimhafiza.presentation.common.StartupPrompts.openingShownThisLaunch = true }
            FeatureTourDialog(
                onFinish = { viewModel.markFeatureTourSeen(); featureTourOpen = false },
                runesOnly = runesTourOnly,
                onOpenRunes = { viewModel.runeMapOpened("tour"); onRunes(false) }
            )
        }

        // The social windows (what came of the "Bil Bakalım" links, the friend streaks) wait for the same quiet as the rune
        // offer, and the offer and the notification question wait for them.
        var socialShowing by remember { mutableStateOf(false) }
        val quietBase = openingClear && !featureTourOpen && !rescueOnScreen && !ratingPrompt && freeChestReward == null &&
            loginPopup == null && loginChests.isEmpty() && !exitPromptOpen && !announcementOnScreen &&
            !framePickerOpen && !penPickerOpen && !rankLadderOpen
        val quietForRunes = quietBase && !socialShowing
        LaunchedEffect(quietForRunes) { homeQuiet = quietForRunes }
        SocialHomeWindows(quiet = quietBase, activity = activity, onOpenFriends = onFriends, onShowing = { socialShowing = it })

        NotificationPermissionWhenQuiet(
            quiet = openingClear && !featureTourOpen && !rescueOnScreen && !ratingPrompt && freeChestReward == null &&
                loginPopup == null && loginChests.isEmpty() && !gamePlayed && !exitPromptOpen && !announcementOnScreen &&
                !framePickerOpen && !penPickerOpen && !rankLadderOpen && !socialShowing,
            asked = viewModel.notificationPermissionAsked,
            onAsked = viewModel::markNotificationPermissionAsked,
            onResult = viewModel::onNotificationPermissionResult
        )

        if (penPickerOpen) {
            PenPickerSheet(
                items = penSkinItems,
                onSelect = { viewModel.selectPenSkin(it); penPickerOpen = false },
                onDismiss = { penPickerOpen = false }
            )
        }


        if (framePickerOpen) {
            AvatarFramePickerSheet(
                items = avatarFrameItems,
                photoSource = avatarSource,
                onPhotoSource = viewModel::selectAvatarSource,
                onSelect = { viewModel.selectAvatarFrame(it) }, // the window now holds the picture as well: it stays open, the X closes it
                onDismiss = { framePickerOpen = false }
            )
        }

    }
    penaltyWarning?.takeIf { splashDone }?.let { penalty ->
        // First why (the reviewer's reason, the drawings, the name), then what it costs. A warning that takes nothing
        // ends with the first window.
        var noticeRead by androidx.compose.runtime.saveable.rememberSaveable(penalty.id) { mutableStateOf(!penalty.hasNotice) }
        val takesNothing = penalty.isWarningOnly
        if (!noticeRead) {
            ViolationNoticeDialog(penalty = penalty, onContinue = {
                if (takesNothing) viewModel.dismissPenaltyWarning() else noticeRead = true
            })
        } else {
            PenaltyDialog(penalty = penalty, onDismiss = viewModel::dismissPenaltyWarning)
        }
    }
    // The win reward a player is owed because a rival cheated: shown once any penalty window of their own is closed.
    val compensation by viewModel.compensation.collectAsState()
    compensation?.takeIf { splashDone && penaltyWarning == null }?.let { c ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::dismissCompensation,
            title = { androidx.compose.material3.Text(stringResource(R.string.compensation_title)) },
            text = { androidx.compose.material3.Text(stringResource(R.string.compensation_body, c.xpGranted, c.goldGranted)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::dismissCompensation) {
                    androidx.compose.material3.Text(stringResource(R.string.penalty_understood))
                }
            }
        )
    }
}

/**
 * What the player is told when a round of theirs was rejected in review.
 *
 * Says the number out loud rather than letting the XP quietly differ from
 * what they remember: a penalty nobody notices deters nobody, and a level
 * that dropped without explanation reads as a bug.
 */
@Composable
private fun PenaltyDialog(penalty: Penalty, onDismiss: () -> Unit) {
    val message = when {
        penalty.doubled -> stringResource(R.string.penalty_body_double, penalty.xpRevoked / 2, penalty.goldRevoked / 2, penalty.xpRevoked, penalty.goldRevoked)
        penalty.goldRevoked > 0 -> stringResource(R.string.penalty_body_report, penalty.xpRevoked, penalty.goldRevoked)
        penalty.rounds > 1 -> stringResource(R.string.penalty_body_many, penalty.rounds, penalty.xpRevoked)
        penalty.breaksDailyStreak -> stringResource(R.string.penalty_body_daily, penalty.xpRevoked)
        else -> stringResource(R.string.penalty_body, penalty.xpRevoked)
    }
    // What happens NEXT is the part that changes behaviour. A penalty that only reports what was taken reads as a
    // fine; saying how close the lockout is turns it into a warning, which is the point.
    val warning = if (com.sualtikasifi.cizimhafiza.domain.model.Moderation.isPermanent(penalty.lockedUntilMillis)) {
        stringResource(R.string.penalty_banned_warning)
    } else if (penalty.lockedUntilMillis > 0L) {
        val lockMillis = (penalty.lockedUntilMillis - penalty.createdAtMillis).coerceAtLeast(0L)
        val minutes = ((lockMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val duration = when {
            minutes < 60 -> stringResource(if (minutes == 1) R.string.lock_duration_minutes_one else R.string.lock_duration_minutes, minutes)
            minutes >= 24 * 60 && minutes % (24 * 60) == 0 -> (minutes / (24 * 60)).let { stringResource(if (it == 1) R.string.lock_duration_days_one else R.string.lock_duration_days, it) }
            else -> ((minutes + 59) / 60).let { stringResource(if (it == 1) R.string.lock_duration_hours_one else R.string.lock_duration_hours, it) }
        }
        stringResource(R.string.penalty_locked, penalty.strike, duration)
    } else if (penalty.strike > 0) {
        stringResource(R.string.penalty_strikes, penalty.strike)
    } else {
        // a daily-challenge penalty is not counted as an offence, so there is no number to give
        stringResource(R.string.penalty_warn_next)
    }
    com.sualtikasifi.cizimhafiza.presentation.common.PaintedPenaltyDialog(
        title = stringResource(R.string.penalty_title),
        message = message,
        warning = warning,
        buttonText = stringResource(R.string.penalty_understood),
        onDismiss = onDismiss
    )
}

/**
 * Either a tintable glyph ([icon], on a colored [IconWell]) or a full-color
 * illustration ([imageRes]) — never both. The illustrated set (achievements,
 * the mode cards) already carries its own color and container shape, so
 * putting it inside another tinted circle would double up on both.
 */

/**
 * The profile-picture window: first the picture inside the avatar frame (the Karalak mascot or one of the gallery pictures, see
 * AvatarGallery; nothing else can be worn), then a grid of every [AvatarFrame] the player has unlocked so far (plus locked
 * ones ahead, dimmed with the level that opens them), tapping an unlocked one picks it — see MainMenuViewModel.selectAvatarFrame.
 * No level-number face is drawn on the swatches (unlike [LevelAvatar]): this is about choosing the ring, not restating the
 * player's level eleven times over.
 *
 * One grid for both, so the window scrolls as a whole: twelve columns, a picture takes three of them (four to a row), a frame four
 * (three to a row), and a title takes the whole row.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AvatarFramePickerSheet(
    items: List<AvatarFrameUiItem>,
    photoSource: String,
    onPhotoSource: (String) -> Unit,
    onSelect: (AvatarFrame) -> Unit,
    onDismiss: () -> Unit
) {
    com.sualtikasifi.cizimhafiza.presentation.common.AppWindowDialog(title = stringResource(R.string.avatar_frame_picker_title), onDismiss = onDismiss) {
        val chosen = com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.entryOfSource(photoSource)
        // whatever the idle preload on the home screen has not reached yet is decoded now, in the background
        val sheetContext = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            com.sualtikasifi.cizimhafiza.presentation.common.ArtCache.preload(
                sheetContext,
                listOf(R.drawable.avatar_dino) +
                    com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.entries.map { it.res } +
                    items.map { it.frame.drawableRes }
            )
        }
        val title = @Composable { text: String -> PickerSectionHeader(text) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(12),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            // The window leaves a wide gap under its banner; the grid is pulled up into it, so the first title sits close to the
            // banner and the pictures below come up with it (the grid gets that much more height, so nothing is lost at the bottom).
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).layout { measurable, constraints ->
                val pull = 28.dp.roundToPx()
                val placeable = measurable.measure(constraints.copy(maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + pull else constraints.maxHeight))
                layout(placeable.width, (placeable.height - pull).coerceAtLeast(0)) { placeable.placeRelative(0, -pull) }
            }
        ) {
            item(key = "avatar_title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                title(stringResource(R.string.avatar_source_title))
            }
            item(key = "avatar_mascot", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                AvatarSourceOption(
                    label = null, // no caption under the mascot: the gallery pictures have none either (the name stays for screen readers)
                    contentDescription = stringResource(R.string.avatar_source_karalak),
                    selected = chosen == null,
                    photo = com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto.Dino,
                    onClick = { onPhotoSource("DINO") }
                )
            }
            gridItems(
                com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.entries,
                key = { "avatar_" + it.id },
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }
            ) { entry ->
                AvatarSourceOption(
                    label = null,
                    contentDescription = stringResource(
                        R.string.avatar_gallery_item_cd,
                        com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.entries.indexOf(entry) + 1
                    ),
                    selected = chosen?.id == entry.id,
                    photo = com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto.Res(entry.res),
                    onClick = { onPhotoSource(com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery.source(entry.id)) }
                )
            }
            item(key = "frame_title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Spacer(modifier = Modifier.height(6.dp))
                title(stringResource(R.string.avatar_frame_section))
            }
            gridItems(items, key = { it.frame.name }, span = { androidx.compose.foundation.lazy.grid.GridItemSpan(4) }) { item ->
                AvatarFrameSwatch(item = item, onClick = { if (item.unlocked) onSelect(item.frame) })
            }
        }
    }
}


@Composable
private fun AvatarFrameSwatch(item: AvatarFrameUiItem, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = if (item.selected) PickerSelectedFill else MaterialTheme.colorScheme.surface),
        border = if (item.selected) BorderStroke(3.dp, PickerAccent) else BorderStroke(1.dp, PickerHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.unlocked, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(96.dp).padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            // from the picture cache, decoded once off the main thread: painterResource decoded a 512 px frame on the
            // main thread for every swatch that scrolled into view, which was the stutter of this window
            val frameArt = com.sualtikasifi.cizimhafiza.presentation.common.rememberArtBitmap(item.frame.drawableRes)
            if (frameArt != null) {
                Image(
                    bitmap = frameArt,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().alpha(if (item.unlocked) 1f else 0.35f)
                )
            }
            if (!item.unlocked) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(imageVector = Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (item.frame.isRuneReward) {
                            stringResource(R.string.cosmetic_locked_rune)
                        } else if (item.frame.isFriendReward) {
                            stringResource(R.string.cosmetic_locked_friend)
                        } else if (item.frame.isStoreItem) {
                            stringResource(R.string.store_in_store)
                        } else if (item.frame.isLeagueReward) {
                            stringResource(R.string.cosmetic_locked_league)
                        } else {
                            stringResource(R.string.avatar_frame_locked_level, item.frame.unlockLevel)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        // a reason that wraps to several lines ("Arkadaş serisiyle açılır") is centred, not flush left
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            // drawn last so the ring's artwork cannot cover it; bottom right, as on the chosen picture
            if (item.selected) PickerCheckBadge(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp))
        }
    }
}

/**
 * The menu's first call to action: today's challenge, or — once it's done —
 * the streak it just extended.
 *
 * Deliberately shows the streak in both states. Before playing it's what's
 * at stake; after playing it's the reward, and seeing it tick up is most of
 * the reason to come back tomorrow.
 */
@Composable
private fun DailyChallengeCard(state: DailyChallengeState, onPlay: () -> Unit, compact: Boolean = false) {
    val available = state.isAvailableToday
    val todayResult = state.todayResult
    val top = if (available) Color(0xFF9B6BF2) else Color(0xFF52C378)
    val bottom = if (available) Color(0xFF6440D6) else Color(0xFF2E9A55)
    val edge = if (available) Color(0xFF3F2699) else Color(0xFF1E6E3B)
    val words = DailyChallenge.WORD_COUNT
    val correct = todayResult?.correctCount ?: 0

    // The button breathes only while there is something to do.
    val transition = rememberInfiniteTransition(label = "dailyPulse")
    val pulse = transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dailyPulseFraction"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .chunky(Brush.verticalGradient(listOf(top, bottom)), edge, corner = 22.dp, lift = 4.dp, rim = Color.White.copy(alpha = 0.35f))
            .then(if (available) Modifier.clickable(onClick = onPlay) else Modifier)
            .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The calendar mark sits straight on the card — no disc behind it.
            Image(
                painter = painterResource(R.drawable.daily_calendar_icon),
                contentDescription = null,
                modifier = Modifier.size(if (compact) 60.dp else 68.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.daily_challenge_title),
                    fontFamily = com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = if (available) {
                        stringResource(R.string.daily_challenge_ready, words)
                    } else {
                        stringResource(R.string.daily_challenge_done, correct, words)
                    },
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 2
                )
            }
            if (state.currentStreak > 0) {
                // The streak: the badge says "this keeps going", the number is what it is worth.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.daily_streak_icon),
                        contentDescription = null,
                        modifier = Modifier.size(if (compact) 50.dp else 56.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.daily_challenge_multiplier_badge,
                            XpAwards.dailyStreakMultiplier(state.currentStreak)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (available) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .padding(vertical = if (compact) 5.dp else 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.daily_play_now).uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale),
                    fontFamily = com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = Color(0xFF5B3FC4)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.18f))
                    .padding(vertical = 6.dp, horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "✓ " + stringResource(R.string.daily_done_badge),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.daily_challenge_resets_in, midnightCountdownText()),
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.95f)
                )
            }
        }
    }
}

/**
 * "HH:MM:SS" until local midnight, ticking every second. Local time, not
 * UTC: the daily challenge itself resets on [java.time.LocalDate]'s day
 * boundary (see DailyChallenge/DailyChallengeRepository), which is the
 * device's local calendar day — the countdown has to agree with the exact
 * moment the card it's showing will actually flip to "ready" again.
 */
@Composable
internal fun midnightCountdownText(): String {
    var remaining by remember {
        mutableStateOf(java.time.Duration.between(com.sualtikasifi.cizimhafiza.util.TurkeyTime.now(), nextMidnight()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1_000)
            remaining = java.time.Duration.between(com.sualtikasifi.cizimhafiza.util.TurkeyTime.now(), nextMidnight())
        }
    }
    val total = remaining.seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

private fun nextMidnight(): java.time.LocalDateTime =
    com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().plusDays(1).atStartOfDay()

/**
 * The one deliberate way back from a broken streak.
 *
 * Deliberately a modal: someone who has just lost a 60-day streak will not
 * go looking for a button, and the offer expires within a couple of days
 * (see DailyChallengeRepository.MAX_RESCUE_GAP_DAYS).
 *
 * The action is a full button carrying a play icon and the word "ad",
 * because it opens a rewarded video. AdMob's policies require the reward
 * and the fact that an ad is coming to be stated before the tap, and a bare
 * line of tappable text stated neither — it did not even look like a
 * control.
 */
@Composable
private fun StreakRescueDialog(lostStreak: Int, onRescue: () -> Unit, onDismiss: () -> Unit) {
    // The painted card: the dog, the board, the broken flame and both buttons are the picture; the words are ours.
    com.sualtikasifi.cizimhafiza.presentation.common.PaintedStreakRescueDialog(
        title = stringResource(R.string.streak_rescue_title, lostStreak),
        message = stringResource(R.string.streak_rescue_message),
        rescueText = stringResource(R.string.streak_rescue_action),
        dismissText = stringResource(R.string.streak_rescue_dismiss),
        onRescue = com.sualtikasifi.cizimhafiza.presentation.common.adOnly(onRescue),
        onDismiss = onDismiss
    )
}

/**
 * The daily challenge tile, built like a game's quest card:
 *  - artwork with a soft glow and, when the streak multiplies today's XP, a gold "🔥 3x" sticker on it;
 *  - the title and one pip per word — empty before playing, green/red for right/wrong afterwards,
 *    so "5 kelime" is something you see rather than read;
 *  - an edge-to-edge footer that is the call to action: a glossy gold "OYNA ▸" with a moving
 *    shine while the challenge is open, a green "✓ Tamamlandı" with the countdown to tomorrow once done.
 */
@Composable
private fun DailyChallengeCardNarrow(state: DailyChallengeState, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val available = state.isAvailableToday
    val top = if (available) Color(0xFF9B6BF2) else Color(0xFF52C378)
    val bottom = if (available) Color(0xFF6440D6) else Color(0xFF2E9A55)
    val edge = if (available) Color(0xFF3F2699) else Color(0xFF1E6E3B)
    val transition = rememberInfiniteTransition(label = "dailyTile")
    val shine = transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(2200, easing = androidx.compose.animation.core.LinearEasing)),
        label = "dailyShine"
    )
    val arrowNudge = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dailyArrow"
    )
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bold = androidx.compose.ui.text.font.FontWeight.ExtraBold
    val textShadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.3f), androidx.compose.ui.geometry.Offset(0f, 2f), 3f)
    )
    val flags = state.todayResult?.correctFlags.orEmpty()
    val multiplier = XpAwards.dailyStreakMultiplier(state.streakIfCompletedToday)

    Column(
        modifier = modifier
            .chunky(Brush.verticalGradient(listOf(top, bottom)), edge, corner = 22.dp, lift = 4.dp, rim = Color.White.copy(alpha = 0.35f))
            .then(if (available) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onPlay) else Modifier)
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)),
                        radius = size.minDimension / 2f
                    )
                }
                Image(
                    painter = painterResource(R.drawable.daily_calendar_icon),
                    contentDescription = null,
                    modifier = Modifier.size(50.dp).offset(y = (-8).dp).graphicsLayer { rotationZ = -6f }
                )
                run {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = 2.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.verticalGradient(listOf(Color(0xFFFFE566), Color(0xFFFFB300))))
                            .border(1.5.dp, Color(0xFFB36B00), RoundedCornerShape(50))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "🔥", fontSize = 10.sp)
                        Text(
                            text = "${multiplier}x",
                            softWrap = false,
                            fontSize = 12.sp,
                            fontWeight = bold,
                            color = Color(0xFF4A2600),
                            maxLines = 1
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = stringResource(R.string.daily_challenge_title),
                    fontFamily = com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont,
                    fontWeight = bold,
                    fontSize = 15.sp,
                    lineHeight = 16.sp,
                    color = Color.White,
                    style = textShadow,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                // One pip per word, sharing the row's width so all five always fit: a green disc with a white tick for a
                // right answer, a red one with a white cross for a wrong one, a faint empty disc before playing — each with
                // the same thin white rim.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(DailyChallenge.WORD_COUNT) { index ->
                        val flag = flags.getOrNull(index)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    when (flag) {
                                        true -> Color(0xFF14833F)
                                        false -> Color(0xFFE53935)
                                        null -> Color.White.copy(alpha = 0.22f)
                                    }
                                )
                                .border(1.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            when (flag) {
                                true -> Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize(0.72f))
                                false -> Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize(0.72f))
                                null -> Unit
                            }
                        }
                    }
                }
            }
        }
        if (available) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB300))))
                    .drawWithContent {
                        drawContent()
                        val x = size.width * shine.value
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                                startX = x - 26.dp.toPx(),
                                endX = x + 26.dp.toPx()
                            )
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.daily_play_now).uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale),
                        fontFamily = com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont,
                        fontSize = 15.sp,
                        fontWeight = bold,
                        color = Color(0xFF4A2600),
                        maxLines = 1
                    )
                    Text(
                        text = "▸",
                        fontSize = 16.sp,
                        fontWeight = bold,
                        color = Color(0xFF4A2600),
                        modifier = Modifier.graphicsLayer { translationX = 3.dp.toPx() * arrowNudge.value }
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(Color.Black.copy(alpha = 0.24f))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "⏳ " + midnightCountdownText(),
                    fontSize = 12.sp,
                    fontWeight = bold,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1
                )
                Text(
                    text = "✓ " + stringResource(R.string.daily_done_badge),
                    fontSize = 13.sp,
                    fontWeight = bold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

/** The streak's XP multiplier as a gold pill: dark on gold, readable on both card colours. */
@Composable
private fun MultiplierChip(multiplier: Int) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xFFFFE566), Color(0xFFFFB300))))
            .border(1.5.dp, Color(0xFFB36B00), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = "🔥", fontSize = 13.sp)
        Text(
            text = stringResource(R.string.daily_challenge_multiplier_badge, multiplier),
            fontSize = 13.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            color = Color(0xFF4A2600),
            maxLines = 1
        )
    }
}

/**
 * Lays [content] out at its natural size and, if that is taller than the space
 * given, scales the whole thing down to fit instead of scrolling — so the home
 * screen never moves, whatever the phone's height, density or font setting.
 * Shorter content is centred vertically. Touch input follows the scaling.
 */
@Composable
private fun FitToHeight(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.layout.Layout(
        content = { Column(horizontalAlignment = Alignment.CenterHorizontally, content = content) },
        modifier = modifier.clipToBounds()
    ) { measurables, constraints ->
        val available = constraints.maxHeight
        val placeable = measurables.first().measure(
            constraints.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        )
        val scale = if (placeable.height > available && placeable.height > 0) {
            (available.toFloat() / placeable.height).coerceAtLeast(0.55f)
        } else 1f
        val scaledHeight = (placeable.height * scale).toInt()
        layout(constraints.maxWidth, available) {
            val x = (constraints.maxWidth - placeable.width) / 2
            val y = ((available - scaledHeight) / 2).coerceAtLeast(0)
            placeable.placeWithLayer(x, y) {
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            }
        }
    }
}

private val PickerAccent = Color(0xFFFF7A21)
private val PickerHairline = Color(0xFFD9B57A)
private val PickerSelectedFill = Color(0xFFFFF1DC)

/** The tick that marks the chosen picture or frame: an orange disc with a white rim, so it reads on any artwork. */
@Composable
private fun PickerCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(22.dp)
            .background(PickerAccent, CircleShape)
            .border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
    }
}

/** A section title of the profile window: centred, between two thin rules that fade out towards the edges. */
@Composable
private fun PickerSectionHeader(text: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Color(0x00C99A5B), Color(0xFFC99A5B))), RoundedCornerShape(1.dp)))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            color = Color(0xFF3A2416),
            letterSpacing = 0.4.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Color(0xFFC99A5B), Color(0x00C99A5B))), RoundedCornerShape(1.dp)))
    }
}

/** One picture choice for the avatar: a round preview with its name (if it has one), ringed when selected. */
@Composable
private fun AvatarSourceOption(
    label: String?,
    selected: Boolean,
    photo: com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto,
    onClick: () -> Unit,
    contentDescription: String? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription ?: label.orEmpty(); this.selected = selected }
            .padding(2.dp)
    ) {
        // The chosen picture wears an orange ring with a gap and a tick; the others a thin tan line.
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(if (selected) 3.dp else 1.dp, if (selected) PickerAccent else PickerHairline, CircleShape)
                    .padding(if (selected) 4.dp else 3.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhotoFace(photo = photo, modifier = Modifier.fillMaxSize())
            }
            if (selected) PickerCheckBadge(Modifier.align(Alignment.BottomEnd))
        }
        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.Medium,
                color = Color(0xFF3A2416)
            )
        }
    }
}


/**
 * Asks for the notification permission (API 33+) once, on a quiet visit to the home screen: never in a launch that has
 * already shown the date-of-birth prompt or "Yenilikler" (see StartupPrompts), not right after a game (the login streak
 * may be on its way), and only after a few seconds in which nothing else was open. The Settings screen's notifications
 * switch asks again for anyone who said no.
 */
@Composable
private fun NotificationPermissionWhenQuiet(
    quiet: Boolean,
    asked: Boolean,
    onAsked: () -> Unit,
    onResult: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> onResult(granted) }
    // Keyed on [quiet]: anything opening in the meantime cancels the wait, and it starts again once all is quiet.
    LaunchedEffect(quiet) {
        if (!quiet || asked || com.sualtikasifi.cizimhafiza.presentation.common.StartupPrompts.openingShownThisLaunch) return@LaunchedEffect
        delay(2_500)
        onAsked()
        val granted = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}
