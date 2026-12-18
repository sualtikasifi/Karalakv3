package com.sualtikasifi.cizimhafiza.data.repository

import kotlinx.serialization.Serializable

/**
 * Everything that makes up a player's progress, in one value.
 *
 * Exists so the same snapshot can be written to two independent places —
 * the account's cloud backup and a local archive on this device (see
 * BackupRepositoryImpl.archiveLocally) — from one definition. Progress
 * used to live in exactly one destroyable place: a cloud document keyed by
 * a uid the player could stop being. Signing out then deleted the only
 * local copy on the strength of a cloud write nobody had verified, so a
 * single failed or skipped upload was the whole account, gone.
 *
 * Adding a field here means adding it to [BackupRepositoryImpl.buildSnapshot]
 * and to the apply path — a field this class does not carry is a field that
 * does not survive a sign-out.
 */
@Serializable
data class ProgressSnapshot(
    val lifetimeScore: Int,
    val lifetimeXp: Int,
    val lifetimeWordsDrawn: Int,
    val lifetimeGamesPlayed: Int,
    val lifetimePerfectRounds: Int,
    val lifetimeOnlineWins: Int,
    val bestStreak: Int,
    val nickname: String,
    val selectedAvatarFrameId: String,
    val selectedPenSkinId: String,
    val dailyLastCompletedEpochDay: Long,
    val dailyCurrentStreak: Int,
    val dailyBestStreak: Int,
    val unlockedAchievementIds: List<String>,
    /**
     * League prizes this account has won — see
     * SettingsRepository.earnedLeagueRewardIds.
     *
     * Carried here because it is the only record they were won. Nothing else
     * in the app can re-derive a prize: it is not a function of XP, level or
     * anything else a fresh install could recompute.
     */
    val earnedLeagueRewardIds: List<String>,
    /** One "worldId:levelIndex:stars:score" entry per cleared level. */
    val levelProgress: List<String>,
    /**
     * How many moderation penalties this device has applied — see
     * PenaltyRepository.
     *
     * Carried in the snapshot for one reason: XP is otherwise only ever
     * allowed to go UP. Both the local archive and the cloud restore refuse a
     * lower figure on purpose, because every account-loss bug in this area
     * looked like a smaller number arriving over a bigger one. A penalty is
     * the single legitimate exception, and this counter is how the guards
     * tell the two apart — a snapshot that has applied MORE penalties is
     * newer even when its XP is smaller.
     */
    val penaltiesApplied: Int = 0,
    /**
     * Chest gold (see SettingsRepository.goldBalance). The chests themselves
     * travel too — see [chestSlots]: a chest won on the account should still
     * be there after a reinstall or on a new phone.
     */
    val goldBalance: Int = 0,
    /** Store purchases ("pen:NAME" / "frame:NAME") — bought with gold, so they travel with it. */
    val ownedStoreIds: List<String> = emptyList(),
    /** Joker inventory as "TYPE:count" strings. */
    val jokerCounts: List<String> = emptyList(),
    /** Chest slots — see ChestBackupCodec. Travels with the account so a reinstall does not lose won chests. */
    val chestSlots: List<String> = emptyList(),
    /** Seed and position of this account's chest tier cycle — 0 when never generated. */
    val chestCycleSeed: Long = 0L,
    val chestCycleIndex: Int = 0,
    /** This month's league XP and the month it belongs to (LeaguePeriod id), so a reinstall does not zero the standings. */
    val periodXp: Int = 0,
    val periodId: Long = -1L,
    /** 2 from the version that reads the month's XP against the current month; older backups' periodXp is not trusted. */
    val periodXpVersion: Int = 0,
    /**
     * Home-screen ad rewards: when the 500-gold ad unlocks again, and when the free-chest ad does (it was once the day
     * the chest was last taken, hence the name; older backups hold a small day number, which reads as "ready").
     */
    val adGoldNextAt: Long = 0L,
    val adChestDay: Long = -1L,
    /** Giriş Serisi: consecutive days claimed and the epoch day of the last claim. */
    val loginStreak: Int = 0,
    val loginLastClaimDay: Long = -1L,
    /** Karalak Rünleri: level bought per rune id. */
    val runeLevels: Map<String, Int> = emptyMap(),
    /** Which unlocked achievements had their reward collected, so a reinstall does not hand rewards out twice or lose uncollected ones. */
    val claimedAchievementIds: List<String> = emptyList(),
    /** True when [claimedAchievementIds] is meaningful; older backups lack it and treat every unlock as already collected. */
    val claimsSaved: Boolean = false,
    /**
     * Today's daily-challenge result as "epochDay|1,0,1,1,0|score|xp|streak" (empty when there is none), so the
     * ticks and crosses on the home card — and the "done" state they belong to — survive signing in or out.
     * Without it a restore kept "completed today" but wiped which answers were right.
     */
    val dailyResult: String = "",
    /** 1 once the rating ask was shown, and how many Quick Match rounds were finished — so a reinstall does not ask again. */
    val ratingPromptShown: Int = 0,
    val quickMatchGames: Int = 0,
    /**
     * What the account earned this league month, by source (see EarnLog): which month, then XP and gold per source. Only read by
     * the developer panel, never restored into the game.
     */
    val earnedPeriod: Long = -1L,
    val xpSources: Map<String, Long> = emptyMap(),
    val goldSources: Map<String, Long> = emptyMap(),
    /** This month's gold that left the wallet, by sink (EarnLog.out). Only read by the server's economy watchdog and the panel. */
    val goldOut: Map<String, Long> = emptyMap(),
    /**
     * Which copy of the wallet wrote this (EconomyLedger.walletId): a restore, another account or another phone is another copy.
     * The economy watchdog compares two backups only when they come from the same one. Never restored.
     */
    val walletId: String = "",
    /** The picture inside the avatar frame (SettingsRepository.avatarSource: "AVATAR:<id>", or "" for the mascot) — without it a reinstall shows the mascot again. */
    val avatarSource: String = "",
    val backedUpAt: Long
) {
    /**
     * True when this snapshot holds nothing worth keeping. Used to refuse
     * to overwrite a real backup with an empty one — the shape every
     * account-loss bug in this area ultimately took.
     */
    val isEmpty: Boolean
        get() = lifetimeXp == 0 && lifetimeScore == 0 && lifetimeGamesPlayed == 0 &&
            unlockedAchievementIds.isEmpty() && levelProgress.isEmpty()

    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "penaltiesApplied" to penaltiesApplied,
        "lifetimeScore" to lifetimeScore,
        "lifetimeXp" to lifetimeXp,
        "lifetimeWordsDrawn" to lifetimeWordsDrawn,
        "lifetimeGamesPlayed" to lifetimeGamesPlayed,
        "lifetimePerfectRounds" to lifetimePerfectRounds,
        "lifetimeOnlineWins" to lifetimeOnlineWins,
        "bestStreak" to bestStreak,
        "nickname" to nickname,
        "selectedAvatarFrameId" to selectedAvatarFrameId,
        "selectedPenSkinId" to selectedPenSkinId,
        "dailyLastCompletedEpochDay" to dailyLastCompletedEpochDay,
        "dailyCurrentStreak" to dailyCurrentStreak,
        "dailyBestStreak" to dailyBestStreak,
        "unlockedAchievementIds" to unlockedAchievementIds,
        "earnedLeagueRewardIds" to earnedLeagueRewardIds,
        "levelProgress" to levelProgress,
        "goldBalance" to goldBalance,
        "ownedStoreIds" to ownedStoreIds,
        "jokerCounts" to jokerCounts,
        "chestSlots" to chestSlots,
        "chestCycleSeed" to chestCycleSeed,
        "chestCycleIndex" to chestCycleIndex,
        "periodXp" to periodXp,
        "periodId" to periodId,
        "periodXpVersion" to periodXpVersion,
        "adGoldNextAt" to adGoldNextAt,
        "adChestDay" to adChestDay,
        "loginStreak" to loginStreak,
        "loginLastClaimDay" to loginLastClaimDay,
        "runeLevels" to runeLevels,
        "claimedAchievementIds" to claimedAchievementIds,
        "claimsSaved" to claimsSaved,
        "dailyResult" to dailyResult,
        "ratingPromptShown" to ratingPromptShown,
        "quickMatchGames" to quickMatchGames,
        "earnedPeriod" to earnedPeriod,
        "xpSources" to xpSources,
        "goldSources" to goldSources,
        "goldOut" to goldOut,
        "walletId" to walletId,
        // the browser game writes the same document and marks it "web"; it keeps no earning log, so the watchdog skips its saves
        "client" to "android",
        "avatarSource" to avatarSource,
        "backedUpAt" to backedUpAt
    )

    companion object {

        /**
         * The inverse of [toFirestoreMap].
         *
         * Takes a plain map rather than a Firestore DocumentSnapshot so the
         * round trip can actually be tested. The pair of functions is the
         * narrowest point in the whole backup path — a field added to one
         * side and forgotten on the other silently stops surviving a
         * sign-out, with nothing failing and nothing to see until somebody
         * signs back in and finds it gone.
         */
        fun fromFirestoreMap(data: Map<String, Any?>): ProgressSnapshot = ProgressSnapshot(
            lifetimeScore = data.int("lifetimeScore"),
            lifetimeXp = data.int("lifetimeXp"),
            lifetimeWordsDrawn = data.int("lifetimeWordsDrawn"),
            lifetimeGamesPlayed = data.int("lifetimeGamesPlayed"),
            lifetimePerfectRounds = data.int("lifetimePerfectRounds"),
            lifetimeOnlineWins = data.int("lifetimeOnlineWins"),
            bestStreak = data.int("bestStreak"),
            nickname = data.str("nickname"),
            selectedAvatarFrameId = data.str("selectedAvatarFrameId"),
            selectedPenSkinId = data.str("selectedPenSkinId"),
            // -1 rather than 0: epoch day 0 is a real date (1 Jan 1970), so
            // a missing value has to be a day that cannot be mistaken for
            // one somebody played on.
            dailyLastCompletedEpochDay = data.long("dailyLastCompletedEpochDay", absent = -1L),
            dailyCurrentStreak = data.int("dailyCurrentStreak"),
            dailyBestStreak = data.int("dailyBestStreak"),
            unlockedAchievementIds = data.strings("unlockedAchievementIds"),
            earnedLeagueRewardIds = data.strings("earnedLeagueRewardIds"),
            levelProgress = data.strings("levelProgress"),
            goldBalance = data.int("goldBalance"),
            ownedStoreIds = data.strings("ownedStoreIds"),
            jokerCounts = data.strings("jokerCounts"),
            chestSlots = data.strings("chestSlots"),
            chestCycleSeed = data.long("chestCycleSeed"),
            chestCycleIndex = data.int("chestCycleIndex"),
            periodXp = data.int("periodXp"),
            periodId = data.long("periodId", absent = -1L),
            periodXpVersion = data.int("periodXpVersion"),
            adGoldNextAt = data.long("adGoldNextAt"),
            adChestDay = data.long("adChestDay", absent = -1L),
            loginStreak = data.int("loginStreak"),
            loginLastClaimDay = data.long("loginLastClaimDay", absent = -1L),
            runeLevels = (data["runeLevels"] as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toInt() ?: 0) } }?.toMap().orEmpty(),
            claimedAchievementIds = data.strings("claimedAchievementIds"),
            claimsSaved = data["claimsSaved"] as? Boolean ?: false,
            dailyResult = data.str("dailyResult"),
            ratingPromptShown = data.int("ratingPromptShown"),
            quickMatchGames = data.int("quickMatchGames"),
            earnedPeriod = data.long("earnedPeriod", absent = -1L),
            xpSources = (data["xpSources"] as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toLong() ?: 0L) } }?.toMap().orEmpty(),
            goldSources = (data["goldSources"] as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toLong() ?: 0L) } }?.toMap().orEmpty(),
            goldOut = (data["goldOut"] as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toLong() ?: 0L) } }?.toMap().orEmpty(),
            walletId = data.str("walletId"),
            avatarSource = data.str("avatarSource"),
            backedUpAt = data.long("backedUpAt")
        )

        /**
         * The copy with more progress in it, not simply the newer one.
         *
         * A cloud read that comes back empty does not mean "this account is
         * new" — it can equally mean the write never arrived. Trusting the
         * timestamp would then let an empty record overwrite real progress,
         * which is the shape every account-loss bug here has taken. Only
         * when both hold the same XP does recency decide.
         */
        fun richer(remote: ProgressSnapshot?, archived: ProgressSnapshot?): ProgressSnapshot? {
            val winner = pickRicher(remote, archived) ?: return null
            // League prizes are UNIONED across both copies rather than taken
            // from the winner alone. Everything else here is a number that
            // one side simply has more of; a prize is a fact, and two
            // devices can each hold a week the other never saw. Picking one
            // copy wholesale would quietly un-win the other's.
            val allRewards = (
                remote?.earnedLeagueRewardIds.orEmpty() + archived?.earnedLeagueRewardIds.orEmpty()
                ).distinct()
            return if (allRewards.size == winner.earnedLeagueRewardIds.size) winner
            else winner.copy(earnedLeagueRewardIds = allRewards)
        }

        private fun pickRicher(remote: ProgressSnapshot?, archived: ProgressSnapshot?): ProgressSnapshot? = when {
            remote == null -> archived
            archived == null -> remote
            // Penalties first, and deliberately ahead of XP: the whole point
            // of a penalty is that the smaller number is the correct one, so
            // asking "which has more XP" would hand the cheated total back
            // every time the account was restored.
            archived.penaltiesApplied > remote.penaltiesApplied -> archived
            remote.penaltiesApplied > archived.penaltiesApplied -> remote
            archived.lifetimeXp > remote.lifetimeXp -> archived
            remote.lifetimeXp > archived.lifetimeXp -> remote
            else -> if (archived.backedUpAt > remote.backedUpAt) archived else remote
        }

        private fun Map<String, Any?>.long(key: String, absent: Long = 0L): Long =
            (this[key] as? Number)?.toLong() ?: absent

        private fun Map<String, Any?>.int(key: String): Int = long(key).toInt()

        private fun Map<String, Any?>.str(key: String): String = this[key] as? String ?: ""

        /**
         * filterIsInstance rather than an unchecked cast to List<String>: the
         * cast succeeds on ANY list and only throws later, deep in the apply
         * path, where the failure would look like a corrupt account rather
         * than a corrupt field.
         */
        private fun Map<String, Any?>.strings(key: String): List<String> =
            (this[key] as? List<*>)?.filterIsInstance<String>().orEmpty()
    }
}
