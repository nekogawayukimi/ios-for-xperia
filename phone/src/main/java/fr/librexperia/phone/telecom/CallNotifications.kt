package fr.librexperia.phone.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import fr.librexperia.phone.MainActivity
import fr.librexperia.phone.R
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.ui.incall.InCallActivity

/**
 * Notifications d'appel : appel entrant (style appel, écran plein si verrouillé, « heads-up » sinon),
 * appel en cours, rappel « Me rappeler ».
 */
object CallNotifications {
    const val CH_INCOMING = "incoming"
    const val CH_ONGOING = "ongoing"
    const val CH_REMINDER = "reminder"
    private const val ID_CALL = 1
    private const val ID_REMINDER_BASE = 1000

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_INCOMING, "Appels entrants", NotificationManager.IMPORTANCE_HIGH).apply {
                    // La sonnerie est jouée par Android (sonnerie générale ou du contact).
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CH_ONGOING, "Appel en cours", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
                NotificationChannel(CH_REMINDER, "Rappels « Me rappeler »", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    private fun inCallIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(context: Context, action: String, callId: String?, req: Int): PendingIntent = PendingIntent.getBroadcast(
        context, req,
        Intent(context, CallActionReceiver::class.java).setAction(action).putExtra(CallActionReceiver.EXTRA_CALL_ID, callId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun update(context: Context, calls: List<CallUi>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (calls.isEmpty()) {
            nm.cancel(ID_CALL)
            return
        }
        val ringing = calls.firstOrNull { it.isRinging }
        val n = if (ringing != null) incoming(context, ringing, waiting = calls.size > 1) else ongoing(context, calls)
        runCatching { nm.notify(ID_CALL, n) }
    }

    private fun incoming(context: Context, c: CallUi, waiting: Boolean): Notification {
        val person = Person.Builder().setName(c.title).setImportant(true).build()
        val style = Notification.CallStyle.forIncomingCall(
            person,
            action(context, CallActionReceiver.ACTION_DECLINE, c.id, 1),
            action(context, CallActionReceiver.ACTION_ANSWER, c.id, 2),
        )
        return Notification.Builder(context, CH_INCOMING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(c.title)
            .setContentText(if (waiting) "Deuxième appel" else "Appel entrant")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(inCallIntent(context))
            .setFullScreenIntent(inCallIntent(context), true)
            .setStyle(style)
            .build()
    }

    private fun ongoing(context: Context, calls: List<CallUi>): Notification {
        val main = calls.firstOrNull { it.isActive } ?: calls.first()
        val text = when {
            calls.size > 1 -> "${calls.size} appels · ${calls.count { it.isHolding }} en attente"
            main.isDialing -> "Appel en cours de connexion…"
            main.isHolding -> "En attente"
            else -> "Appel en cours"
        }
        return Notification.Builder(context, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(main.title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColorized(true)
            .setColor(0xFF34C77B.toInt())
            .setUsesChronometer(main.isActive && main.connectTime > 0)
            .setWhen(if (main.connectTime > 0) main.connectTime else System.currentTimeMillis())
            .setContentIntent(inCallIntent(context))
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_stat_call), "Raccrocher",
                    action(context, CallActionReceiver.ACTION_HANGUP, main.id, 3),
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_stat_call), "Haut-parleur",
                    action(context, CallActionReceiver.ACTION_SPEAKER, main.id, 4),
                ).build(),
            )
            .build()
    }

    /** Rappel « Me rappeler » : notification avec une action pour rappeler. */
    fun showReminder(context: Context, number: String, name: String?) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val title = name?.takeIf { it.isNotBlank() } ?: PhoneNumbers.format(number)
        val call = PendingIntent.getActivity(
            context, number.hashCode(),
            Intent(Intent.ACTION_CALL).setClassName(context, MainActivity.CALL_ALIAS).setData(android.net.Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CH_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle("Rappeler $title")
            .setContentText("Vous aviez demandé à rappeler ce correspondant.")
            .setAutoCancel(true)
            .setContentIntent(call)
            .addAction(Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_stat_call), "Appeler", call).build())
            .build()
        runCatching { nm.notify(ID_REMINDER_BASE + (number.hashCode() and 0xffff), n) }
    }
}
