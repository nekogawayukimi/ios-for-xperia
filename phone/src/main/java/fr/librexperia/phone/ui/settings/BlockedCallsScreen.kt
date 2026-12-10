package fr.librexperia.phone.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.CallEntry
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.tabs.EmptyState
import fr.librexperia.phone.ui.tabs.shortDate
import fr.librexperia.phone.ui.tabs.timeOf

/** Journal des appels bloqués (type « bloqué » du journal d'Android). */
@Composable
fun BlockedCallsScreen(nav: Nav) {
    val list by produceState<List<CallEntry>?>(null) { value = PhoneApp.instance.callLog.load(limit = 300, onlyBlocked = true) }
    SubScreen("Appels bloqués", "Numéros bloqués", { nav.pop() }) {
        val l = list
        when {
            l == null -> Unit
            l.isEmpty() -> EmptyState("Aucun appel bloqué", "Les appels rejetés par vos règles apparaîtront ici.")
            else -> CellGroup {
                l.forEachIndexed { i, e ->
                    CellRow(
                        if (e.hidden || e.number.isBlank()) "Numéro masqué" else PhoneNumbers.format(e.number),
                        value = "${shortDate(e.date)} ${timeOf(e.date)}",
                        showDivider = i < l.lastIndex,
                    )
                }
            }
        }
    }
}
