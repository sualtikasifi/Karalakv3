package com.sualtikasifi.cizimhafiza.data.repository

import com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice
import com.sualtikasifi.cizimhafiza.util.ViolationFields
import com.sualtikasifi.cizimhafiza.domain.model.GhostRuns
import com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sualtikasifi.cizimhafiza.domain.model.Moderation
import com.sualtikasifi.cizimhafiza.domain.model.DrawingReport
import com.sualtikasifi.cizimhafiza.domain.model.PendingDailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.PendingRun
import com.sualtikasifi.cizimhafiza.domain.model.ResultItem
import com.sualtikasifi.cizimhafiza.domain.model.ReviewerIdentity
import com.sualtikasifi.cizimhafiza.domain.model.RunPage
import com.sualtikasifi.cizimhafiza.domain.repository.ModerationRepository
import com.sualtikasifi.cizimhafiza.util.AdminAudit
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firestore layout:
 *  - `pendingRuns/{id}` + `pendingRunItems/{id}` — the queue, written by
 *    GhostRunRepositoryImpl and emptied only from here.
 *  - `ghostRuns/{id}` + `ghostRunItems/{id}` — the live pool. A run reaches
 *    it by being copied verbatim out of the queue.
 *  - `penalties/{id}` — one per rejected round, applied by the offending
 *    device (see PenaltyRepositoryImpl).
 *  - `moderationStrikes/{uid}` — lifetime rejections. Never cleared: see
 *    Moderation.lockoutMillisFor.
 *
 * See firestore.rules: the pool is created only by these copies, so a client
 * can no longer write itself into the pool at all.
 */
@Singleton
class ModerationRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : ModerationRepository {

    private val pendingRuns get() = firestore.collection("pendingRuns")
    private val pendingRunItems get() = firestore.collection("pendingRunItems")
    private val ghostRuns get() = firestore.collection("ghostRuns")
    private val ghostRunItems get() = firestore.collection("ghostRunItems")
    private val penalties get() = firestore.collection("penalties")
    private val strikes get() = firestore.collection("moderationStrikes")
    private val pendingDailyChallenges get() = firestore.collection("pendingDailyChallenges")

    private val json = Json { ignoreUnknownKeys = true }

    /** The reviewer's address, for the audit line that goes into every decision's own batch (see [AdminAudit]). */
    private val by: String? get() = auth.currentUser?.email

    private fun audit(batch: com.google.firebase.firestore.WriteBatch, action: String, target: String, detail: String) =
        AdminAudit.add(firestore, batch, by, action, target, detail)

    override suspend fun pendingRuns(limit: Int, after: Long?): Result<RunPage> = runCatching {
        // Oldest first: the queue is a backlog, and the round that has waited
        // longest is the one keeping somebody out of the pool.
        read(pendingRuns, pendingRunItems, limit, Query.Direction.ASCENDING, after)
    }

    override suspend fun pendingRoomRuns(limit: Int): Result<List<PendingRun>> = runCatching {
        val docs = pendingRuns.whereEqualTo("source", GhostRuns.SOURCE_ROOM).limit(limit.toLong()).get().await().documents
        docs.sortedBy { it.getLong("createdAt") ?: 0L }.mapNotNull { decodeRun(it, pendingRunItems) }
    }

    override suspend fun pendingRunCount(): Result<Long> = runCatching {
        pendingRuns.count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count
    }

    override suspend fun poolRuns(limit: Int, after: Long?, active: Boolean): Result<RunPage> = runCatching {
        // Newest first: the pool is not a backlog, so what is worth seeing is
        // what most recently got in.
        if (active) {
            // Only the live ones, straight from the server: nothing else is read.
            read(ghostRuns, ghostRunItems, limit, Query.Direction.DESCENDING, after, filter = { it.whereEqualTo("active", true) })
        } else {
            // The passive ones are every round that is not switched on, including the older rounds that have no flag at all, and
            // Firestore cannot ask for "field missing". So the pool is read newest first and the live ones are skipped by their
            // flag BEFORE their drawings are fetched: a skipped round costs one read, not two.
            read(ghostRuns, ghostRunItems, limit, Query.Direction.DESCENDING, after, keep = { it.getBoolean("active") != true })
        }
    }

    override suspend fun allPoolRuns(limit: Int, after: Long?): Result<RunPage> = runCatching {
        read(ghostRuns, ghostRunItems, limit, Query.Direction.DESCENDING, after)
    }

