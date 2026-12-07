package com.tuneq.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.LifecycleService
import com.tuneq.app.MainActivity
import com.tuneq.app.R
import com.tuneq.eq.BuiltinPresets
import com.tuneq.eq.EngineConfig
import com.tuneq.eq.Preset
import com.tuneq.eq.PresetCodec
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Lightweight keep-alive + preset quick-actions notification.
 *
 * - Low-importance, ongoing: stops OEM kill without stealing focus (goal 1)
 * - Up to 3 action buttons apply presets without opening the app (goal 2)
 * - Static [refresh] re-posts from SharedPreferences — service never owns DSP;
 *   [com.tuneq.app.TuneqViewModel] remains the audio source of truth.
 */
class EqForegroundService : LifecycleService() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification(this))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Each start (e.g. from MainActivity) just re-syncs the notification
        runCatching {
            NotificationManagerCompat.from(this)
                .notify(NOTIFICATION_ID, buildNotification(this))
        }
        return START_STICKY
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
                    description = "Keeps equalizer active · preset quick actions"
                    setShowBadge(false)
                },
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "tuneq_fx"
        private const val NOTIFICATION_ID = 42

        /** Start the keep-alive service (idempotent). */
        fun start(context: Context) {
            val i = Intent(context, EqForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        /**
         * Re-post the notification from current prefs. Safe to call any time —
         * if the service isn't running this is a no-op notify (channel exists
         * after first start; if never started, we start first).
         */
        fun refresh(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context)
                    .notify(NOTIFICATION_ID, buildNotification(context))
            }
        }

        fun buildNotification(context: Context): Notification {
            val prefs = context.getSharedPreferences("tuneq", 0)
            val config = runCatching {
                PresetCodec.decode(prefs.getString("config", null) ?: error("empty"))
            }.getOrDefault(EngineConfig())
            val presets = loadPresets(prefs)

            val currentName = presets.firstOrNull { it.id == config.presetId }?.name ?: "Custom"
            val title = if (config.eq.enabled) "Tuneq · $currentName" else "Tuneq · EQ off"
            val body = if (config.eq.enabled) {
                "${config.eq.bandCount.value}-band equalizer active"
            } else {
                "Tap to open · presets below"
            }

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setShowWhen(false)

            // Up to 3 preset actions (Android action-button cap)
            presetActions(presets, config).forEach { preset ->
                builder.addAction(
                    0,
                    preset.name,
                    presetPendingIntent(context, preset.id),
                )
            }

            return builder.build()
        }

        /**
         * Flat first, then the active preset if any, then fill — always ≤3.
         */
        private fun presetActions(presets: List<Preset>, config: EngineConfig): List<Preset> {
            val flat = presets.firstOrNull { it.id == "flat" }
            val current = presets.firstOrNull { it.id == config.presetId && it.id != "flat" }
            val rest = presets.filter {
                it.id != "flat" && it.id != config.presetId && it.builtin
            }
            return (listOfNotNull(flat, current) + rest)
                .distinctBy { it.id }
                .take(3)
        }

        private fun presetPendingIntent(context: Context, presetId: String): PendingIntent {
            val intent = Intent(context, PresetActionReceiver::class.java).apply {
                putExtra(PresetActionReceiver.EXTRA_PRESET_ID, presetId)
            }
            return PendingIntent.getBroadcast(
                context,
                presetId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun loadPresets(prefs: android.content.SharedPreferences): List<Preset> {
            val custom = runCatching {
                val raw = prefs.getString("presets", null) ?: return@runCatching emptyList()
                Json.decodeFromString(ListSerializer(Preset.serializer()), raw)
            }.getOrDefault(emptyList())
            return BuiltinPresets.all() + custom
        }
    }
}
