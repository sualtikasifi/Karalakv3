package com.sualtikasifi.cizimhafiza.data.repository

import com.sualtikasifi.cizimhafiza.util.ReadMeter
import com.google.firebase.firestore.FirebaseFirestore
import com.sualtikasifi.cizimhafiza.domain.repository.XpEvent
import com.sualtikasifi.cizimhafiza.domain.repository.XpEventRepository
import com.sualtikasifi.cizimhafiza.util.AdminAudit
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads/writes the single `config/xpEvent` document — see
 * [XpEventRepository] and firestore.rules' `config/xpEvent` match block
 * (reviewer-only write, same pattern as `leaderboards/config`).
 */
@Singleton
class XpEventRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: com.google.firebase.auth.FirebaseAuth,
    private val xpBoost: com.sualtikasifi.cizimhafiza.util.XpBoostStore,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : XpEventRepository {

    private val eventDoc get() = firestore.document("config/xpEvent")

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val _live = kotlinx.coroutines.flow.MutableStateFlow<XpEvent?>(null)
    override val live: kotlinx.coroutines.flow.StateFlow<XpEvent?> = _live

    // True once the listener has delivered a snapshot; until then the cached
    // one-off read below is what answers.
    @Volatile private var liveReady = false
    private var listening = false

    @Synchronized
    override fun startListening() {
        if (listening) return
        listening = true
        if (debugEvent()) return
        scope.launch {
            firestoreFlow<XpEvent?>("xpEvent") { emit, onError ->
                eventDoc.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onError(error)
                        return@addSnapshotListener
                    }
                    ReadMeter.doc(ReadMeter.Source.XP_EVENT, snapshot)
                    emit(snapshot?.data?.let { parse(it) })
                }
            }.catch { com.sualtikasifi.cizimhafiza.util.NonFatal.report("XpEventRepositoryImpl", "listener failed", it) }.collect { event ->
                _live.value = event
                liveReady = true
            }
        }
    }

    /**
     * Debug builds only: an event given in files/debug_xp_event.txt ("multiplier|minutes|label", written with run-as) stands in for the
     * one in Firestore, so the emulator tests can open the real home screen with an event running.
     */
    private fun debugEvent(): Boolean {
        if (!com.sualtikasifi.cizimhafiza.BuildConfig.DEBUG) return false
        val parts = runCatching { java.io.File(context.filesDir, "debug_xp_event.txt").readText().trimEnd('\n').split('|', limit = 3) }.getOrNull() ?: return false
        if (parts.size < 2) return false
        _live.value = XpEvent(
            active = true,
            multiplier = parts[0].toDoubleOrNull() ?: 2.0,
            endsAtMillis = System.currentTimeMillis() + (parts[1].toLongOrNull() ?: 15L) * 60_000L,
            label = parts.getOrNull(2)
        )
        liveReady = true
        return true
    }

    // Same cache-with-a-window shape as GlobalLeagueRepositoryImpl — this is
    // read once per match start, not once per word, so a few stale minutes
    // costs nothing and saves a read on every single round played.
    private var cached: XpEvent? = null
    private var cachedAtMillis = 0L

    override suspend fun currentMultiplier(): Double {
        // The live listener knows the instant an event starts or stops; the
        // 5-minute cache below is only the fallback before it has reported.
        // The player's own 30-minute boost (a rewarded ad) counts like an event, and the larger of the two applies: they do not stack.
        val boost = xpBoost.multiplierNow()
        val event = (if (liveReady) _live.value else current().getOrNull()) ?: return boost
        val stillRunning = event.active && System.currentTimeMillis() < event.endsAtMillis
        return maxOf(boost, if (stillRunning) event.multiplier else 1.0)
    }

    override suspend fun current(): Result<XpEvent?> {
        if (liveReady) return Result.success(_live.value)
        val fresh = cached
        if (fresh != null && System.currentTimeMillis() - cachedAtMillis < XpEventRepository.REFRESH_WINDOW_MILLIS) {
            return Result.success(fresh)
        }
        return runCatching {
            val doc = eventDoc.get().await()
            val event = doc.data?.let { parse(it) }
            cached = event
            cachedAtMillis = System.currentTimeMillis()
            event
        }
    }

    override suspend fun startEvent(multiplier: Double, durationMillis: Long, label: String?): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        // the event and its audit line in one batch: an event nobody recorded cannot start
        AdminAudit.commit(
            firestore, auth.currentUser?.email, "xp-start", "config/xpEvent",
            "x$multiplier, ${durationMillis / 3_600_000} saat" + (label?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "")
        ) { batch ->
            batch.set(
                eventDoc,
                mapOf(
                    "active" to true,
                    "multiplier" to multiplier,
                    "startedAtMillis" to now,
                    "endsAtMillis" to (now + durationMillis),
                    "label" to label
                )
            )
        }
        cached = null
        Unit
    }

    override suspend fun stopEvent(): Result<Unit> = runCatching {
        AdminAudit.commit(firestore, auth.currentUser?.email, "xp-stop", "config/xpEvent", "etkinlik erken bitirildi") { batch ->
            batch.set(eventDoc, mapOf("active" to false))
        }
        cached = null
        Unit
    }

    private fun parse(data: Map<String, Any?>): XpEvent = XpEvent(
        active = data["active"] as? Boolean ?: false,
        multiplier = ((data["multiplier"] as? Number)?.toDouble() ?: 1.0).coerceIn(1.0, 10.0),
        endsAtMillis = (data["endsAtMillis"] as? Number)?.toLong() ?: 0L,
        label = data["label"] as? String
    )
}
