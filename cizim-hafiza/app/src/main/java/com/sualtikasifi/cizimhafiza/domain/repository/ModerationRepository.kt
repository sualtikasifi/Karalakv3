package com.sualtikasifi.cizimhafiza.domain.repository

import com.sualtikasifi.cizimhafiza.domain.model.DrawingReport
import com.sualtikasifi.cizimhafiza.domain.model.PendingDailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.PendingRun
import com.sualtikasifi.cizimhafiza.domain.model.ResultItem
import com.sualtikasifi.cizimhafiza.domain.model.ReviewerIdentity
import com.sualtikasifi.cizimhafiza.domain.model.RunPage

/**
 * The reviewer's side of the Hızlı Eşleş pool: what is waiting, and the two
 * decisions that can be taken about it.
 *
 * Only ever called from the passcode-gated review screen. Nothing here is
 * reachable by a player.
 */
interface ModerationRepository {

    /** Who this device is to the rules — see [ReviewerIdentity]. */
    fun identity(): ReviewerIdentity

    /**
     * Oldest first — the queue is worked through in the order it arrived.
     *
     * Paged, because a row is expensive: pass the previous page's
     * [RunPage.nextCursor] as [after] to continue, or null to start.
     */
    suspend fun pendingRuns(limit: Int, after: Long? = null): Result<RunPage>

    /** How many rounds are waiting in the queue in all (one count query, not the pages read so far): the figure on the panel's badge. */
    suspend fun pendingRunCount(): Result<Long>

    /**
     * The queued rounds that were played in a room with a friend (at most [limit]), so the panel can put them ahead of the rest.
     * One equality filter and no ordering (an ordered one would need an index that is not deployed): the caller sorts them.
     */
    suspend fun pendingRoomRuns(limit: Int = 30): Result<List<PendingRun>>

    /**
     * What is already in the live pool, newest first.
     *
     * Read back in the same shape as the queue so the same row can show it:
     * a run in the pool is a run that was approved, and the only thing worth
     * doing with one is looking at it again. Paged for the same reason.
     */
    suspend fun poolRuns(limit: Int, after: Long? = null, active: Boolean = false): Result<RunPage>

    /** The whole pool, switched on or not, newest first (the video studio's drawing list). Same paging as [poolRuns]. */
    suspend fun allPoolRuns(limit: Int, after: Long? = null): Result<RunPage> = poolRuns(limit, after, false)

    /**
     * Lets Hızlı Eşleş deal this pool round to players ([active]) or stops it doing so. A round enters the pool
     * passive; only the reviewer switches it on, so the pool grows under control. Nothing else about it changes.
     */
    suspend fun setRunActive(runId: String, active: Boolean): Result<Unit>

    /** How many rounds the pool holds in all, and how many of them are switched on (two aggregate reads, no documents). */
    suspend fun poolCounts(): Result<com.sualtikasifi.cizimhafiza.domain.model.PoolCounts>

    /**
     * Deletes a pool round for good (the round and its drawings), with no penalty for its author: for rounds that were
     * taken in but are not wanted in the pool. Unlike [sendBackToQueue] nothing is left to decide afterwards.
     */
    suspend fun deletePoolRun(runId: String): Result<Unit>

    /** Lets a round into the live pool. */
    suspend fun approve(runId: String): Result<Unit>

    /**
     * Changes the name a run is presented under.
     *
     * The pool is seeded largely by one person's own play while it fills, so
     * without this every opponent a player meets carries the same two or
     * three names. The drawings are real and worth keeping; only the label
     * on them is wrong.
     *
     * [inPool] says which collection the run is in — the two are separate
     * documents and a run is only ever in one of them.
     */
    suspend fun rename(runId: String, nickname: String, inPool: Boolean): Result<Unit>

    /**
     * Changes everything a round is presented under: the name, the level (and with it the level band the matching
     * query filters on), the ring, and the picture ([photoKey] is a BotPhotos key; null goes back to the picture the
     * name picks). The drawings, the score and the words are left alone.
     */
    suspend fun updateIdentity(
        runId: String, nickname: String, level: Int, frameId: String, photoKey: String?, inPool: Boolean
    ): Result<Unit>

    /**
     * Pulls a round back out of the pool and into the queue.
     *
     * The undo for [approve], and the way rounds that reached the pool before
     * review existed get looked at. No penalty: this only says the round is
     * not playable until somebody has judged it.
     */
    suspend fun sendBackToQueue(runId: String): Result<Unit>

