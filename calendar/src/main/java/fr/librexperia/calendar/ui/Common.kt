package fr.librexperia.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.calendar.data.softenColor
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import java.time.LocalDate
import java.time.LocalDateTime

/** Couleurs propres à l'Agenda : rouge du jour courant et des actions. */
object AgendaColors {
    val TodayFill = Color(0xFFFF4D5E)

    @Composable
    fun accent(): Color = if (Libre.colors.isDark) Color(0xFFFF6B6B) else Color(0xFFE5303F)

    @Composable
    fun event(argb: Int): Color = Color(softenColor(argb, Libre.colors.isDark))

    @Composable
    fun inactive(): Color = if (Libre.colors.isDark) Color(0xFF8A8F9C) else Color(0xFF7A7E89)

    @Composable
    fun glassStyle(): GlassStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()
}

/** Pictogrammes au trait ajoutés pour l'agenda (même grille que LibreIcons). */
object AgendaIcons {
    private fun icon(name: String, d: String, stroke: Float = 2f): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.White),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    val List by lazy { icon("list", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01") }
    val Inbox by lazy { icon("inbox", "M4 13.5 6.5 6h11l2.5 7.5V18a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18zM4 13.5h4.5l1 2h5l1-2H20") }
    val Stack by lazy { icon("stack", "M12 4 20 8.5 12 13 4 8.5zM4 12.5 12 17l8-4.5M4 16.5 12 21l8-4.5") }
    val Repeat by lazy { icon("repeat", "M17 3.5 20 6.5 17 9.5M4 11.5V10a3.5 3.5 0 0 1 3.5-3.5H20M7 20.5 4 17.5 7 14.5M20 12.5V14a3.5 3.5 0 0 1-3.5 3.5H4") }
}

/** Heure courante, mise à jour à chaque minute. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
        }
    }
    return now
}

/** Date du jour, qui change à minuit. */
@Composable
fun rememberToday(): LocalDate = rememberNow().toLocalDate()

/** Bouton rond en verre (rechercher, ajouter…). */
@Composable
fun GlassCircleButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Libre.colors.textPrimary) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(40.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, AgendaColors.glassStyle())
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(19.dp))
    }
}

/** Gélule de verre « ‹ Décembre » / « Aujourd'hui ». */
@Composable
fun GlassTextPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, back: Boolean = false, color: Color = AgendaColors.accent()) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .height(40.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, AgendaColors.glassStyle())
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = if (back) 8.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (back) Icon(LibreIcons.ChevronLeft, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, style = Libre.type.body.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}

/** Bouton texte simple (Annuler, Ajouter, Modifier…). */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, bold: Boolean = false, color: Color = AgendaColors.accent()) {
    Text(
        text,
        style = Libre.type.body.copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
        color = if (enabled) color else Libre.colors.textTertiary,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    )
}

/** Barre d'onglets flottante en verre. */
@Composable
fun AgendaTabBar(selected: Int, onSelect: (Int) -> Unit, invitationCount: Int, modifier: Modifier = Modifier) {
    val items = listOf(
        Triple("Agenda", LibreIcons.Calendar, 0),
        Triple("Liste", AgendaIcons.List, 0),
        Triple("Invitations", AgendaIcons.Inbox, invitationCount),
    )
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .fillMaxWidth()
            .height(64.dp)
            .glass(RoundedCornerShape(32.dp), AgendaColors.glassStyle())
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, (label, icon, badge) ->
            val color = if (i == selected) AgendaColors.accent() else AgendaColors.inactive()
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(role = Role.Tab, onClick = { onSelect(i) })
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(23.dp))
                    if (badge > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(start = 18.dp).size(16.dp).clip(CircleShape).background(AgendaColors.TodayFill),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (badge > 9) "9+" else badge.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(label, style = Libre.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold), color = color)
            }
        }
    }
}

