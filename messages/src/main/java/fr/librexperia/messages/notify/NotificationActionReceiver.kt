package fr.librexperia.messages.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import fr.librexperia.messages.MainActivity
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.transport.OutgoingMessage
import kotlinx.coroutines.launch

/** Actions des notifications : réponse rapide, marquer comme lu, copier le code. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(MainActivity.EXTRA_THREAD_ID, -1L)
        if (threadId < 0) return
        val app = MessagesApp.get(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(MessageNotifier.KEY_REPLY)?.toString()
                        if (!text.isNullOrBlank()) {
                            val recipients = app.repository.participants(threadId).map { it.address }
                            if (recipients.isNotEmpty()) {
                                app.send(OutgoingMessage(recipients, text, subscriptionId = app.prefs.value.subIdFor(threadId), threadId = threadId))
                            }
                        }
                        app.repository.markRead(threadId)
                        app.notifier.cancel(threadId)
                    }
                    ACTION_MARK_READ -> {
                        app.repository.markRead(threadId)
                        app.notifier.cancel(threadId)
                    }
                    ACTION_COPY_CODE -> intent.getStringExtra(EXTRA_CODE)?.let { app.copyCode(it) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "fr.librexperia.messages.REPLY"
        const val ACTION_MARK_READ = "fr.librexperia.messages.MARK_READ"
        const val ACTION_COPY_CODE = "fr.librexperia.messages.COPY_CODE"
        const val EXTRA_CODE = "code"
    }
}
