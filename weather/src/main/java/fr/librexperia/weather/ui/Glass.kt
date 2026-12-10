package fr.librexperia.weather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.InterFamily
import fr.librexperia.design.glass

internal val CardShape = RoundedCornerShape(24.dp)
internal val CardGlass = GlassStyle.onWallpaper(alpha = 0.14f)
internal val RainBlue = Color(0xFF8FD0FF)
internal val Soft = Color.White.copy(alpha = 0.7f)

internal fun inter(size: Float, weight: FontWeight = FontWeight.SemiBold, color: Color = Color.White) =
    TextStyle(fontFamily = InterFamily, fontSize = size.sp, fontWeight = weight, color = color)

/** Carte en verre clair posée sur le ciel, avec titre en petites capitales facultatif. */
@Composable
internal fun GlassCard(
    title: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().glass(CardShape, CardGlass).padding(14.dp)) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, tint = Soft, modifier = Modifier.size(14.dp))
                Text(title.uppercase(), style = inter(12f, color = Soft).copy(letterSpacing = 0.3.sp))
            }
            Spacer(Modifier.height(8.dp))
        }
        content()
    }
}

@Composable
internal fun CardDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
}
