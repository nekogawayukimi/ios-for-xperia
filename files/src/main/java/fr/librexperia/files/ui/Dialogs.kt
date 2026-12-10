package fr.librexperia.files.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.files.core.Names

/** Action d'une feuille d'actions ou d'un menu contextuel. */
data class SheetAction(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Menu contextuel en verre qui monte du bas (appui long, bouton « ⋯ »).
 * Les groupes sont séparés par un trait épais, comme sur la maquette « Menu appui long ».
 */
@Composable
fun ActionSheet(
    onDismiss: () -> Unit,
    groups: List<List<SheetAction>>,
    header: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val shown = remember { MutableTransitionState(false).apply { targetState = true } }
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { it / 3 }) {
                Column(
                    Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(12.dp)
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .glass(RoundedCornerShape(26.dp), barGlass())
                        .clickable(remember { MutableInteractionSource() }, indication = null) {}
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (header != null) {
                        Box(Modifier.padding(16.dp)) { header() }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                    }
                    groups.filter { it.isNotEmpty() }.forEachIndexed { gi, group ->
                        if (gi > 0) Box(Modifier.fillMaxWidth().height(7.dp).background(Color.Black.copy(alpha = if (Libre.colors.isDark) 0.35f else 0.06f)))
                        group.forEachIndexed { i, a ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onDismiss(); a.onClick() }
                                    .padding(horizontal = 18.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (a.checked) {
                                    Icon(FilesIcons.Check, contentDescription = "Actif", tint = Libre.colors.textPrimary, modifier = Modifier.size(18.dp))
                                    Box(Modifier.width(10.dp))
                                }
                                Text(
                                    a.label, style = Libre.type.body,
                                    color = if (a.destructive) Libre.colors.red else Libre.colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (a.icon != null) Icon(a.icon, contentDescription = null, tint = if (a.destructive) Libre.colors.red else Libre.colors.textPrimary, modifier = Modifier.size(20.dp))
                            }
                            if (i < group.lastIndex) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                        }
                    }
                }
            }
        }
    }
}

/** Alerte centrée façon système : titre, message, deux boutons. */
@Composable
fun LibreAlert(
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(290.dp).glass(RoundedCornerShape(24.dp), barGlass()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
                if (message != null) Text(message, style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center)
                content?.invoke()
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            Row(Modifier.fillMaxWidth().height(48.dp)) {
                Box(Modifier.weight(1f).height(48.dp).clickable(role = Role.Button, onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("Annuler", style = Libre.type.body, color = Libre.colors.accent)
                }
                Box(Modifier.width(0.5.dp).height(48.dp).background(Libre.colors.separator))
                Box(
                    Modifier.weight(1f).height(48.dp).clickable(enabled = confirmEnabled, role = Role.Button) { onConfirm() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        confirmLabel, style = Libre.type.bodyStrong,
                        color = when {
                            !confirmEnabled -> Libre.colors.textTertiary
                            destructive -> Libre.colors.red
                            else -> Libre.colors.accent
                        },
                    )
                }
            }
        }
    }
}

/** Saisie d'un nom (renommer, nouveau dossier, nouveau tag). Le nom sans l'extension est présélectionné. */
@Composable
fun NamePrompt(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
    keepExtension: Boolean = true,
) {
    val base = if (keepExtension) Names.split(initial).first.length else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, base))) }
    val error = Names.validate(value.text.trim())
    val focus = remember { FocusRequester() }
    LibreAlert(
        title = title, message = message, confirmLabel = confirmLabel,
        onConfirm = { if (error == null) onConfirm(value.text.trim()) },
        onDismiss = onDismiss, confirmEnabled = error == null,
    ) {
        Box(
            Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Libre.colors.fill).padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                cursorBrush = SolidColor(Libre.colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (error == null) onConfirm(value.text.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (error != null && value.text.isNotEmpty()) {
            Text(error, style = Libre.type.caption, color = Libre.colors.red, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** Voile « opération en cours » au centre de l'écran. */
@Composable
fun BusyOverlay(label: String) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)).clickable(remember { MutableInteractionSource() }, indication = null) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.glass(RoundedCornerShape(22.dp), barGlass()).padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.material3.CircularProgressIndicator(color = Libre.colors.textPrimary, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Text(label, style = Libre.type.callout.copy(fontWeight = FontWeight.Medium), color = Libre.colors.textPrimary)
        }
    }
}
