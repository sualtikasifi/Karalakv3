package com.sualtikasifi.cizimhafiza.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.sualtikasifi.cizimhafiza.domain.model.DailyChallengeResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything that persists about the daily challenge: whether today's is
 * done, how long the streak is, and how many misses the player can still
 * absorb.
 *
 * Kept in SharedPreferences alongside [SettingsRepository]'s other lifetime
 * counters for the same reason those are — Room runs with
 * fallbackToDestructiveMigration(), and a streak someone has held for two
 * months must not be a schema change away from disappearing.
 *
 * Deliberately separate from [SettingsRepository]'s `currentStreak`, which
 * counts *any* day the player opened a game. The daily streak is the one
 * with something at stake, so conflating the two would let a casual solo
 * game silently keep a "daily" streak alive.
 */
@Singleton
class DailyChallengeRepository @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<DailyChallengeState> = _state.asStateFlow()

    /** Re-reads the stored state; call when the day may have rolled over while the app sat open. */
    fun refresh() {
        _state.value = readState()
    }

    /**
     * Records a finished attempt and returns the resulting state.
     *
     * Extends the streak when yesterday was played, and otherwise starts
     * again at 1. Nothing bridges a gap automatically any more: a missed day
     * is recovered deliberately, by watching an ad ([rescueStreak]), and
     * only within [MAX_RESCUE_GAP_DAYS]. The
     * caller is responsible for having checked [DailyChallengeState.isAvailableToday]
     * first — a second call on the same day is ignored rather than
     * double-counting the streak.
     *
     * [xpForStreak] computes the total XP to award from the *actual*
     * resulting streak — not a guess made before a reset is
     * accounted for. Passing a plain number here would occasionally overpay
     * (a caller assuming the streak extends when it's actually about to
     * reset to 1) or, with a rate that climbs by streak tier, credit a tier
     * the streak never really reached.
     */
    fun recordCompletion(correctFlags: List<Boolean>, score: Int, xpForStreak: (Int) -> Int): DailyChallengeState {
        val today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        val last = lastCompletedEpochDay
        if (last == today) return _state.value

        val gap = if (last < 0) Long.MAX_VALUE else today - last
        val newStreak = if (gap == 1L) currentStreak + 1 else 1
        val xpEarned = xpForStreak(newStreak)

        prefs.edit {
            // Device-level too: this key is NOT account-scoped, so switching or signing out of an account cannot hand the
            // day's challenge back (see carryTodayOver).
            putLong(KEY_DEVICE_PLAYED_DAY, today)
            putLong(KEY_LAST_COMPLETED, today)
            putInt(KEY_CURRENT_STREAK, newStreak)
            if (newStreak > bestStreak) putInt(KEY_BEST_STREAK, newStreak)
            putLong(KEY_RESULT_DAY, today)
            putString(KEY_RESULT_FLAGS, correctFlags.joinToString(",") { if (it) "1" else "0" })
            putInt(KEY_RESULT_SCORE, score)
            putInt(KEY_RESULT_XP, xpEarned)
            putInt(KEY_RESULT_STREAK, newStreak)
        }
        _state.value = readState()
        return _state.value
    }

    /**
     * Resets the streak to 0 after a reviewer catches a typed-not-drawn
     * daily-challenge attempt (see ModerationRepository.rejectDailyChallenge /
     * PenaltyRepositoryImpl) — a streak partly built on that attempt was
     * never really kept. Leaves [KEY_LAST_COMPLETED] alone: the player still
     * used up today's attempt (they cannot replay it), they just don't get
     * to count it toward a streak.
     */
    fun breakStreak() {
        if (currentStreak == 0) return
        prefs.edit { putInt(KEY_CURRENT_STREAK, 0) }
        _state.value = readState()
    }

    /**
     * Keeps a streak alive across a missed day or two, in exchange for a
     * watched rewarded ad.
     *
     * This replaced a stock of "streak freezes" the player banked in advance
     * and spent silently. Banking never worked as a mechanic here: the count
     * was invisible until it had already been spent, so a player learned the
     * feature existed only by noticing a streak that should have broken
     * hadn't. A deliberate offer at the moment of the break is both clearer
     * and honest — the player chooses to keep it, and knows what it cost.
     *
     * Bounded by [MAX_RESCUE_GAP_DAYS] and to one rescue per day, so it
     * covers a forgotten evening or a weekend away, not a fortnight: a
     * streak an ad can always resurrect is not a streak.
     *
     * Implemented by backdating the last-completed day to yesterday, so
     * today's challenge then extends the restored streak through the normal
     * path in [recordCompletion] with no special case anywhere.
     */
    /**
     * Hides the rescue offer for this app session without spending it, and
     * counts the refusal. Someone who dismisses it by reflex still gets it
     * back on their next visit rather than losing a long streak to one stray
     * tap; but once the same lapse has been turned down [RescueRefusals.MAX]
     * times it is not offered again — pressing on past that reads as nagging.
     * A later streak that lapses is a new break and is offered afresh.
     */
    fun dismissRescuePrompt() {
        if (!rescuePromptDismissed) {
            val lapse = lastCompletedEpochDay
            val refusals = RescueRefusals.next(prefs.getLong(KEY_RESCUE_REFUSED_FOR, -1L), prefs.getInt(KEY_RESCUE_REFUSALS, 0), lapse)
            prefs.edit {
                putLong(KEY_RESCUE_REFUSED_FOR, lapse)
                putInt(KEY_RESCUE_REFUSALS, refusals)
            }
        }
        rescuePromptDismissed = true
        _state.value = readState()
    }

    @Volatile
    private var rescuePromptDismissed = false

    fun rescueStreak(): Boolean {
        val today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        if (_state.value.rescuableStreak <= 0) return false
        prefs.edit {
            putLong(KEY_LAST_COMPLETED, today - 1)
            putLong(KEY_LAST_RESCUE_DAY, today)
        }
        _state.value = readState()
        return true
    }

    /**
     * Erases this player's whole daily-challenge history — the streak, and
     * just as importantly today's stored RESULT. Without the result keys a
     * switched-to account would open the menu to a "bugün tamamlandı" card
     * showing the previous account's score, and could not play the day's
     * challenge at all because the day was already marked complete.
     */
    fun clearAccountScopedState() {
        // commit(), not apply(): the caller restarts the process right
        // after, and an asynchronous write could still be in flight when it
        // does — see SettingsRepository.clearAccountScopedState.
        val kept = capturePlayedToday()
        prefs.edit(commit = true) {
            stageAccountScopedClear()
            kept?.let { carryTodayOver(it, accountLast = -1L, accountStreak = 0, accountBest = 0) }
        }
        _state.value = readState()
    }

    /** Today's play on THIS device: its result keys (when still held), or just the fact it happened. */
    private class PlayedToday(val flags: String, val score: Int, val xp: Int, val streak: Int, val hasResult: Boolean)

    /**
     * Whether this device already finished today's daily, whichever account did it — read BEFORE an account switch or a
     * sign-out wipe clears the account-scoped keys. Null when today's is still open.
     */
    private fun capturePlayedToday(): PlayedToday? {
        val today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        val played = prefs.getLong(KEY_DEVICE_PLAYED_DAY, -1L) == today || lastCompletedEpochDay == today
        if (!played) return null
        val hasResult = prefs.getLong(KEY_RESULT_DAY, -1L) == today
        return PlayedToday(
            flags = prefs.getString(KEY_RESULT_FLAGS, "").orEmpty(),
            score = prefs.getInt(KEY_RESULT_SCORE, 0),
            xp = prefs.getInt(KEY_RESULT_XP, 0),
            streak = prefs.getInt(KEY_RESULT_STREAK, 0),
            hasResult = hasResult
        )
    }

    /**
     * Today's daily was already played on this device, so whatever account the device now belongs to, it is done for
     * today: playing as a guest, then signing into a Google account (whose backup says "not played today"), used to
     * open the day's challenge a second time. The play counts for the account instead: it extends the account's streak
     * by one like a normal completion, and shows the result it earned. Does nothing when the account itself already
     * finished today.
     */
    private fun SharedPreferences.Editor.carryTodayOver(kept: PlayedToday, accountLast: Long, accountStreak: Int, accountBest: Int) {
        val today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        if (accountLast == today) return
        val streak = if (accountLast == today - 1) accountStreak + 1 else 1
        putLong(KEY_DEVICE_PLAYED_DAY, today)
        putLong(KEY_LAST_COMPLETED, today)
        putInt(KEY_CURRENT_STREAK, streak)
        putInt(KEY_BEST_STREAK, maxOf(accountBest, streak))
        if (kept.hasResult) {
            putLong(KEY_RESULT_DAY, today)
            putString(KEY_RESULT_FLAGS, kept.flags)
            putInt(KEY_RESULT_SCORE, kept.score)
            putInt(KEY_RESULT_XP, kept.xp)
            putInt(KEY_RESULT_STREAK, streak)
        }
    }

    /**
     * Staged onto the caller's editor rather than committed here, so
     * [replaceWithAccount] can clear and restore in a single write — see
     * SettingsRepository.replaceWithAccount for the account that was lost
     * to those being two.
     */
    private fun SharedPreferences.Editor.stageAccountScopedClear() {
        remove(KEY_LAST_COMPLETED)
        remove(KEY_CURRENT_STREAK)
        remove(KEY_BEST_STREAK)
        remove(KEY_RESULT_DAY)
        remove(KEY_RESULT_FLAGS)
        remove(KEY_RESULT_SCORE)
        remove(KEY_RESULT_XP)
        remove(KEY_RESULT_STREAK)
        remove(KEY_LAST_RESCUE_DAY)
        remove(KEY_RESCUE_REFUSED_FOR)
        remove(KEY_RESCUE_REFUSALS)
    }

    /**
     * Adopts an account's backed-up daily streak, used only when the
     * signed-in uid itself changed (see SettingsRepository.replaceWithAccount).
     * Starts from [clearAccountScopedState] rather than merging: the local
     * numbers and the backup describe two DIFFERENT players here, so the
     * outgoing streak must be overwritten outright, not compared against.
     */
    fun replaceWithAccount(lastCompletedEpochDay: Long, currentStreak: Int, bestStreak: Int, result: String = "") {
        // One durable write for the clear AND the restore — see
        // SettingsRepository.replaceWithAccount.
        // A backup written before results were included (see ProgressSnapshot.dailyResult) carries none. If this
        // device already holds the result of that very day's completion, it is the same player's own and is kept,
        // rather than being wiped along with the rest and leaving "completed" with no ticks or crosses.
        val keepLocal = result.isBlank() && lastCompletedEpochDay >= 0 &&
            prefs.getLong(KEY_RESULT_DAY, -1L) == lastCompletedEpochDay
        val keptFlags = prefs.getString(KEY_RESULT_FLAGS, "").orEmpty()
        val keptScore = prefs.getInt(KEY_RESULT_SCORE, 0)
        val keptXp = prefs.getInt(KEY_RESULT_XP, 0)
        val keptStreak = prefs.getInt(KEY_RESULT_STREAK, 0)
        val playedToday = capturePlayedToday()
        prefs.edit(commit = true) {
            stageAccountScopedClear()
            putLong(KEY_LAST_COMPLETED, lastCompletedEpochDay)
            putInt(KEY_CURRENT_STREAK, currentStreak)
            putInt(KEY_BEST_STREAK, bestStreak)
            if (keepLocal) {
                putLong(KEY_RESULT_DAY, lastCompletedEpochDay)
                putString(KEY_RESULT_FLAGS, keptFlags)
                putInt(KEY_RESULT_SCORE, keptScore)
                putInt(KEY_RESULT_XP, keptXp)
                putInt(KEY_RESULT_STREAK, keptStreak)
            }
            // The last result goes back too (see ProgressSnapshot.dailyResult); a malformed one is simply skipped.
            val parts = result.split("|")
            val day = parts.getOrNull(0)?.toLongOrNull()
            if (parts.size == 5 && day != null) {
                putLong(KEY_RESULT_DAY, day)
                putString(KEY_RESULT_FLAGS, parts[1])
                putInt(KEY_RESULT_SCORE, parts[2].toIntOrNull() ?: 0)
                putInt(KEY_RESULT_XP, parts[3].toIntOrNull() ?: 0)
                putInt(KEY_RESULT_STREAK, parts[4].toIntOrNull() ?: 0)
            }
            // Last, so today's play on this device wins over an older result the backup carries.
            playedToday?.let { carryTodayOver(it, lastCompletedEpochDay, currentStreak, bestStreak) }
        }
        _state.value = readState()
    }

    private fun readState(): DailyChallengeState {
        val today = com.sualtikasifi.cizimhafiza.util.TurkeyTime.today().toEpochDay()
        val last = lastCompletedEpochDay
        // A streak is only still "live" if it was kept today or yesterday;
        // beyond that the stored number is history unless the player buys it
        // back, and showing it as current would be a lie.
        val streakIsLive = last >= 0 && today - last <= 1
        // The stored streak survives a lapse even though the *exposed* one
        // reads zero — that is what makes the rescue offer possible (see
        // rescueStreak). One or two missed days can be bought back; from the
        // third the streak is genuinely over.
        val gap = if (last < 0) Long.MAX_VALUE else today - last
        val rescuable = when {
            rescuePromptDismissed -> 0
            streakIsLive -> 0
            currentStreak <= 0 -> 0
            gap > MAX_RESCUE_GAP_DAYS -> 0
            prefs.getLong(KEY_LAST_RESCUE_DAY, -1L) == today -> 0
            // this very lapse was already turned down often enough
            RescueRefusals.enough(prefs.getLong(KEY_RESCUE_REFUSED_FOR, -1L), prefs.getInt(KEY_RESCUE_REFUSALS, 0), last) -> 0
            else -> currentStreak
        }
        return DailyChallengeState(
            todayEpochDay = today,
            lastCompletedEpochDay = last,
            currentStreak = if (streakIsLive) currentStreak else 0,
            bestStreak = bestStreak,
            lastResult = readLastResult(),
            rescuableStreak = rescuable
        )
    }

    private fun readLastResult(): DailyChallengeResult? {
        val day = prefs.getLong(KEY_RESULT_DAY, -1L)
        if (day < 0) return null
        val flags = prefs.getString(KEY_RESULT_FLAGS, "").orEmpty()
            .split(",")
            .filter { it.isNotBlank() }
            .map { it == "1" }
        return DailyChallengeResult(
            epochDay = day,
            correctFlags = flags,
            score = prefs.getInt(KEY_RESULT_SCORE, 0),
            streakAfter = prefs.getInt(KEY_RESULT_STREAK, 0),
            xpEarned = prefs.getInt(KEY_RESULT_XP, 0)
        )
    }

    private val lastCompletedEpochDay: Long get() = prefs.getLong(KEY_LAST_COMPLETED, -1L)
    private val currentStreak: Int get() = prefs.getInt(KEY_CURRENT_STREAK, 0)
    private val bestStreak: Int get() = prefs.getInt(KEY_BEST_STREAK, 0)

    private companion object {
        const val PREFS_NAME = "karalak_daily_challenge"
        const val KEY_LAST_COMPLETED = "last_completed_epoch_day"
        /** The last day a daily was finished on THIS device, by any account; never cleared by an account switch. */
        const val KEY_DEVICE_PLAYED_DAY = "device_played_epoch_day"
        const val KEY_CURRENT_STREAK = "current_streak"
        const val KEY_BEST_STREAK = "best_streak"
        const val KEY_RESULT_DAY = "result_epoch_day"
        const val KEY_RESULT_FLAGS = "result_flags"
        const val KEY_RESULT_SCORE = "result_score"
        const val KEY_RESULT_XP = "result_xp"
        const val KEY_RESULT_STREAK = "result_streak"
        const val KEY_LAST_RESCUE_DAY = "last_rescue_epoch_day"
        /** The lapse (its last completed day) the rescue offer was last turned down for, and how many times. */
        const val KEY_RESCUE_REFUSED_FOR = "rescue_refused_for_epoch_day"
        const val KEY_RESCUE_REFUSALS = "rescue_refusals"

        /**
         * How stale a break can be and still be bought back: a gap of 3 days
         * means two were missed. From the third missed day the player has
         * genuinely stopped playing daily, and letting an ad undo a week
         * away would make the streak meaningless.
         */
        const val MAX_RESCUE_GAP_DAYS = 3L
    }
}

