package fr.librexperia.contacts.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import fr.librexperia.design.LibreIcons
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

/** Bouton rond en verre de 44 dp (retour, +, réglages) : zone tactile confortable. */
@Composable
fun GlassCircleButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(44.dp)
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
            .height(44.dp)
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
            .height(44.dp)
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

/** Saisie d'un texte court (nom de liste, libellé personnalisé). */
@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Libre.colors.cell),
        ) {
            Text(
                title,
                style = Libre.type.bodyStrong,
                color = Libre.colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, start = 16.dp, end = 16.dp),
            )
            Box(
                Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Libre.colors.fill)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (text.isEmpty()) Text(placeholder, style = Libre.type.body, color = Libre.colors.textTertiary)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(80) },
                    singleLine = true,
                    textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                    cursorBrush = SolidColor(Libre.colors.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onConfirm(text.trim()) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Divider(0)
            Row(Modifier.fillMaxWidth().height(50.dp)) {
                Text(
                    "Annuler",
                    style = Libre.type.body,
                    color = Libre.colors.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onDismiss).wrapContentHeight(),
                )
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(Libre.colors.separator))
                Text(
                    confirm,
                    style = Libre.type.bodyStrong,
                    color = if (text.isNotBlank()) Libre.colors.accent else Libre.colors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = text.isNotBlank(), role = Role.Button) { onConfirm(text.trim()) }
                        .wrapContentHeight(),
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** Choix multiple avec coches (listes d'une fiche). */
@Composable
fun <T> MultiSelectDialog(
    title: String,
    items: List<T>,
    label: (T) -> String,
    sublabel: (T) -> String?,
    initial: Set<T>,
    onDismiss: () -> Unit,
    onConfirm: (Set<T>) -> Unit,
) {
    var selected by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Libre.colors.cell),
        ) {
            Text(
                title,
                style = Libre.type.bodyStrong,
                color = Libre.colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            Divider(0)
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                items.forEach { item ->
                    val on = item in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Checkbox) { selected = if (on) selected - item else selected + item }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CheckCircle(on)
                        Column(Modifier.weight(1f)) {
                            Text(label(item), style = Libre.type.body, color = Libre.colors.textPrimary)
                            sublabel(item)?.let { Text(it, style = Libre.type.footnote, color = Libre.colors.textSecondary) }
                        }
                    }
                }
            }
            Divider(0)
            Row(Modifier.fillMaxWidth().height(50.dp)) {
                Text(
                    "Annuler", style = Libre.type.body, color = Libre.colors.accent, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onDismiss).wrapContentHeight(),
                )
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(Libre.colors.separator))
                Text(
                    "OK", style = Libre.type.bodyStrong, color = Libre.colors.accent, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { onConfirm(selected) }.wrapContentHeight(),
                )
            }
        }
    }
}

/** Rond de sélection (vide ou coché, couleur d'accent). */
@Composable
fun CheckCircle(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) Libre.colors.accent else Color.Transparent)
            .then(if (checked) Modifier else Modifier.border(1.5.dp, Libre.colors.textTertiary, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(LibreIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

/**
 * Fond de la barre du haut : transparent tant que le contenu n'a pas défilé, puis
 * verre (les boutons restent lisibles au-dessus du texte qui passe dessous).
 */
@Composable
fun TopBarBackground(scrolled: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (scrolled) 1f else 0f, label = "topbar")
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { this.alpha = alpha }
                .glass(RoundedCornerShape(0.dp), appGlass()),
        )
        content()
    }
}
