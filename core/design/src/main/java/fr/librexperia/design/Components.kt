package fr.librexperia.design

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Réduit légèrement un élément pendant l'appui, avec un ressort (style des touches). */
@Composable
fun Modifier.pressScaleEffect(interaction: MutableInteractionSource, pressed: Float = 0.94f): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, LibreMotion.press(), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Grand titre de page (32 sp gras). */
@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Libre.type.largeTitle, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** En-tête de section en petites capitales. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = Libre.type.sectionHeader,
        color = Libre.colors.textSecondary,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 22.dp, bottom = 7.dp),
    )
}

/** Groupe de cellules arrondies (fond #1C1C21 en mode sombre). */
@Composable
fun CellGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Libre.colors.cell),
        content = content,
    )
}

/** Petite tuile colorée d'icône utilisée dans les listes de réglages. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 30.dp) {
    Box(
        Modifier.size(size).clip(SquircleShape(0.26f)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}

/** Ligne de cellule : icône facultative, titre, sous-titre, valeur et élément de fin. */
@Composable
fun CellRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = false,
    showDivider: Boolean = true,
    titleColor: Color = Libre.colors.textPrimary,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) Libre.colors.cellPressed else Color.Transparent, label = "cellBg")
    Column(
        modifier
            .fillMaxWidth()
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = Libre.type.body, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value != null) Text(value, style = Libre.type.body, color = Libre.colors.textSecondary, maxLines = 1)
            trailing?.invoke()
            if (showChevron) {
                Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
            }
        }
        if (showDivider) {
            Box(
                Modifier
                    .padding(start = if (leading != null) 58.dp else 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(Libre.colors.separator),
            )
        }
    }
}

/** Interrupteur original (piste arrondie, pastille blanche) animé par ressort. */
@Composable
fun LibreSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val track by animateColorAsState(if (checked) Libre.colors.green else Libre.colors.fill, label = "track")
    val pos by animateFloatAsState(if (checked) 1f else 0f, LibreMotion.panel(), label = "thumb")
    Box(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(track)
            .clickable(enabled = enabled, role = Role.Switch, interactionSource = null, indication = null) { onCheckedChange(!checked) },
    ) {
        Box(
            Modifier
                .padding(2.dp)
                .offset(x = (20 * pos).dp)
                .size(27.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** Contrôle segmenté (ex. Tous / Manqués). */
@Composable
fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Libre.colors.fill)
            .padding(2.dp),
    ) {
        val segW = maxWidth / options.size
        val x by animateFloatAsState(selected.toFloat(), LibreMotion.panel(), label = "seg")
        Box(
            Modifier
                .offset(x = segW * x)
                .width(segW)
                .fillMaxHeight()
                .shadow(2.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(if (Libre.colors.isDark) Color(0xFF5A5B63) else Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(role = Role.Tab, interactionSource = null, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = Libre.type.callout, color = Libre.colors.textPrimary, maxLines = 1)
                }
            }
        }
    }
}

/** Gélule de verre cliquable (bouton « Rechercher », « Modifier », etc.). */
@Composable
fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: GlassStyle = LocalGlassStyle.current,
    contentColor: Color = Color.White,
    contentDescription: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val iconOnly = text.isEmpty()
    Row(
        modifier
            // Zone tactile d'au moins 48 dp, même si la gélule n'en mesure que 34.
            .minimumInteractiveComponentSize()
            .pressScaleEffect(interaction)
            .glass(CircleShape, style)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .height(34.dp)
            .then(if (iconOnly) Modifier.width(34.dp) else Modifier.padding(horizontal = 14.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (iconOnly) Arrangement.Center else Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = if (iconOnly) contentDescription else null, tint = contentColor, modifier = Modifier.size(if (iconOnly) 17.dp else 15.dp))
        if (!iconOnly) Text(text, style = Libre.type.callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = contentColor)
    }
}

/** Champ de recherche arrondi. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    glassStyle: GlassStyle? = null,
    contentColor: Color = Libre.colors.textPrimary,
    placeholderColor: Color = Libre.colors.textSecondary,
) {
    val base = if (glassStyle != null) modifier.glass(RoundedCornerShape(14.dp), glassStyle)
    else modifier.clip(RoundedCornerShape(14.dp)).background(Libre.colors.fill)
    Row(
        base.height(40.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(LibreIcons.Search, contentDescription = null, tint = placeholderColor, modifier = Modifier.size(17.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = Libre.type.body, color = placeholderColor, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = Libre.type.body.copy(color = contentColor),
                cursorBrush = SolidColor(Libre.colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(placeholderColor.copy(alpha = 0.6f))
                    .clickable(role = Role.Button) { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(LibreIcons.Close, contentDescription = "Effacer", tint = Color.Black, modifier = Modifier.size(11.dp))
            }
        }
    }
}

/** Pastille rouge de notification. */
@Composable
fun NotificationBadge(count: Int, modifier: Modifier = Modifier) {
    val text = if (count > 99) "99+" else count.toString()
    Box(
        modifier
            .heightIn(min = 22.dp)
            .width(if (text.length > 1) (14 + 7 * text.length).dp else 22.dp)
            .clip(CircleShape)
            .background(LibrePalette.Red),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = Color.White)
    }
}

/** Curseur épais de verre (luminosité, volume, réglage du verre). */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    icon: ImageVector? = null,
    trackColor: Color = Color.White.copy(alpha = 0.18f),
    fillColor: Color = Color.White,
    iconTint: Color = Color(0xFF6B6E78),
    cornerRadius: Dp = 22.dp,
) {
    val current by rememberUpdatedState(value)
    val onChange by rememberUpdatedState(onValueChange)
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(trackColor)
            .pointerInput(vertical) {
                detectTapGestures { o ->
                    val v = if (vertical) 1f - o.y / size.height else o.x / size.width
                    onChange(v.coerceIn(0f, 1f))
                }
            }
            .pointerInput(vertical) {
                var v = 0f
                if (vertical) {
                    detectVerticalDragGestures(onDragStart = { v = current }) { change, drag ->
                        change.consume()
                        v = (v - drag / size.height).coerceIn(0f, 1f)
                        onChange(v)
                    }
                } else {
                    detectHorizontalDragGestures(onDragStart = { v = current }) { change, drag ->
                        change.consume()
                        v = (v + drag / size.width).coerceIn(0f, 1f)
                        onChange(v)
                    }
                }
            },
    ) {
        val v = value.coerceIn(0f, 1f)
        if (vertical) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * v).background(fillColor))
        } else {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(maxWidth * v).background(fillColor))
        }
        if (icon != null) {
            Icon(
                icon, contentDescription = null, tint = iconTint,
                modifier = Modifier.align(if (vertical) Alignment.BottomCenter else Alignment.CenterStart)
                    .padding(if (vertical) 14.dp else 12.dp).size(22.dp),
            )
        }
    }
}

/** Dégradé à deux couleurs utilisé pour les tuiles d'icônes des apps Libre Xperia. */
fun tileGradient(top: Color, bottom: Color) = Brush.linearGradient(listOf(top, bottom))

@Composable
fun VSpacer(h: Dp) = Spacer(Modifier.height(h))
