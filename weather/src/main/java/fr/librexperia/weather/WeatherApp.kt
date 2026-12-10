package fr.librexperia.weather

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import fr.librexperia.weather.work.RefreshWorker

class WeatherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            ALERTS_CHANNEL,
            getString(R.string.alerts_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = getString(R.string.alerts_channel_description) }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        RefreshWorker.schedule(this)
    }

    companion object {
        const val ALERTS_CHANNEL = "weather_alerts"
    }
}