/**
 * How often a lapsed streak's rescue offer was turned down. A lapse is known by its last completed day: the same
 * break keeps counting, a new one starts again at one.
 */
internal object RescueRefusals {
    /** After this many "Şimdi değil"s for the same lapse, the offer is not shown again. */
    const val MAX = 3

    /** The count after one more refusal of [lapse], the last one having been for [refusedFor]. */
    fun next(refusedFor: Long, refusals: Int, lapse: Long): Int = if (refusedFor == lapse) refusals + 1 else 1

    /** Whether [lapse] has been turned down [MAX] times already. */
    fun enough(refusedFor: Long, refusals: Int, lapse: Long): Boolean = refusedFor == lapse && refusals >= MAX
}

data class DailyChallengeState(
    val todayEpochDay: Long,
    val lastCompletedEpochDay: Long,
    val currentStreak: Int,
    val bestStreak: Int,
    val lastResult: DailyChallengeResult?,
    /** A recently-lapsed streak the player can still buy back with an ad; 0 when there is nothing to rescue. */
    val rescuableStreak: Int = 0
) {
    val isAvailableToday: Boolean get() = lastCompletedEpochDay != todayEpochDay

    /** Today's finished attempt, or null if today hasn't been played yet. */
    val todayResult: DailyChallengeResult? get() = lastResult?.takeIf { it.epochDay == todayEpochDay }

    /**
     * The streak today's challenge would settle on if it were finished right
     * now — freeze bridging included, mirroring [DailyChallengeRepository.recordCompletion].
     *
     * Exists so the menu can promise the exact streak multiplier the player
     * is about to earn (see XpAwards.dailyStreakMultiplier). Assuming the
     * streak always extends would overstate it for anyone coming back after
     * a gap they have no freezes to cover.
     */
    val streakIfCompletedToday: Int get() {
        if (!isAvailableToday) return currentStreak
        // Nothing bridges a gap on its own any more (see
        // DailyChallengeRepository.recordCompletion): today either continues
        // yesterday's streak or starts a fresh one. A rescue, when taken,
        // has already backdated lastCompletedEpochDay to yesterday, so it
        // needs no special case here.
        val gap = if (lastCompletedEpochDay < 0) Long.MAX_VALUE else todayEpochDay - lastCompletedEpochDay
        return if (gap == 1L) currentStreak + 1 else 1
    }
}