    override suspend fun poolCounts(): Result<com.sualtikasifi.cizimhafiza.domain.model.PoolCounts> = runCatching {
        val server = com.google.firebase.firestore.AggregateSource.SERVER
        val total = ghostRuns.count().get(server).await().count
        val active = ghostRuns.whereEqualTo("active", true).count().get(server).await().count
        com.sualtikasifi.cizimhafiza.domain.model.PoolCounts(total, active)
    }

    override suspend fun deletePoolRun(runId: String): Result<Unit> = runCatching {
        // The round and its drawings go together, in one batch: a drawings document left behind would be invisible to every
        // query and still be billed for storage.
        val batch = firestore.batch()
        batch.delete(ghostRuns.document(runId))
        batch.delete(ghostRunItems.document(runId))
        audit(batch, "run-pool-delete", runId, "havuzdan silindi")
        batch.commit().await()
    }

    override suspend fun setRunActive(runId: String, active: Boolean): Result<Unit> = runCatching {
        val batch = firestore.batch()
        batch.update(ghostRuns.document(runId), "active", active)
        audit(batch, "run-active", runId, if (active) "havuzda aktif edildi" else "havuzda pasife alındı")
        batch.commit().await()
    }

    /** One queued or pooled round with its drawings, or null when the drawings did not survive (it cannot be reviewed). */
    private suspend fun decodeRun(doc: com.google.firebase.firestore.DocumentSnapshot, items: CollectionReference): PendingRun? {
        // The drawings live in their own document (they are ~100x the size of the round), so a row costs two reads. Worth
        // it: a row without its drawings cannot be judged, which is the entire point of the screen.
        val itemsDoc = runCatching { items.document(doc.id).get().await() }.getOrNull()
        val decoded = runCatching {
            json.decodeFromString<List<ResultItem>>(itemsDoc?.getString("itemsJson").orEmpty())
        }.getOrDefault(emptyList())
        // A round whose drawings did not survive is not offered: it is cleaned up with the rest of the queue rather than
        // sitting here unreviewable forever.
        if (decoded.isEmpty()) return null
        return PendingRun(
            id = doc.id,
            uid = doc.getString("uid").orEmpty(),
            nickname = doc.getString("nickname").orEmpty(),
            level = (doc.getLong("level") ?: 1L).toInt(),
            items = decoded,
            totalScore = (doc.getLong("totalScore") ?: 0L).toInt(),
            correctCount = (doc.getLong("correctCount") ?: 0L).toInt(),
            xpEarned = (doc.getLong("xpEarned") ?: 0L).toInt(),
            goldEarned = (doc.getLong("goldEarned") ?: 0L).toInt(),
            createdAtMillis = doc.getLong("createdAt") ?: 0L,
            frameId = doc.getString("frameId").orEmpty(),
            photoKey = doc.getString("photoKey"),
            active = doc.getBoolean("active") == true,
            source = doc.getString("source") ?: GhostRuns.SOURCE_QUICK
        )
    }

    /**
     * Reads a run collection and its sibling drawings collection into the
     * shape the review screen shows.
     *
     * Shared by the queue and the pool because the two hold identical
     * documents — a pool run is a queue run that was copied across verbatim.
     */
    private suspend fun read(
        runs: CollectionReference,
        items: CollectionReference,
        limit: Int,
        direction: Query.Direction,
        after: Long?,
        filter: (Query) -> Query = { it },
        /** Rounds this returns false for are skipped without reading their drawings (a page is then topped up from the next one). */
        keep: (com.google.firebase.firestore.DocumentSnapshot) -> Boolean = { true }
    ): RunPage {
        // startAfter on the ordering field rather than a document snapshot:
        // the cursor has to travel up into UI state, and a raw millisecond is
        // the only form of it that can.
        var cursor = after
        val docs = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
        var ended = false
        // At most a few top-up reads, so a long run of skipped rounds can never turn one page into an endless scan.
        for (attempt in 0 until 4) {
            val ordered = filter(runs).orderBy("createdAt", direction)
            val from = cursor
            val page = if (from == null) ordered else ordered.startAfter(from)
            val batch = page.limit(limit.toLong()).get().await().documents
            val last = batch.lastOrNull()?.getLong("createdAt")
            if (last != null) cursor = last
            docs += batch.filter(keep)
            if (batch.size < limit) { ended = true; break }
            if (docs.size >= limit) break
        }
        val lastScannedCursor = cursor

        val decoded = docs.mapNotNull { doc -> decodeRun(doc, items) }

        return RunPage(
            runs = decoded,
            // Taken from the last DOCUMENT READ, not the last row returned: a
            // row can be dropped above for having no drawings, and cursoring
            // from the last surviving row would read it again forever.
            nextCursor = lastScannedCursor,
            // Short page means the collection ended. A page that is full but
            // decoded to nothing is not the end — it just had nothing worth
            // showing, and the next page still has to be asked for.
            endReached = ended
        )
    }

