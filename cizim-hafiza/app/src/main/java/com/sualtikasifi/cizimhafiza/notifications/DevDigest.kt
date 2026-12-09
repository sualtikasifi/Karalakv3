package com.sualtikasifi.cizimhafiza.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.Moderation
import com.sualtikasifi.cizimhafiza.presentation.MainActivity
import com.sualtikasifi.cizimhafiza.util.NewPlayerStats
import com.sualtikasifi.cizimhafiza.util.NewPlayers
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * The developer's own "new players" notification, at 13:00 and 22:00 by the phone's clock: how many players have joined since
 * midnight, against yesterday over the same stretch.
 *
 * It is a LOCAL notification and nothing else: no push, no topic, no server. The phone reads the count itself and posts the
 * notice itself, so there is no path by which a player could ever receive it. It is armed only where the signed-in Google
 * account is the developer's verified one (the same check as the developer panel's door) and the card's switch is on; on any
 * other account [arm] schedules nothing and cancels what is there, and the worker re-checks before it posts.
 *
 * WorkManager, not an alarm: a notice a few minutes late is fine, and the work survives a reboot by itself. Each run arms the
 * next slots before it ends, so the chain continues for as long as the app is the developer's.
 */
object DevDigest {
    private const val PREFS = "dev_digest"
    private const val KEY_ENABLED = "enabled"
    const val CHANNEL_ID = "dev_digest"
    private const val NOTIFICATION_ID = 1401
    private const val TAG = "dev_digest"
    private const val LOG = "DevDigest"

    /** The card's switch; on until the developer turns it off. */
    fun isEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        arm(context)
    }

    /** True on the developer's own verified Google account. */
    fun isDeveloper(): Boolean = runCatching {
        FirebaseAuth.getInstance().currentUser?.let { it.email == Moderation.REVIEWER_EMAIL && it.isEmailVerified } == true
    }.getOrDefault(false)

    /** Schedules the next two slots when this is the developer's phone and the switch is on; otherwise cancels everything. */
    fun arm(context: Context) {
        runCatching {
            val work = WorkManager.getInstance(context)
            if (!isEnabled(context) || !isDeveloper()) {
                work.cancelAllWorkByTag(TAG)
                return
            }
            NewPlayers.upcomingSlots(ZonedDateTime.now()).forEach { slot ->
                val millis = slot.toInstant().toEpochMilli()
                val request = OneTimeWorkRequestBuilder<DevDigestWorker>()
                    .setInitialDelay(millis - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(Data.Builder().putLong(DevDigestWorker.SLOT, millis).putInt(DevDigestWorker.HOUR, slot.hour).build())
                    .addTag(TAG)
                    .build()
                // one work per slot time: arming twice (every start, every run) never doubles a notice
                work.enqueueUniqueWork("dev_digest_$millis", ExistingWorkPolicy.KEEP, request)
            }
        }.onFailure { Log.w(LOG, "Could not arm the developer digest", it) }
    }

    internal fun post(context: Context, hour: Int, today: Long, yesterday: Long) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService<NotificationManager>() ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Geliştirici özeti", NotificationManager.IMPORTANCE_DEFAULT))
        val (title, body) = NewPlayers.digest(hour, today, yesterday)
        val open = PendingIntent.getActivity(
            context, 4401,
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

/** One slot's run: counts, posts, and arms what comes next. Does nothing on a phone that is not the developer's. */
class DevDigestWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!DevDigest.isEnabled(context) || !DevDigest.isDeveloper()) return Result.success()
        val slot = inputData.getLong(SLOT, 0L)
        val hour = inputData.getInt(HOUR, 13)
        val late = slot > 0L && System.currentTimeMillis() - slot > LATE_MILLIS
        if (!late) {
            val sent = runCatching {
                val w = NewPlayers.windows(ZonedDateTime.ofInstant(Instant.now(), ZoneId.systemDefault()))
                val stats = NewPlayerStats(FirebaseFirestore.getInstance())
                val today = stats.count(w.todayStart, w.now + 1)
                val yesterday = stats.count(w.yesterdayStart, w.yesterdaySameTime + 1)
                DevDigest.post(context, hour, today, yesterday)
            }
            // the network or the sign-in may not be ready yet: a few more tries, then this slot is skipped
            if (sent.isFailure && runAttemptCount < 3) return Result.retry()
        }
        DevDigest.arm(context)
        return Result.success()
    }

    companion object {
        const val SLOT = "slot"
        const val HOUR = "hour"
        /** A slot that runs this long after its time (a phone that was off) is skipped rather than announced at a odd hour. */
        private const val LATE_MILLIS = 3 * 3_600_000L
    }
}
