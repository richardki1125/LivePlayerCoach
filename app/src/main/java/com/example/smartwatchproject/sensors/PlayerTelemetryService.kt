package com.example.smartwatchproject.sensors

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log

/**
 * Könnyű Foreground Service, hogy lezárt képernyőnél / zsebre tett telefonnál
 * az Android rendszer ne lője le a GPS-t és a Wi-Fi adatküldést.
 */
class PlayerTelemetryService : Service() {

    companion object {
        private const val TAG = "PlayerTelemetryService"
        private const val CHANNEL_ID = "live_player_telemetry_channel"
        private const val NOTIFICATION_ID = 1042
        private const val EXTRA_LABEL = "extra_label"

        fun start(context: Context, playerLabel: String) {
            val intent = Intent(context, PlayerTelemetryService::class.java).apply {
                putExtra(EXTRA_LABEL, playerLabel)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { err ->
                Log.w(TAG, "Foreground service indítása sikertelen (folytatás nélküle)", err)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, PlayerTelemetryService::class.java))
            }.onFailure { err ->
                Log.w(TAG, "Foreground service leállítása sikertelen", err)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val label = intent?.getStringExtra(EXTRA_LABEL) ?: "Élő GPS telemetria"
        ensureChannel()
        val notification = buildNotification(label)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "startForeground hiba", err)
            stopSelf()
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Élő Játékos GPS",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Aktív edzés alatti GPS és telemetria küldés fenntartása"
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(label: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Live Player – Aktív GPS küldés")
            .setContentText(label)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }
}
