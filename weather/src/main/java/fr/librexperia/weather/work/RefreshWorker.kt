package fr.librexperia.weather.work

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Notification
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.librexperia.weather.MainActivity
import fr.librexperia.weather.R
import fr.librexperia.weather.WeatherApp
import fr.librexperia.weather.data.Alerts
import fr.librexperia.weather.data.LocationProvider
import fr.librexperia.weather.data.WeatherCodes
import fr.librexperia.weather.data.WeatherRepository
import fr.librexperia.weather.widget.WeatherWidgets
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Actualisation en arrière-plan : position, prévisions, widgets et alertes. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = WeatherRepository.get(applicationContext)
        val store = repo.store

        if (store.useLocation.first()) {
            LocationProvider(applicationContext).currentPlace()?.let { store.setCurrentLocation(it) }
        }

        val places = store.currentPlaces()
        var failures = 0
        places.forEach { place ->
            val result = repo.forecast(place, force = false)
            if (result.isFailure) failures++
        }
        WeatherWidgets.updateAll(applicationContext)

        val first = places.firstOrNull()
        if (first != null && store.alertsEnabled.first() && canNotify()) {
            repo.cached(first)?.let { forecast ->
                Alerts.detect(first, forecast).forEach { alert ->
                    if (store.markAlerted(alert.key)) notify(alert.key.hashCode(), alert.title, alert.text, forecast.current.code)
                }
            }
        }
        return if (places.isNotEmpty() && failures == places.size) Result.retry() else Result.success()
    }

    private fun canNotify(): Boolean =
        applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun notify(id: Int, title: String, text: String, code: Int) {
        val ctx = applicationContext
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(ctx, WeatherApp.ALERTS_CHANNEL)
            .setSmallIcon(WeatherCodes.icon(code))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .build()
        ctx.getSystemService(NotificationManager::class.java)?.notify(id, notification)
    }

    companion object {
        private const val PERIODIC = "weather-refresh"
        private const val NOW = "weather-refresh-now"

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(1, TimeUnit.HOURS)
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
