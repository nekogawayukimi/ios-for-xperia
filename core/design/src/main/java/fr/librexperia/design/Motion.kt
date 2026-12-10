package fr.librexperia.design

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Ressorts de référence (cahier des charges, « Animations des icônes »). */
object LibreMotion {
    /** Appui sur une icône : amortissement 0,6, raideur 800. */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)

    /** Déplacement et réorganisation : 0,8 / 380. */
    fun <T> move(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)

    /** Ressort par défaut des panneaux : amortissement 0,8, raideur moyenne. */
    fun <T> panel(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)

    /** Zoom d'ouverture et zoom inverse des apps : ressort sans rebond visible. */
    fun <T> zoom(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 260f)

    /** Pastille : rebond marqué (0 → 125 % → 100 %). */
    fun <T> badge(): SpringSpec<T> = spring(dampingRatio = 0.45f, stiffness = 600f)
}

/**
 * Vrai si l'utilisateur a désactivé les animations dans Android (Accessibilité ›
 * Supprimer les animations, ou échelle d'animation à 0). Les animations sont alors
 * remplacées par de simples fondus.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

fun <T> motionOrSnap(reduceMotion: Boolean, spec: AnimationSpec<T>): AnimationSpec<T> =
    if (reduceMotion) snap() else spec

fun <T> fadeOrSpec(reduceMotion: Boolean, spec: AnimationSpec<T>): AnimationSpec<T> =
    if (reduceMotion) tween(150) else spec
