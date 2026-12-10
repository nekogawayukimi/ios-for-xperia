package fr.librexperia.messages.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sauvegarde et restauration des SMS dans un fichier JSON local (choisi par l'utilisateur).
 * Les MMS (photos, vidéos) ne sont pas inclus en v1 : seul leur texte l'est.
 */
class SmsBackup(private val context: Context) {
    private val cr get() = context.contentResolver

    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("address", "body", "date", "date_sent", "type", "read", "status", "sub_id"),
            null, null, "date ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                arr.put(
                    JSONObject()
                        .put("address", c.getString(0) ?: "")
                        .put("body", c.getString(1) ?: "")
                        .put("date", c.getLong(2))
                        .put("date_sent", c.getLong(3))
                        .put("type", c.getInt(4))
                        .put("read", c.getInt(5))
                        .put("status", c.getInt(6))
                        .put("sub_id", c.getInt(7)),
                )
            }
        }
        val mms = JSONArray()
        cr.query(Uri.parse("content://mms/part"), arrayOf("mid", "text"), "ct = 'text/plain'", null, null)?.use { c ->
            while (c.moveToNext()) mms.put(JSONObject().put("mid", c.getLong(0)).put("text", c.getString(1) ?: ""))
        }
        val root = JSONObject()
            .put("app", "libre-xperia-messages")
            .put("version", 1)
            .put("exported", System.currentTimeMillis())
            .put("sms", arr)
            .put("mms_text", mms)
        cr.openOutputStream(target, "wt")?.use { it.write(root.toString().toByteArray()) } ?: error("Fichier inaccessible")
        arr.length()
    }

    /** Restaure les SMS absents (même numéro, même date, même texte) ; renvoie le nombre ajouté. */
    suspend fun import(source: Uri): Int = withContext(Dispatchers.IO) {
        val text = cr.openInputStream(source)?.use { it.readBytes().decodeToString() } ?: error("Fichier illisible")
        val root = JSONObject(text)
        require(root.optString("app") == "libre-xperia-messages") { "Ce fichier n'est pas une sauvegarde de Messages" }
        val existing = HashSet<String>()
        cr.query(Telephony.Sms.CONTENT_URI, arrayOf("address", "date", "body"), null, null, null)?.use { c ->
            while (c.moveToNext()) existing += key(c.getString(0), c.getLong(1), c.getString(2))
        }
        val arr = root.getJSONArray("sms")
        var added = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val k = key(o.optString("address"), o.optLong("date"), o.optString("body"))
            if (!existing.add(k)) continue
            val v = ContentValues().apply {
                put("address", o.optString("address"))
                put("body", o.optString("body"))
                put("date", o.optLong("date"))
                put("date_sent", o.optLong("date_sent"))
                put("type", o.optInt("type", Telephony.Sms.MESSAGE_TYPE_INBOX).let { if (it == Telephony.Sms.MESSAGE_TYPE_OUTBOX || it == Telephony.Sms.MESSAGE_TYPE_QUEUED) Telephony.Sms.MESSAGE_TYPE_FAILED else it })
                put("read", 1)
                put("seen", 1)
                put("status", o.optInt("status", -1))
                put("sub_id", o.optInt("sub_id", -1))
            }
            if (runCatching { cr.insert(Telephony.Sms.CONTENT_URI, v) }.getOrNull() != null) added++
        }
        added
    }

    private fun key(address: String?, date: Long, body: String?) = "${address.orEmpty()}|$date|${body.orEmpty().hashCode()}"
}
