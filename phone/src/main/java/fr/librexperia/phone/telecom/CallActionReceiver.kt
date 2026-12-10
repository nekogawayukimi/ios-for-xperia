package fr.librexperia.phone.telecom

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import fr.librexperia.phone.ui.incall.InCallActivity

/** Actions des notifications d'appel et rappels programmés (« Me rappeler »). */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_CALL_ID)
        when (intent.action) {
            ACTION_ANSWER -> {
                val calls = CallManager.calls.value
                if (id != null) {
                    if (calls.any { it.id != id && (it.isActive || it.isHolding) }) CallManager.holdAndAnswer(id) else CallManager.answer(id)
                }
                context.startActivity(Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            ACTION_DECLINE -> id?.let { CallManager.reject(it) }
            ACTION_HANGUP -> id?.let { CallManager.hangup(it) }
            ACTION_SPEAKER -> CallManager.setSpeaker(!CallManager.audio.value.speaker)
            ACTION_REMIND -> {
                val number = intent.getStringExtra(EXTRA_NUMBER) ?: return
                CallNotifications.showReminder(context, number, intent.getStringExtra(EXTRA_NAME))
            }
        }
    }

    companion object {
        const val ACTION_ANSWER = "fr.librexperia.phone.ANSWER"
        const val ACTION_DECLINE = "fr.librexperia.phone.DECLINE"
        const val ACTION_HANGUP = "fr.librexperia.phone.HANGUP"
        const val ACTION_SPEAKER = "fr.librexperia.phone.SPEAKER"
        const val ACTION_REMIND = "fr.librexperia.phone.REMIND"
        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_NUMBER = "number"
        const val EXTRA_NAME = "name"

        /** Programme un rappel dans [minutes] (alarme non exacte : aucune autorisation spéciale). */
        fun scheduleReminder(context: Context, number: String, name: String?, minutes: Int) {
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(
                context, number.hashCode(),
                Intent(context, CallActionReceiver::class.java).setAction(ACTION_REMIND)
                    .putExtra(EXTRA_NUMBER, number).putExtra(EXTRA_NAME, name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, pi)
        }
    }
}
