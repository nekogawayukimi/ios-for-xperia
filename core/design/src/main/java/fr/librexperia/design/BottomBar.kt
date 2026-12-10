package fr.librexperia.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hauteur réelle de la barre du bas posée par [LibreBottomBarLayout] (onglets, outils),
 * barre de navigation d'Android comprise. 0 quand la barre est masquée ou absente.
 */
val LocalBottomBarHeight = compositionLocalOf { 0.dp }

/** Étiquettes de test des deux zones de [LibreBottomBarLayout]. */
object BottomBarTags {
    const val Content = "libre_bottom_bar_content"
    const val Bar = "libre_bottom_bar"
}

/**
 * Écran avec une barre flottante en bas (barre d'onglets, barre d'outils) : la barre est mesurée
 * telle qu'elle est (navigation par gestes ou à 3 boutons, police agrandie, bandeau en plus) et
 * le contenu s'arrête juste au-dessus. Rien ne passe sous la barre, et le dernier élément d'une
 * liste reste visible en entier.
 *
 * Quand la barre est masquée (hauteur nulle), le contenu prend toute la hauteur : il gère alors
 * lui-même la barre de navigation, par exemple avec [BottomBarSpacer].
 */
@Composable
fun LibreBottomBarLayout(
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bar = subcompose("bar") { Box(Modifier.testTag(BottomBarTags.Bar)) { bottomBar() } }.map { it.measure(loose) }
        val barHeight = (bar.maxOfOrNull { it.height } ?: 0).coerceAtMost(height)
        val barDp = barHeight.toDp()
        val contentHeight = (height - barHeight).coerceAtLeast(0)
        val body = subcompose("content") {
            CompositionLocalProvider(LocalBottomBarHeight provides barDp) {
                Box(Modifier.fillMaxSize().clipToBounds().testTag(BottomBarTags.Content)) { content() }
            }
        }.map { it.measure(Constraints.fixed(width, contentHeight)) }
        layout(width, height) {
            body.forEach { it.place(0, 0) }
            bar.forEach { it.place((width - it.width) / 2, height - it.height) }
        }
    }
}

/**
 * Espace à garder en bas d'un contenu défilant : petit écart si une barre du bas est posée
 * par [LibreBottomBarLayout] (le contenu s'arrête déjà au-dessus), sinon la barre de navigation
 * d'Android plus [whenNoBar] (par exemple une barre flottante dessinée par l'écran lui-même).
 */
@Composable
fun bottomBarClearance(extra: Dp = 16.dp, whenNoBar: Dp = 0.dp): Dp {
    val bar = LocalBottomBarHeight.current
    return if (bar > 0.dp) extra else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + whenNoBar + extra
}

/** Fin de liste : voir [bottomBarClearance]. */
@Composable
fun BottomBarSpacer(extra: Dp = 16.dp, whenNoBar: Dp = 0.dp) {
    Spacer(Modifier.height(bottomBarClearance(extra, whenNoBar)))
}
