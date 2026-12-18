package com.sualtikasifi.cizimhafiza.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The developer's own phone as a receiver of the server's alerts and morning digest (functions/src/adminAlerts.ts): its
 * sign-up in adminDevices/{id}, made from the panel's "Telefon uyarıları" page, and the notification an alert becomes.
 *
 * The id is made on this phone and kept in its preferences, so signing up again replaces the same document instead of adding
 * another one, and a new push token (onNewToken) is carried over to it. Developer-only, so its texts are Turkish only, like
 * the rest of the panel.
 */
@Singleton
class DeveloperAlerts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore
) {
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** This phone's id in adminDevices, made the first time it is asked for. */
    fun deviceId(): String = prefs.getString(KEY_ID, null) ?: newId().also { prefs.edit().putString(KEY_ID, it).apply() }

    /** Whether this phone signed up, as far as it knows (the panel reads the document itself). */
    val signedUp: Boolean get() = prefs.getBoolean(KEY_SIGNED_UP, false)

    /** Signs this phone up, or changes its switches, with its current push token. */
    suspend fun signUp(alerts: Boolean, digest: Boolean): Result<Unit> = runCatching {
        val token = FirebaseMessaging.getInstance().token.await()
        firestore.collection(DEVICES).document(deviceId()).set(
            mapOf(
                "token" to token, "name" to deviceName(), "alerts" to alerts, "digest" to digest,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
        prefs.edit().putBoolean(KEY_SIGNED_UP, true).apply()
        createChannels(context)
    }

    /** Takes this phone off the list. */
    suspend fun leave(): Result<Unit> = runCatching {
        firestore.collection(DEVICES).document(deviceId()).delete().await()
        prefs.edit().putBoolean(KEY_SIGNED_UP, false).apply()
    }

    /** Firebase gave this phone a new push token: the sign-up follows it (best effort; the server forgets a dead token). */
    suspend fun tokenChanged(token: String) {
        if (!signedUp) return
        runCatching {
            firestore.collection(DEVICES).document(deviceId())
                .update(mapOf("token" to token, "updatedAt" to System.currentTimeMillis())).await()
        }
    }

    companion object {
        const val DEVICES = "adminDevices"
        const val ALERTS_CHANNEL_ID = "developer_alerts"
        const val DIGEST_CHANNEL_ID = "developer_digest"
        private const val PREFS = "developer_alerts"
        private const val KEY_ID = "device_id"
        private const val KEY_SIGNED_UP = "signed_up"
        private const val NOTIFICATION_BASE = 7400

        /** A tapped alert: the panel page it opens (a ReportsTab name), until the panel has taken it. */
        val pendingTab = MutableStateFlow<String?>(null)

        private fun newId() = UUID.randomUUID().toString().replace("-", "").take(20)

        /** "Google Pixel 8", or the model alone when it already names its maker ("SM-S918B" stays as it is). */
        fun deviceName(manufacturer: String = Build.MANUFACTURER.orEmpty(), model: String = Build.MODEL.orEmpty()): String {
            val maker = manufacturer.replaceFirstChar { it.uppercase() }
            val name = if (model.startsWith(manufacturer, ignoreCase = true) || manufacturer.isBlank()) model else "$maker $model"
            return name.trim().ifBlank { "Android" }.take(60)
        }

        /** Two channels, so the morning digest can be made quiet without silencing the alerts (or the other way round). */
        fun createChannels(context: Context) {
            val manager = context.getSystemService<NotificationManager>() ?: return
            manager.createNotificationChannel(
                NotificationChannel(ALERTS_CHANNEL_ID, "Geliştirici uyarıları", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Bir arka plan işi durunca, onay kuyruğu birikince, ekonomi bekçisi bir şey bulunca"
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(DIGEST_CHANNEL_ID, "Sabah özeti", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Her sabah dünün oyuncuları, geliri ve bekleyen işler"
                }
            )
        }

        /** Notification id of an alert: the same problem again replaces its last notification instead of stacking up. */
        internal fun notificationId(key: String): Int = NOTIFICATION_BASE + Math.floorMod(key.hashCode(), 10_000)

        /** Shows one `admin_alert` push (title, body, the tab it opens, whether it is the digest). */
        fun show(context: Context, data: Map<String, String>) {
            val title = data["title"].orEmpty()
            val body = data["body"].orEmpty()
            if (title.isBlank() && body.isBlank()) return
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            createChannels(context)
            val digest = data["digest"] == "1"
            val id = notificationId(data["key"].orEmpty().ifBlank { title })
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.ADMIN_TAB_EXTRA, data["tab"].orEmpty().ifBlank { "Dashboard" })
            }
            val pending = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, if (digest) DIGEST_CHANNEL_ID else ALERTS_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (digest) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
