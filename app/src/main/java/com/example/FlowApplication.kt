package com.example

import kotlinx.coroutines.launch
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.data.TranscriptionHistory

class FlowApplication : Application() {

    companion object {
        const val OVERLAY_CHANNEL_ID = "wispr_flow_overlay_channel"
        const val OVERLAY_CHANNEL_NAME = "VoFlow Overlay Service"
        lateinit var instance: FlowApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            TranscriptionHistory.initialize(this@FlowApplication)
        }
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                OVERLAY_CHANNEL_ID,
                OVERLAY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows ongoing status of VoFlow overlay dictation button"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
