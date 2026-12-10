package fr.librexperia.privacy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.VSpacer
import fr.librexperia.privacy.filter.TrackerCategory

/** Écran secondaire : bouton retour (zone tactile 48 dp), grand titre, contenu. */
@Composable
internal fun SubScreen(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Libre.colors.background)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            Modifier
                .padding(start = 6.dp, top = 2.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Retour", onClick = onBack)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LibreIcons.ChevronLeft, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp))
            Text("Confidentialité", style = Libre.type.body, color = Libre.colors.accent)
        }
        LargeTitle(title)
        content()
    }
}

@Composable
internal fun FootNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Libre.type.footnote,
        color = Libre.colors.textSecondary,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 4.dp),
    )
}

@Composable
internal fun CategoryDot(c: TrackerCategory?) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(c)))
}

@Composable
internal fun categoryColor(c: TrackerCategory?): Color = when (c) {
    TrackerCategory.Ads -> Libre.colors.red
    TrackerCategory.Analytics -> Libre.colors.orange
    TrackerCategory.Marketing -> Libre.colors.yellow
    TrackerCategory.CrashReports -> Libre.colors.accent
    TrackerCategory.Strict -> Color(0xFFB07CFF)
    null -> Libre.colors.textTertiary
}

/** Bouton plein, 50 dp de haut. */
@Composable
internal fun BigButton(text: String, background: Color, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.bodyStrong, color = if (enabled) color else Libre.colors.textTertiary, maxLines = 1)
    }
}

/** Carte d'alerte orange avec une action. */
@Composable
internal fun WarningCard(text: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Libre.colors.orange.copy(alpha = 0.16f))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
    ) {
        Text(text, style = Libre.type.callout, color = Libre.colors.textPrimary)
        Box(
            Modifier
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onAction),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(action, style = Libre.type.bodyStrong, color = Libre.colors.orange)
        }
    }
}

/** Boîte de dialogue au style des feuilles d'actions : titre, texte, actions empilées. */
@Composable
internal fun ActionDialog(
    title: String,
    message: String?,
    onDismiss: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Libre.colors.cell)
                .padding(vertical = 8.dp),
        ) {
            Text(
                title, style = Libre.type.headline, color = Libre.colors.textPrimary,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
            )
            if (message != null) {
                Text(message, style = Libre.type.callout, color = Libre.colors.textSecondary, modifier = Modifier.padding(horizontal = 20.dp))
            }
            VSpacer(8.dp)
            actions()
        }
    }
}

@Composable
internal fun DialogAction(text: String, color: Color, bold: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        style = if (bold) Libre.type.body.copy(fontWeight = FontWeight.SemiBold) else Libre.type.body,
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
    )
}

/** Petite tuile de statistique. */
@Composable
internal fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Libre.colors.cell).padding(14.dp)) {
        Text(value, style = Libre.type.title, color = color, maxLines = 1)
        Text(label, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1)
    }
}

/** Ligne avec coche de sélection (choix exclusif). */
@Composable
internal fun CheckRow(title: String, subtitle: String?, checked: Boolean, showDivider: Boolean, onClick: () -> Unit) {
    fr.librexperia.design.CellRow(
        title = title,
        subtitle = subtitle,
        trailing = {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (checked) Icon(LibreIcons.Check, contentDescription = "Choisi", tint = Libre.colors.accent, modifier = Modifier.size(20.dp))
            }
        },
        showDivider = showDivider,
        onClick = onClick,
    )
}

internal val rowSpacing = Arrangement.spacedBy(10.dp)
