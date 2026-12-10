package fr.librexperia.clock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.pressScaleEffect
import kotlinx.coroutines.delay

/** Couleur d'accent de l'Horloge (orange, comme les commandes de l'app). */
val ClockAccent: Color @Composable get() = Libre.colors.orange

/** Chiffres fins et à chasse fixe pour les grandes heures (police système, pas d'asset tiers). */
fun bigDigits(size: TextUnit, weight: FontWeight = FontWeight.Light) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size,
    lineHeight = size * 1.1f,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.5).sp,
)

/** Horloge qui se met à jour au début de chaque période (seconde, minute…). */
@Composable
fun rememberNow(periodMs: Long = 1_000L): State<Long> {
    val state = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            val now = System.currentTimeMillis()
            state.longValue = now
            delay(periodMs - now % periodMs + 5)
        }
    }
    return state
}

/** Barre du haut : action texte à gauche, boutons à droite, puis grand titre. */
@Composable
fun ClockHeader(
    title: String,
    leftText: String? = null,
    onLeft: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leftText != null) TextAction(leftText, onLeft)
            Box(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Text(
            title,
            style = Libre.type.largeTitle,
            color = Libre.colors.textPrimary,
            modifier = Modifier.padding(start = 20.dp, end = 16.dp, bottom = 6.dp),
        )
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, enabled: Boolean = true, bold: Boolean = false, color: Color = ClockAccent) {
    Text(
        text,
        style = if (bold) Libre.type.headline else Libre.type.body.copy(fontSize = 17.sp),
        color = if (enabled) color else Libre.colors.textTertiary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
    )
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = ClockAccent, modifier = Modifier.size(24.dp))
    }
}

/** Bouton rond à double anneau (Démarrer, Arrêter, Tour…). */
@Composable
fun RoundButton(
    text: String,
    background: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 84.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .pressScaleEffect(interaction, 0.92f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(CircleShape)
            .background(background)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(3.dp)
            .border(2.dp, Libre.colors.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.body.copy(fontSize = 16.sp), color = content, textAlign = TextAlign.Center)
    }
}

/** Couleurs des boutons ronds (fond translucide, texte vif). */
object RoundColors {
    val greenBg @Composable get() = if (Libre.colors.isDark) Color(0xFF0E3A1E) else Color(0xFFD5F3E1)
    val green @Composable get() = if (Libre.colors.isDark) Color(0xFF34C77B) else Color(0xFF15803D)
    val redBg @Composable get() = if (Libre.colors.isDark) Color(0xFF3F1311) else Color(0xFFFBDADA)
    val red @Composable get() = if (Libre.colors.isDark) Color(0xFFFF5A55) else Color(0xFFC62828)
    val orangeBg @Composable get() = if (Libre.colors.isDark) Color(0xFF3F2808) else Color(0xFFFDE7CF)
    val grayBg @Composable get() = if (Libre.colors.isDark) Color(0xFF333338) else Color(0xFFDADBE0)
    val gray @Composable get() = Libre.colors.textPrimary
}

/** Pastille rouge « – » du mode Modifier. */
@Composable
fun DeleteBadge(onClick: () -> Unit) {
    // Pastille de 24 dp, zone tactile de 44 dp.
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Libre.colors.red), contentAlignment = Alignment.Center) {
            Icon(LibreIcons.Minus, contentDescription = "Supprimer", tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Ligne qu'on balaie vers la gauche pour la supprimer (fond rouge « Supprimer »).
 * Geste maison : le SwipeToDismissBox de Material peut se déclencher tout seul quand
 * la ligne apparaît (ancres à zéro), ce qui supprimait l'élément juste créé.
 */
@Composable
fun SwipeToDelete(key: Any, enabled: Boolean = true, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val onDel by rememberUpdatedState(onDelete)
    val offset = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember(key) { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat() }
            .pointerInput(key, enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (width > 0f && offset.value < -width * 0.4f) {
                                offset.animateTo(-width, tween(180))
                                onDel()
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    scope.launch { offset.snapTo((offset.value + drag).coerceIn(-width, 0f)) }
                }
            },
    ) {
        if (offset.value < 0f) {
            Box(
                Modifier.matchParentSize().background(Libre.colors.red).padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("Supprimer", style = Libre.type.bodyStrong, color = Color.White)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .background(Libre.colors.background),
        ) { content() }
    }
}

/** Marge basse des listes : barre d'onglets flottante + barre de navigation du système. */
@Composable
fun tabBarClearance(): Dp =
    TabBarHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

private val TabBarHeight = 92.dp

/** Feuille qui monte du bas et couvre presque tout l'écran (création, réglages…). */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SheetPage(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // Voile et feuille dans un même conteneur : la feuille est toujours au-dessus du voile
    // pour l'affichage comme pour les touches.
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(260))) {
        BackHandler(onBack = onDismiss)
        Box(Modifier.fillMaxSize()) {
            // Le voile bloque les touches vers l'écran du dessous mais ne ferme pas la feuille
            // (comme sur iOS, on ferme par « Annuler » ou le geste retour).
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
            )
            Column(
                Modifier
                    .animateEnterExit(
                        enter = slideInVertically(tween(320)) { it },
                        exit = slideOutVertically(tween(260)) { it },
                    )
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .imePadding()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(if (Libre.colors.isDark) Color(0xFF151518) else Libre.colors.background),
                content = content,
            )
        }
    }
}

/** Barre de titre d'une feuille : Annuler · titre · Enregistrer. */
@Composable
fun SheetBar(title: String, onCancel: () -> Unit, confirm: String? = null, onConfirm: () -> Unit = {}, confirmEnabled: Boolean = true) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { TextAction("Annuler", onCancel) }
        Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.align(Alignment.Center))
        if (confirm != null) Box(Modifier.align(Alignment.CenterEnd)) { TextAction(confirm, onConfirm, enabled = confirmEnabled, bold = true) }
    }
}

/** Texte vide centré (« Aucune alarme »). */
@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Libre.type.title.copy(fontWeight = FontWeight.Normal), color = Libre.colors.textTertiary)
    }
}
