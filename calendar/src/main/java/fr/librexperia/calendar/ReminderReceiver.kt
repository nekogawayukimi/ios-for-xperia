package fr.librexperia.calendar

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.CalendarAlerts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import fr.librexperia.calendar.data.AgendaPrefs
import fr.librexperia.calendar.data.CalendarRepository
import fr.librexperia.calendar.data.DateMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Rappels : Android diffuse EVENT_REMINDER à l'heure d'une alerte. Si l'option est
 * activée dans les réglages, l'app affiche une notification pour chaque événement concerné.
 * Désactivée par défaut, car Google Agenda (s'il est installé) affiche déjà ces rappels.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CalendarContract.ACTION_EVENT_REMINDER) return
        val alarmTime = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (AgendaPrefs.get(app).current().reminderNotifications) notify(app, alarmTime)
            } finally {
                pending.finish()
            }
        }
    }

    private fun notify(context: Context, alarmTime: Long) {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val proj = arrayOf(CalendarAlerts.EVENT_ID, CalendarAlerts.TITLE, CalendarAlerts.BEGIN, CalendarAlerts.END, CalendarAlerts.ALL_DAY, CalendarAlerts.EVENT_LOCATION)
        runCatching {
            context.contentResolver.query(CalendarAlerts.CONTENT_URI, proj, "${CalendarAlerts.ALARM_TIME}=?", arrayOf(alarmTime.toString()), null)?.use { c ->
                val seen = HashSet<Pair<Long, Long>>()
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val begin = c.getLong(2)
                    if (!seen.add(id to begin)) continue
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(Sans titre)"
                    val allDay = c.getInt(4) == 1
                    val location = c.getString(5)?.takeIf { it.isNotBlank() }
                    val whenText = if (allDay) "Toute la journée" else DateMath.time(begin) + " – " + DateMath.time(c.getLong(3))
                    val open = Intent(Intent.ACTION_VIEW, CalendarRepository.eventUri(id))
                        .setComponent(ComponentName(context, MainActivity::class.java))
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, c.getLong(3))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val pi = PendingIntent.getActivity(context, (id xor begin).toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val n = NotificationCompat.Builder(context, CHANNEL)
                        .setSmallIcon(fr.librexperia.design.R.drawable.ic_app_calendar_mono)
                        .setContentTitle(title)
                        .setContentText(whenText + (location?.let { " · $it" } ?: ""))
                        .setCategory(NotificationCompat.CATEGORY_EVENT)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(pi)
                        .setWhen(begin)
                        .setShowWhen(!allDay)
                        .build()
                    NotificationManagerCompat.from(context).notify((id xor begin).toInt(), n)
                }
            }
        }
    }

    companion object {
        const val CHANNEL = "agenda_reminders"
    }
}
