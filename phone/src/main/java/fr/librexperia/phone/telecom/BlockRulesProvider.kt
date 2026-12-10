package fr.librexperia.phone.telecom

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.logic.BlockDecision
import kotlinx.coroutines.runBlocking

/**
 * Fournisseur en lecture seule pour l'app Messages (même clé de signature) :
 * content://fr.librexperia.phone.blocking/check?number=… renvoie une ligne
 * (blocked INTEGER, reason TEXT) selon les règles de blocage applicables aux SMS.
 * Protégé par la permission de signature fr.librexperia.permission.READ_BLOCK_RULES.
 */
class BlockRulesProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(arrayOf("blocked", "reason"))
        if (uri.lastPathSegment != "check") return cursor
        val number = uri.getQueryParameter("number")
        val app = PhoneApp.instance
        val decision = runBlocking {
            val cfg = app.settings.current().blockConfig
            cfg.decide(number, app.contacts.isContactBlocking(number), forSms = true)
        }
        when (decision) {
            BlockDecision.Allow -> cursor.addRow(arrayOf<Any?>(0, null))
            is BlockDecision.Block -> cursor.addRow(arrayOf<Any?>(1, decision.reason))
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.fr.librexperia.block"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
