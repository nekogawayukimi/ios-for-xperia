package fr.librexperia.phone.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.phone.ui.tabs.CellRowBack

/** Écran empilé : retour, grand titre, contenu défilant. */
@Composable
fun SubScreen(title: String, back: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CellRowBack(back, onBack)
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            LargeTitle(title)
            content()
            Spacer(Modifier.height(48.dp))
        }
    }
}

/** Note explicative sous un groupe de cellules. */
@Composable
fun Footnote(text: String) {
    Text(text, color = Libre.colors.textSecondary, style = Libre.type.footnote, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
}
