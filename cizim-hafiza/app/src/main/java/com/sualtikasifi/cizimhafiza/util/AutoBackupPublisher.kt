package com.sualtikasifi.cizimhafiza.util

import android.util.Log
import com.sualtikasifi.cizimhafiza.domain.repository.AuthRepository
import com.sualtikasifi.cizimhafiza.domain.repository.AuthState
import com.sualtikasifi.cizimhafiza.domain.repository.BackupRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps a linked account's cloud backup current without the player ever
 * having to remember to press "Şimdi Yedekle".
 *
 * Before this, [BackupRepository.backupNow] only ever ran on an explicit
 * tap on the Hesap screen — a screen most players never revisit once
 * they've linked once. A phone lost or reset between that one tap and
 * whatever progress came after it would restore to a stale backup, which
 * defeats the entire point of linking in the first place.
 *
 * Follows [SettingsRepository]'s own observable progress fields the same
 * way [LeagueScorePublisher] follows league XP: a StateFlow-backed value
 * changing is itself the trigger, debounced so a whole match's worth of
 * per-word XP collapses into one write a few seconds after the player
 * stops earning, rather than one write per word.
 */
@Singleton
class AutoBackupPublisher @Inject constructor(
    private val authRepository: AuthRepository,
    private val backupRepository: BackupRepository,
    private val settingsRepository: SettingsRepository,
    private val dailyChallengeRepository: DailyChallengeRepository,
    private val achievementDao: com.sualtikasifi.cizimhafiza.data.local.dao.AchievementDao
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    /** Safe to call repeatedly; only the first call subscribes. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch {
            // The daily challenge is in here explicitly rather than riding on
            // the XP it happens to pay. A streak is the one piece of progress
            // a player counts in days, so it is also the one they notice
            // missing after a reinstall — and the flow that pays for it must
            // not be an accident of what else changed at the same time.
            // Chests, gold, jokers and store purchases too: opening a chest
            // moves gold and jokers but no XP, so without these a chest
            // opened right before a reinstall was never backed up.
            val progressChanged = combine(
                listOf<kotlinx.coroutines.flow.Flow<Any?>>(
                    settingsRepository.lifetimeXp,
                    settingsRepository.nickname,
                    settingsRepository.selectedAvatarFrameId,
                    settingsRepository.selectedPenSkinId,
                    settingsRepository.avatarSource,
                    dailyChallengeRepository.state,
                    settingsRepository.chestSlots,
                    settingsRepository.goldBalance,
                    settingsRepository.jokerCounts,
                    settingsRepository.ownedStoreIds,
                    // A collected achievement reward moves gold or XP too, but the flag itself is what a restore reads.
                    achievementDao.observeClaimedCount()
                )
            ) { Unit }

            combine(authRepository.authState, progressChanged) { authState, _ -> authState }
                .filterIsInstance<AuthState.Linked>()
                .debounce(BACKUP_DEBOUNCE_MS)
                .collect { runBackup() }
        }
    }

    /**
     * Called when the app leaves the foreground — a safety net alongside
     * the debounced trigger above, for the rarer change (an achievement
     * unlocking with no XP attached, a streak freeze) that this class's own
     * observed fields would not otherwise catch on their own.
     */
    fun backupNowIfLinked() {
        if (authRepository.authState.value !is AuthState.Linked) return
        scope.launch { runBackup() }
    }

    /**
     * Heals first, uploads second — and that order is the point.
     *
     * If a restore has failed and this account has come up empty, the very
     * next thing that would otherwise happen is this class faithfully
     * uploading the empty state over the account's good cloud backup. The
     * automatic backup would finish the job the bug started. Asking the
     * repository to put the account back BEFORE writing anything means the
     * worst case is a wasted preference read, and the best case is that the
     * player never finds out anything went wrong.
     */
    private suspend fun runBackup() {
        backupRepository.recoverIfEmptied()
            .onSuccess { recovered -> if (recovered) Log.w(TAG, "Recovered an emptied account before backing up") }
        backupRepository.backupNow().onFailure { NonFatal.report(TAG, "Auto backup failed", it) }
    }

    private companion object {
        const val TAG = "AutoBackupPublisher"

        /** Long enough to sit out a match's per-word XP, short enough to land before the app is closed. */
        /**
         * How long the progress must stand still before it is uploaded. It used to be 10 seconds, and a drawing game
         * moves gold and XP after every word, so one match of ten words could upload the whole snapshot several times:
         * for a signed-in player that is most of their daily Firestore writes. A minute still lands the progress long
         * before anything can be lost, and leaving the app (backupNowIfLinked) and signing out upload at once anyway.
         */
        const val BACKUP_DEBOUNCE_MS = 60_000L
    }
}
