package com.tuneq.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import com.tuneq.app.MainActivity
import com.tuneq.app.R

/**
 * Keeps EQ effects alive while music plays. Lightweight — no media playback
 * of its own; holds [EffectSession] via the ViewModel process scope in practice.
 * For v0.1 the session is bound in [com.tuneq.app.TuneqViewModel]; this
 * service only persists a low-priority notification so OEMs don't kill us.
 */
class EqForegroundService : LifecycleService() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Tuneq effects",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps equalizer active"
                    setShowBadge(false)
                },
            )
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tuneq")
            .setContentText("Equalizer active")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "tuneq_fx"
        private const val NOTIFICATION_ID = 42
    }
}
