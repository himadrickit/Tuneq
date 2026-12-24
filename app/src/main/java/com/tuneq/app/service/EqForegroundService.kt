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
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Lightweight keep-alive + preset quick-actions.
 *
 * - Fully silent (no sound / no heads-up on EQ changes)
 * - Skips re-post when content is unchanged
 * - Stops itself when EQ is off (zero background cost after closing the app
 *   with EQ disabled)
 * - Reads the user-chosen preset list from prefs ("notif_presets")
 */
class EqForegroundService : LifecycleService() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // Never crash the process if the system refuses the FGS notification
        // (OEM battery killers / missing POST_NOTIFICATIONS on some ROMs).
        runCatching {
            startForeground(NOTIFICATION_ID, buildNotification(this))
        }.onFailure {
            // Fallback: still try a plain notify; if that fails we stay alive quietly
            runCatching {
                NotificationManagerCompat.from(this)
                    .notify(NOTIFICATION_ID, buildNotification(this))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
                    // LOW: no heads-up, no sound — stays out of the way
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Equalizer status · preset quick actions"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "tuneq_fx"
        private const val NOTIFICATION_ID = 42
        private const val KEY_NOTIF_PRESETS = "notif_presets"
        private const val MAX_ACTIONS = 3

        /** Content fingerprint — skip notify() when nothing visible changed. */
        @Volatile
        private var lastSignature: String? = null

        fun start(context: Context) {
            val i = Intent(context, EqForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        /** Stop keep-alive entirely (EQ off / user wants zero background). */
        fun stop(context: Context) {
            lastSignature = null
            runCatching {
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            }
            runCatching { context.stopService(Intent(context, EqForegroundService::class.java)) }
        }

        /**
         * Re-post only when the visible payload changed. Always silent —
         * changing EQ must never pop the notification.
         */
        fun refresh(context: Context) {
            runCatching {
                val notification = buildNotification(context)
                val sig = signatureOf(notification)
                if (sig == lastSignature) return
                lastSignature = sig
                NotificationManagerCompat.from(context)
                    .notify(NOTIFICATION_ID, notification)
            }
        }

        private fun signatureOf(n: Notification): String {
            val title = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = n.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val actions = (n.actions ?: emptyArray()).joinToString(",") { it.title?.toString() ?: "" }
            return "$title|$text|$actions"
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
                "Open Tuneq to start equalizing"
            }

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setOngoing(config.eq.enabled)
                .setOnlyAlertOnce(true)
                .setSilent(true) // never alert on updates
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setShowWhen(false)
                .apply {
                    if (config.eq.enabled) {
                        notificationPresets(presets, prefs).forEach { preset ->
                            addAction(0, preset.name, presetPendingIntent(context, preset.id))
                        }
                    }
                }
                .build()
        }

        /** User-chosen preset ids (max 3); falls back to Flat + first builtins. */
        private fun notificationPresets(
            presets: List<Preset>,
            prefs: android.content.SharedPreferences,
        ): List<Preset> {
            val chosenIds: List<String>? = runCatching {
                val raw = prefs.getString(KEY_NOTIF_PRESETS, null)
                if (raw == null) {
                    null
                } else {
                    Json.decodeFromString(ListSerializer(String.serializer()), raw)
                }
            }.getOrNull()

            val byId = presets.associateBy { it.id }
            val chosen: List<Preset> = chosenIds?.mapNotNull { id -> byId[id] } ?: emptyList()

            if (chosen.isNotEmpty()) {
                return chosen.take(MAX_ACTIONS)
            }
            // Default: Flat + two common builtins
            return listOfNotNull(
                byId["flat"],
                byId["bass"],
                byId["treble"],
            ).take(MAX_ACTIONS)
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
