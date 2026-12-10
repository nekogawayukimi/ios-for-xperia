package fr.librexperia.calculator.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import fr.librexperia.design.InterFamily
import fr.librexperia.design.Libre

/** Couleurs des touches, d'après les maquettes (opérateurs orange, fonctions gris clair). */
@Immutable
data class CalcColors(
    val background: Color,
    val digit: Color,
    val digitPressed: Color,
    val digitText: Color,
    val function: Color,
    val functionPressed: Color,
    val functionText: Color,
    val operator: Color,
    val operatorPressed: Color,
    val operatorText: Color,
    val scientific: Color,
    val scientificPressed: Color,
    val scientificActive: Color,
    val text: Color,
    val secondary: Color,
)

val DarkCalcColors = CalcColors(
    background = Color.Black,
    digit = Color(0xFF2E3038),
    digitPressed = Color(0xFF5A5D68),
    digitText = Color.White,
    function = Color(0xFFA5A9B4),
    functionPressed = Color(0xFFD9DCE3),
    functionText = Color(0xFF111318),
    operator = Color(0xFFFF9F43),
    operatorPressed = Color(0xFFFFC98F),
    operatorText = Color.White,
    scientific = Color(0xFF1C1C21),
    scientificPressed = Color(0xFF45464E),
    scientificActive = Color(0xFF5A5D68),
    text = Color.White,
    secondary = Color(0xFF9EA3B0),
)

val LightCalcColors = CalcColors(
    background = Color(0xFFF2F3F7),
    digit = Color.White,
    digitPressed = Color(0xFFD5D7DE),
    digitText = Color(0xFF111318),
    function = Color(0xFFD1D4DB),
    functionPressed = Color(0xFFB4B8C2),
    functionText = Color(0xFF111318),
    operator = Color(0xFFFF9F43),
    operatorPressed = Color(0xFFFFC98F),
    operatorText = Color.White,
    scientific = Color(0xFFE4E6EB),
    scientificPressed = Color(0xFFC8CBD3),
    scientificActive = Color(0xFFB4B8C2),
    text = Color(0xFF111318),
    secondary = Color(0xFF62656F),
)

val calcColors: CalcColors
    @Composable get() = if (Libre.colors.isDark) DarkCalcColors else LightCalcColors

enum class KeyKind { Digit, Function, Operator, Scientific }

/**
 * Touche ronde (ou en pilule) : s'éclaire à l'appui puis s'estompe, avec un léger retour haptique.
 * [selected] : opérateur en attente (couleurs inversées) ; [active] : 2nd ou Rad enclenché.
 */
@Composable
fun CalcKey(
    label: String,
    kind: KeyKind,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    description: String = spokenLabel(label),
    selected: Boolean = false,
    active: Boolean = false,
    startAligned: Boolean = false,
    startPadding: Dp = 0.dp,
    onClick: () -> Unit,
) {
    val c = calcColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val (base, lit, textColor) = when (kind) {
        KeyKind.Digit -> Triple(c.digit, c.digitPressed, c.digitText)
        KeyKind.Function -> Triple(c.function, c.functionPressed, c.functionText)
        KeyKind.Operator -> if (selected) Triple(c.operatorText, c.operatorPressed, c.operator) else Triple(c.operator, c.operatorPressed, c.operatorText)
        KeyKind.Scientific -> Triple(if (active) c.scientificActive else c.scientific, c.scientificPressed, c.text)
    }
    // Allumage immédiat, extinction lente, comme sur une calculatrice de poche.
    val bg by animateColorAsState(if (pressed) lit else base, if (pressed) snap() else tween(320), label = "key")
    val fg by animateColorAsState(textColor, tween(200), label = "keyText")
    val view = LocalView.current
    Box(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(bg)
            .semantics {
                contentDescription = description
                this.selected = selected || active
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
        contentAlignment = if (startAligned) Alignment.CenterStart else Alignment.Center,
    ) {
        Text(
            label,
            color = fg,
            fontSize = fontSize,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = startPadding),
        )
    }
}

/** Libellés lus par TalkBack. */
fun spokenLabel(label: String): String = when (label) {
    "÷" -> "diviser"
    "×" -> "multiplier"
    "−" -> "moins"
    "+" -> "plus"
    "=" -> "égal"
    "±" -> "changer de signe"
    "%" -> "pourcentage"
    "," -> "virgule"
    "AC" -> "tout effacer"
    "C" -> "effacer"
    "mc" -> "effacer la mémoire"
    "m+" -> "ajouter à la mémoire"
    "m−" -> "soustraire de la mémoire"
    "mr" -> "rappeler la mémoire"
    "2nd" -> "deuxième fonction"
    "x²" -> "carré"
    "x³" -> "cube"
    "xʸ" -> "puissance"
    "¹/x" -> "inverse"
    "²√x" -> "racine carrée"
    "³√x" -> "racine cubique"
    "ʸ√x" -> "racine y-ième"
    "x!" -> "factorielle"
    "EE" -> "fois dix puissance"
    "Rand" -> "nombre aléatoire"
    "Rad" -> "passer en radians"
    "Deg" -> "passer en degrés"
    "π" -> "pi"
    else -> label
}

/** Pictogramme « liste » de l'historique, dessiné au trait. */
@Composable
fun HistoryGlyph(color: Color, size: Dp = 24.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 24f
        val w = 2f * u
        for (y in listOf(6f, 12f, 18f)) {
            drawLine(color, Offset(8f * u, y * u), Offset(20f * u, y * u), w, StrokeCap.Round)
            drawLine(color, Offset(4f * u, y * u), Offset(4.01f * u, y * u), w, StrokeCap.Round)
        }
    }
}
