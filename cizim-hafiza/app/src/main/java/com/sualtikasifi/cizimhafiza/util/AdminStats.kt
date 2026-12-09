package com.sualtikasifi.cizimhafiza.util

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Daily counters for the developer panel's "İstatistik" tab: ad requests / payouts / estimated
 * revenue per placement, app opens, finished games, and how many different players opened the
 * app each day.
 *
 * One document per device per UTC day (`adminStats/{yyyy-MM-dd}/devices/{uid}`), each counter a
 * FieldValue.increment; the developer panel adds the devices up (ConsoleData.loadDaySeries). It used to be one
 * document per day that every device added to — any player could overwrite everyone's numbers there, and every
 * device in the world wrote to the same document. Events are held in memory and written together — at most
 * once every [FLUSH_INTERVAL_MILLIS], when [FLUSH_AT_EVENTS] pile up, or when the app leaves the
 * screen — so an ad-heavy session costs a couple of writes, not one per ad. A counter lost with a
 * killed process is an accepted error; these are trends, not accounting.
 *
 * Failing here is silent by design: statistics must never affect the game.
 */
@Singleton
class AdminStats @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: Lazy<FirebaseFirestore>,
    private val auth: Lazy<FirebaseAuth>,
    private val legalConsentStore: Lazy<LegalConsentStore>
) {
    /** No usage numbers at all for a player who may be under 13 (see LegalConsentStore and the privacy policy). */
    private val counting: Boolean get() = !legalConsentStore.get().childMode.value
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val pending = HashMap<String, Long>()
    private var pendingEvents = 0
    private var lastFlushAt = System.currentTimeMillis()

    /** Flushes when the app goes to the background; call once from Application.onCreate. */
    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStopped(activity: Activity) {
                // A visit ends when NO activity is on screen: an ad or the Google sign-in sheet is an activity of its own,
                // and the game going behind it for a moment is not the player leaving.
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) recordSessionEnd()
                flush()
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities++ == 0) sessionStartedAt = System.currentTimeMillis()
            }
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    @Volatile private var sessionStartedAt = 0L
    private var startedActivities = 0

    /** How long the app was on screen and where it was left: `fn__sess__<bucket>` and `fn__exit__<screen>` (see [Funnel]). */
    private fun recordSessionEnd() {
        val started = sessionStartedAt.takeIf { it > 0L } ?: return
        sessionStartedAt = 0L
        record(Funnel.KEY_SESSION + Funnel.sessionBucket(System.currentTimeMillis() - started))
        record(Funnel.KEY_EXIT + Funnel.cleanScreen(ScreenTracker.route))
    }

    /**
     * Counts a funnel step ONCE per device, ever (`fn__<step>`, and `fn__<step>__<dim>` for each of [dims]): the day a
     * player first reaches it. Nothing is marked as done while counting is off (a possible child), so the step is
     * still counted if counting comes on later. Best-effort like everything here.
     */
    fun reachOnce(step: String, vararg dims: String) {
        if (!counting) return
        val done = synchronized(doneLock) { prefs.getStringSet(KEY_DONE_STEPS, emptySet()).orEmpty() }
        if (step in done) return
        synchronized(doneLock) { prefs.edit().putStringSet(KEY_DONE_STEPS, done + step).apply() }
        record(Funnel.KEY_STEP + step)
        dims.forEach { record(Funnel.KEY_STEP + step + "__" + Funnel.cleanScreen(it)) }
    }

    private val doneLock = Any()

    fun record(key: String, amount: Long = 1L) {
        if (amount == 0L || !counting) return
        val flushNow = synchronized(pending) {
            pending[key] = (pending[key] ?: 0L) + amount
            pendingEvents++
            pendingEvents >= FLUSH_AT_EVENTS || System.currentTimeMillis() - lastFlushAt >= FLUSH_INTERVAL_MILLIS
        }
        if (flushNow) flush()
    }

    /** Counts this player once for today; the day's document is the distinct-player list. */
    fun markActiveToday() {
        if (!counting) return
        val day = today()
        if (prefs.getString(KEY_LAST_ACTIVE_DAY, null) == day) return
        scope.launch {
            runCatching {
                val uid = auth.get().currentUser?.uid ?: return@launch
                // uid inside the marker as well, so deleting the account can find it (functions/src/maintenance.ts).
                firestore.get().collection(COLLECTION).document(day)
                    .collection(USERS).document(uid)
                    .set(mapOf("at" to FieldValue.serverTimestamp(), "uid" to uid)).await()
                prefs.edit().putString(KEY_LAST_ACTIVE_DAY, day).apply()
            }
        }
    }

    fun flush() {
        val batch = synchronized(pending) {
            if (pending.isEmpty()) return
            val copy = HashMap(pending)
            pending.clear()
            pendingEvents = 0
            lastFlushAt = System.currentTimeMillis()
            copy
        }
        val day = today()
        scope.launch {
            runCatching {
                val uid = auth.get().currentUser?.uid ?: error("not signed in yet")
                firestore.get().collection(COLLECTION).document(day).collection(DEVICES).document(uid).set(
                    mapOf(
                        "day" to day,
                        "uid" to uid,
                        "counts" to batch.mapValues { FieldValue.increment(it.value) }
                    ),
                    SetOptions.merge()
                ).await()
            }.onFailure {
                // Put the numbers back so the next flush retries them.
                synchronized(pending) { batch.forEach { (k, v) -> pending[k] = (pending[k] ?: 0L) + v } }
            }
        }
    }

    companion object {
        const val COLLECTION = "adminStats"
        const val DEVICES = "devices"
        const val USERS = "users"

        private const val PREFS_NAME = "admin_stats"
        private const val KEY_LAST_ACTIVE_DAY = "last_active_day"
        private const val KEY_DONE_STEPS = "funnel_done_steps"
        private const val FLUSH_AT_EVENTS = 25
        private const val FLUSH_INTERVAL_MILLIS = 10 * 60 * 1000L

        fun today(): String = LocalDate.now(ZoneOffset.UTC).toString()

        /** Counter names are `ad__<placement>__<event>`; split on the double underscore. */
        fun adKey(placement: String, event: String) = "ad__${placement}__$event"
    }
}