    override suspend fun approve(runId: String): Result<Unit> = runCatching {
        val runDoc = pendingRuns.document(runId).get().await()
        val data = runDoc.data ?: error("Pending run $runId has no data")
        val itemsDoc = pendingRunItems.document(runId).get().await()
        val itemsData = itemsDoc.data ?: error("Pending run $runId has no drawings")

        // One batch: the run, its drawings and the removal of the queue entry
        // all land together, so the pool can never hold a run whose drawings
        // stayed behind — the same reasoning that made the original write a
        // batch.
        val batch = firestore.batch()
        // In the pool it starts passive: whether Hızlı Eşleş deals it is a separate, deliberate choice (see setRunActive).
        batch.set(ghostRuns.document(runId), data + ("active" to false))
        batch.set(ghostRunItems.document(runId), itemsData)
        batch.delete(pendingRuns.document(runId))
        batch.delete(pendingRunItems.document(runId))
        audit(batch, "run-approve", runId, "oyuncu ${data["nickname"].toString().take(24)}, havuza alındı")
        // The author's strike count is deliberately left alone. An approval
        // says this round was fine, not that the earlier offences did not
        // happen — clearing it would let somebody alternate a cheated round
        // with an honest one and never reach a lockout.
        batch.commit().await()
    }

    override suspend fun rename(runId: String, nickname: String, inPool: Boolean): Result<Unit> =
        runCatching {
            val trimmed = nickname.trim()
            require(trimmed.isNotEmpty()) { "A run cannot be renamed to nothing" }
            // A single-field update, not a rewrite of the document: the score,
            // the words and the timestamp are what the round IS, and a rename
            // is not allowed to disturb any of them. The audit line travels in the same batch.
            val collection = if (inPool) ghostRuns else pendingRuns
            val batch = firestore.batch()
            batch.update(collection.document(runId), "nickname", trimmed)
            audit(batch, "run-rename", runId, "yeni ad: $trimmed (${if (inPool) "havuz" else "kuyruk"})")
            batch.commit().await()
        }

    override suspend fun updateIdentity(
        runId: String, nickname: String, level: Int, frameId: String, photoKey: String?, inPool: Boolean
    ): Result<Unit> = runCatching {
        val trimmed = nickname.trim()
        require(trimmed.isNotEmpty()) { "A run cannot be renamed to nothing" }
        val lvl = level.coerceIn(1, PlayerLevel.MAX_LEVEL)
        val collection = if (inPool) ghostRuns else pendingRuns
        val batch = firestore.batch()
        // levelBand moves with the level: it is what the matching query filters on, so a round left in its old band
        // would keep being offered to the wrong players.
        batch.update(
            collection.document(runId),
            mapOf(
                "nickname" to trimmed,
                "level" to lvl.toLong(),
                "levelBand" to GhostRuns.levelBandFor(lvl).toLong(),
                "frameId" to frameId,
                "photoKey" to (photoKey ?: com.google.firebase.firestore.FieldValue.delete())
            )
        )
        audit(batch, "run-identity", runId, "ad: $trimmed · sv $lvl · ${if (inPool) "havuz" else "kuyruk"}")
        batch.commit().await()
    }

    override suspend fun sendBackToQueue(runId: String): Result<Unit> = runCatching {
        val runDoc = ghostRuns.document(runId).get().await()
        val data = runDoc.data ?: error("Pool run $runId has no data")
        val itemsDoc = ghostRunItems.document(runId).get().await()
        val itemsData = itemsDoc.data ?: error("Pool run $runId has no drawings")

        // The exact mirror of approve(), one batch for the same reason: the
        // round must never exist in both places at once, or a player could be
        // matched against a run that is supposedly awaiting review.
        val batch = firestore.batch()
        batch.set(pendingRuns.document(runId), data - "active")
        batch.set(pendingRunItems.document(runId), itemsData)
        batch.delete(ghostRuns.document(runId))
        batch.delete(ghostRunItems.document(runId))
        audit(batch, "run-sendback", runId, "havuzdan kuyruğa geri alındı")
        batch.commit().await()
    }

