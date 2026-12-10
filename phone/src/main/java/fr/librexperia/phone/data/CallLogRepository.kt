package fr.librexperia.phone.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import fr.librexperia.phone.logic.PhoneNumbers
import java.util.Calendar

enum class CallKind { Incoming, Outgoing, Missed, Rejected, Blocked, Voicemail, Other }

data class CallEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val kind: CallKind,
    val date: Long,
    val durationSec: Long,
    val accountId: String?,
    val hidden: Boolean,
    val video: Boolean,
)

/** Ligne des Récents : appels consécutifs du même numéro et du même genre, le même jour. */
data class RecentGroup(val entries: List<CallEntry>) {
    val first: CallEntry get() = entries.first()
    val count: Int get() = entries.size
    val missed: Boolean get() = first.kind == CallKind.Missed || first.kind == CallKind.Rejected
}

class CallLogRepository(private val context: Context) {
    fun canRead(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    suspend fun load(limit: Int = 500, onlyBlocked: Boolean = false): List<CallEntry> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val selection = if (onlyBlocked) "${CallLog.Calls.TYPE} = ${CallLog.Calls.BLOCKED_TYPE}" else null
        val list = ArrayList<CallEntry>()
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, limit.toString()).build(),
                arrayOf(
                    CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                    CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.PHONE_ACCOUNT_ID,
                    CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.FEATURES,
                ),
                selection, null, "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val kind = when (c.getInt(3)) {
                        CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallKind.Incoming
                        CallLog.Calls.OUTGOING_TYPE -> CallKind.Outgoing
                        CallLog.Calls.MISSED_TYPE -> CallKind.Missed
                        CallLog.Calls.REJECTED_TYPE -> CallKind.Rejected
                        CallLog.Calls.BLOCKED_TYPE -> CallKind.Blocked
                        CallLog.Calls.VOICEMAIL_TYPE -> CallKind.Voicemail
                        else -> CallKind.Other
                    }
                    list += CallEntry(
                        id = c.getLong(0),
                        number = c.getString(1) ?: "",
                        cachedName = c.getString(2)?.takeIf { it.isNotBlank() },
                        kind = kind,
                        date = c.getLong(4),
                        durationSec = c.getLong(5),
                        accountId = c.getString(6),
                        hidden = c.getInt(7) != CallLog.Calls.PRESENTATION_ALLOWED,
                        video = (c.getInt(8) and CallLog.Calls.FEATURES_VIDEO) != 0,
                    )
                }
            }
        }
        list
    }

    /** Regroupe les appels comme dans les Récents (sans les appels bloqués). */
    fun group(entries: List<CallEntry>): List<RecentGroup> {
        val groups = ArrayList<MutableList<CallEntry>>()
        for (e in entries) {
            if (e.kind == CallKind.Blocked || e.kind == CallKind.Voicemail) continue
            val last = groups.lastOrNull()
            val head = last?.first()
            if (head != null && sameLine(head, e) && sameCategory(head.kind, e.kind) && sameDay(head.date, e.date)) {
                last.add(e)
            } else {
                groups.add(mutableListOf(e))
            }
        }
        return groups.map { RecentGroup(it) }
    }

    private fun sameLine(a: CallEntry, b: CallEntry) =
        (a.hidden && b.hidden) || (!a.hidden && !b.hidden && PhoneNumbers.same(a.number, b.number))

    private fun sameCategory(a: CallKind, b: CallKind): Boolean {
        val missed = setOf(CallKind.Missed, CallKind.Rejected)
        return (a in missed) == (b in missed)
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    suspend fun delete(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        runCatching {
            context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} IN (${ids.joinToString(",")})",
                null,
            )
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null) }
    }

    /** Appels manqués pas encore vus (pastille de l'onglet Récents). */
    suspend fun countNewMissed(): Int = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext 0
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls._ID),
                "${CallLog.Calls.TYPE} = ${CallLog.Calls.MISSED_TYPE} AND ${CallLog.Calls.NEW} = 1", null, null,
            )?.use { it.count } ?: 0
        }.getOrDefault(0)
    }

    /** Marque les appels manqués comme vus (pastille de l'icône). */
    suspend fun markMissedRead() = withContext(Dispatchers.IO) {
        runCatching {
            val v = android.content.ContentValues().apply {
                put(CallLog.Calls.NEW, 0)
                put(CallLog.Calls.IS_READ, 1)
            }
            context.contentResolver.update(
                CallLog.Calls.CONTENT_URI, v,
                "${CallLog.Calls.TYPE} = ${CallLog.Calls.MISSED_TYPE} AND ${CallLog.Calls.NEW} = 1", null,
            )
        }
    }
}
