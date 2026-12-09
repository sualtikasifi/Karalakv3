package com.sualtikasifi.cizimhafiza.presentation.mainmenu

import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.LevelProgressState
import com.sualtikasifi.cizimhafiza.domain.model.LeagueReward
import com.sualtikasifi.cizimhafiza.domain.model.PenSkin
import com.sualtikasifi.cizimhafiza.util.DailyChallengeRepository
import com.sualtikasifi.cizimhafiza.util.DailyChallengeState
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.app.Activity
import com.sualtikasifi.cizimhafiza.ads.AdManager
import com.sualtikasifi.cizimhafiza.ads.RewardedOutcome
import com.sualtikasifi.cizimhafiza.data.local.dao.AchievementDao
import com.sualtikasifi.cizimhafiza.domain.model.Penalty
import com.sualtikasifi.cizimhafiza.domain.model.DuelStatus
import com.sualtikasifi.cizimhafiza.domain.repository.DuelRepository
import com.sualtikasifi.cizimhafiza.domain.repository.FriendRepository
import com.sualtikasifi.cizimhafiza.domain.repository.PenaltyRepository
import com.sualtikasifi.cizimhafiza.util.ReferralRewardClaimer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One avatar frame paired with whether the current level has unlocked it and whether it's the active pick. */
data class AvatarFrameUiItem(val frame: AvatarFrame, val unlocked: Boolean, val selected: Boolean)

data class PenSkinUiItem(val skin: PenSkin, val unlocked: Boolean, val selected: Boolean)

/**
 * Whether this cosmetic is actually available to wear.
 *
 * A league prize is NOT reached by levelling — its unlockLevel is 0 purely
 * so PenSkin/AvatarFrame.resolve will render it for somebody already
 * wearing one (including an opponent, see PenSkin.isLeagueReward). Asking
 * the level about it would hand every league prize to every player at level
 * one, which is the exact opposite of what a prize is.
 */
private fun PenSkin.isUnlockedBy(level: Int, earnedRewardIds: Set<String>, owned: Set<String>): Boolean =
    if (isStoreItem) "pen:$name" in owned else
    if (isLeagueReward) LeagueReward.Pen(this).id in earnedRewardIds else level >= unlockLevel

private fun AvatarFrame.isUnlockedBy(level: Int, earnedRewardIds: Set<String>, owned: Set<String>): Boolean =
    if (isStoreItem) "frame:$name" in owned else
    if (isLeagueReward) LeagueReward.Frame(this).id in earnedRewardIds else level >= unlockLevel

/** What a finished rewarded streak action should confirm on screen. */
enum class StreakToast { Rescued, AdGoldEarned, AdUnavailable }

/** The home chip for the 30-minute double XP: [activeUntil] while it runs, or [offerable] when the ad can be offered now. */

