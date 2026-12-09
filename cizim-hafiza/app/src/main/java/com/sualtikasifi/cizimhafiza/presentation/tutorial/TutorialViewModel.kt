package com.sualtikasifi.cizimhafiza.presentation.tutorial

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Difficulty
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.domain.model.Word
import com.sualtikasifi.cizimhafiza.presentation.game.GamePhase
import com.sualtikasifi.cizimhafiza.domain.model.JokerType
import com.sualtikasifi.cizimhafiza.domain.model.letterGroupsOf
import com.sualtikasifi.cizimhafiza.presentation.game.GuessFeedback
import com.sualtikasifi.cizimhafiza.presentation.game.JokerSpotlight
import com.sualtikasifi.cizimhafiza.util.AnswerMatcher
import com.sualtikasifi.cizimhafiza.util.GameConstants
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A full-screen coaching card shown between turns. While one of these is on
 * screen the tutorial's own timer is not running at all, so a first-time
 * player can read at their own pace without a countdown ticking underneath.
 */
data class TutorialCoach(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val emoji: String,
    @StringRes val buttonRes: Int,
    // Set only on the intro card, which shows the Karalak mascot instead of
    // an emoji glyph; every other card falls back to [emoji].
    @DrawableRes val imageRes: Int? = null
)

/**
 * A miniature, self-contained 3-word run of the real game loop for first
 * launch: draw three words, then guess them back.
 *
 * Deliberately NOT built on [com.sualtikasifi.cizimhafiza.presentation.game.GameViewModel]:
 * nothing here touches Room, the word pool, scoring, achievements or ads —
 * the three words are hardcoded and no result is ever persisted, so a
 * practice run can't pollute "Son Oyunlar" or unlock real achievements. It
 * only reuses [GamePhase] so the actual DrawingScreen/GuessScreen
 * composables can be rendered unchanged.
 */
