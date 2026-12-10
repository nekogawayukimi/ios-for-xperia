package fr.librexperia.calculator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.calculator.CalculatorViewModel
import fr.librexperia.calculator.engine.UnitCategory
import fr.librexperia.design.InterFamily
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import java.text.Normalizer
import java.util.Locale

/** Quelle unité la feuille modifie. */
enum class UnitSlot { From, To }

/** Choix de la catégorie et de l'unité (recherche par nom ou symbole). */
@Composable
fun UnitPicker(model: CalculatorViewModel, slot: UnitSlot?, onDismiss: () -> Unit) {
    val colors = Libre.colors
    var query by remember(slot) { mutableStateOf("") }
    CalcSheet(
        visible = slot != null,
        title = if (slot == UnitSlot.To) "Convertir en" else "Convertir depuis",
        onDismiss = onDismiss,
    ) {
        val rowState = rememberLazyListState()
        LaunchedEffect(slot) {
            if (slot != null) rowState.scrollToItem(UnitCategory.entries.indexOf(model.category).coerceAtLeast(0))
        }
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        ) {
            items(UnitCategory.entries) { cat ->
                val selected = cat == model.category
                Box(
                    Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) calcColors.operator else colors.fill)
                        .semantics { this.selected = selected }
                        .clickable(role = Role.Tab) {
                            model.selectCategory(cat)
                            query = ""
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        cat.label,
                        color = if (selected) calcColors.operatorText else colors.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Rechercher une unité",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
        )
        val current = if (slot == UnitSlot.To) model.toId else model.fromId
        val units = model.categoryUnits.filter { u ->
            val q = fold(query.trim())
            q.isEmpty() || fold(u.name).contains(q) || fold(u.symbol).contains(q) || fold(u.id).contains(q)
        }
        if (model.category == UnitCategory.Currency) RatesNote(model)
        if (units.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    if (model.category == UnitCategory.Currency && model.categoryUnits.isEmpty()) "Taux de change indisponibles" else "Aucune unité",
                    color = colors.textSecondary,
                    style = Libre.type.body,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(top = 6.dp)) {
                items(units, key = { it.id }) { u ->
                    val selected = u.id == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .semantics { this.selected = selected }
                            .clickable(role = Role.RadioButton) {
                                if (slot == UnitSlot.To) model.setTo(u.id) else model.setFrom(u.id)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, color = colors.textPrimary, style = Libre.type.body)
                            Text(u.symbol, color = colors.textSecondary, style = Libre.type.footnote)
                        }
                        if (selected) {
                            Icon(LibreIcons.Check, contentDescription = "Sélectionnée", tint = calcColors.operator, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(colors.separator))
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

/** Source et date des taux, avec actualisation. */
@Composable
fun RatesNote(model: CalculatorViewModel, modifier: Modifier = Modifier) {
    val colors = Libre.colors
    val r = model.rates
    val text = when {
        model.ratesLoading -> "Mise à jour des taux…"
        r != null -> "Taux de référence BCE du ${frenchDate(r.date)}"
        else -> "Taux indisponibles : vérifiez la connexion"
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = colors.textSecondary, style = Libre.type.footnote, modifier = Modifier.weight(1f))
        if (!model.ratesLoading) TextAction("Actualiser", calcColors.operator) { model.loadRates(force = true) }
    }
}

/** « 2026-12-09 » → « 09/12/2026 ». */
fun frenchDate(iso: String): String {
    val p = iso.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}

/** Minuscules sans accents, pour la recherche. */
private fun fold(s: String): String =
    Normalizer.normalize(s.lowercase(Locale.FRENCH), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
