package fr.librexperia.phone.telecom

import android.net.Uri
import android.telecom.Call

/**
 * Transfert d'appel (Call.transfer). Ces méthodes et les capacités CAPABILITY_TRANSFER(_CONSULTATIVE)
 * existent dans Android 11+ mais ne sont pas publiées dans le SDK : on les appelle par réflexion.
 * Si Android refuse cet accès, le transfert reste grisé avec une explication.
 */
object CallTransfer {
    /** Valeurs des constantes Call.Details.CAPABILITY_TRANSFER et CAPABILITY_TRANSFER_CONSULTATIVE (AOSP). */
    const val CAPABILITY_TRANSFER = 0x04000000
    const val CAPABILITY_TRANSFER_CONSULTATIVE = 0x08000000

    private val blindMethod by lazy {
        runCatching { Call::class.java.getMethod("transfer", Uri::class.java, Boolean::class.javaPrimitiveType) }.getOrNull()
    }
    private val consultMethod by lazy {
        runCatching { Call::class.java.getMethod("transfer", Call::class.java) }.getOrNull()
    }

    val available: Boolean get() = blindMethod != null || consultMethod != null

    fun blind(call: Call, target: Uri): Boolean {
        val m = blindMethod ?: return false
        return runCatching { m.invoke(call, target, false); true }.getOrDefault(false)
    }

    fun consultative(call: Call, toCall: Call): Boolean {
        val m = consultMethod ?: return false
        return runCatching { m.invoke(call, toCall); true }.getOrDefault(false)
    }
}
