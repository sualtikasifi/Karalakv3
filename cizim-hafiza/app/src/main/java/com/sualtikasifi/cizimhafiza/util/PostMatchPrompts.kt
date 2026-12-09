package com.sualtikasifi.cizimhafiza.util

import com.sualtikasifi.cizimhafiza.domain.repository.AuthState

/**
 * Decides whether a one-time onboarding nudge is due: a Google sign-in prompt once
 * the first match has been played on this device, a Play Store rating prompt after
 * the third. Both are asked on the MAIN MENU (MainMenuViewModel), never on a result
 * screen: signing in there used to switch the device to the Google account right after
 * a daily challenge had been played as a guest, so that day's play was lost and the
 * daily could be played a second time. Both are evaluated right after [SettingsRepository.lifetimeGamesPlayed]
 * has already been bumped for THIS match (see GameRepositoryImpl.finishSaving,
 * called before either result screen reads it), so the count read here is
 * this match's own, not the one before it.
 *
 * Each prompt is truly one-time: calling either function flips its "shown"
 * flag the moment it decides to show the prompt, not when the player acts
 * on it — so a dismissed or ignored prompt never comes back on a later
 * match either. That is a deliberate choice: this is a first-impressions
 * nudge, not a recurring ask.
 */
object PostMatchPrompts {
    const val SIGN_IN_PROMPT_AT_GAME = 1
    /** Finished Quick Match rounds (not games in general) after which the rating ask may appear. */
    const val RATING_PROMPT_AT_GAME = 3

    /** A player who tapped "Sonra" the first time is asked once more, after a win from this many rounds on. */
    const val RATING_SECOND_AT_GAME = 15

    /**
     * Whether a Quick Match round that just finished makes the rating ask due. Only a WON round counts: the ask
     * comes in a happy moment, never right after a loss. The first ask from the 3rd round on, one more from the
     * 15th if the first was put off, never again once "Puanla" was tapped. The text never asks for a score and no
     * answer changes where the button goes (Google Play forbids steering only happy players to the store).
     */
    fun ratingDue(won: Boolean, rated: Boolean, firstShown: Boolean, secondShown: Boolean, games: Int): Boolean = when {
        !won || rated -> false
        !firstShown -> games >= RATING_PROMPT_AT_GAME
        !secondShown -> games >= RATING_SECOND_AT_GAME
        else -> false
    }

    /**
     * Later, softer reminders for a player who is still a guest: by the 10th and the 30th finished game there is real
     * progress to lose, which is exactly when "do not lose it" is persuasive. Each is shown once.
     */
    val SIGN_IN_REMINDER_AT = listOf(10, 30)

    fun shouldShowSignIn(settingsRepository: SettingsRepository, authState: AuthState): Boolean {
        if (authState is AuthState.Linked) return false
        val games = settingsRepository.lifetimeGamesPlayed
        if (!settingsRepository.signInPromptShown && games >= SIGN_IN_PROMPT_AT_GAME) {
            settingsRepository.signInPromptShown = true
            return true
        }
        val next = nextReminderStage(games, settingsRepository.signInReminderStage) ?: return false
        settingsRepository.signInReminderStage = next
        return true
    }

    /**
     * The reminder stage to move to when a later sign-in reminder is due, or null when none is. Moves past every
     * threshold already reached, so a restored high game count asks once, not once per threshold.
     */
    fun nextReminderStage(games: Int, stage: Int): Int? {
        val due = SIGN_IN_REMINDER_AT.getOrNull(stage) ?: return null
        if (games < due) return null
        return SIGN_IN_REMINDER_AT.count { games >= it }
    }

    fun shouldShowRating(settingsRepository: SettingsRepository): Boolean {
        if (settingsRepository.ratingRated) return false
        // Due only once a won Quick Match round has finished — see SettingsRepository.markRatingDueIfEligible.
        // Counters restored from a backup alone never qualify.
        if (!settingsRepository.ratingPromptPending) return false
        settingsRepository.ratingPromptPending = false
        if (!settingsRepository.ratingPromptShown) settingsRepository.ratingPromptShown = true
        else if (!settingsRepository.ratingSecondShown) settingsRepository.ratingSecondShown = true
        else return false
        return true
    }
}