    override suspend fun dismiss(runId: String): Result<Unit> = runCatching {
        val batch = firestore.batch()
        batch.delete(pendingRuns.document(runId))
        batch.delete(pendingRunItems.document(runId))
        audit(batch, "run-dismiss", runId, "cezasız kuyruktan çıkarıldı")
        batch.commit().await()
    }

    override suspend fun reject(runId: String, xpToRevoke: Int, goldToRevoke: Int, notice: ViolationNotice?): Result<Unit> = runCatching {
        val runDoc = pendingRuns.document(runId).get().await()
        val uid = runDoc.getString("uid").orEmpty()
        require(uid.isNotEmpty()) { "Pending run $runId has no author" }

        // Read before write rather than in a transaction: this is one person
        // tapping a button on one screen, so there is no second writer to
        // race with, and a transaction here would buy nothing.
        val previous = runCatching {
            (strikes.document(uid).get().await().getLong("count") ?: 0L).toInt()
        }.getOrDefault(0)
        val strike = previous + 1
        // Every third offence, not "three or more": the count never resets,
        // so `>=` would lock the account out on every offence from the third
        // onwards.
        // The reviewer's clock, stored absolute. Computing it on the offending device would let somebody sit out a
        // lockout by moving their own clock forward.
        // No automatic lockout any more: the modes are what the game earns from, so a rejected round costs what it
        // paid twice over (revoked, then the same again) and a strike, and the player keeps playing. Only the
        // developer panel's explicit ban closes a mode.
        val lockedUntil = 0L
        val earnedXp = xpToRevoke.coerceAtLeast(0)
        val earnedGold = goldToRevoke.coerceAtLeast(0)
        val roomCode = runDoc.getString("roomCode").orEmpty()
        val isRoom = runDoc.getString("source") == GhostRuns.SOURCE_ROOM && roomCode.isNotEmpty()
        // The players who lost this room round to the cheater (each filed a note when the round ended).
        val losses = if (isRoom) runCatching {
            firestore.collection("roomLosses").whereEqualTo("winnerUid", uid).get().await().documents
                .filter { it.getString("roomCode") == roomCode }
        }.getOrDefault(emptyList()) else emptyList()

        val batch = firestore.batch()
        losses.forEach { loss ->
            val loserUid = loss.getString("uid").orEmpty()
            if (loserUid.isEmpty() || loserUid == uid) return@forEach
            batch.set(
                penalties.document("comp_${roomCode}_$loserUid"),
                mapOf(
                    "uid" to loserUid,
                    "kind" to "compensation",
                    "xpGranted" to (loss.getLong("xp") ?: 0L).coerceIn(0L, 2_000L),
                    "goldGranted" to (loss.getLong("gold") ?: 0L).coerceIn(0L, 5_000L),
                    "appliedAt" to 0L,
                    "createdAt" to System.currentTimeMillis()
                )
            )
            batch.delete(loss.reference)
        }
        batch.delete(pendingRuns.document(runId))
        batch.delete(pendingRunItems.document(runId))
        batch.set(
            penalties.document(),
            mapOf(
                "uid" to uid,
                // Twice what the round paid: that amount taken back, and the same again as the penalty.
                "xpRevoked" to earnedXp * 2L,
                "goldRevoked" to earnedGold * 2L,
                "doubled" to true,
                "strike" to strike.toLong(),
                "lockedUntil" to lockedUntil,
                // Seeded at zero rather than left absent: the offending device
                // finds its outstanding penalties with an equality on this
                // field, and Firestore cannot ask for "missing".
                "appliedAt" to 0L,
                "createdAt" to System.currentTimeMillis()
            ) + ViolationFields.of(notice)
        )
        batch.set(
            strikes.document(uid),
            mapOf(
                "count" to strike.toLong(),
                "updatedAt" to System.currentTimeMillis()
            )
        )
        audit(batch, "run-reject", runId, "oyuncu ${uid.take(8)}, ceza $strike, $xpToRevoke XP + $goldToRevoke altın geri alındı" + if (lockedUntil > 0L) ", kilit" else "")
        batch.commit().await()
    }

    override fun identity(): ReviewerIdentity {
        val user = auth.currentUser
        return ReviewerIdentity(
            uid = user?.uid,
            email = user?.email,
            // Matched on the address, like the rules — and only when Firebase
            // says it is verified, again like the rules, so the panel never
            // claims authority the server will refuse.
            isReviewer = user?.email == Moderation.REVIEWER_EMAIL && user.isEmailVerified
        )
    }