    /**
     * Rejects a round and penalises its author.
     *
     * Deletes the round, writes a [com.sualtikasifi.cizimhafiza.domain.model.Penalty]
     * for the XP it paid out, and — on the third consecutive rejection —
     * locks the account out of the online modes for a day.
     *
     * The lockout deadline is computed here, on the reviewer's clock, and
     * stored as an absolute time. A device could otherwise sit out its
     * lockout by moving its own clock forward.
     */
    suspend fun reject(runId: String, xpToRevoke: Int, goldToRevoke: Int = 0, notice: com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice? = null): Result<Unit>

    /**
     * Turns a round down without judging its author: the round is deleted from
     * the queue, and that is all. No penalty, no strike, no XP taken back —
     * and it never reaches the pool either. For a round that is simply not
     * wanted (a poor drawing, a duplicate) as opposed to one that broke the
     * rules, which is what [reject] is for.
     */
    suspend fun dismiss(runId: String): Result<Unit>

    // --- Günlük Meydan Okuma review — the one exception to this whole
    // interface's "reviewer only" rule: submitDailyChallengeForReview is
    // called by every PLAYER's own device, right after finishing the day's
    // challenge. The XP was already paid at that point (typing instead of
    // drawing costs the player nothing to try, so there is no reason to
    // hold the reward hostage to a review that might take a day) — this
    // queue exists only to catch the cases where they typed the word into
    // the canvas instead of drawing it, same as Hızlı Eşleş's WrittenWordDetector
    // problem, and claw the XP back after the fact. firestore.rules enforces
    // the actual split: create is any signed-in uid writing their own
    // document, read/delete stay reviewer-only exactly like the rest of
    // this interface. ---

    /** Queues this attempt for review. Best-effort — a failed upload never blocks the player's own result screen. */
    suspend fun submitDailyChallengeForReview(
        items: List<ResultItem>,
        score: Int,
        correctCount: Int,
        xpEarned: Int,
        goldEarned: Int = 0
    ): Result<Unit>

    /** Oldest first, reviewer only. */
    suspend fun pendingDailyChallenges(limit: Int): Result<List<PendingDailyChallenge>>

    /**
     * Players who agreed to appear in Karalak's videos (see FeatureConsentPublisher), for the video studio. Read-only.
     */
    suspend fun featuredPlayers(limit: Int = 500): Result<List<com.sualtikasifi.cizimhafiza.domain.model.FeaturedPlayer>> =
        Result.success(emptyList())

    /**
     * The attempt was drawn honestly — deletes it from the queue. No
     * notification: an approval is not something the player needs to hear
     * about, it just means the XP they already have stays theirs.
     */
    suspend fun approveDailyChallenge(id: String): Result<Unit>

    /**
     * The word was typed rather than drawn — deletes the attempt, revokes
     * [xpToRevoke] via the same [com.sualtikasifi.cizimhafiza.domain.model.Penalty]
     * pipeline Hızlı Eşleş rejections use (so the player is told, same as
     * any other penalty), and additionally breaks today's daily-challenge
     * streak — see PenaltyRepositoryImpl, which is what actually resets it
     * once this device's own penalty write is applied.
     */
    suspend fun rejectDailyChallenge(id: String, xpToRevoke: Int, goldToRevoke: Int = 0, notice: com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice? = null): Result<Unit>

    /**
     * Upholds a player's report: writes a penalty (XP and gold back, one more strike, a lockout on
     * every third) against the drawer and clears every report of that same drawing, so it cannot be
     * punished twice. Amounts and lockout come from the drawer's strike count — see Moderation.reportPenalty and Moderation.lockoutMillisFor.
     */
    suspend fun upholdReport(report: DrawingReport, notice: com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice? = null): Result<Unit>

    /** Accounts locked out of the online modes right now, longest lockout first. */
    suspend fun activeLocks(): Result<List<com.sualtikasifi.cizimhafiza.domain.model.ActiveLock>>

    /**
     * Cancels one violation: the lockout ends now, one strike is taken off the account's count, and a penalty its
     * device has not applied yet no longer takes any XP or gold. XP and gold already taken are not given back.
     */
    suspend fun cancelLock(lock: com.sualtikasifi.cizimhafiza.domain.model.ActiveLock): Result<Unit>

    /** Throws a report out as unfounded — nothing happens to the drawer. */
    suspend fun dismissReport(reportId: String): Result<Unit>

    /** Throws several reports out as unfounded in one go (the panel's multi-select); nothing happens to the drawers. */
    suspend fun dismissReports(reportIds: List<String>): Result<Unit>
}
