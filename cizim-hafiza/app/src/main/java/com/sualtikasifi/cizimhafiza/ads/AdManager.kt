package com.sualtikasifi.cizimhafiza.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.firebase.analytics.FirebaseAnalytics
import com.sualtikasifi.cizimhafiza.BuildConfig
import com.sualtikasifi.cizimhafiza.util.GameConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AdMob infrastructure — see [GameConstants.ADMOB_ENABLED].
 *
 * Placement plan (per the product brief, to avoid accidental-click policy
 * issues): interstitial after the result screen (never mid-drawing/guessing),
 * rewarded ad offered opt-in for an extra hint / extra time, never auto-shown.
 */
@Singleton
class AdManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val adminStats: dagger.Lazy<com.sualtikasifi.cizimhafiza.util.AdminStats>,
    private val legalConsentStore: com.sualtikasifi.cizimhafiza.util.LegalConsentStore,
    private val remote: AdRemoteConfig
) {

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private val interstitialUnitId = BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID
    private val rewardedUnitId = BuildConfig.ADMOB_REWARDED_UNIT_ID
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // Which ad buttons players actually use, and whether the ad then paid out. Each call
    // site passes a short placement name; events carry it as the "placement" parameter.
    // Never allowed to affect an ad: analytics failing is silent.
    private val analytics by lazy { runCatching { FirebaseAnalytics.getInstance(context) }.getOrNull() }

    private fun logAdEvent(event: String, placement: String) {
        runCatching {
            analytics?.logEvent(event, android.os.Bundle().apply { putString("placement", placement) })
        }
        // The same event also feeds the developer panel's own counters (AdminStats).
        runCatching {
            adminStats.get().record(
                com.sualtikasifi.cizimhafiza.util.AdminStats.adKey(placement, event.removePrefix("ad_"))
            )
        }
    }

    // Preloaded ahead of time (see preloadInterstitial) so maybeShowInterstitial
    // can show instantly instead of eating a multi-second network load right
    // at the moment the player reaches the result screen. Plain var, not
    // synchronized: every AdMob SDK callback that touches this is delivered
    // on the main thread, same as every call site here.
    private var cachedInterstitial: InterstitialAd? = null
    private var cachedInterstitialAt = 0L
    private var interstitialLoading = false
    private var interstitialRetries = 0

    // Same single-threaded (main-thread callback) reasoning as
    // cachedInterstitial. rewardedLoading keeps a second preload from being
    // fired while one is already in flight, which would otherwise happen
    // every time a match ends near a hint request.
    private var cachedRewarded: RewardedAd? = null
    private var cachedRewardedAt = 0L
    private var rewardedLoading = false

    // initializeIfConsented can be reached more than once (a consent form
    // resolving after a configuration change), and MobileAds.initialize is
    // not free to repeat.
    private var initialized = false

    /**
     * Initialises the ads SDK — but only once [ConsentManager] reports that
     * ad requests are permitted for this player's jurisdiction. Calling this
     * unconditionally, as an earlier revision did, requests ads in the EEA
     * with no lawful basis.
     */
    fun initializeIfConsented(consentManager: ConsentManager) {
        if (!consentManager.canRequestAds) {
            Log.d(TAG, "Ads not initialised: consent not granted or unavailable")
            return
        }
        initializeIfEnabled()
    }

    private fun initializeIfEnabled() {
        if (!GameConstants.ADMOB_ENABLED || initialized) return
        initialized = true
        // General/mixed audience (not a children's-only app — see the
        // product decision on target audience): keeps personalized ads
        // available for a healthier eCPM, while MAX_AD_CONTENT_RATING_PG
        // still keeps a family-friendly ceiling on what can show. The Play
        // Console "target audience and content" declaration is a separate,
        // account-side step that has to be done manually — this only
        // configures the SDK's own request behavior.
        //
        // The player's age (the first-run year-of-birth question, see LegalConsentStore) narrows that: a player who may
        // be under 13 gets child-directed treatment (no personalisation, no ad ID, rated G), one who may be under 16
        // is tagged as under the age of consent (no personalisation). This runs after that question is answered —
        // MainActivity only asks for ad consent, and so only gets here, once it is.
        MobileAds.setRequestConfiguration(requestConfiguration())
        // Off the main thread, as Google advises: initialising the SDK reads its config from disk and can take long
        // enough to drop frames (or, on a slow phone, to trigger an ANR) if it runs on the UI thread. The ads
        // themselves are still loaded from the main thread once it is done.
        Thread({
            MobileAds.initialize(context) {
                mainHandler.post {
                    preloadInterstitial()
                    preloadRewarded()
                }
            }
        }, "ads-init").start()
    }

    /**
     * The player's age changed after ads were set up (their Google account's year of birth was adopted, see
     * AccountAgeSync): ads asked for from now on follow it, and any already loaded under the old one are dropped.
     */
    fun applyAudience() {
        if (!GameConstants.ADMOB_ENABLED || !initialized) return
        mainHandler.post {
            MobileAds.setRequestConfiguration(requestConfiguration())
            cachedInterstitial = null
            cachedRewarded = null
            preloadInterstitial()
            preloadRewarded()
        }
    }

    private fun requestConfiguration(): RequestConfiguration {
        val child = legalConsentStore.childMode.value
        return RequestConfiguration.Builder()
            .setMaxAdContentRating(if (child) RequestConfiguration.MAX_AD_CONTENT_RATING_G else RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
            .setTagForChildDirectedTreatment(
                if (child) RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE
                else RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED
            )
            .setTagForUnderAgeOfConsent(
                if (legalConsentStore.underConsentAge) RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE
                else RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED
            )
            // Developer phone (local.properties) always gets test ads, so
            // playing on it never counts as invalid traffic on real units.
            .setTestDeviceIds(listOfNotNull(BuildConfig.ADMOB_TEST_DEVICE_ID.takeIf { it.isNotBlank() }))
            .build()
    }

    /**
     * Makes sure BOTH ad types are sitting ready. Safe to call as often as
     * wanted — it is a no-op for anything already cached and fresh. Called
     * when a game screen opens, so by the time the player taps "+10 sn" (or
     * finishes a round) the ad is already in memory instead of being fetched
     * on the spot, and so an ad that sat cached past AdMob's ~1 hour expiry
     * is replaced before it can fail to show.
     */
    fun warmUp() {
        remote.refresh()
        if (!GameConstants.ADMOB_ENABLED || !initialized) return
        dropStale()
        preloadInterstitial()
        preloadRewarded()
    }

    /** Ads expire about an hour after loading — an expired one fails at show time, the worst moment to find out. */
    private fun dropStale() {
        val now = System.currentTimeMillis()
        if (cachedInterstitial != null && now - cachedInterstitialAt > AD_FRESH_MILLIS) cachedInterstitial = null
        if (cachedRewarded != null && now - cachedRewardedAt > AD_FRESH_MILLIS) cachedRewarded = null
    }

    /**
     * Fetches an interstitial in the background and holds onto it until
     * [maybeShowInterstitial] consumes it. A no-op if one is already cached
     * or ads are disabled — safe to call opportunistically (called once at
     * app start, and again every time [maybeShowInterstitial] runs, so the
     * cache is topped back up right after being spent).
     */
    private fun preloadInterstitial() {
        if (!GameConstants.ADMOB_ENABLED || cachedInterstitial != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(
            context,
            interstitialUnitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialLoading = false
                    interstitialRetries = 0
                    cachedInterstitial = ad
                    cachedInterstitialAt = System.currentTimeMillis()
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    interstitialLoading = false
                    Log.d(TAG, "Interstitial preload failed: ${adError.message}")
                    // Backed-off retry, same as the rewarded one: a single
                    // failed fill used to leave the cache empty until the
                    // next game happened to top it up.
                    if (interstitialRetries < PRELOAD_RETRIES) {
                        val delayMillis = RETRY_BASE_MILLIS shl interstitialRetries
                        interstitialRetries++
                        mainHandler.postDelayed({ preloadInterstitial() }, delayMillis)
                    }
                }
            }
        )
    }

    /**
     * Call after the result screen is shown, never between drawing/guessing
     * turns. Shows instantly if [preloadInterstitial] already has one ready;
     * only falls back to an on-demand load (with its multi-second delay) on
     * the rare occasion nothing was preloaded yet. A load failure or a
     * disabled flag both fall straight through to [onDismissed] so the
     * result screen is never blocked on an ad.
     *
     * Frequency — the balance between revenue and AdMob's invalid-traffic /
     * "too many interstitials" scrutiny: one ad after every
     * [INTERSTITIAL_EVERY_N_GAMES]nd finished game (Hızlı Eşleş, offline and
     * online share one counter, persisted so it survives an app restart; the
     * very first game never shows one), but never closer than
     * [MIN_INTERSTITIAL_GAP_MILLIS] to the previous ad, so a run of very
     * short games can't stack them. A game that would have shown an ad but
     * falls inside that gap simply shows none; the next eligible game does.
     * [force] skips both checks for the one placement (the daily challenge,
     * once a day) meant to show every time.
     */
    fun maybeShowInterstitial(
        activity: Activity,
        onDismissed: () -> Unit,
        force: Boolean = false,
        /**
         * With [force]: the shortest time since the previous interstitial for
         * this one to still show. 0 (the daily challenge) shows every time;
         * the Bölümler levels use a short gap so failing and instantly
         * retrying an even level does not stack ads back to back.
         */
        forceMinGapMillis: Long = 0L,
        /** Where the ad was triggered, for analytics only. */
        placement: String = "interstitial"
    ) {
        if (countFinishedGame(force, forceMinGapMillis, placement)) showDueInterstitial(activity, placement, onDismissed)
        else onDismissed()
    }

    /**
     * The first half of [maybeShowInterstitial], for a result screen that shows its ad only when the player LEAVES it:
     * counts the finished game (when the result appears, so a game whose result was closed by killing the app still
     * counts) and says whether this game is one the cadence gives an ad to. The ad itself waits for
     * [showDueInterstitial] on the way out — an ad that opens by itself over a result the player is reading, or a
     * moment late while they reach for "Tekrar oyna", is the unexpected interstitial AdMob counts accidental clicks on.
     */
    fun countFinishedGame(force: Boolean = false, forceMinGapMillis: Long = 0L, placement: String = "interstitial"): Boolean {
        runCatching { adminStats.get().record("games__finished__$placement") }
        if (!GameConstants.ADMOB_ENABLED) return false
        countResultSeen()
        if (force && forceMinGapMillis > 0L) {
            val sinceLast = System.currentTimeMillis() - prefs.getLong(KEY_LAST_AD_AT, 0L)
            if (sinceLast < forceMinGapMillis) {
                warmUp()
                return false
            }
        }
        if (!force) {
            // Lifetime finished-game counter: the very first game never shows an
            // ad, after that every INTERSTITIAL_EVERY_N_GAMES-th game does
            // (2nd, 4th, 6th, ...) — unless the previous ad was too recent.
            val games = prefs.getInt(KEY_TOTAL_GAMES, 0) + 1
            prefs.edit().putInt(KEY_TOTAL_GAMES, games).apply()
            val sinceLast = System.currentTimeMillis() - prefs.getLong(KEY_LAST_AD_AT, 0L)
            if (games < INTERSTITIAL_EVERY_N_GAMES ||
                games % INTERSTITIAL_EVERY_N_GAMES != 0 ||
                sinceLast < MIN_INTERSTITIAL_GAP_MILLIS
            ) {
                warmUp() // keep the cache warm for next time either way
                return false
            }
        }
        warmUp()
        return true
    }

    /**
     * The second half: the ad [countFinishedGame] said was due, shown now (the player has just pressed a button to
     * leave). The gate is asked here, not when the result appeared, so a rewarded ad watched on the result screen
     * (double XP, a chest) still keeps an interstitial from following it straight away.
     */
    fun showDueInterstitial(activity: Activity, placement: String, onDismissed: () -> Unit) {
        // The one door: new-player grace, the gap between any two full-screen ads, the quiet after a rewarded one, the hourly
        // cap, and the switch in config/ads (see AdGate / AdRemoteConfig).
        if (!GameConstants.ADMOB_ENABLED || !gateAllows(placement, prefs.getInt(KEY_RESULTS_SEEN, 0))) {
            warmUp()
            onDismissed()
            return
        }
        showInterstitialNow(activity, placement, onDismissed)
    }

    /** Shows the preloaded interstitial (or, for a moment, loads one) now: every check has already passed. */
    private fun showInterstitialNow(activity: Activity, placement: String, onDismissed: () -> Unit) {
        dropStale()
        val preloaded = cachedInterstitial
        if (preloaded != null) {
            cachedInterstitial = null
            preloaded.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() = recordInterstitialShown(placement)
                override fun onAdClicked() = recordAdClick(placement)
                override fun onAdDismissedFullScreenContent() {
                    onDismissed()
                    preloadInterstitial()
                }
                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    onDismissed()
                    preloadInterstitial()
                }
            }
            trackRevenue(preloaded, placement)
            preloaded.show(activity)
            return
        }

        // Nothing preloaded (e.g. the very first match right after a cold
        // start, before the initial preload finished) — fall back to an
        // on-demand load, but only for a moment. An ad that arrives later
        // would open over whatever the player has moved on to, which is
        // exactly the "unexpected interstitial" AdMob penalises: past
        // ON_DEMAND_INTERSTITIAL_TIMEOUT_MILLIS the result screen goes on
        // without one, and a late ad is kept for the next eligible game.
        var settled = false
        val finish = {
            if (!settled) {
                settled = true
                onDismissed()
            }
        }
        val timeout = Runnable {
            if (!settled) Log.d(TAG, "Interstitial took too long to load; skipped this time")
            finish()
        }
        mainHandler.postDelayed(timeout, ON_DEMAND_INTERSTITIAL_TIMEOUT_MILLIS)
        InterstitialAd.load(
            context,
            interstitialUnitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    mainHandler.removeCallbacks(timeout)
                    if (settled || activity.isFinishing || activity.isDestroyed) {
                        if (cachedInterstitial == null) {
                            cachedInterstitial = ad
                            cachedInterstitialAt = System.currentTimeMillis()
                        }
                        finish()
                        return
                    }
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdShowedFullScreenContent() = recordInterstitialShown(placement)
                        override fun onAdClicked() = recordAdClick(placement)
                        override fun onAdDismissedFullScreenContent() = finish()
                        override fun onAdFailedToShowFullScreenContent(adError: AdError) = finish()
                    }
                    trackRevenue(ad, placement)
                    ad.show(activity)
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    mainHandler.removeCallbacks(timeout)
                    Log.d(TAG, "Interstitial failed to load: ${adError.message}")
                    finish()
                }
            }
        )
    }

    /**
     * An interstitial at a natural pause that is not a finished game (a chest opened, a finished duel's result closed): only every
     * [everyN]th time, and through the same gate as every other interstitial (gap, quiet after a rewarded ad, hourly cap, new-player
     * grace, the switch in config/ads). The player has just pressed a button, so this is never an ad that appears by itself.
     */
    fun maybeShowAtBreak(activity: Activity, placement: String, everyN: Int, onDismissed: () -> Unit = {}) {
        if (!GameConstants.ADMOB_ENABLED) {
            onDismissed()
            return
        }
        val key = "break_count_$placement"
        val count = prefs.getInt(key, 0) + 1
        prefs.edit().putInt(key, count).apply()
        if (count % everyN != 0 || !gateAllows(placement, prefs.getInt(KEY_RESULTS_SEEN, 0))) {
            warmUp()
            onDismissed()
            return
        }
        showInterstitialNow(activity, placement, onDismissed)
    }

    /**
     * Impression-level revenue for the developer panel: AdMob reports what each shown ad earned (in
     * micros of the account's currency) through OnPaidEventListener. Summed per placement in
     * AdminStats as `rev__<placement>__micros`, with the currency counted once per impression as
     * `revcur__<CODE>`. Only reported when the AdMob account has impression-level revenue on.
     */
    private fun trackRevenue(ad: Any, placement: String) {
        val listener = com.google.android.gms.ads.OnPaidEventListener { value ->
            runCatching {
                val stats = adminStats.get()
                stats.record("rev__${placement}__micros", value.valueMicros)
                stats.record("revcur__${value.currencyCode}")
            }
        }
        runCatching {
            when (ad) {
                is InterstitialAd -> ad.onPaidEventListener = listener
                is RewardedAd -> ad.onPaidEventListener = listener
            }
        }
    }

    /**
     * A tap on an ad, for the developer panel's counters only (never Analytics: a click is not a product event). The economy
     * watchdog reads it: a device tapping its own ads again and again is the pattern AdMob treats as invalid traffic, and it
     * is cheaper to see it in the panel than in a suspended ad account.
     */
    private fun recordAdClick(placement: String) {
        runCatching { adminStats.get().record(com.sualtikasifi.cizimhafiza.util.AdminStats.adKey(placement, "clicked")) }
    }

    /** Only an ad that actually reached the screen starts the gap — a failed one must not cost the player their next chance. */
    private fun recordInterstitialShown(placement: String) {
        logAdEvent("ad_interstitial_shown", placement)
        val now = System.currentTimeMillis()
        prefs.edit()
            .putLong(KEY_LAST_AD_AT, now)
            .putLong(KEY_LAST_FULLSCREEN_AT, now)
            .putString(KEY_RECENT_INTERSTITIALS, AdGate.keepRecent(recentInterstitials() + now, now).joinToString(","))
            .apply()
    }

    /** Counts this finished game; an install that already had games before this counter existed is not treated as new. */
    private fun countResultSeen(): Int {
        var seen = prefs.getInt(KEY_RESULTS_SEEN, -1)
        if (seen < 0) seen = if (prefs.contains(KEY_TOTAL_GAMES) || prefs.contains(KEY_LAST_AD_AT)) AdGate.DEFAULT_NEW_PLAYER_RESULTS else 0
        seen++
        prefs.edit().putInt(KEY_RESULTS_SEEN, seen).apply()
        return seen
    }

    private fun recentInterstitials(): List<Long> =
        prefs.getString(KEY_RECENT_INTERSTITIALS, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    /** The account's level, read from the settings file (restored with the account after a reinstall). */
    private fun playerLevel(): Int = runCatching {
        val xp = context.getSharedPreferences(com.sualtikasifi.cizimhafiza.util.SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(com.sualtikasifi.cizimhafiza.util.SettingsRepository.KEY_LIFETIME_XP, 0)
        com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel.levelForXp(xp)
    }.getOrDefault(1)

    private fun gateAllows(placement: String, resultsSeen: Int): Boolean {
        if (remote.isOff(placement)) return false
        val state = AdGate.State(
            resultsSeen = resultsSeen,
            lastFullscreenAt = prefs.getLong(KEY_LAST_FULLSCREEN_AT, 0L),
            lastRewardedAt = prefs.getLong(KEY_LAST_REWARDED_AT, 0L),
            recentInterstitials = recentInterstitials(),
            level = playerLevel()
        )
        return AdGate.allows(state, remote.gateLimits(), System.currentTimeMillis())
    }

    /** Whether a placement may be offered at all (config/ads): a rewarded button for a switched-off placement is simply not drawn. */
    fun placementEnabled(placement: String): Boolean = GameConstants.ADMOB_ENABLED && !remote.isOff(placement)

    /** A rewarded ad is loaded and fresh, so a button that offers one can be drawn: an offer that then makes the player wait is worse than none. */
    fun rewardedReady(): Boolean {
        if (!GameConstants.ADMOB_ENABLED) return false
        dropStale()
        return cachedRewarded != null
    }

    /** A rewarded ad is on screen: it starts the quiet that keeps an interstitial from following it. */
    private fun recordRewardedShown() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_FULLSCREEN_AT, now).putLong(KEY_LAST_REWARDED_AT, now).apply()
    }

    /**
     * Fetches a rewarded ad in the background and holds it until
     * [maybeShowRewarded] consumes it. Same rationale as
     * [preloadInterstitial], but the payoff is larger: a rewarded ad is
     * always requested at a moment the game clock is deliberately stopped
     * (see GameViewModel.useHint), so every second spent loading is a second
     * the player sits looking at a frozen countdown and a "Yükleniyor…"
     * label wondering whether the button worked.
     */
    private var rewardedRetries = 0

    private fun scheduleRewardedPreloadRetry() {
        if (rewardedRetries >= PRELOAD_RETRIES) return
        val delayMillis = RETRY_BASE_MILLIS shl rewardedRetries
        rewardedRetries++
        mainHandler.postDelayed({ preloadRewarded() }, delayMillis)
    }

    private fun preloadRewarded() {
        if (!GameConstants.ADMOB_ENABLED || cachedRewarded != null || rewardedLoading) return
        rewardedLoading = true
        RewardedAd.load(
            context,
            rewardedUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedLoading = false
                    rewardedRetries = 0
                    cachedRewarded = ad
                    cachedRewardedAt = System.currentTimeMillis()
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    rewardedLoading = false
                    Log.d(TAG, "Rewarded preload failed: ${adError.message}")
                    // One failed fill used to mean no rewarded ad for the
                    // rest of the session: nothing ever tried again until a
                    // player tapped, and that tap then had to wait on a
                    // fresh network load that could fail the same way. Retry
                    // on a backoff so the cache is usually warm by the time
                    // anyone asks.
                    scheduleRewardedPreloadRetry()
                }
            }
        )
    }

    /**
     * User-initiated only (e.g. "extra hint" button) — never auto-triggered.
     *
     * Reports *why* no reward was granted, not merely that none was. A
     * player who skipped the video and a player whose ad never loaded both
     * used to arrive as `false`, so the screen could only sit on
     * "Yükleniyor…" forever and say nothing — the reported bug. The two
     * cases need different answers: one is a choice, the other is worth
     * apologising for and worth offering again.
     */
    fun maybeShowRewarded(activity: Activity, placement: String = "unknown", onResult: (RewardedOutcome) -> Unit) {
        logAdEvent("ad_reward_requested", placement)
        if (!GameConstants.ADMOB_ENABLED) {
            logAdEvent("ad_reward_unavailable", placement)
            onResult(RewardedOutcome.UNAVAILABLE)
            return
        }

        // onReward drives resuming a paused game countdown, so it must fire
        // exactly once no matter which SDK callback path is taken — a
        // double-resume would start two competing timer coroutines, and a
        // missed one would leave the round frozen forever.
        var settled = false
        val settle: (RewardedOutcome) -> Unit = { outcome ->
            if (!settled) {
                settled = true
                logAdEvent(
                    when (outcome) {
                        RewardedOutcome.EARNED -> "ad_reward_earned"
                        RewardedOutcome.SKIPPED -> "ad_reward_skipped"
                        RewardedOutcome.UNAVAILABLE -> "ad_reward_unavailable"
                    },
                    placement
                )
                onResult(outcome)
                preloadRewarded() // top the cache back up for next time
            }
        }

        fun show(ad: RewardedAd) {
            // onAdDismissedFullScreenContent always fires once the ad closes,
            // whether the viewer watched to completion or skipped early — by
            // then `earned` already reflects whether the reward callback
            // fired first, so skipping early correctly resolves as no reward.
            var earned = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() = recordRewardedShown()

                override fun onAdClicked() = recordAdClick(placement)

                override fun onAdDismissedFullScreenContent() =
                    settle(if (earned) RewardedOutcome.EARNED else RewardedOutcome.SKIPPED)

                // Failing to *show* an ad that loaded is the player's
                // problem to be told about, not their choice — same answer
                // as never having one to show.
                override fun onAdFailedToShowFullScreenContent(adError: AdError) =
                    settle(RewardedOutcome.UNAVAILABLE)
            }
            trackRevenue(ad, placement)
            ad.show(activity) { earned = true }
        }

        dropStale()
        val preloaded = cachedRewarded
        if (preloaded != null) {
            cachedRewarded = null
            show(preloaded)
            return
        }

        // Asked for by a tap, so a short wait is expected — but not an open-ended one: past
        // ON_DEMAND_REWARDED_TIMEOUT_MILLIS the player is told none is available (and can tap again), and an ad that turns
        // up later is kept for that next tap instead of opening on its own.
        val timeout = Runnable { settle(RewardedOutcome.UNAVAILABLE) }
        mainHandler.postDelayed(timeout, ON_DEMAND_REWARDED_TIMEOUT_MILLIS)
        RewardedAd.load(
            context,
            rewardedUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    mainHandler.removeCallbacks(timeout)
                    if (settled || activity.isFinishing || activity.isDestroyed) {
                        if (cachedRewarded == null) {
                            cachedRewarded = ad
                            cachedRewardedAt = System.currentTimeMillis()
                        }
                        settle(RewardedOutcome.UNAVAILABLE)
                        return
                    }
                    show(ad)
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    mainHandler.removeCallbacks(timeout)
                    Log.d(TAG, "Rewarded ad failed to load: ${adError.message}")
                    settle(RewardedOutcome.UNAVAILABLE)
                }
            }
        )
    }

    private companion object {
        const val TAG = "AdManager"
        const val PREFS_NAME = "ad_manager_prefs"
        const val KEY_TOTAL_GAMES = "total_finished_games"
        const val KEY_LAST_AD_AT = "last_interstitial_at"
        const val KEY_LAST_FULLSCREEN_AT = "last_fullscreen_at"
        const val KEY_LAST_REWARDED_AT = "last_rewarded_at"
        const val KEY_RECENT_INTERSTITIALS = "recent_interstitials"
        const val KEY_RESULTS_SEEN = "results_seen"

        /** How long a result screen waits for an interstitial that was not preloaded before going on without one. */
        const val ON_DEMAND_INTERSTITIAL_TIMEOUT_MILLIS = 3_500L
        /** How long a tapped rewarded ad may take to load before the player is told none is available. */
        const val ON_DEMAND_REWARDED_TIMEOUT_MILLIS = 8_000L

        /** Every 2nd finished game (the first never) — see [maybeShowInterstitial]. Matches the Play listing and privacy policy. */
        const val INTERSTITIAL_EVERY_N_GAMES = 2

        /** Never two interstitials closer together than this, however short the games between them. */
        const val MIN_INTERSTITIAL_GAP_MILLIS = 3 * 60 * 1000L

        /** Cached ads are dropped after this — AdMob expires them at about an hour. */
        const val AD_FRESH_MILLIS = 55 * 60 * 1000L

        /** How many times a failed preload is retried before giving up for this session. */
        const val PRELOAD_RETRIES = 4
        const val RETRY_BASE_MILLIS = 15_000L
    }
}

/** Why a rewarded ad did or did not pay out — see AdManager.maybeShowRewarded. */
enum class RewardedOutcome {
    /** Watched to the point the SDK granted the reward. */
    EARNED,

    /** Shown, but closed early — a deliberate choice, so nothing to report. */
    SKIPPED,

    /** Never shown: no fill, a load error, or ads disabled. Worth telling the player. */
    UNAVAILABLE
}
