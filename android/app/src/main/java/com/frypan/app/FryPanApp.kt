package com.frypan.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class FryPanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_MODEL_DOWNLOADS,
                "AI Model Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live progress, pause, resume, and stop controls for Hugging Face model downloads"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_MODEL_DOWNLOADS = "frypan_model_downloads"
        const val FRYPAN_RELEASES_URL = "https://github.com/long-life-2004/Yes/releases/tag/fry-pan-v1.3.0"
        const val FRYPAN_APK_DIRECT_URL = "https://github.com/long-life-2004/Yes/releases/download/fry-pan-v1.3.0/FryPan-v1.3.0.apk"
        const val FRYPAN_REPO_URL = "https://github.com/long-life-2004/Yes"
    }
}
