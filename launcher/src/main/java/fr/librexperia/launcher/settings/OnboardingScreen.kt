@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.settings

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.design.AppIconShape
import fr.librexperia.design.CellGroup
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import kotlinx.coroutines.launch

@Composable
private fun StepRow(n: Int, title: String, subtitle: String, done: Boolean, action: String, last: Boolean = false, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(if (done) Libre.colors.green else Libre.colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(LibreIcons.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                else Text("$n", style = Libre.type.bodyStrong, color = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary)
                Text(subtitle, style = Libre.type.footnote, color = Libre.colors.textSecondary)
            }
            if (!done) {
                Text(
                    action, style = Libre.type.callout, color = Libre.colors.accent,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Libre.colors.fill).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (!last) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

/** Assistant de premier lancement : chaque accès est expliqué et demandé pas à pas. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = LibreLauncherApp.instance
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    @Suppress("UNUSED_VARIABLE") val t = tick
    val isHome = Permissions.isDefaultHome(context)
    val notif = Permissions.hasNotificationAccess(context)
    val overlay = Permissions.canDrawOverlays(context)
    val postNotif = androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    Column(
        Modifier
            .fillMaxSize()
            .background(Libre.colors.background)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(84.dp).clip(AppIconShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF7C8CFF), Color(0xFF5146D9)))), contentAlignment = Alignment.Center) {
            Icon(LibreIcons.Grid, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Bienvenue dans Libre Xperia", style = Libre.type.largeTitle, color = Libre.colors.textPrimary)
        Text(
            "Quelques autorisations pour que l'écran d'accueil fonctionne comme prévu. Vous pourrez les changer plus tard.",
            style = Libre.type.body, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp),
        )
        Spacer(Modifier.height(10.dp))
        CellGroup {
            StepRow(1, "Écran d'accueil par défaut", "Remplace l'accueil Xperia", isHome, "Choisir") {
                Permissions.homeRoleIntent(context)?.let { roleLauncher.launch(it) }
                    ?: LauncherActions.openSettingsPanel(context, android.provider.Settings.ACTION_HOME_SETTINGS)
            }
            StepRow(2, "Paramètres restreints", "Infos de l'appli › ⋮ › Autoriser les paramètres restreints (APK installé hors store)", notif, "Ouvrir") {
                LauncherActions.safeStart(context, Permissions.appDetails(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StepRow(3, "Accès aux notifications", "Centre de notifications, pastilles et lecteur", notif, "Autoriser") {
                LauncherActions.safeStart(context, Permissions.notificationAccess().addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StepRow(4, "Notifications de Libre Xperia", "Pour la couche d'écran de verrouillage", postNotif, "Autoriser") {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            StepRow(5, "Écran de verrouillage (option)", "Couche au-dessus du verrouillage Android", overlay, "Activer", last = true) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                LauncherActions.safeStart(context, Permissions.overlay(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                scope.launch { app.settings.setLockScreen(true) }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "Continuer",
            style = Libre.type.headline, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Libre.colors.accent)
                .clickable(onClick = onDone)
                .padding(vertical = 15.dp),
        )
    }
}