/** Ligne d'événement dans une liste : barre de couleur, titre, lieu, heure. */
@Composable
fun EventRow(
    title: String,
    subtitle: String?,
    trailing: String,
    trailing2: String? = null,
    color: Color,
    showDivider: Boolean,
    onClick: () -> Unit,
    dimmed: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(color))
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = Libre.type.bodyStrong, color = if (dimmed) Libre.colors.textSecondary else Libre.colors.textPrimary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) Text(subtitle, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(trailing, style = Libre.type.callout, color = Libre.colors.textSecondary, maxLines = 1)
                if (trailing2 != null) Text(trailing2, style = Libre.type.footnote, color = Libre.colors.textTertiary, maxLines = 1)
            }
        }
        if (showDivider) Box(Modifier.padding(start = 30.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

/**
 * Roue de sélection façon iOS (heures, minutes) : liste qui s'aimante sur la ligne centrale.
 * [cyclic] : la liste boucle (23 → 0).
 */
@Composable
fun Wheel(
    count: Int,
    selected: Int,
    onSelected: (Int) -> Unit,
    label: (Int) -> String,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 36.dp,
    visible: Int = 5,
    cyclic: Boolean = true,
) {
    val total = if (cyclic) count * 400 else count
    val base = if (cyclic) count * 200 else 0
    val state = rememberLazyListState(initialFirstVisibleItemIndex = base + selected)
    val onSel by rememberUpdatedState(onSelected)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val idx = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 0 &&
                    state.layoutInfo.visibleItemsInfo.firstOrNull()?.let { info -> state.firstVisibleItemScrollOffset > info.size / 2 } == true) 1 else 0
                onSel(idx.mod(count))
            }
    }
    // Suit une valeur changée de l'extérieur.
    LaunchedEffect(selected) {
        if (!state.isScrollInProgress && state.firstVisibleItemIndex.mod(count) != selected) {
            val target = state.firstVisibleItemIndex - state.firstVisibleItemIndex.mod(count) + selected
            state.scrollToItem(target.coerceIn(0, total - 1))
        }
    }
    val pad = itemHeight * (visible / 2)
    Box(modifier.height(itemHeight * visible)) {
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(itemHeight)
                .clip(RoundedCornerShape(9.dp)).background(Libre.colors.fill),
        )
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
            contentPadding = PaddingValues(vertical = pad),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(total) { i ->
                val v = i.mod(count)
                Box(Modifier.fillMaxWidth().height(itemHeight), contentAlignment = Alignment.Center) {
                    Text(
                        label(v),
                        style = Libre.type.headline.copy(fontWeight = if (v == selected) FontWeight.SemiBold else FontWeight.Normal),
                        color = if (v == selected) Libre.colors.textPrimary else Libre.colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Feuille d'actions en bas de l'écran (suppression d'une occurrence ou de la série…). */
data class SheetAction(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

@Composable
fun ActionSheet(visible: Boolean, title: String?, actions: List<SheetAction>, onDismiss: () -> Unit) {
    if (visible) BackHandler(onBack = onDismiss)
    AnimatedVisibility(visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(interactionSource = null, indication = null, onClick = onDismiss))
    }
    AnimatedVisibility(
        visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(10.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Libre.colors.cell)) {
                    if (title != null) {
                        Text(
                            title, style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                    }
                    actions.forEachIndexed { i, a ->
                        Text(
                            a.label,
                            style = Libre.type.headline.copy(fontWeight = FontWeight.Normal),
                            color = if (a.destructive) Libre.colors.red else AgendaColors.accent(),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clickable { a.onClick() }.padding(vertical = 15.dp),
                        )
                        if (i < actions.lastIndex) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                    }
                }
                Text(
                    "Annuler",
                    style = Libre.type.headline,
                    color = AgendaColors.accent(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Libre.colors.cell)
                        .clickable(onClick = onDismiss).padding(vertical = 15.dp),
                )
            }
        }
    }
}

/** Petit message temporaire en bas de l'écran. */
class Toaster {
    var message by mutableStateOf<String?>(null)
        private set
    private var stamp by mutableLongStateOf(0L)

    fun show(text: String) {
        message = text
        stamp = System.currentTimeMillis()
    }

    @Composable
    fun Host(modifier: Modifier = Modifier) {
        LaunchedEffect(stamp) {
            if (message != null) {
                delay(2600)
                message = null
            }
        }
        AnimatedVisibility(message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
            Text(
                message.orEmpty(),
                style = Libre.type.callout,
                color = Libre.colors.textPrimary,
                modifier = Modifier
                    .padding(24.dp)
                    .glass(RoundedCornerShape(18.dp), AgendaColors.glassStyle())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}
