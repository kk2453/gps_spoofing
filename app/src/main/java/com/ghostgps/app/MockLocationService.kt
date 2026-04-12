package com.ghostgps.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.Timer
import java.util.TimerTask

/**
 * MockLocationService — a foreground service that continuously pushes
 * fake GPS coordinates at a fixed interval (500ms).
 *
 * Why a foreground service?
 *   - Android kills background work aggressively.
 *   - A foreground service with a persistent notification keeps us alive.
 *   - This is exactly what real Fake GPS apps do.
 *
 * Communication with MainActivity:
 *   - START: intent extras carry lat, lng, accuracy
 *   - STOP:  intent action = ACTION_STOP
 *   - UPDATE: intent action = ACTION_UPDATE (change coords while running)
 */
class MockLocationService : Service() {

    companion object {
        const val TAG = "MockLocationService"
        const val CHANNEL_ID = "ghost_gps_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_STOP = "com.ghostgps.app.STOP"
        const val ACTION_UPDATE = "com.ghostgps.app.UPDATE"

        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LNG = "extra_lng"
        const val EXTRA_ACCURACY = "extra_accuracy"

        // Push interval in milliseconds
        private const val PUSH_INTERVAL_MS = 500L
    }

    private var mockManager: MockLocationManager? = null
    private var timer: Timer? = null

    private var targetLat: Double = 0.0
    private var targetLng: Double = 0.0
    private var accuracy: Float = 3.0f

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        mockManager = MockLocationManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Log.d(TAG, "Stop command received")
                stopSpoofing()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                // Update coordinates while running
                targetLat = intent.getDoubleExtra(EXTRA_LAT, targetLat)
                targetLng = intent.getDoubleExtra(EXTRA_LNG, targetLng)
                accuracy = intent.getFloatExtra(EXTRA_ACCURACY, accuracy)
                Log.d(TAG, "Coordinates updated → $targetLat, $targetLng")
                updateNotification()
                return START_STICKY
            }
            else -> {
                // Start spoofing
                targetLat = intent?.getDoubleExtra(EXTRA_LAT, 0.0) ?: 0.0
                targetLng = intent?.getDoubleExtra(EXTRA_LNG, 0.0) ?: 0.0
                accuracy = intent?.getFloatExtra(EXTRA_ACCURACY, 3.0f) ?: 3.0f

                Log.d(TAG, "Starting spoof → $targetLat, $targetLng (±${accuracy}m)")
                startSpoofing()
                return START_STICKY
            }
        }
    }

    private fun startSpoofing() {
        // Start as foreground service with notification
        startForeground(NOTIFICATION_ID, buildNotification())

        // Register mock provider
        val success = mockManager?.start() ?: false
        if (!success) {
            Log.e(TAG, "Failed to start mock provider! Is the app selected in Developer Options?")
            stopSelf()
            return
        }

        // Start the push loop
        timer?.cancel()
        timer = Timer().apply {
            scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    mockManager?.pushLocation(targetLat, targetLng, accuracy)
                }
            }, 0L, PUSH_INTERVAL_MS)
        }

        Log.d(TAG, "Spoofing active ✓")
    }

    private fun stopSpoofing() {
        timer?.cancel()
        timer = null
        mockManager?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        Log.d(TAG, "Spoofing stopped")
    }

    // ── Notification ──────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ghost GPS Spoofing",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when GPS spoofing is active"
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        // Tap notification → open app
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Stop button in notification
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, MockLocationService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val latStr = String.format("%.4f", targetLat)
        val lngStr = String.format("%.4f", targetLng)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("👻 Ghost GPS Active")
            .setContentText("Spoofing → $latStr, $lngStr")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Stop",
                stopIntent
            )
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    // ── Lifecycle ─────────────────────────────────────────────────

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopSpoofing()
        super.onDestroy()
    }
}