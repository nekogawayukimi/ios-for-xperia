package fr.librexperia.phone.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.VoicemailContract.Voicemails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Voicemail(
    val id: Long,
    val number: String,
    val date: Long,
    val durationSec: Long,
    val transcription: String?,
    val hasContent: Boolean,
    val read: Boolean,
) {
    val uri: Uri get() = ContentUris.withAppendedId(Voicemails.CONTENT_URI, id)
}

/**
 * Messages vocaux visuels déposés par l'opérateur (ou l'app de messagerie visuelle)
 * dans le fournisseur d'Android. L'app d'appel par défaut peut les lire.
 * Sans messagerie visuelle, la liste est vide et l'onglet propose d'appeler le répondeur.
 */
class VoicemailRepository(private val context: Context) {
    suspend fun list(): List<Voicemail> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(
                Voicemails.CONTENT_URI,
                arrayOf(Voicemails._ID, Voicemails.NUMBER, Voicemails.DATE, Voicemails.DURATION, Voicemails.TRANSCRIPTION, Voicemails.HAS_CONTENT, Voicemails.IS_READ),
                "${Voicemails.DELETED} = 0", null, "${Voicemails.DATE} DESC",
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(Voicemail(c.getLong(0), c.getString(1) ?: "", c.getLong(2), c.getLong(3), c.getString(4), c.getInt(5) != 0, c.getInt(6) != 0))
                    }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun markRead(v: Voicemail) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.update(v.uri, android.content.ContentValues().apply { put(Voicemails.IS_READ, 1) }, null, null)
        }
    }

    suspend fun delete(v: Voicemail) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.update(v.uri, android.content.ContentValues().apply { put(Voicemails.DELETED, 1) }, null, null)
        }
    }
}
