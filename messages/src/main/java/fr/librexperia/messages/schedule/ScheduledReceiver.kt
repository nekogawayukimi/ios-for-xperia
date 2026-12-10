package fr.librexperia.messages.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.transport.SendResult
import kotlinx.coroutines.launch

/** Envoie les messages programmés échus ; réarme l'alarme après un redémarrage. */
class ScheduledReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = MessagesApp.get(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Scheduler.ACTION_FIRE -> Unit
            else -> return
        }
        val pending = goAsync()
        app.scope.launch {
            try {
                for (s in app.scheduler.takeDue()) {
                    val r = app.send(s.toOutgoing())
                    if (r is SendResult.Failed) app.notifier.notifyScheduledFailure(s.threadId, r.reason)
                    app.scheduler.done(s)
                }
                app.scheduler.arm()
            } finally {
                pending.finish()
            }
        }
    }
}
