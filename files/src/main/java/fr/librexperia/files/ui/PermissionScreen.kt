package fr.librexperia.files.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import fr.librexperia.design.Libre

/** Premier lancement : demande de l'accès à tous les fichiers (Réglages Android). */
@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Libre.colors.background).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        fr.librexperia.design.LibreAppIcon(fr.librexperia.design.LibreApp.Files, 96.dp)
        Text("Bienvenue dans Fichiers", style = Libre.type.title, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
        Text(
            "Pour parcourir la mémoire du téléphone et la carte microSD, Fichiers a besoin de l'accès à tous les fichiers. " +
                "Android ouvre ses réglages : activez « Autoriser l'accès pour gérer tous les fichiers », puis revenez.",
            style = Libre.type.callout, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
        )
        Text(
            "Rien ne quitte le téléphone : l'app n'a pas accès à Internet.",
            style = Libre.type.footnote, color = Libre.colors.textTertiary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        PrimaryButton("Autoriser l'accès", FilesIcons.Browse, onGrant)
    }
}
