package fr.librexperia.phone.ui

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.phone.logic.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dégradés d'avatar, choisis d'après le nom (stables d'un écran à l'autre). */
private val AVATAR_GRADIENTS = listOf(
    Color(0xFFFF8A5C) to Color(0xFFE9497A),
    Color(0xFF5BC0F8) to Color(0xFF2F7BF6),
    Color(0xFF7BE0A0) to Color(0xFF2FAE6B),
    Color(0xFFB59CFF) to Color(0xFF6C5CE7),
    Color(0xFFFFD45C) to Color(0xFFF08A24),
    Color(0xFF9AA3B5) to Color(0xFF5E6678),
)

fun avatarBrush(key: String): Brush {
    val (a, b) = AVATAR_GRADIENTS[(key.hashCode() and 0x7fffffff) % AVATAR_GRADIENTS.size]
    return Brush.linearGradient(listOf(a, b))
}

@Composable
private fun rememberPhoto(photoUri: String?, sizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, photoUri) {
        value = if (photoUri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val src = android.graphics.ImageDecoder.createSource(context.contentResolver, Uri.parse(photoUri))
                android.graphics.ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.setTargetSize(sizePx, sizePx)
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    return photo
}

/** Avatar rond : photo du contact, sinon initiales sur dégradé, sinon pictogramme. */
@Composable
fun Avatar(name: String?, photoUri: String?, size: Dp, modifier: Modifier = Modifier) {
    val photo = rememberPhoto(photoUri, 256)
    val initials = PhoneNumbers.initials(name)
    Box(
        modifier.size(size).clip(CircleShape).background(avatarBrush(name ?: "?")),
        contentAlignment = Alignment.Center,
    ) {
        when {
            photo != null -> Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            initials.isNotEmpty() -> Text(
                initials,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.38f).sp,
                fontFamily = Libre.type.body.fontFamily,
            )
            else -> Icon(PhoneIcons.Contacts, null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
        }
    }
}

/**
 * Bouton rond de l'écran d'appel (76 dp, verre clair ; blanc quand il est activé),
 * avec son libellé dessous.
 */
@Composable
fun RoundCallButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 76.dp,
    background: Color? = null,
    iconTint: Color? = null,
    sublabel: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val alpha by animateFloatAsState(if (enabled) 1f else 0.38f, label = "enabled")
    Column(modifier.alpha(alpha), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val bg = background ?: if (selected) Color.White else Color.White.copy(alpha = 0.18f)
        val tint = iconTint ?: if (selected) Color(0xFF141A3A) else Color.White
        Box(
            Modifier
                .pressScaleEffect(interaction, 0.9f)
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, Color.White.copy(alpha = if (background == null) 0.3f else 0f), CircleShape)
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.4f))
        }
        Text(label, color = Color.White, style = Libre.type.caption.copy(fontSize = 13.sp), textAlign = TextAlign.Center, maxLines = 1)
        if (sublabel != null) {
            Text(sublabel, color = Color.White.copy(alpha = 0.7f), style = Libre.type.caption, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** Fond de l'écran d'appel : dégradé rose et violet flouté (comme la maquette). */
val InCallBackground = Brush.verticalGradient(
    0f to Color(0xFF4A1E5C),
    0.45f to Color(0xFF2A1745),
    1f to Color(0xFF141A3A),
)

/** Barre d'onglets flottante en verre. */
data class TabItem(val label: String, val icon: ImageVector, val badge: Int = 0)

@Composable
fun FloatingTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val glassStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(64.dp)
            .glass(RoundedCornerShape(32.dp), glassStyle)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            val active = i == selected
            val color = if (active) Libre.colors.accent else Libre.colors.textSecondary
            Column(
                Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (active) Libre.colors.accent.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable(role = Role.Tab, interactionSource = null, indication = null) { onSelect(i) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(item.icon, item.label, tint = color, modifier = Modifier.size(24.dp))
                    if (item.badge > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(start = 14.dp).size(16.dp).clip(CircleShape).background(Libre.colors.red),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(item.badge.coerceAtMost(99).toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(item.label, color = color, style = Libre.type.caption.copy(fontSize = 10.5.sp), maxLines = 1)
            }
        }
    }
}

/** Petit bouton rond d'action dans les listes (« i », appeler…). */
@Composable
fun SmallRoundIcon(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color = Libre.colors.accent, size: Dp = 32.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(size * 0.7f))
    }
}

/** Grande pastille d'action (Appeler / Message / Contact…) dans les fiches. */
@Composable
fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Libre.colors.accent) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Libre.colors.cell)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = tint, style = Libre.type.caption)
    }
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
