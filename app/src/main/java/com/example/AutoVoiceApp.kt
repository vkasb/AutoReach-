package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.repository.OutreachRepository

class AutoVoiceApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: OutreachRepository by lazy { OutreachRepository(database) }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_CAMPAIGN,
                getString(R.string.notification_channel_campaign),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_campaign_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_CAMPAIGN = "autovoice_campaign_channel"
    }
}
