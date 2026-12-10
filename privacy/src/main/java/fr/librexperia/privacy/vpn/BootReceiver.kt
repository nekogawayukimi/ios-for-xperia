package fr.librexperia.privacy.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import fr.librexperia.privacy.PrivacyApp

/** Relance la protection après un redémarrage ou une mise à jour de l'app, si elle était active. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!PrivacyApp.instance.repository.protectionWanted) return
        if (VpnService.prepare(context) != null) return
        runCatching { PrivacyVpnService.start(context) }
    }
}
