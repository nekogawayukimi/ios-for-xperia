package fr.librexperia.phone.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.logic.BlockRule
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.logic.RuleKind
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.tabs.clickableNoIndication
import kotlinx.coroutines.launch
import java.util.UUID

/** Création ou modification d'une série bloquée (maquette « Nouvelle série bloquée »). */
@Composable
fun RuleEditScreen(rule: BlockRule?, nav: Nav) {
    val app = PhoneApp.instance
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(rule?.kind ?: RuleKind.StartsWith) }
    var value by remember { mutableStateOf(rule?.value ?: "") }
    var valueEnd by remember { mutableStateOf(rule?.valueEnd ?: "") }
    var keepTrace by remember { mutableStateOf(rule?.keepTrace ?: true) }
    var sms by remember { mutableStateOf(rule?.applyToSms ?: true) }
    var enabled by remember { mutableStateOf(rule?.enabled ?: true) }
    var test by remember { mutableStateOf("") }

    fun build(): BlockRule {
        val v = if (kind == RuleKind.Contains) PhoneNumbers.clean(value) else PhoneNumbers.normalize(value)
        return BlockRule(
            id = rule?.id ?: UUID.randomUUID().toString(),
            kind = kind,
            value = v,
            valueEnd = if (kind == RuleKind.Range) PhoneNumbers.normalize(valueEnd) else "",
            keepTrace = keepTrace,
            applyToSms = sms,
            enabled = enabled,
        )
    }
    val valid = value.isNotBlank() && (kind != RuleKind.Range || valueEnd.isNotBlank())
    val preview = build()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Annuler", color = Libre.colors.accent, style = Libre.type.body, modifier = Modifier.clickableNoIndication { nav.pop() })
            Text(if (rule == null) "Nouvelle série" else "Série", color = Libre.colors.textPrimary, style = Libre.type.headline, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text(
                "OK", color = if (valid) Libre.colors.accent else Libre.colors.textTertiary, style = Libre.type.bodyStrong,
                modifier = Modifier.clickableNoIndication {
                    if (valid) scope.launch { app.settings.saveRule(build()); nav.pop() }
                },
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SegmentedControl(
                listOf("Commence par", "Contient", "Plage"), kind.ordinal, { kind = RuleKind.entries[it] },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            )
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value, { value = it },
                    label = { Text(if (kind == RuleKind.Range) "Du numéro" else if (kind == RuleKind.Contains) "Chiffres" else "Préfixe (ex. 0162)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == RuleKind.Range) {
                    OutlinedTextField(
                        valueEnd, { valueEnd = it }, label = { Text("Au numéro") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Footnote("Formats acceptés : 0162, +33 162 et 0033 162 sont traités comme le même préfixe. Exemple de plage : 01 62 00 00 00 à 01 62 99 99 99.")

            SectionHeader("Action")
            CellGroup {
                CellRow("Rejeter sans sonner", value = "Toujours")
                CellRow("Garder une trace", subtitle = "Visible dans « Appels bloqués »", trailing = { LibreSwitch(keepTrace, { keepTrace = it }) })
                CellRow("Appliquer aux SMS", trailing = { LibreSwitch(sms, { sms = it }) })
                CellRow("Série active", trailing = { LibreSwitch(enabled, { enabled = it }) }, showDivider = false)
            }

            SectionHeader("Aperçu")
            CellGroup {
                val examples = buildList {
                    if (test.isNotBlank()) add(test)
                    when (kind) {
                        RuleKind.StartsWith -> if (value.isNotBlank()) add(PhoneNumbers.normalize(value).padEnd(10, '5'))
                        RuleKind.Contains -> if (value.isNotBlank()) add("06" + PhoneNumbers.clean(value).padEnd(8, '1').take(8))
                        RuleKind.Range -> if (value.isNotBlank()) add(PhoneNumbers.normalize(value))
                    }
                    add("0612345678")
                }.distinct()
                examples.forEach { n ->
                    val blocked = preview.copy(enabled = true).matches(n)
                    CellRow(
                        PhoneNumbers.format(n),
                        value = if (blocked) "bloqué" else "autorisé",
                        titleColor = Libre.colors.textPrimary,
                    )
                }
                OutlinedTextField(
                    test, { test = it }, label = { Text("Tester un numéro") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
            if (rule != null) {
                Spacer(Modifier.height(16.dp))
                CellGroup {
                    CellRow("Supprimer la série", titleColor = Libre.colors.red, showDivider = false, onClick = {
                        scope.launch { app.settings.deleteRule(rule.id); nav.pop() }
                    })
                }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}
