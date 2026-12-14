HostStreamForegroundService · KT
package com.youandme.app.streaming
 
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
 
class HostStreamForegroundService : Service() {
 
    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("you&me ❤️ Watch Party Active")
            .setContentText("Streaming video to your partner in real time")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }
 
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("projection", false) == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("you&me Screen Share")
                .setContentText("Your screen is being shared with your partner")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .build()
            runCatching {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            }
        }
        return START_NOT_STICKY
    }
 
    override fun onBind(intent: Intent?): IBinder? = null
 
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Watch Party Streaming",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
 
    companion object {
        private const val CHANNEL_ID = "youandme_stream_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
