package fr.librexperia.phone.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.ui.Nav
import kotlinx.coroutines.launch

/** Réponses par SMS proposées sur l'écran d'appel entrant (bouton « Message »). */
@Composable
fun QuickRepliesScreen(prefs: PhonePrefs, nav: Nav) {
    val app = PhoneApp.instance
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Int?>(null) }
    val list = prefs.quickReplies
    SubScreen("Réponses par message", "Réglages", { nav.pop() }) {
        CellGroup {
            list.forEachIndexed { i, r ->
                CellRow(r, onClick = { editing = i })
            }
            CellRow("Ajouter une réponse", titleColor = Libre.colors.accent, showDivider = false, onClick = { editing = list.size })
        }
        Footnote("Pour supprimer une réponse, effacez son texte. Le SMS est envoyé par l'app de SMS par défaut.")
        CellGroup {
            CellRow("Rétablir les réponses d'origine", titleColor = Libre.colors.red, showDivider = false, onClick = {
                scope.launch { app.settings.setQuickReplies(PhonePrefs.DEFAULT_REPLIES) }
            })
        }
    }
    editing?.let { i ->
        NumberDialog(
            title = if (i < list.size) "Modifier la réponse" else "Nouvelle réponse",
            message = null,
            initial = list.getOrNull(i) ?: "",
            keyboard = KeyboardType.Text,
            onDismiss = { editing = null },
            onConfirm = { text ->
                val updated = list.toMutableList()
                if (i < updated.size) updated[i] = text.trim() else updated.add(text.trim())
                scope.launch { app.settings.setQuickReplies(updated.filter { it.isNotBlank() }) }
                editing = null
            },
        )
    }
}
