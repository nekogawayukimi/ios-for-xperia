package fr.librexperia.phone.ui.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.BlockedNumbersRepository
import fr.librexperia.phone.data.CallKind
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.ArcepPrefixes
import fr.librexperia.phone.logic.BlockConfig
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.logic.RuleKind
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.Route
import kotlinx.coroutines.launch

/** Numéros bloqués (maquette « Téléphone – Numéros bloqués »). */
@Composable
fun BlockingScreen(prefs: PhonePrefs, nav: Nav, isScreening: Boolean, onRequestScreening: () -> Unit) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var numbers by remember { mutableStateOf<List<BlockedNumbersRepository.Blocked>>(emptyList()) }
    var blockedThisMonth by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        numbers = app.blocked.list()
        val since = java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        blockedThisMonth = app.callLog.load(limit = 1000, onlyBlocked = true).count { it.kind == CallKind.Blocked && it.date >= since }
    }

    SubScreen("Numéros bloqués", "Réglages", { nav.pop() }) {
        if (!isScreening) {
            CellGroup {
                CellRow(
                    "Activer le filtrage des appels",
                    subtitle = "Nécessaire pour les séries et la liste ARCEP",
                    titleColor = Libre.colors.accent,
                    showDivider = false,
                    onClick = onRequestScreening,
                )
            }
        }
        SectionHeader("Démarchage (liste ARCEP)")
        CellGroup {
            CellRow(
                "Bloquer le démarchage",
                subtitle = ArcepPrefixes.METROPOLE.joinToString(", ") + " + DOM",
                trailing = { LibreSwitch(prefs.blockArcep, { scope.launch { app.settings.setBlockArcep(it) } }) },
                value = prefs.ruleCounts[BlockConfig.ARCEP_ID]?.let { "$it" },
                showDivider = false,
            )
        }

        SectionHeader("Mes séries")
        CellGroup {
            prefs.rules.forEach { r ->
                val kind = when (r.kind) {
                    RuleKind.StartsWith -> "Commence par"
                    RuleKind.Contains -> "Contient"
                    RuleKind.Range -> "Plage"
                }
                val count = prefs.ruleCounts[r.id] ?: 0
                CellRow(
                    r.display(),
                    subtitle = kind + if (!r.enabled) " · désactivée" else "",
                    value = if (count <= 1) "$count bloqué" else "$count bloqués",
                    showChevron = true,
                    onClick = { nav.push(Route.RuleEdit(r)) },
                )
            }
            CellRow("Ajouter une série", titleColor = Libre.colors.accent, showDivider = false, onClick = { nav.push(Route.RuleEdit(null)) })
        }

        SectionHeader("Numéros")
        CellGroup {
            numbers.forEach { b ->
                CellRow(
                    PhoneNumbers.format(b.number),
                    value = "Débloquer",
                    onClick = { scope.launch { app.blocked.unblock(b.number); reload++ } },
                )
            }
            CellRow(
                "Masqué / inconnu",
                subtitle = "Bloquer les appels sans numéro",
                trailing = { LibreSwitch(prefs.blockHidden, { scope.launch { app.settings.setBlockHidden(it) } }) },
            )
            CellRow("Ajouter un numéro", titleColor = Libre.colors.accent, showDivider = false, onClick = {
                if (!app.blocked.available()) {
                    Toast.makeText(context, "Définissez Téléphone comme app d'appel par défaut pour bloquer", Toast.LENGTH_LONG).show()
                } else {
                    adding = true
                }
            })
        }

        Spacer16()
        CellGroup {
            CellRow("Appels bloqués", value = "$blockedThisMonth ce mois", showChevron = true, onClick = { nav.push(Route.BlockedCalls) })
            CellRow(
                "Bloquer aussi les SMS",
                subtitle = "Appliqué par l'app Messages de Libre Xperia",
                trailing = { LibreSwitch(prefs.blockSms, { scope.launch { app.settings.setBlockSms(it) } }) },
                showDivider = false,
            )
        }
        Footnote("Les contacts enregistrés ne sont jamais bloqués. Un appel bloqué ne sonne pas et apparaît seulement dans « Appels bloqués ».")
    }

    if (adding) {
        NumberDialog("Bloquer un numéro", null, "", onDismiss = { adding = false }, onConfirm = { n ->
            adding = false
            scope.launch { app.blocked.block(n); reload++ }
        })
    }
}

@Composable
fun Spacer16() = Spacer(Modifier.height(16.dp))
