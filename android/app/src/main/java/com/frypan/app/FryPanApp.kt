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
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_MODEL_DOWNLOADS,
                    "AI Model Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Live progress, pause, resume, and stop controls for Hugging Face model downloads"
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_APP_BUILDS,
                    "Live App & Game Builds",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps Fry Pan building full-stack apps and games cleanly in the background"
                    setShowBadge(false)
                }
            )
        }
    }

    companion object {
        const val CHANNEL_MODEL_DOWNLOADS = "frypan_model_downloads"
        const val CHANNEL_APP_BUILDS = "frypan_app_builds"
        const val FRYPAN_RELEASES_URL = "https://github.com/long-life-2004/Yes/releases/tag/fry-pan-v1.7.0"
        const val FRYPAN_APK_DIRECT_URL = "https://github.com/long-life-2004/Yes/releases/download/fry-pan-v1.7.0/FryPan-v1.7.0.apk"
        const val FRYPAN_REPO_URL = "https://github.com/long-life-2004/Yes"
    }
}
