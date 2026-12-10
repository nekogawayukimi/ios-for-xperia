package fr.librexperia.messages.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.IconTile
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.messages.data.MessagesPrefs
import fr.librexperia.messages.transport.Sim

interface SettingsActions {
    fun back()
    fun requestDefault()
    fun setTheme(mode: ThemeMode)
    fun setDefaultSim(subId: Int)
    fun setDeliveryReports(v: Boolean)
    fun setGroupAsMms(v: Boolean)
    fun setLongAsMms(v: Boolean)
    fun setAutoCopyCodes(v: Boolean)
    fun setNotificationPreview(v: Boolean)
    fun notificationSettings()
    fun blockedNumbers()
    fun exportBackup()
    fun importBackup()
}

@Composable
fun SettingsScreen(prefs: MessagesPrefs, isDefaultApp: Boolean, sims: List<Sim>, actions: SettingsActions) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Libre.colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 32.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(LibreIcons.ChevronLeft, "Retour", actions::back, size = 40.dp)
        }
        LargeTitle("Réglages")

        CellGroup {
            CellRow(
                "App SMS par défaut",
                value = if (isDefaultApp) "Oui" else "Non",
                showChevron = !isDefaultApp,
                leading = { IconTile(MsgIcons.Compose, Color(0xFF34C77B)) },
                onClick = if (isDefaultApp) null else actions::requestDefault,
            )
            CellRow(
                "Apparence", showDivider = false, leading = { IconTile(LibreIcons.Moon, Color(0xFF3A3F4B)) },
                trailing = {
                    SegmentedControl(
                        listOf("Sombre", "Clair", "Auto"),
                        selected = when (prefs.themeMode) { ThemeMode.Dark -> 0; ThemeMode.Light -> 1; ThemeMode.System -> 2 },
                        onSelect = { i -> actions.setTheme(listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)[i]) },
                        modifier = Modifier.width(190.dp),
                    )
                },
            )
        }

        SectionHeader("Envoi")
        CellGroup {
            if (sims.size > 1) {
                CellRow("SIM par défaut", leading = { IconTile(MsgIcons.Sim, Color(0xFF2F7BF6)) }, showDivider = true)
                sims.forEach { sim ->
                    val selected = prefs.defaultSubId == sim.subId
                    CellRow(
                        sim.shortLabel + " · " + sim.label,
                        subtitle = sim.carrier.takeIf { it.isNotBlank() && it != sim.label },
                        trailing = { if (selected) Icon(LibreIcons.Check, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp)) },
                        onClick = { actions.setDefaultSim(sim.subId) },
                    )
                }
                CellRow(
                    "Demander à Android",
                    trailing = { if (prefs.defaultSubId < 0) Icon(LibreIcons.Check, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp)) },
                    onClick = { actions.setDefaultSim(-1) },
                )
            }
            CellRow(
                "Accusés de réception", subtitle = "Affiche « Distribué » sous vos SMS",
                leading = { IconTile(LibreIcons.Check, Color(0xFF34C77B)) },
                trailing = { LibreSwitch(prefs.deliveryReports, actions::setDeliveryReports) },
            )
            CellRow(
                "Groupes en MMS", subtitle = "Une seule conversation partagée ; sinon un SMS par personne",
                leading = { IconTile(MsgIcons.Group, Color(0xFF6C5CE7)) },
                trailing = { LibreSwitch(prefs.groupAsMms, actions::setGroupAsMms) },
            )
            CellRow(
                "Longs messages en MMS", subtitle = "Au-delà de 3 SMS", showDivider = false,
                leading = { IconTile(LibreIcons.Notes, Color(0xFFFF9F43)) },
                trailing = { LibreSwitch(prefs.longAsMms, actions::setLongAsMms) },
            )
        }

        SectionHeader("Réception")
        CellGroup {
            CellRow(
                "Copier les codes de vérification", subtitle = "Le code reçu par SMS est copié automatiquement",
                leading = { IconTile(MsgIcons.Key, Color(0xFF8E8E93)) },
                trailing = { LibreSwitch(prefs.autoCopyCodes, actions::setAutoCopyCodes) },
            )
            CellRow(
                "Aperçu dans les notifications",
                leading = { IconTile(LibreIcons.Bell, Color(0xFFEB3B3B)) },
                trailing = { LibreSwitch(prefs.notificationPreview, actions::setNotificationPreview) },
            )
            CellRow("Notifications", showChevron = true, leading = { IconTile(LibreIcons.Bell, Color(0xFFFF9F43)) }, onClick = actions::notificationSettings)
            CellRow(
                "Numéros bloqués", showChevron = true, showDivider = false,
                leading = { IconTile(LibreIcons.Lock, Color(0xFF3A3F4B)) },
                onClick = actions::blockedNumbers,
            )
        }

        SectionHeader("Sauvegarde")
        CellGroup {
            CellRow("Exporter les SMS", subtitle = "Fichier JSON local", showChevron = true, leading = { IconTile(MsgIcons.Backup, Color(0xFF2F7BF6)) }, onClick = actions::exportBackup)
            CellRow("Restaurer des SMS", showChevron = true, showDivider = false, leading = { IconTile(MsgIcons.Restore, Color(0xFF2F7BF6)) }, onClick = actions::importBackup)
        }

        SectionHeader("RCS")
        Text(
            "Android ne donne pas encore accès au RCS aux apps SMS installées par APK. Messages envoie donc en SMS et en MMS ; " +
                "sa couche d'envoi est prête à utiliser le RCS dès qu'une interface officielle existera.",
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Libre Xperia · Messages", style = Libre.type.caption, color = Libre.colors.textTertiary, modifier = Modifier.padding(top = 24.dp))
        }
    }
}
