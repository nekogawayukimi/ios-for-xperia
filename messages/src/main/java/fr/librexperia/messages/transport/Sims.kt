package fr.librexperia.messages.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/** Carte SIM active (double SIM du Xperia 10 IV). */
data class Sim(val subId: Int, val slot: Int, val label: String, val carrier: String) {
    val shortLabel: String get() = "SIM ${slot + 1}"
}

object Sims {
    fun list(context: Context): List<Sim> {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        return runCatching {
            context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()
                .sortedBy { it.simSlotIndex }
                .map { Sim(it.subscriptionId, it.simSlotIndex, it.displayName?.toString() ?: "SIM ${it.simSlotIndex + 1}", it.carrierName?.toString() ?: "") }
        }.getOrDefault(emptyList())
    }

    /** Abonnement à utiliser : celui demandé, sinon la SIM SMS par défaut, sinon la première. */
    fun resolve(context: Context, subId: Int): Int {
        val sims = list(context)
        if (subId >= 0 && (sims.isEmpty() || sims.any { it.subId == subId })) return subId
        val def = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (def >= 0) return def
        return sims.firstOrNull()?.subId ?: -1
    }

    fun smsManager(context: Context, subId: Int): SmsManager {
        val base = context.getSystemService(SmsManager::class.java)
        val id = resolve(context, subId)
        return if (id >= 0) base.createForSubscriptionId(id) else base
    }
}
