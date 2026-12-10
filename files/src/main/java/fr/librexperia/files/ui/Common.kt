@file:OptIn(ExperimentalFoundationApi::class)

package fr.librexperia.files.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect

/** Verre sombre ou clair des barres flottantes, selon le thème. */
@Composable
fun barGlass(): GlassStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()

/** Hauteur de la barre d'actions de la sélection multiple, marge comprise (dessinée par l'écran, par-dessus la liste). */
val SelectionBarSpace: Dp = 80.dp

/**
 * Fin de liste. Avec la barre d'onglets, le contenu s'arrête déjà au-dessus (LibreBottomBarLayout) :
 * petite marge seulement. En sélection multiple, les onglets disparaissent et la barre d'actions
 * flotte sur la liste : on lui laisse la place, barre de navigation d'Android comprise.
 */
@Composable
fun BottomSpacer(extra: Dp = 0.dp) {
    fr.librexperia.design.BottomBarSpacer(extra = 16.dp + extra, whenNoBar = SelectionBarSpace)
}

/** Nombre de colonnes de la grille selon la largeur (3 en portrait sur le Xperia 10 IV, plus en paysage). */
@Composable
fun gridColumns(): Int = (LocalConfiguration.current.screenWidthDp / 124).coerceIn(3, 8)

/** Bouton rond de verre avec un pictogramme (barre du haut). */
@Composable
fun GlassIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Libre.colors.textPrimary) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(44.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, barGlass())
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Gélule de verre avec du texte (« Sélectionner », « OK », bouton retour). */
@Composable
fun GlassTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, leading: ImageVector? = null, color: Color = Libre.colors.textPrimary, bold: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .height(44.dp)
            .widthIn(max = 220.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, barGlass())
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = if (leading != null) 8.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(
            text, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = Libre.type.body.copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
        )
    }
}

/** En-tête d'écran : barre de boutons, grand titre, puis contenu facultatif (recherche, puces de tri). */
@Composable
fun ScreenHeader(
    title: String,
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleAccessory: (@Composable () -> Unit)? = null,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                leading != null -> leading()
                onBack != null -> GlassTextButton(backLabel ?: "Retour", onBack, leading = LibreIcons.ChevronLeft)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            titleAccessory?.invoke()
            Text(
                title, style = Libre.type.largeTitle.copy(fontSize = Libre.type.largeTitle.fontSize * 0.94f),
                color = Libre.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        below()
    }
}

/** Ligne de liste dans une cellule arrondie, avec appui long. */
@Composable
fun FileCellRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    divider: Boolean = true,
    titleColor: Color = Libre.colors.textPrimary,
    dividerInset: Dp = if (leading != null) 66.dp else 16.dp,
    selected: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        selected -> Libre.colors.accent.copy(alpha = 0.18f)
        pressed -> Libre.colors.cellPressed
        else -> Color.Transparent
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(interaction, indication = null, role = Role.Button, onLongClick = onLongClick, onClick = { onClick?.invoke() })
                } else Modifier,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = Libre.type.body, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                footer?.invoke()
            }
            if (value != null) Text(value, style = Libre.type.body, color = Libre.colors.textSecondary, maxLines = 1)
            trailing?.invoke()
            if (chevron) Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
        }
        if (divider) Box(Modifier.padding(start = dividerInset).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

/** Conteneur arrondi des groupes de lignes. */
@Composable
fun Cells(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell),
        content = content,
    )
}

/** Titre de section, dans le style des maquettes (petites capitales). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = Libre.type.sectionHeader, color = Libre.colors.textSecondary, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Pastille de couleur d'un tag. */
@Composable
fun TagDot(color: Long, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Color(color)))
}

/** Cercle de sélection (vide ou coché). */
@Composable
fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) Libre.colors.accent else Color.Black.copy(alpha = 0.25f))
            .then(if (selected) Modifier else Modifier.padding(1.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)).padding(1.5.dp).clip(CircleShape).background(Libre.colors.cell.copy(alpha = 0.7f))),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(FilesIcons.Check, contentDescription = "Sélectionné", tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}

/** Message centré pour une liste vide. */
@Composable
fun EmptyState(icon: ImageVector, title: String, message: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(52.dp))
        Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary)
        Text(message, style = Libre.type.callout, color = Libre.colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Puces de tri (Nom, Date, Taille, Type) ; un second appui inverse le sens. */
@Composable
fun SortChips(order: fr.librexperia.files.core.SortOrder, onChange: (fr.librexperia.files.core.SortOrder) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fr.librexperia.files.core.SortKey.entries.forEach { key ->
            val active = key == order.key
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) Libre.colors.accent else Libre.colors.fill)
                    .clickable(role = Role.Tab) {
                        onChange(
                            if (active) order.copy(ascending = !order.ascending)
                            else fr.librexperia.files.core.SortOrder(key, fr.librexperia.files.core.Sorting.defaultAscending(key)),
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(key.label, style = Libre.type.footnote, color = if (active) Color.White else Libre.colors.textPrimary)
                if (active) {
                    Icon(
                        LibreIcons.ArrowUp, contentDescription = if (order.ascending) "croissant" else "décroissant",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp).rotate(if (order.ascending) 0f else 180f),
                    )
                }
            }
        }
    }
}
