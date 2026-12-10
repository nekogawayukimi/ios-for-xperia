package fr.librexperia.privacy

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Raccourci vers un réglage de confidentialité Google ou Android. */
data class Shortcut(val title: String, val subtitle: String, val open: (Context) -> Unit)

/**
 * Réglages qu'aucun filtrage réseau ne remplace : ils coupent la collecte à la source,
 * dans le compte Google ou dans Android. Les pages web s'ouvrent dans le navigateur.
 */
object GoogleShortcuts {

    private fun Context.tryStart(vararg intents: Intent): Boolean {
        for (i in intents) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    private fun web(url: String): (Context) -> Unit = { it.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    val phone: List<Shortcut> = listOf(
        Shortcut(
            "Supprimer l'identifiant publicitaire",
            "Réglages › Confidentialité › Annonces : supprime l'ID publicitaire, les apps reçoivent des zéros.",
        ) {
            it.tryStart(
                Intent("com.google.android.gms.settings.ADS_PRIVACY"),
                Intent(Settings.ACTION_PRIVACY_SETTINGS),
            )
        },
        Shortcut(
            "Utilisation et diagnostics",
            "Réglages › Google › Tous les services : désactiver l'envoi des données d'utilisation.",
        ) {
            it.tryStart(
                Intent().setClassName("com.google.android.gms", "com.google.android.gms.app.settings.GoogleSettingsLink"),
                Intent(Settings.ACTION_SETTINGS),
            )
        },
        Shortcut(
            "Localisation et précision Google",
            "Désactiver « Précision de la localisation Google » et l'accès des apps inutiles.",
        ) { it.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        Shortcut(
            "Confidentialité d'Android",
            "Tableau de bord, autorisations, micro et caméra.",
        ) { it.tryStart(Intent(Settings.ACTION_PRIVACY_SETTINGS)) },
        Shortcut(
            "VPN permanent",
            "Choisir Libre Xperia Confidentialité en « VPN permanent » pour une protection dès le démarrage.",
        ) { it.tryStart(Intent(Settings.ACTION_VPN_SETTINGS)) },
    )

    val account: List<Shortcut> = listOf(
        Shortcut(
            "Commandes relatives à l'activité",
            "Activité sur le Web et les applications, historique YouTube, suppression automatique.",
            web("https://myactivity.google.com/activitycontrols"),
        ),
        Shortcut(
            "Mon Centre publicitaire",
            "Désactiver les annonces personnalisées et les sujets d'intérêt.",
            web("https://myadcenter.google.com/"),
        ),
        Shortcut(
            "Check-up Confidentialité",
            "Parcours guidé de Google sur les données collectées.",
            web("https://myaccount.google.com/privacycheckup"),
        ),
        Shortcut(
            "Données et confidentialité",
            "Vue d'ensemble, téléchargement et suppression des données du compte.",
            web("https://myaccount.google.com/data-and-privacy"),
        ),
    )

    fun openNetworkSettings(context: Context) {
        context.tryStart(Intent(Settings.ACTION_WIRELESS_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    }
}
