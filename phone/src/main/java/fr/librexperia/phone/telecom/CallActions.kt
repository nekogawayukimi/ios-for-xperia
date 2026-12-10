package fr.librexperia.phone.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.widget.Toast
import kotlinx.coroutines.launch
import fr.librexperia.phone.logic.PhoneNumbers

/** Ligne téléphonique (SIM) utilisable pour appeler. */
data class SimLine(val handle: PhoneAccountHandle, val label: String, val number: String?, val slot: Int) {
    val id: String get() = handle.id
}

/** Actions Telecom utilisées hors de l'écran d'appel : composer, choisir la SIM, codes opérateur. */
object CallActions {
    fun telecom(context: Context): TelecomManager = context.getSystemService(TelecomManager::class.java)

    fun isDefaultDialer(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    fun hasCallPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun simLines(context: Context): List<SimLine> {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val tm = telecom(context)
        return runCatching {
            tm.callCapablePhoneAccounts.mapIndexedNotNull { i, h ->
                val acc = tm.getPhoneAccount(h) ?: return@mapIndexedNotNull null
                val label = acc.label?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${i + 1}"
                SimLine(h, label, acc.address?.schemeSpecificPart, i + 1)
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Compose [number]. Sans [account] et avec plusieurs SIM, Telecom passe l'appel à l'état
     * « choix du compte » et l'écran d'appel propose les lignes.
     */
    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, number: String, account: PhoneAccountHandle? = null, video: Boolean = false): Boolean {
        val clean = PhoneNumbers.dialable(number).ifEmpty { return false }
        val uri = Uri.fromParts("tel", clean, null)
        val extras = Bundle()
        if (account != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        if (video) extras.putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, android.telecom.VideoProfile.STATE_BIDIRECTIONAL)
        return try {
            telecom(context).placeCall(uri, extras)
            true
        } catch (e: SecurityException) {
            Toast.makeText(context, "Autorisez les appels pour l'app Téléphone", Toast.LENGTH_LONG).show()
            false
        }
    }

    /**
     * Compose en appliquant les réglages : ligne préférée du numéro, sinon SIM par défaut
     * (sinon Android demande) ; préfixe #31# si « Masquer mon numéro » est activé.
     */
    fun dial(context: Context, number: String, video: Boolean = false) {
        val app = fr.librexperia.phone.PhoneApp.instance
        app.appScope.launch {
            val prefs = app.settings.current()
            val lines = simLines(context)
            val wanted = prefs.preferredSims[PhoneNumbers.normalize(number)]?.takeIf { it.isNotBlank() } ?: prefs.defaultSim
            val account = lines.firstOrNull { it.id == wanted }?.handle
            val target = if (prefs.hideMyNumber) fr.librexperia.phone.logic.GsmCodes.withHiddenNumber(number) else number
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                placeCall(context, target, account, video)
            }
        }
    }

    /** Appelle le répondeur de la ligne. */
    @SuppressLint("MissingPermission")
    fun callVoicemail(context: Context, account: PhoneAccountHandle? = null): Boolean {
        val extras = Bundle()
        if (account != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        return try {
            telecom(context).placeCall(Uri.fromParts("voicemail", "", null), extras)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /**
     * Code de service (*#21#, **21*…#, *43#…) : envoyé à l'opérateur via Telecom ; la réponse
     * de l'opérateur est affichée par Android. Les codes secrets *#*#…#*#* vont au système.
     */
    @SuppressLint("MissingPermission")
    fun sendServiceCode(context: Context, code: String, account: PhoneAccountHandle? = null): Boolean {
        val c = code.trim()
        if (c.startsWith("*#*#") && c.endsWith("#*#*")) {
            return runCatching {
                context.getSystemService(TelephonyManager::class.java).sendDialerSpecialCode(c.removePrefix("*#*#").removeSuffix("#*#*"))
                true
            }.getOrDefault(false)
        }
        val handled = runCatching {
            if (account != null) telecom(context).handleMmi(c, account) else telecom(context).handleMmi(c)
        }.getOrDefault(false)
        if (handled) return true
        return placeCall(context, c, account)
    }

    /** Réglages d'appel d'Android (repli si l'opérateur refuse les codes). */
    fun openSystemCallSettings(context: Context) {
        val intents = listOf(
            Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in intents) {
            if (runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)) return
        }
    }

    fun openSms(context: Context, number: String, body: String? = null) {
        val i = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", PhoneNumbers.clean(number), null))
        if (body != null) i.putExtra("sms_body", body)
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun addContact(context: Context, number: String) {
        val i = Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
            type = android.provider.ContactsContract.Contacts.CONTENT_ITEM_TYPE
            putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, number)
        }
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openContact(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