    // --- Günlük Meydan Okuma review — see ModerationRepository's own doc on
    // why submitDailyChallengeForReview alone, of everything in this class,
    // is called by an ordinary player's device rather than the reviewer's. ---

    override suspend fun submitDailyChallengeForReview(
        items: List<ResultItem>,
        score: Int,
        correctCount: Int,
        xpEarned: Int,
        goldEarned: Int
    ): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: return@runCatching Unit
        val nickname = runCatching {
            firestore.collection("users").document(uid).get(com.google.firebase.firestore.Source.CACHE).await()
        }.getOrNull()?.takeIf { it.exists() }?.getString("nickname").orEmpty()
        pendingDailyChallenges.add(
            mapOf(
                "uid" to uid,
                "nickname" to nickname,
                "itemsJson" to json.encodeToString(items),
                "score" to score,
                "correctCount" to correctCount,
                "xpEarned" to xpEarned,
                "goldEarned" to goldEarned,
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
        Unit
    }

    override suspend fun featuredPlayers(limit: Int): Result<List<com.sualtikasifi.cizimhafiza.domain.model.FeaturedPlayer>> = runCatching {
        firestore.collection("users").whereEqualTo("featureConsent", true).limit(limit.toLong()).get().await().documents.map { d ->
            com.sualtikasifi.cizimhafiza.domain.model.FeaturedPlayer(
                uid = d.id,
                nickname = d.getString("nickname").orEmpty().trim().ifBlank { "Oyuncu" },
                level = (d.getLong("level") ?: 1L).toInt().coerceAtLeast(1),
                frameId = d.getString("frameId").orEmpty()
            )
        }
    }

    override suspend fun pendingDailyChallenges(limit: Int): Result<List<PendingDailyChallenge>> = runCatching {
        pendingDailyChallenges
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(limit.toLong())
            .get()
            .await()
            .documents
            .mapNotNull { doc ->
                val uid = doc.getString("uid") ?: return@mapNotNull null
                val itemsJson = doc.getString("itemsJson") ?: return@mapNotNull null
                val items = runCatching { json.decodeFromString<List<ResultItem>>(itemsJson) }.getOrDefault(emptyList())
                PendingDailyChallenge(
                    id = doc.id,
                    uid = uid,
                    nickname = doc.getString("nickname").orEmpty(),
                    items = items,
                    score = (doc.getLong("score") ?: 0L).toInt(),
                    correctCount = (doc.getLong("correctCount") ?: 0L).toInt(),
                    xpEarned = (doc.getLong("xpEarned") ?: 0L).toInt(),
                    goldEarned = (doc.getLong("goldEarned") ?: 0L).toInt(),
                    createdAtMillis = doc.getLong("createdAt") ?: 0L
                )
            }
    }

    override suspend fun approveDailyChallenge(id: String): Result<Unit> = runCatching {
        val batch = firestore.batch()
        batch.delete(pendingDailyChallenges.document(id))
        audit(batch, "daily-approve", id, "günlük deneme onaylandı")
        batch.commit().await()
    }

    override suspend fun rejectDailyChallenge(id: String, xpToRevoke: Int, goldToRevoke: Int, notice: ViolationNotice?): Result<Unit> = runCatching {
        val doc = pendingDailyChallenges.document(id).get().await()
        val uid = doc.getString("uid").orEmpty()
        require(uid.isNotEmpty()) { "Pending daily challenge $id has no author" }

        val batch = firestore.batch()
        batch.delete(pendingDailyChallenges.document(id))
        batch.set(
            penalties.document(),
            mapOf(
                "uid" to uid,
                "xpRevoked" to xpToRevoke.coerceAtLeast(0).toLong(),
                "goldRevoked" to goldToRevoke.coerceAtLeast(0).toLong(),
                // No strike/lockout here — that ladder is Hızlı Eşleş's own
                // (see reject() above); a typed daily-challenge word costs XP
                // and the streak, never online-mode access.
                "strike" to 0L,
                "lockedUntil" to 0L,
                "breaksDailyStreak" to true,
                "appliedAt" to 0L,
                "createdAt" to System.currentTimeMillis()
            ) + ViolationFields.of(notice)
        )
        audit(batch, "daily-reject", id, "oyuncu ${uid.take(8)}, $xpToRevoke XP + $goldToRevoke altın geri alındı, seri bozuldu")
        batch.commit().await()
    }

    override suspend fun upholdReport(report: DrawingReport, notice: ViolationNotice?): Result<Unit> = runCatching {
        val uid = report.reportedUid
        require(uid.isNotEmpty()) { "Report ${report.id} has no drawer" }
        val previous = runCatching {
            (strikes.document(uid).get().await().getLong("count") ?: 0L).toInt()
        }.getOrDefault(0)
        val strike = previous + 1
        val lockedUntil = 0L // no automatic lockout; see reject()
        val (xpToRevoke, goldToRevoke) = Moderation.reportPenalty(report.reason, strike)
        // Every report of this same drawing goes with it (same drawer, same word, same run) — one
        // drawing is one offence however many players reported it.
        val siblings = runCatching {
            firestore.collection("drawingReports").whereEqualTo("reportedUid", uid).get().await().documents
                .filter { it.getString("word") == report.word && it.getString("runId").orEmpty() == report.runId }
                .map { it.id }
        }.getOrDefault(emptyList())

        val batch = firestore.batch()
        (siblings + report.id).distinct().forEach { batch.delete(firestore.collection("drawingReports").document(it)) }
        batch.set(
            penalties.document(),
            mapOf(
                "uid" to uid,
                "xpRevoked" to xpToRevoke.coerceAtLeast(0).toLong(),
                "goldRevoked" to goldToRevoke.coerceAtLeast(0).toLong(),
                "strike" to strike.toLong(),
                "lockedUntil" to lockedUntil,
                "appliedAt" to 0L,
                "createdAt" to System.currentTimeMillis()
            ) + ViolationFields.of(notice)
        )
        batch.set(strikes.document(uid), mapOf("count" to strike.toLong(), "updatedAt" to System.currentTimeMillis()))
        audit(batch, "report-uphold", report.id, "oyuncu ${uid.take(8)}, ${report.word}, ${report.reason.name}, ceza $strike")
        batch.commit().await()
    }

    override suspend fun dismissReport(reportId: String): Result<Unit> = dismissReports(listOf(reportId))

    override suspend fun dismissReports(reportIds: List<String>): Result<Unit> = runCatching {
        // the reports leave and the audit line is written in the same batch (at most 400 at a time)
        reportIds.distinct().chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(firestore.collection("drawingReports").document(it)) }
            audit(batch, "report-dismiss-drawing", chunk.first(), if (chunk.size == 1) "şikayet haksız bulundu" else "${chunk.size} şikayet haksız bulundu")
            batch.commit().await()
        }
    }

    override suspend fun activeLocks(): Result<List<com.sualtikasifi.cizimhafiza.domain.model.ActiveLock>> = runCatching {
        val now = System.currentTimeMillis()
        penalties.whereGreaterThan("lockedUntil", now).get().await().documents
            .map { doc ->
                val uid = doc.getString("uid").orEmpty()
                val nickname = runCatching {
                    firestore.collection("users").document(uid).get().await().getString("nickname").orEmpty()
                }.getOrDefault("")
                com.sualtikasifi.cizimhafiza.domain.model.ActiveLock(
                    penaltyId = doc.id,
                    uid = uid,
                    nickname = nickname,
                    strike = (doc.getLong("strike") ?: 1L).toInt(),
                    lockedUntilMillis = doc.getLong("lockedUntil") ?: 0L,
                    createdAtMillis = doc.getLong("createdAt") ?: 0L
                )
            }
            .sortedByDescending { it.lockedUntilMillis }
    }

    override suspend fun cancelLock(lock: com.sualtikasifi.cizimhafiza.domain.model.ActiveLock): Result<Unit> = runCatching {
        val doc = penalties.document(lock.penaltyId).get().await()
        val notAppliedYet = (doc.getLong("appliedAt") ?: 0L) == 0L
        val previous = runCatching { (strikes.document(lock.uid).get().await().getLong("count") ?: 0L).toInt() }.getOrDefault(0)
        val now = System.currentTimeMillis()
        val update = mutableMapOf<String, Any>("lockedUntil" to 0L, "canceledAt" to now)
        if (notAppliedYet) {
            // Its device has not taken anything yet and now never will; marking it applied also stops its window.
            update["xpRevoked"] = 0L
            update["goldRevoked"] = 0L
            update["appliedAt"] = now
        }
        val batch = firestore.batch()
        batch.update(penalties.document(lock.penaltyId), update)
        batch.set(strikes.document(lock.uid), mapOf("count" to (previous - 1).coerceAtLeast(0).toLong(), "updatedAt" to now))
        audit(batch, "lock-cancel", lock.uid, "ceza ${lock.strike} iptal edildi")
        batch.commit().await()
    }
}
