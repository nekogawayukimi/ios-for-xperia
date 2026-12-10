package fr.librexperia.calculator.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.calculator.BuildConfig
import fr.librexperia.calculator.CalculatorViewModel
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.launch

/** Réglages de la calculatrice. */
@Composable
fun SettingsSheet(model: CalculatorViewModel, visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { LibreSettings(context.applicationContext) }
    val theme by settings.themeMode.collectAsState(initial = ThemeMode.Dark)
    val scope = rememberCoroutineScope()
    CalcSheet(visible = visible, title = "Réglages", onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            SectionHeader("Apparence")
            SegmentedControl(
                listOf("Sombre", "Clair", "Système"),
                selected = ThemeMode.entries.indexOf(theme),
                onSelect = { i -> scope.launch { settings.setThemeMode(ThemeMode.entries[i]) } },
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            )

            SectionHeader("Mode scientifique")
            SegmentedControl(
                listOf("Degrés", "Radians"),
                selected = if (model.display.angle == AngleMode.Degrees) 0 else 1,
                onSelect = { i -> model.setAngle(if (i == 0) AngleMode.Degrees else AngleMode.Radians) },
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            )

            SectionHeader("Clavier")
            CellGroup {
                CellRow(
                    title = "Retour haptique",
                    showDivider = false,
                    trailing = { LibreSwitch(model.haptics, onCheckedChange = model::updateHaptics) },
                )
            }

            SectionHeader("Historique")
            CellGroup {
                CellRow(
                    title = "Conserver l'historique",
                    subtitle = "Gardé uniquement sur ce téléphone",
                    trailing = { LibreSwitch(model.keepHistory, onCheckedChange = model::updateKeepHistory) },
                )
                CellRow(
                    title = "Effacer l'historique",
                    titleColor = if (model.history.isEmpty()) Libre.colors.textTertiary else Libre.colors.red,
                    showDivider = false,
                    onClick = if (model.history.isEmpty()) null else model::clearHistory,
                )
            }

            SectionHeader("Devises")
            CellGroup {
                CellRow(
                    title = "Taux de change",
                    subtitle = model.rates?.let { "BCE, ${frenchDate(it.date)}" } ?: "Téléchargés au premier usage des devises",
                    value = if (model.ratesLoading) "…" else null,
                    showDivider = false,
                    onClick = { model.loadRates(force = true) },
                )
            }
            Text(
                "Les taux de référence de la Banque centrale européenne sont obtenus auprès du service libre Frankfurter, " +
                    "sans compte ni donnée personnelle. Aucune autre fonction de la calculatrice n'utilise Internet.",
                style = Libre.type.footnote,
                color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )

            SectionHeader("À propos")
            CellGroup {
                CellRow(title = "Version", value = BuildConfig.VERSION_NAME, showDivider = false)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
