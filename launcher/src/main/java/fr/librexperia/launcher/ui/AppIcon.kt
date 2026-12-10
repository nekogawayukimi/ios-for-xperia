package fr.librexperia.launcher.ui

import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.librexperia.design.AppIconShape
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.NotificationBadge
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.IconStyle
import fr.librexperia.launcher.data.LauncherPrefs
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Image d'icône découpée et mise en cache (chargée hors du fil principal). */
@Composable
fun AppIconImage(key: AppKey, size: Dp, prefs: LauncherPrefs, modifier: Modifier = Modifier) {
    val app = LibreLauncherApp.instance
    val px = with(LocalDensity.current) { size.roundToPx() }
    val tick by app.apps.packageEvents.collectAsState()
    val image by produceState<ImageBitmap?>(
        initialValue = app.icons.peek(key, prefs.iconStyle, prefs.tintColor, px),
        key, prefs.iconStyle, prefs.tintColor, px, tick,
    ) {
        value = app.icons.load(key, prefs.iconStyle, prefs.tintColor, px)
    }
    Box(
        modifier
            .size(size)
            .shadow(if (prefs.iconStyle == IconStyle.Clear) 0.dp else 3.dp, AppIconShape, clip = false)
            .then(if (prefs.iconStyle == IconStyle.Clear) Modifier.glass(AppIconShape, GlassStyle.onWallpaper(prefs.glassAlpha)) else Modifier.clip(AppIconShape))
            // Liseré de verre transparent (environ 1 % de la taille, alpha 0,28), identique en thème clair et sombre.
            .border((size * 0.013f).coerceAtLeast(0.6.dp), Color.White.copy(alpha = 0.28f), AppIconShape),
    ) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.12f)))
        }
    }
}

/** Aperçu de dossier : verre et grille 3 × 3 de mini-icônes. */
@Composable
fun FolderIconImage(apps: List<AppKey>, size: Dp, prefs: LauncherPrefs) {
    Box(
        Modifier.size(size).glass(AppIconShape, GlassStyle.onWallpaper(prefs.glassAlpha + 0.06f)).padding(size * 0.12f),
    ) {
        val mini = (size * 0.76f - 4.dp * 2) / 3
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0 until 3) {
                        val k = apps.getOrNull(r * 3 + c)
                        if (k != null) AppIconImage(k, mini, prefs.copy(iconStyle = if (prefs.iconStyle == IconStyle.Clear) IconStyle.Default else prefs.iconStyle))
                        else Spacer(Modifier.size(mini))
                    }
                }
            }
        }
    }
}

/** Rappels d'interaction d'une icône (appui, appui long, glisser). */
class IconCallbacks(
    val onClick: () -> Unit,
    val onLongPress: (bounds: Rect, grab: Offset) -> Unit,
    val onDrag: (delta: Offset) -> Unit,
    val onDragEnd: () -> Unit,
    val onRemove: (() -> Unit)?,
)

/**
 * Icône d'accueil : appui (90 % + assombrissement, retour en rebond), oscillation
 * en mode édition, badge « – », pastille, cascade au retour sur l'accueil.
 */
@Composable
fun HomeIcon(
    id: String,
    label: String?,
    badge: Int,
    iconSize: Dp,
    state: HomeState,
    reduceMotion: Boolean,
    cascadeOrder: Int,
    hidden: Boolean,
    highlighted: Boolean,
    callbacks: IconCallbacks,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(if (pressed && !state.editMode) 0.9f else 1f, LibreMotion.press(), label = "press")
    val dim by animateFloatAsState(if (pressed && !state.editMode) 0.28f else 0f, tween(120), label = "dim")
    val hoverScale by animateFloatAsState(if (highlighted) 1.18f else 1f, LibreMotion.move(), label = "hover")
    val cb by rememberUpdatedState(callbacks)
    // Suppression : rétrécit jusqu'à 0 en s'effaçant. Apparition : grandit depuis 0 (nouvelle app).
    val removeScale by animateFloatAsState(if (state.removingId == id) 0f else 1f, tween(250), label = "remove")

    // Cascade de 118 % à 100 % au retour sur l'accueil, 15 ms de décalage par icône.
    val cascade = remember { Animatable(1f) }
    LaunchedEffect(state.returnTick) {
        if (state.returnTick > 0 && !reduceMotion) {
            cascade.snapTo(1.18f)
            delay(cascadeOrder * 15L)
            cascade.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
        }
    }

    // Oscillation ±2° à environ 3,5 Hz, phase différente par icône.
    val wiggle = if (state.editMode && !reduceMotion) {
        val t = rememberInfiniteTransition(label = "wiggle")
        val phase = remember(id) { (abs(id.hashCode()) % 1000) / 1000f }
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(286, easing = LinearEasing), RepeatMode.Restart), label = "w")
        (2f * sin(2 * PI * (v + phase))).toFloat()
    } else 0f

    Column(
        modifier
            .graphicsLayer {
                val r = removeScale
                alpha = if (hidden) 0f else r
                scaleX = r; scaleY = r
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (label != null) contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(iconSize + 12.dp)
                .padding(6.dp)
                .onGloballyPositioned { state.iconBounds[id] = it.boundsInWindow() }
                .graphicsLayer {
                    val s = pressScale * cascade.value * hoverScale
                    scaleX = s; scaleY = s
                    rotationZ = wiggle
                }
                .pointerInput(id) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = { cb.onClick() },
                    )
                }
                .pointerInput(id) {
                    var origin = Rect.Zero
                    detectDragGesturesAfterLongPress(
                        onDragStart = { grab ->
                            pressed = false
                            origin = state.iconBounds[id] ?: Rect.Zero
                            cb.onLongPress(origin, grab)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            cb.onDrag(amount)
                        },
                        onDragEnd = { cb.onDragEnd() },
                        onDragCancel = { cb.onDragEnd() },
                    )
                },
        ) {
            Box(
                Modifier.graphicsLayer { alpha = if (state.zoomBack?.id == id) 0f else 1f }.drawWithContent {
                    drawContent()
                    if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
                },
            ) { icon() }
            // Pastille de notification : apparition en rebond.
            androidx.compose.animation.AnimatedVisibility(
                visible = badge > 0 && !state.editMode,
                enter = scaleIn(LibreMotion.badge()),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp),
            ) {
                NotificationBadge(badge)
            }
            // Badge « – » du mode édition.
            androidx.compose.animation.AnimatedVisibility(
                visible = state.editMode && cb.onRemove != null,
                enter = scaleIn(LibreMotion.badge()),
                exit = scaleOut(),
                modifier = Modifier.align(Alignment.TopStart).offset(x = (-18).dp, y = (-18).dp),
            ) {
                // Pastille de 24 dp, zone tactile de 44 dp.
                Box(
                    Modifier
                        .size(44.dp)
                        .clickable(role = Role.Button, onClickLabel = "Retirer", indication = null, interactionSource = null) { cb.onRemove?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(24.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color(0xFFDDDEE3)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LibreIcons.Minus, contentDescription = "Retirer", tint = Color(0xFF111318), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        if (label != null) {
            Text(
                label,
                style = Libre.type.caption.copy(
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1.5f), 4f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(iconSize + 18.dp).height(16.dp),
            )
        }
    }
}

fun Float.px(): Int = roundToInt()
