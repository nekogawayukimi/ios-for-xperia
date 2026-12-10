package fr.librexperia.contacts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect

/** Verre des boutons flottants, sombre ou clair selon le thème. */
@Composable
fun appGlass(): GlassStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()

/** Bouton rond en verre de 40 dp (retour, +, réglages). */
@Composable
fun GlassCircleButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(40.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, appGlass())
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Libre.colors.textPrimary, modifier = Modifier.size(20.dp))
    }
}

/** Gélule de verre avec texte (« Modifier », « Annuler »). */
@Composable
fun GlassTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(40.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, appGlass())
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Libre.type.callout.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) Libre.colors.textPrimary else Libre.colors.textTertiary,
        )
    }
}

/** Gélule pleine de la couleur d'accent (« OK »). */
@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(40.dp)
            .pressScaleEffect(interaction)
            .clip(CircleShape)
            .background(if (enabled) Libre.colors.accent else Libre.colors.fill)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Libre.type.callout.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Color.White else Libre.colors.textTertiary,
        )
    }
}

/** Groupe arrondi sans marge horizontale (le parent gère les marges). */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Libre.colors.cell),
    ) { content() }
}

@Composable
fun Divider(start: Int = 16) {
    Box(
        Modifier
            .padding(start = start.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Libre.colors.separator),
    )
}

/** Ligne d'action en couleur d'accent (« Partager le contact »). */
@Composable
fun ActionRow(text: String, onClick: () -> Unit, color: Color = Libre.colors.accent, divider: Boolean = true, enabled: Boolean = true) {
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)) {
        Text(
            text,
            style = Libre.type.body,
            color = if (enabled) color else Libre.colors.textTertiary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        )
        if (divider) Divider()
    }
}

data class Choice(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** Feuille de choix centrée (style feuille d'actions). */
@Composable
fun ChoiceDialog(title: String?, choices: List<Choice>, onDismiss: () -> Unit, message: String? = null) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Libre.colors.cell)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (title != null || message != null) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (title != null) Text(title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
                        if (message != null) Text(message, style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center)
                    }
                    Divider(0)
                }
                choices.forEachIndexed { i, c ->
                    Text(
                        c.label,
                        style = Libre.type.body,
                        color = if (c.destructive) Libre.colors.red else Libre.colors.accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onDismiss(); c.onClick() }
                            .padding(vertical = 15.dp),
                    )
                    if (i < choices.lastIndex) Divider(0)
                }
            }
            Text(
                "Annuler",
                style = Libre.type.bodyStrong,
                color = Libre.colors.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Libre.colors.cell)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(vertical = 15.dp),
            )
        }
    }
}

/** En-tête de section en petites capitales, aligné sur les groupes. */
@Composable
fun Caps(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = Libre.type.sectionHeader,
        color = Libre.colors.textSecondary,
        modifier = modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp),
    )
}
