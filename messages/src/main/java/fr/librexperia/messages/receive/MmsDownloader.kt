package fr.librexperia.messages.receive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import fr.librexperia.messages.data.MessagesRepository
import fr.librexperia.messages.mms.MmsStore
import fr.librexperia.messages.transport.Sims

/** Téléchargement des MMS par le service MMS d'Android (APN de l'opérateur). */
class MmsDownloader(private val context: Context, private val store: MmsStore) {
    fun download(notificationUri: Uri, contentLocation: String, transactionId: String?, subId: Int) {
        val id = notificationUri.lastPathSegment ?: return
        val file = store.pduFile("dl-$id.pdu")
        file.delete()
        file.createNewFile()
        val intent = Intent(MmsDownloadedReceiver.ACTION, notificationUri, context, MmsDownloadedReceiver::class.java)
            .putExtra(MmsDownloadedReceiver.EXTRA_FILE, file.path)
            .putExtra(MmsDownloadedReceiver.EXTRA_SUB, subId)
            .putExtra(MmsDownloadedReceiver.EXTRA_TID, transactionId)
            .putExtra(MmsDownloadedReceiver.EXTRA_LOCATION, contentLocation)
        val pi = PendingIntent.getBroadcast(context, (id.toIntOrNull() ?: 0) * 2 + 2_000_000, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        store.setNotificationState(notificationUri, MessagesRepository.MMS_ST_DOWNLOADING)
        try {
            Sims.smsManager(context, subId).downloadMultimediaMessage(context, contentLocation, store.shareUri(file), null, pi)
        } catch (e: Exception) {
            store.setNotificationState(notificationUri, MessagesRepository.MMS_ST_FAILED)
            file.delete()
        }
    }

    /** Nouvel essai depuis la conversation. */
    fun retry(notificationUri: Uri) {
        val (location, tid, subId) = store.readNotification(notificationUri) ?: return
        download(notificationUri, location, tid, subId)
    }
}