@HiltViewModel
class TutorialViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val adminStats: com.sualtikasifi.cizimhafiza.util.AdminStats,
    @ApplicationContext context: Context
) : ViewModel() {

    // Negative ids so these can never collide with a real word's Room id
    // (which DrawingScreen keys its canvas on). Pulled through R.string
    // rather than the real word pool (see class doc) — but still needs to
    // follow the device's language, so this is the one place in this class
    // that reads a resource at all.
    init {
        // The funnel (util/Funnel): this device has started the tutorial.
        runCatching { adminStats.reachOnce("tutorial_started") }
    }

    private val words = listOf(
        Word(id = -1, text = context.getString(R.string.tutorial_word_1), category = "", difficulty = Difficulty.EASY),
        Word(id = -2, text = context.getString(R.string.tutorial_word_2), category = "", difficulty = Difficulty.EASY),
        Word(id = -3, text = context.getString(R.string.tutorial_word_3), category = "", difficulty = Difficulty.EASY)
    )

    private val _phase = MutableStateFlow<GamePhase>(GamePhase.Loading)
    val phase: StateFlow<GamePhase> = _phase.asStateFlow()

    private val _coach = MutableStateFlow<TutorialCoach?>(INTRO_COACH)
    val coach: StateFlow<TutorialCoach?> = _coach.asStateFlow()

    private val _isFinished = MutableStateFlow(false)
    val isFinished: StateFlow<Boolean> = _isFinished.asStateFlow()

    /** Practice stock for the guess turns: three of each, spent only on screen — the real gift comes at the end. */
    private val _jokers = MutableStateFlow(mapOf(JokerType.FIRST_LETTER to PRACTICE_JOKERS, JokerType.LETTER_COUNT to PRACTICE_JOKERS))
    val jokers: StateFlow<Map<JokerType, Int>> = _jokers.asStateFlow()

    /** Non-null while the player is being walked through one joker: the clock is stopped and only that button works. */
    private val _spotlight = MutableStateFlow<JokerSpotlight?>(null)
    val spotlight: StateFlow<JokerSpotlight?> = _spotlight.asStateFlow()

    // What the jokers have revealed for the word being guessed — kept here because the countdown rebuilds the phase every second.
    private var revealedLetter: String? = null
    /** The free hint (the guess screen's "İpucu" tile) was taken for this word. */
    private var hintTaken = false
    private var revealedGroups: List<Int>? = null

    private var drawingIndex = 0
    private var guessIndex = 0
    private val strokesPerWord = mutableMapOf<Int, List<DrawingStroke>>()
    private var currentStrokes = mutableListOf<DrawingStroke>()
    private var pendingStroke: DrawingStroke = emptyList()
    private var timerJob: Job? = null

    /** Advances past whichever coaching card is currently showing. */
    fun dismissCoach() {
        _coach.value = null
        when {
            drawingIndex < words.size -> startDrawingTurn()
            guessIndex < words.size -> showGuess()
            else -> _isFinished.value = true
        }
    }

    // --- Drawing ---

    private fun startDrawingTurn() {
        timerJob?.cancel()
        currentStrokes = mutableListOf()
        pendingStroke = emptyList()
        val word = words[drawingIndex]

        // First word is untimed on purpose — the very first thing a new
        // player does shouldn't be racing a clock they've never seen.
        if (drawingIndex == 0) {
            _phase.value = drawingPhase(word, secondsLeft = 0, totalSeconds = 0, isUntimed = true)
            return
        }

        val total = if (drawingIndex == 1) TUTORIAL_TIMED_DRAW_SECONDS else TUTORIAL_DRAW_SECONDS
        timerJob = viewModelScope.launch {
            for (secondsLeft in total downTo 1) {
                _phase.value = drawingPhase(
                    word = word,
                    secondsLeft = secondsLeft,
                    totalSeconds = total,
                    isUntimed = false,
                    isWarning = secondsLeft <= GameConstants.WARNING_THRESHOLD_SECONDS
                )
                delay(1_000)
            }
            finishDrawingTurn()
        }
    }

    private fun drawingPhase(
        word: Word,
        secondsLeft: Int,
        totalSeconds: Int,
        isUntimed: Boolean,
        isWarning: Boolean = false
    ) = GamePhase.Drawing(
        word = word,
        wordNumber = drawingIndex + 1,
        totalWords = words.size,
        secondsLeft = secondsLeft,
        totalSeconds = totalSeconds,
        isWarning = isWarning,
        strokes = currentStrokes.toList(),
        isUntimed = isUntimed,
        // No whole-match clock and no rewarded-ad hint during the tutorial —
        // both would be noise while someone is still learning the basics.
        matchSecondsRemaining = null,
        hintUsed = true
    )

    fun onStrokeFinished(wordId: Int, stroke: DrawingStroke) {
        if (words.getOrNull(drawingIndex)?.id != wordId) return
        currentStrokes.add(stroke)
        pendingStroke = emptyList()
        refreshDrawingStrokes()
    }

    fun onStrokeProgress(wordId: Int, points: DrawingStroke) {
        if (words.getOrNull(drawingIndex)?.id != wordId) return
        pendingStroke = points
    }

    fun onClearCanvas() {
        currentStrokes.clear()
        pendingStroke = emptyList()
        refreshDrawingStrokes()
    }

    fun onEraseStroke(stroke: DrawingStroke) {
        if (!currentStrokes.remove(stroke)) return
        refreshDrawingStrokes()
    }

    fun onUndoLastStroke() {
        if (currentStrokes.isEmpty()) return
        currentStrokes.removeAt(currentStrokes.lastIndex)
        refreshDrawingStrokes()
    }

    private fun refreshDrawingStrokes() {
        (_phase.value as? GamePhase.Drawing)?.let { current ->
            _phase.value = current.copy(strokes = currentStrokes.toList())
        }
    }

    /** The "Sonraki Kelime" button on the first word (no clock) and the second (finishes it early), and "Çizimi Bitir" on the last, which goes on to the answers. */
    fun advanceDrawing() {
        if (_phase.value !is GamePhase.Drawing) return
        finishDrawingTurn()
    }

    private fun finishDrawingTurn() {
        timerJob?.cancel()
        val word = words[drawingIndex]
        strokesPerWord[word.id] = currentStrokes.toList() +
            listOfNotNull(pendingStroke.toList().takeIf { it.size >= 2 })
        pendingStroke = emptyList()
        drawingIndex++
        _coach.value = when (drawingIndex) {
            1 -> TIMED_COACH
            2 -> LAST_WORD_COACH
            else -> GUESS_INTRO_COACH
        }
    }

    // --- Guessing ---

    private fun showGuess() {
        timerJob?.cancel()
        revealedLetter = null
        hintTaken = false
        revealedGroups = null
        // The first two guesses teach one joker each, with the clock held until it has been used; the third is free.
        // Which joker comes first is random, and the second lesson is always the other one.
        val lesson = jokerLessonOrder.getOrNull(guessIndex)?.let { jokerLesson(it) }
        if (lesson != null) {
            _phase.value = guessingPhase(TUTORIAL_GUESS_SECONDS, feedback = null)
            _spotlight.value = lesson
            return
        }
        startGuessCountdown()
    }

    /** The two jokers taught in the first two guesses, in a random order chosen once per tutorial run. */
    private val jokerLessonOrder: List<JokerType> = listOf(JokerType.FIRST_LETTER, JokerType.LETTER_COUNT).shuffled()

    private fun jokerLesson(type: JokerType) = when (type) {
        JokerType.FIRST_LETTER -> JokerSpotlight(type, R.string.tutorial_joker_first_title, R.string.tutorial_joker_first_body)
        else -> JokerSpotlight(type, R.string.tutorial_joker_count_title, R.string.tutorial_joker_count_body)
    }

    private fun guessingPhase(secondsLeft: Int, feedback: GuessFeedback?) = GamePhase.Guessing(
        guessNumber = guessIndex + 1,
        totalGuesses = words.size,
        strokes = strokesPerWord[words[guessIndex].id].orEmpty(),
        feedback = feedback,
        secondsLeft = secondsLeft,
        totalSeconds = TUTORIAL_GUESS_SECONDS,
        isWarning = secondsLeft <= GameConstants.WARNING_THRESHOLD_SECONDS,
        hintUsed = hintTaken,
        hintLetter = revealedLetter,
        letterCount = revealedGroups?.sum(),
        letterGroups = revealedGroups
    )

    private fun startGuessCountdown() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (secondsLeft in TUTORIAL_GUESS_SECONDS downTo 1) {
                _phase.value = guessingPhase(secondsLeft, feedback = null)
                delay(1_000)
            }
            submitGuess("") // time's up, counts the same as a wrong guess
        }
    }

    /** The "İpucu" tile: in the lesson it is free (no ad) and writes the word's first letter. */
    fun useHint() {
        val current = _phase.value as? GamePhase.Guessing ?: return
        if (current.feedback != null || _spotlight.value != null || hintTaken || revealedLetter != null) return
        hintTaken = true
        revealedLetter = words[guessIndex].text.take(1)
        _phase.value = guessingPhase(current.secondsLeft, feedback = null)
    }

    /** First Letter joker: writes the word's first letter onto the board. */
    fun useFirstLetterJoker() = useJoker(JokerType.FIRST_LETTER) {
        revealedLetter = words[guessIndex].text.take(1)
    }

    /** Letter Count joker: draws one blank per letter. */
    fun useLetterCountJoker() = useJoker(JokerType.LETTER_COUNT) {
        revealedGroups = letterGroupsOf(words[guessIndex].text)
    }

    private fun useJoker(type: JokerType, reveal: () -> Unit) {
        val current = _phase.value as? GamePhase.Guessing ?: return
        if (current.feedback != null) return
        val lesson = _spotlight.value
        // During a lesson only the joker being taught counts.
        if (lesson != null && lesson.type != type) return
        val already = if (type == JokerType.FIRST_LETTER) revealedLetter != null else revealedGroups != null
        if (already || (_jokers.value[type] ?: 0) <= 0) return
        _jokers.value = _jokers.value + (type to (_jokers.value.getValue(type) - 1))
        reveal()
        _phase.value = guessingPhase(current.secondsLeft, feedback = null)
        if (lesson != null) {
            _spotlight.value = null
            startGuessCountdown()
        }
    }

    fun onAnswerChanged(text: String) {
        val current = _phase.value as? GamePhase.Guessing ?: return
        if (_spotlight.value != null || current.feedback != null || text.isBlank()) return
        if (AnswerMatcher.normalize(text) == AnswerMatcher.normalize(words[guessIndex].text)) {
            submitGuess(text)
        }
    }

    fun submitGuess(answer: String) {
        val current = _phase.value as? GamePhase.Guessing ?: return
        if (_spotlight.value != null || current.feedback != null) return
        timerJob?.cancel()
        val word = words[guessIndex]
        val isCorrect = AnswerMatcher.isCorrect(answer, word.text)
        _phase.value = current.copy(
            feedback = GuessFeedback(isCorrect = isCorrect, correctAnswer = word.text)
        )
        viewModelScope.launch {
            delay(1_400)
            guessIndex++
            _coach.value = when {
                guessIndex >= words.size -> FINALE_COACH
                // Before the free guess: say that now the jokers are the player's to use (or not) as they like.
                guessIndex == 2 -> FREE_JOKER_COACH
                else -> null
            }
            if (_coach.value == null) showGuess()
        }
    }

    /** Marks the tutorial done so it never auto-starts again. Also used by "Atla". */
    fun completeTutorial() {
        timerJob?.cancel()
        settingsRepository.tutorialCompleted = true
        // A brand-new player has just been shown how the game works; the "Yenilikler" tour (chests, jokers, store, runes)
        // is for players who already know it and would only pile a fourth window onto the opening. The mascot's rune offer
        // and the first use of each feature explain themselves instead.
        settingsRepository.featureTourSeen = true
        settingsRepository.runesTourSeen = true
        // The developer panel's funnel: how many play the tutorial through and how many skip it.
        val playedThrough = _isFinished.value || _coach.value == FINALE_COACH
        runCatching { adminStats.record(if (playedThrough) "tutorial__finished__count" else "tutorial__skipped__count") }
        // The funnel (util/Funnel): once per device; a skip also says at which guess.
        runCatching {
            adminStats.reachOnce("tutorial_done")
            if (playedThrough) adminStats.reachOnce("tutorial_finished")
            else { adminStats.reachOnce("tutorial_skipped"); adminStats.record("fn__quit__tutorial__w${guessIndex + 1}") }
        }
        // Whoever plays it through gets the practice jokers for real (once); skipping does not.
        if (_isFinished.value || _coach.value == FINALE_COACH) settingsRepository.grantTutorialJokersOnce()
    }

    /** The speaker button at the top right of both screens: the same switch the other game modes use. */
    val musicEnabled: StateFlow<Boolean> = settingsRepository.musicEnabled

    fun toggleMusic() = settingsRepository.setMusicEnabled(!settingsRepository.musicEnabled.value)

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }

    private companion object {
        // Word 2 (the one this coach card introduces) is short on purpose —
        // just enough to notice the countdown exists. 3 s shorter than it was (12).
        const val TUTORIAL_TIMED_DRAW_SECONDS = 9

        // Final word's own duration (3 s shorter than it was: 10).
        const val TUTORIAL_DRAW_SECONDS = 7

        // Guessing-phase countdown, per word.
        const val TUTORIAL_GUESS_SECONDS = 10

        // Practice stock shown on the joker buttons.
        const val PRACTICE_JOKERS = 3

        val INTRO_COACH = TutorialCoach(
            R.string.tutorial_intro_title, R.string.tutorial_intro_body, "👋", R.string.tutorial_intro_button,
            imageRes = R.drawable.brand_logo
        )
        val TIMED_COACH = TutorialCoach(
            R.string.tutorial_timed_title, R.string.tutorial_timed_body, "⏱️", R.string.tutorial_generic_button,
            imageRes = R.drawable.tutorial_timed_mascot
        )
        val LAST_WORD_COACH = TutorialCoach(
            R.string.tutorial_last_word_title, R.string.tutorial_last_word_body, "🎨", R.string.tutorial_generic_button,
            imageRes = R.drawable.tutorial_last_word_mascot
        )
        val GUESS_INTRO_COACH = TutorialCoach(
            R.string.tutorial_guess_title, R.string.tutorial_guess_body, "🤔", R.string.tutorial_generic_button,
            imageRes = R.drawable.tutorial_guess_mascot
        )
        val FREE_JOKER_COACH = TutorialCoach(
            R.string.tutorial_joker_free_title, R.string.tutorial_joker_free_body, "🎁", R.string.tutorial_generic_button,
            imageRes = R.drawable.tutorial_joker_mascot
        )
        val FINALE_COACH = TutorialCoach(
            R.string.tutorial_finale_title, R.string.tutorial_finale_body, "🎉", R.string.tutorial_finale_button,
            imageRes = R.drawable.tutorial_finale_mascot
        )
    }
}