@HiltViewModel
class MainMenuViewModel @Inject constructor(
    achievementDao: AchievementDao,
    private val friendRepository: FriendRepository,
    private val duelRepository: DuelRepository,
    private val authRepository: com.sualtikasifi.cizimhafiza.domain.repository.AuthRepository,
    private val dailyChallengeRepository: DailyChallengeRepository,
    private val settingsRepository: SettingsRepository,
    private val penaltyRepository: PenaltyRepository,
    private val adManager: AdManager,
    private val referralRewardClaimer: ReferralRewardClaimer,
    private val usernameRepository: com.sualtikasifi.cizimhafiza.util.UsernameRepository,
    private val achievementUnlocker: com.sualtikasifi.cizimhafiza.util.AchievementUnlocker,
    xpEventRepository: com.sualtikasifi.cizimhafiza.domain.repository.XpEventRepository,
    private val serverClock: com.sualtikasifi.cizimhafiza.domain.repository.ServerClock,
    legalConsentStore: com.sualtikasifi.cizimhafiza.util.LegalConsentStore,
    private val announcementRepository: com.sualtikasifi.cizimhafiza.data.repository.AnnouncementRepository,
    private val runeFunnel: com.sualtikasifi.cizimhafiza.util.RuneFunnel,
    private val xpBoost: com.sualtikasifi.cizimhafiza.util.XpBoostStore
) : ViewModel() {

    /** A notice from the developer panel, shown once per notice (see AnnouncementRepository). */
    val announcement: StateFlow<com.sualtikasifi.cizimhafiza.data.repository.Announcement?> = announcementRepository.current
    fun dismissAnnouncement() = announcementRepository.dismiss()
    init { announcementRepository.refresh() }

    /** The date-of-birth prompt is still to be answered: the home screen's own windows wait for it (see StartupPrompts). */
    val legalPending: StateFlow<Boolean> = legalConsentStore.needsPromptFlow

    /** The notification permission has been asked once already (see MainMenuScreen's NotificationPermissionWhenQuiet). */
    val notificationPermissionAsked: Boolean get() = settingsRepository.notificationPermissionRequested
    fun markNotificationPermissionAsked() { settingsRepository.notificationPermissionRequested = true }
    fun onNotificationPermissionResult(granted: Boolean) = settingsRepository.setNotificationsEnabled(granted)

    // --- Giriş Serisi (login streak) ---

    private val _loginPopup = MutableStateFlow<LoginPopup?>(null)
    /** The daily login window while there is something to show in it, else null. */
    val loginPopup: StateFlow<LoginPopup?> = _loginPopup.asStateFlow()

    /** Chests the login reward gave, opened one after another once the window has closed. */
    private val _loginChests = MutableStateFlow<List<com.sualtikasifi.cizimhafiza.domain.model.ChestReward>>(emptyList())
    val loginChests: StateFlow<List<com.sualtikasifi.cizimhafiza.domain.model.ChestReward>> = _loginChests.asStateFlow()
    private var pendingLoginChests: List<com.sualtikasifi.cizimhafiza.domain.model.ChestReward> = emptyList()

    /** The login reward window only opens once a game has been played this run (see checkLoginStreak's caller). */
    val gamePlayedThisRun: StateFlow<Boolean> = settingsRepository.gamePlayedThisRun

    private var loginDay = 0L
    private var loginChecking = false
    private var loginHandled = false

    /**
     * Asks whether today's login reward is waiting and, if so, opens the window. Needs the internet: "today" comes from
     * the server (see ServerClock), so a phone whose clock was moved cannot collect early. Cheap on the days it is
     * already taken — the phone's own date settles that without a server call. Safe to call again (e.g. when the
     * connection comes back): it does nothing once handled or while a check is running.
     */
    fun checkLoginStreak() {
        if (loginHandled || loginChecking || _loginPopup.value != null) return
        // Already taken today by the phone's own date: nothing to ask the server. (A moved clock cannot take a day early:
        // anything that is not settled by this check goes to the server's date below.)
        if (com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay() == settingsRepository.loginLastClaimDay) {
            loginHandled = true
            return
        }
        loginChecking = true
        viewModelScope.launch {
            val today = serverClock.todayEpochDay()
            loginChecking = false
            // No server answer, no window: "today" is only ever the server's day, never the phone's.
            today ?: return@launch
            loginDay = today
            loginHandled = true
            _loginPopup.value = when (val state = com.sualtikasifi.cizimhafiza.domain.model.LoginStreaks.evaluate(
                settingsRepository.loginStreak, settingsRepository.loginLastClaimDay, today
            )) {
                com.sualtikasifi.cizimhafiza.domain.model.LoginStreakState.ClaimedToday -> null
                is com.sualtikasifi.cizimhafiza.domain.model.LoginStreakState.Claimable -> LoginPopup.Claim(state.streakBefore)
                // The Seri Sigortası rune: once a month a missed day is forgiven and the streak carries on.
                is com.sualtikasifi.cizimhafiza.domain.model.LoginStreakState.Missed ->
                    // Only a single missed day is forgiven; the cover is spent when the reward is taken, not when the window opens.
                    if (settingsRepository.loginLastClaimDay == today - 2 && settingsRepository.streakInsuranceAvailable()) LoginPopup.Claim(state.lostStreak, rescued = true, insured = true)
                    else LoginPopup.Missed(state.lostStreak)
            }
        }
    }

    fun claimLoginReward() {
        val popup = _loginPopup.value as? LoginPopup.Claim ?: return
        // One reward per day: if this day is already recorded (a second tap, a second window), nothing more is paid.
        if (settingsRepository.loginLastClaimDay >= loginDay) {
            _loginPopup.value = null
            return
        }
        if (popup.insured) settingsRepository.useStreakInsurance()
        val rewards = com.sualtikasifi.cizimhafiza.domain.model.LoginStreakRewards
        val day = rewards.cycleDayFor(popup.streakBefore)
        val reward = rewards.forDay(day)
        val newStreak = settingsRepository.recordLoginClaim(loginDay, popup.streakBefore, continuing = true)
        val gold = com.sualtikasifi.cizimhafiza.domain.model.RuneEffects.loginGold(settingsRepository.runeLevels.value, reward.gold)
        if (gold > 0) settingsRepository.earnGold(gold, com.sualtikasifi.cizimhafiza.domain.model.EarnSource.LOGIN)
        if (reward.xp > 0) settingsRepository.addXp(reward.xp, com.sualtikasifi.cizimhafiza.domain.model.EarnSource.LOGIN)
        // The Şanslı Zar rune sometimes adds a joker to the day's reward; it is shown in the window with the rest.
        val dice = settingsRepository.luckyDiceJoker()
        val jokers = reward.jokers + listOfNotNull(dice)
        jokers.forEach { settingsRepository.addJoker(it, 1) }
        val milestone = rewards.milestoneFor(newStreak)
        // Chests are opened on the spot, after the window closes (see consumeLoginPopup).
        pendingLoginChests = listOfNotNull(reward.chest, milestone).map { settingsRepository.openChestNow(it) }
        _loginPopup.value = LoginPopup.Claimed(day, reward.copy(gold = gold, jokers = jokers), newStreak, milestone)
    }

    /** The streak was broken: a watched ad carries it on, as if no day had been missed. */
    fun rescueLoginStreak(activity: Activity) {
        val popup = _loginPopup.value as? LoginPopup.Missed ?: return
        adManager.maybeShowRewarded(activity, "login_streak_rescue") { outcome ->
            when (outcome) {
                RewardedOutcome.EARNED -> _loginPopup.value = LoginPopup.Claim(popup.lostStreak, rescued = true)
                RewardedOutcome.SKIPPED -> Unit
                else -> _streakToast.value = StreakToast.AdUnavailable
            }
        }
    }

    fun restartLoginStreak() {
        if (_loginPopup.value is LoginPopup.Missed) _loginPopup.value = LoginPopup.Claim(0)
    }

    /** Closes the window; if the reward just taken included chests, they open now. */
    fun consumeLoginPopup() {
        val wasClaimed = _loginPopup.value is LoginPopup.Claimed
        _loginPopup.value = null
        if (wasClaimed && pendingLoginChests.isNotEmpty()) {
            _loginChests.value = pendingLoginChests
            pendingLoginChests = emptyList()
        }
    }

    fun consumeLoginChest() { _loginChests.value = _loginChests.value.drop(1) }

    /** When the player's own ad-earned 2x ends (0 when none ever ran): the home card shows it over a weaker event. */
    val xpBoostUntil: StateFlow<Long> = xpBoost.until

    /** The 2x XP event while one is running (null otherwise) — drives the home banner and the Hızlı Eşleş glow. */
    val xpEvent: StateFlow<com.sualtikasifi.cizimhafiza.domain.repository.XpEvent?> = xpEventRepository.live
        .map { event -> event?.takeIf { it.active && System.currentTimeMillis() < it.endsAtMillis } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A referral reward claimed since app start, for a one-time "kazandın!" toast — see ReferralRewardClaimer. */
    val referralRewardXp: StateFlow<Int> = referralRewardClaimer.lastClaimedXp

    val referralRewardGold: StateFlow<Int> = referralRewardClaimer.lastClaimedGold

    /** What the developer panel sent (a gift, a make-up), claimed since app start: its own toast. */
    val giftRewardXp: StateFlow<Int> = referralRewardClaimer.lastGiftXp

    val giftRewardGold: StateFlow<Int> = referralRewardClaimer.lastGiftGold

    fun consumeReferralRewardNotice() = referralRewardClaimer.consumeClaimedNotice()

    private val _penaltyWarning = MutableStateFlow<Penalty?>(null)

    /**
     * The rejected round the player is about to be told about, or null.
     *
     * Applied from the main menu because that is where every session starts:
     * somebody whose round was rejected overnight finds out the moment they
     * open the game, rather than whenever they next happen to visit some
     * particular screen.
     */
    val penaltyWarning: StateFlow<Penalty?> = _penaltyWarning.asStateFlow()

    // Declared before the init block below: its coroutine can run right up to these lines without ever suspending (nothing
    // to fetch), and a field still waiting for its initializer is null then, which crashed the app on opening.
    private val _compensation = MutableStateFlow<com.sualtikasifi.cizimhafiza.domain.model.Compensation?>(null)

    private var outstandingPenalties: List<Penalty> = emptyList()

    init {
        viewModelScope.launch {
            // Silent and empty on every ordinary launch, and its failures are
            // swallowed inside the repository: a network hiccup must never
            // stand between a player and their main menu.
            val found = penaltyRepository.outstanding()
            _compensation.value = penaltyRepository.pendingCompensations().takeIf { it.isNotEmpty() }?.let { list ->
                com.sualtikasifi.cizimhafiza.domain.model.Compensation(
                    id = list.first().id,
                    xpGranted = list.sumOf { it.xpGranted },
                    goldGranted = list.sumOf { it.goldGranted },
                    createdAtMillis = list.first().createdAtMillis
                )
            }
            if (found.isEmpty()) return@launch
            outstandingPenalties = found
            // One window for everything found, with the totals — nothing is taken until the player acknowledges it.
            _penaltyWarning.value = found.first().copy(
                xpRevoked = found.sumOf { it.xpRevoked },
                goldRevoked = found.sumOf { it.goldRevoked },
                strike = found.maxOf { it.strike },
                lockedUntilMillis = found.maxOf { it.lockedUntilMillis },
                // the window names the mode only when every one of them came from the daily challenge
                breaksDailyStreak = found.all { it.breaksDailyStreak },
                rounds = found.size,
                reasons = found.flatMap { it.reasons }.distinct(),
                evidence = found.flatMap { it.evidence }.take(com.sualtikasifi.cizimhafiza.util.ViolationFields.MAX_EVIDENCE),
                badName = found.firstNotNullOfOrNull { it.badName },
                doubled = found.all { it.doubled }
            )
        }
    }

    /** Win reward owed because a rival cheated in a room round this player lost; shown once, after any penalty window. */
    val compensation: StateFlow<com.sualtikasifi.cizimhafiza.domain.model.Compensation?> = _compensation.asStateFlow()

    /** "Tamam" on the compensation window: the reward is granted now. */
    fun dismissCompensation() {
        _compensation.value = null
        val owed = penaltyRepository.pendingCompensations()
        if (owed.isNotEmpty()) viewModelScope.launch { penaltyRepository.applyCompensations(owed) }
    }


    /** "Anladım": the window closes, and only now do the XP and gold come off — the home screen counts them down. */
    fun dismissPenaltyWarning() {
        _penaltyWarning.value = null
        val toApply = outstandingPenalties
        outstandingPenalties = emptyList()
        if (toApply.isNotEmpty()) viewModelScope.launch { penaltyRepository.apply(toApply) }
    }

    val dailyState: StateFlow<DailyChallengeState> = dailyChallengeRepository.state

    /**
     * A one-shot confirmation for the two rewarded streak actions below, so
     * the menu can say the ad actually paid out. Null once shown.
     */
    private val _streakToast = MutableStateFlow<StreakToast?>(null)
    val streakToast: StateFlow<StreakToast?> = _streakToast.asStateFlow()

    fun consumeStreakToast() { _streakToast.value = null }

    /** Records achievements earned outside a finished game (see AchievementUnlocker); the menu badge follows. */
    fun syncAchievements() { viewModelScope.launch { achievementUnlocker.sync() } }

    private val _ratingPrompt = MutableStateFlow(false)

    /** True when the one-time "rate us" ask should be on screen: from the third finished game on, asked here on the menu rather than on the result screen. */
    val ratingPrompt: StateFlow<Boolean> = _ratingPrompt.asStateFlow()

    fun checkRatingPrompt() {
        if (!_ratingPrompt.value && com.sualtikasifi.cizimhafiza.util.PostMatchPrompts.shouldShowRating(settingsRepository)) {
            _ratingPrompt.value = true
        }
    }

    fun dismissRatingPrompt() { _ratingPrompt.value = false }

    /** "Puanla" was tapped: the store opens and the ask never comes back. */
    fun ratingRated() { settingsRepository.ratingRated = true; _ratingPrompt.value = false }

    private val _signInPrompt = MutableStateFlow(false)

    /** True when the one-time (and 10th/30th game reminder) Google sign-in ask should be on screen: asked here, never on a result screen. */
    val signInPrompt: StateFlow<Boolean> = _signInPrompt.asStateFlow()

    fun checkSignInPrompt() {
        if (!_signInPrompt.value &&
            com.sualtikasifi.cizimhafiza.util.PostMatchPrompts.shouldShowSignIn(settingsRepository, authRepository.authState.value)
        ) {
            _signInPrompt.value = true
        }
    }

    fun dismissSignInPrompt() { _signInPrompt.value = false }

    /** When the 500-gold ad button unlocks again (epoch millis; in the past = ready now). */
    val adGoldNextAtMillis: StateFlow<Long> = settingsRepository.adGoldNextAtMillis

    /** Epoch day the free ad chest was last taken; anything but today means it is available. */
    val adChestNextAtMillis: StateFlow<Long> = settingsRepository.adChestNextAtMillis

    private val _freeChestReward = MutableStateFlow<com.sualtikasifi.cizimhafiza.domain.model.ChestReward?>(null)
    /** The free ad chest just opened, for the opening scene; cleared by [consumeFreeChestReward]. */
    val freeChestReward: StateFlow<com.sualtikasifi.cizimhafiza.domain.model.ChestReward?> = _freeChestReward.asStateFlow()

    fun consumeFreeChestReward() { _freeChestReward.value = null }

    fun watchAdForGold(activity: Activity) {
        if (!settingsRepository.isAdGoldReady()) return
        adManager.maybeShowRewarded(activity, "home_gold") { outcome ->
            when (outcome) {
                RewardedOutcome.EARNED -> if (settingsRepository.claimAdGold()) _streakToast.value = StreakToast.AdGoldEarned
                RewardedOutcome.SKIPPED -> Unit
                else -> _streakToast.value = StreakToast.AdUnavailable
            }
        }
    }

    /**
     * Whether a tap on "Hızlı Eşleş" should first ask about 30 minutes of double XP. Only after five finished Quick Match games, and when eight hours have passed since the last
     * question (whatever was answered), today still has one left, no event already gives 2x, nothing is running, the placement is on
     * in config/ads and an ad is loaded (an offer that makes the player wait is worse than none). Asking marks it as asked.
     */
    fun shouldOfferXpBoost(): Boolean {
        val now = System.currentTimeMillis()
        // not before the first five finished Quick Match games
        if (!com.sualtikasifi.cizimhafiza.util.XpBoostRules.enoughMatchesPlayed(settingsRepository.quickMatchGamesFinished)) return false
        if (xpBoost.multiplierNow(now) > 1.0 || xpBoost.offersLeft() <= 0 || !xpBoost.offerDue(now)) return false
        if ((xpEvent.value?.multiplier ?: 1.0) >= 2.0) return false
        if (!adManager.placementEnabled("xp_boost") || !adManager.rewardedReady()) return false
        xpBoost.markOffered(now)
        return true
    }

    /** The ad for the offer. [onEarned] when the 30 minutes have started, [onUnavailable] when it could not be shown (asked again later). */
    fun watchAdForXpBoost(activity: Activity, onEarned: () -> Unit, onUnavailable: () -> Unit) {
        if (xpBoost.multiplierNow() > 1.0 || xpBoost.offersLeft() <= 0) { onUnavailable(); return }
        adManager.maybeShowRewarded(activity, "xp_boost") { outcome ->
            when (outcome) {
                RewardedOutcome.EARNED -> { xpBoost.grant(); onEarned() }
                RewardedOutcome.SKIPPED -> onUnavailable()
                else -> { xpBoost.forgetOffer(); onUnavailable() }
            }
        }
    }

    fun watchAdForChest(activity: Activity) {
        if (!settingsRepository.isAdChestReady()) return
        adManager.maybeShowRewarded(activity, "home_free_chest") { outcome ->
            when (outcome) {
                RewardedOutcome.EARNED -> settingsRepository.claimAdChest()?.let { _freeChestReward.value = it }
                RewardedOutcome.SKIPPED -> Unit
                else -> _streakToast.value = StreakToast.AdUnavailable
            }
        }
    }

    /** Dismisses the rescue offer for this app session without spending it. */
    fun dismissRescuePrompt() = dailyChallengeRepository.dismissRescuePrompt()

    /**
     * Keeps a lapsed streak alive in exchange for a watched ad.
     *
     * The banked "streak freeze" this replaced was spent silently and shown
     * nowhere, so players only ever learned it existed by noticing a streak
     * that should have broken hadn't. A single deliberate offer, made at the
     * moment of the break, is both clearer and honest about its price.
     */
    fun rescueStreak(activity: Activity) {
        if (dailyChallengeRepository.state.value.rescuableStreak <= 0) return
        adManager.maybeShowRewarded(activity, "streak_rescue") { outcome ->
            val earned = outcome == RewardedOutcome.EARNED
            // The rescue dialog stays open on an unavailable ad, so the
            // player can simply tap again — no separate notice needed.
            if (earned && dailyChallengeRepository.rescueStreak()) {
                _streakToast.value = StreakToast.Rescued
            }
        }
    }

    /** Display name for the header — falls back to the localized default if none was chosen. */
    val nickname: StateFlow<String> = settingsRepository.nickname
        .map { it.trim().ifBlank { settingsRepository.nicknameOrDefault } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = settingsRepository.nicknameOrDefault
        )

    /** The player's own badge, shown on the menu so the level is always in sight. */
    val levelProgress: StateFlow<LevelProgressState> = settingsRepository.lifetimeXp
        .map { LevelProgressState.forXp(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LevelProgressState.forXp(0)
        )

    /** The player's own chosen ring (see AvatarFrame.resolve) for the menu's badge. */
    val selectedFrame: StateFlow<AvatarFrame> = combine(
        settingsRepository.selectedAvatarFrameId,
        settingsRepository.lifetimeXp
    ) { selectedId, xp -> AvatarFrame.resolve(selectedId, LevelProgressState.forXp(xp).level) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AvatarFrame.DEFAULT
        )

    val goldBalance: StateFlow<Int> = settingsRepository.goldBalance

    /** What the home screen's Rünler sign says under its name (see RuneTree.hint). */
    val runeHint: StateFlow<com.sualtikasifi.cizimhafiza.domain.model.RuneHint> =
        combine(settingsRepository.goldBalance, settingsRepository.runeLevels, settingsRepository.lifetimeXp) { gold, levels, xp ->
            com.sualtikasifi.cizimhafiza.domain.model.RuneTree.hint(levels, gold, com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel.levelForXp(xp))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Complete)

    private val runePromptSnoozedUntil = MutableStateFlow(settingsRepository.runePromptSnoozedUntil)

    /**
     * The mascot offers to show a player their first rune: they have never bought one, their gold buys one now, the
     * offer is switched on from the server (config/runes.firstRunePrompt) and they have not closed it in the last few
     * days. Buying any rune ends it for good.
     */
    val runePrompt: StateFlow<Boolean> = combine(runeHint, settingsRepository.runeLevels, runePromptSnoozedUntil) { hint, levels, until ->
        com.sualtikasifi.cizimhafiza.domain.model.RuneGates.firstRunePrompt &&
            com.sualtikasifi.cizimhafiza.domain.model.RuneTree.boughtLevels(levels) == 0 &&
            hint is com.sualtikasifi.cizimhafiza.domain.model.RuneHint.Affordable &&
            System.currentTimeMillis() >= until
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun runePromptShown() = runeFunnel.promptShown()

    /** "Göster": the offer turns into the guide on the rune map. */
    fun runePromptTapped() {
        runeFunnel.promptTapped()
        runeMapOpened("prompt")
    }

    /** The offer was closed: quiet for a few days (config/runes.promptSnoozeDays). */
    fun runePromptDismissed() {
        runeFunnel.promptDismissed()
        val until = System.currentTimeMillis() + com.sualtikasifi.cizimhafiza.domain.model.RuneGates.promptSnoozeDays * 24L * 60 * 60 * 1000
        settingsRepository.runePromptSnoozedUntil = until
        runePromptSnoozedUntil.value = until
    }

    /** The rune map is being opened from [source] ("chip", "mascot", "prompt", "tour"). */
    fun runeMapOpened(source: String) =
        runeFunnel.mapOpened(source, com.sualtikasifi.cizimhafiza.domain.model.RuneTree.boughtLevels(settingsRepository.runeLevels.value))

    val featureTourSeen: Boolean get() = settingsRepository.featureTourSeen
    fun markFeatureTourSeen() { settingsRepository.featureTourSeen = true; settingsRepository.runesTourSeen = true }

    /** A player who saw the tour before it had a rune page has not seen that page yet. */
    val runesTourSeen: Boolean get() = settingsRepository.runesTourSeen
    val nicknameRenameUsed: StateFlow<Boolean> = settingsRepository.nicknameRenameUsed

    init {
        // New players get "Karalak<number>" automatically; nothing is asked on first launch.
        viewModelScope.launch { usernameRepository.ensureUsername() }
    }



    /** The pen the player is drawing with, for the profile bar's "Kalemim" chip. */
    val selectedPen: StateFlow<PenSkin> = combine(
        settingsRepository.selectedPenSkinId,
        settingsRepository.lifetimeXp
    ) { selectedId, xp -> PenSkin.resolve(selectedId, LevelProgressState.forXp(xp).level) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PenSkin.DEFAULT
        )

    /** The full catalog for the frame picker sheet, each paired with whether it's unlocked/currently worn. */
    val avatarFrameItems: StateFlow<List<AvatarFrameUiItem>> = combine(
        settingsRepository.selectedAvatarFrameId,
        levelProgress,
        settingsRepository.earnedLeagueRewardIds,
        settingsRepository.ownedStoreIds
    ) { selectedId, progress, earned, owned ->
        val resolved = AvatarFrame.resolve(selectedId, progress.level)
        // A frame withdrawn from the store stays in the picker only for the players who already own it.
        AvatarFrame.entries.filter { !it.retired || "frame:${it.name}" in owned }.map {
            AvatarFrameUiItem(
                it,
                unlocked = it.isUnlockedBy(progress.level, earned, owned),
                selected = it == resolved
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AvatarFrame.entries.map { AvatarFrameUiItem(it, unlocked = it == AvatarFrame.DEFAULT, selected = it == AvatarFrame.DEFAULT) }
    )

    /** "AVATAR:<id>" (a gallery picture, see AvatarGallery) or "DINO"/"" (the Karalak mascot) — the player's choice, see [avatarPhoto]. */
    val avatarSource: StateFlow<String> = settingsRepository.avatarSource

    /** The picture inside the avatar frame: the gallery picture they chose, else the mascot. */
    val avatarPhoto: StateFlow<com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto> = settingsRepository.avatarSource
        .map { com.sualtikasifi.cizimhafiza.presentation.common.avatarPhotoOfSource(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            com.sualtikasifi.cizimhafiza.presentation.common.avatarPhotoOfSource(settingsRepository.avatarSource.value)
        )

    fun selectAvatarSource(source: String) = settingsRepository.setAvatarSource(source)

    /** Only ever called for a frame [AvatarFrameUiItem.unlocked] — see MainMenuScreen's picker sheet. */
    fun selectAvatarFrame(frame: AvatarFrame) = settingsRepository.setSelectedAvatarFrame(frame)

    /** The pen catalog, same shape as [avatarFrameItems] — see domain.model.PenSkin. */
    val penSkinItems: StateFlow<List<PenSkinUiItem>> = combine(
        settingsRepository.selectedPenSkinId,
        levelProgress,
        settingsRepository.earnedLeagueRewardIds,
        settingsRepository.ownedStoreIds
    ) { selectedId, progress, earned, owned ->
        val resolved = PenSkin.resolve(selectedId, progress.level)
        // A pen withdrawn from the game stays in the picker only for the players who already own it.
        PenSkin.entries.filter { !it.retired || "pen:${it.name}" in owned }.map {
            PenSkinUiItem(
                it,
                unlocked = it.isUnlockedBy(progress.level, earned, owned),
                selected = it == resolved
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PenSkin.entries.map { PenSkinUiItem(it, unlocked = it == PenSkin.DEFAULT, selected = it == PenSkin.DEFAULT) }
    )

    /** Only ever called for a pen [PenSkinUiItem.unlocked]. */
    fun selectPenSkin(skin: PenSkin) = settingsRepository.setSelectedPenSkin(skin)

    /**
     * Re-reads the daily state whenever the menu comes back into view — the
     * app can sit in the background across midnight, at which point a
     * "already done today" card is stale and today's challenge is waiting.
     */
    fun refreshDaily() {
        settingsRepository.refreshPeriodXp() // the month may have turned while the app sat open
        dailyChallengeRepository.refresh()
    }

    // Drives the small badge on the "İstatistikler" tile — cleared the next
    // time StatisticsScreen opens (see StatisticsViewModel.markAllSeen).
    /** True while no Google account is linked — the Ayarlar tile carries a dot nudging the player towards the Hesap row. */
    val accountNotLinked: StateFlow<Boolean> = authRepository.authState
        .map { it !is com.sualtikasifi.cizimhafiza.domain.repository.AuthState.Linked }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = false)

    val hasUnseenAchievement: StateFlow<Boolean> = achievementDao.observeUnseenCount()
        .map { it > 0 }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    /**
     * How many chest slots are already ready to open, for the badge on the
     * "Kasalarım" tile. Recomputed only when [SettingsRepository.chestSlots]
     * itself changes, not on a live tick — a chest that finishes unlocking
     * while the player is sitting on the main menu updates this the next
     * time chestSlots is touched (opening the Chests screen ticks live
     * instead, see ChestsViewModel), which is close enough for a nudge badge.
     */
    val readyChestCount: StateFlow<Int> = settingsRepository.chestSlots
        .map { slots -> slots.count { it?.isReady(System.currentTimeMillis()) == true } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    /**
     * How many friend requests are waiting, for the badge on the Arkadaşlar
     * tile.
     *
     * This count used to live on the online lobby's own button — one screen
     * deeper than the menu. A request only ever appears inside Arkadaşlarım,
     * so a badge you have to already be halfway there to see cannot do the
     * one job it exists for: telling somebody a request arrived. On the menu
     * it is in front of them every time they open the app.
     *
     * Widened to also count duels waiting to be played and duels this
     * player sent whose result just came back (see C2) — a duel a friend
     * sends has no push notification to announce it (a Firestore-write
     * trigger needs the Blaze plan this project deliberately doesn't use,
     * see functions/DEPLOY.md), so this badge is what stands in for one:
     * whatever needs this player's attention on the Friends screen shows up
     * here the moment the app is open, instead of staying invisible until
     * they happen to tap in on their own.
     *
     * An empty collection costs no document reads to watch, and a failure
     * shows no badge rather than an error — a home screen should not grow
     * one over a number this small.
     */
    val pendingFriendRequests: StateFlow<Int> = combine(
        friendRepository.observeFriendRequests().catch { emit(emptyList()) },
        duelRepository.observeIncomingDuels().catch { emit(emptyList()) },
        duelRepository.observeSentDuels().catch { emit(emptyList()) }
    ) { requests, incoming, sent ->
        requests.size + incoming.size + sent.count { it.status == DuelStatus.COMPLETE && !it.seenByChallenger }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )
}

/** What the daily login window is showing. */
sealed interface LoginPopup {
    /** Today's reward can be taken after [streakBefore] days in a row; [rescued] when an ad just saved a broken streak. */
    data class Claim(val streakBefore: Int, val rescued: Boolean = false, val insured: Boolean = false) : LoginPopup

    /** A day was missed: the [lostStreak]-day streak can be saved with an ad or started over. */
    data class Missed(val lostStreak: Int) : LoginPopup

    /** The reward was just taken: [day] of the calendar, the streak now [newStreak] days, plus a [milestone] chest on every 30th. */
    data class Claimed(
        val day: Int,
        val reward: com.sualtikasifi.cizimhafiza.domain.model.LoginDayReward,
        val newStreak: Int,
        val milestone: com.sualtikasifi.cizimhafiza.domain.model.ChestTier?
    ) : LoginPopup
}
