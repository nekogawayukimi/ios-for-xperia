package fr.librexperia.weather.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import fr.librexperia.design.rememberReduceMotion
import fr.librexperia.weather.data.Sky
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Couleurs du ciel (haut, milieu, bas) pour chaque famille de temps. */
fun skyColors(sky: Sky): List<Color> = when (sky) {
    Sky.ClearDay -> listOf(Color(0xFF1F5FC4), Color(0xFF3B83D9), Color(0xFF6FB2EC))
    Sky.ClearNight -> listOf(Color(0xFF050B1E), Color(0xFF0B1530), Color(0xFF1B2A55))
    Sky.CloudyDay -> listOf(Color(0xFF3E4A5E), Color(0xFF5A6880), Color(0xFF7F8EA6))
    Sky.CloudyNight -> listOf(Color(0xFF0D121D), Color(0xFF1A2130), Color(0xFF2C3547))
    Sky.Rain -> listOf(Color(0xFF1E2836), Color(0xFF2D3A4F), Color(0xFF4F6680))
    Sky.Snow -> listOf(Color(0xFF4A5D7C), Color(0xFF6C82A3), Color(0xFF9BB0CC))
    Sky.Storm -> listOf(Color(0xFF0F111B), Color(0xFF1C1F2E), Color(0xFF3D3F5C))
    Sky.Fog -> listOf(Color(0xFF4B535E), Color(0xFF6B737E), Color(0xFF8A939E))
}

private class Particle(val x: Float, val y: Float, val speed: Float, val size: Float, val phase: Float)

private fun particles(count: Int, seed: Int): List<Particle> {
    val r = Random(seed)
    return List(count) { Particle(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, r.nextFloat(), r.nextFloat()) }
}

/**
 * Fond animé de l'écran Météo : dégradé du ciel, soleil, étoiles, nuages,
 * pluie, neige ou éclairs. Figé si l'utilisateur a supprimé les animations.
 */
@Composable
fun SkyBackground(sky: Sky, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    val transition = rememberInfiniteTransition(label = "sky")
    val time: State<Float> = if (reduce) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.3f) }
    } else {
        transition.animateFloat(0f, 1f, infiniteRepeatable(tween(30_000, easing = LinearEasing)), label = "skyTime")
    }
    val colors = skyColors(sky)
    val stars = remember { particles(70, 7) }
    val drops = remember { particles(110, 11) }
    val flakes = remember { particles(80, 13) }
    val clouds = remember { particles(6, 17) }

    Canvas(modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(colors))
        when (sky) {
            Sky.ClearDay -> sunGlow(t)
            Sky.ClearNight -> starsLayer(stars, t, 1f)
            Sky.CloudyDay -> cloudLayer(clouds, t, Color.White, 0.16f)
            Sky.CloudyNight -> {
                starsLayer(stars, t, 0.4f)
                cloudLayer(clouds, t, Color(0xFF8C96AA), 0.14f)
            }
            Sky.Fog -> {
                cloudLayer(clouds, t, Color.White, 0.18f)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent)))
            }
            Sky.Rain -> {
                cloudLayer(clouds, t, Color(0xFFB4C0D3), 0.12f)
                rainLayer(drops, t, 1f)
            }
            Sky.Storm -> {
                cloudLayer(clouds, t, Color(0xFF9097B0), 0.12f)
                rainLayer(drops, t, 1.3f)
                lightning(t)
            }
            Sky.Snow -> {
                cloudLayer(clouds, t, Color.White, 0.12f)
                snowLayer(flakes, t)
            }
        }
    }
}

private fun DrawScope.sunGlow(t: Float) {
    val pulse = 1f + 0.05f * sin(t * 2f * PI.toFloat() * 6f)
    val center = Offset(size.width * 0.82f, size.height * 0.06f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0x66FFF3C4), Color(0x22FFE9A8), Color.Transparent),
            center = center,
            radius = size.width * 0.75f * pulse,
        ),
        radius = size.width * 0.75f * pulse,
        center = center,
    )
}

private fun DrawScope.starsLayer(stars: List<Particle>, t: Float, strength: Float) {
    val h = size.height * 0.6f
    stars.forEach { s ->
        val twinkle = 0.45f + 0.55f * ((sin((t * 40f + s.phase * 10f) * PI.toFloat()) + 1f) / 2f)
        drawCircle(
            Color.White.copy(alpha = (0.25f + 0.6f * s.size) * twinkle * strength),
            radius = 0.8f + s.size * 1.6f,
            center = Offset(s.x * size.width, s.y * h),
        )
    }
}

private fun DrawScope.cloudLayer(clouds: List<Particle>, t: Float, color: Color, alpha: Float) {
    clouds.forEachIndexed { i, c ->
        val w = size.width * (0.7f + c.size * 0.6f)
        val travel = size.width + w
        val x = ((c.x + t * c.speed * 0.5f) % 1f) * travel - w
        val y = size.height * (0.02f + 0.07f * i)
        drawOval(
            Brush.radialGradient(
                listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(x + w / 2f, y + w * 0.18f),
                radius = w / 2f,
            ),
            topLeft = Offset(x, y),
            size = Size(w, w * 0.36f),
        )
    }
}

private fun DrawScope.rainLayer(drops: List<Particle>, t: Float, intensity: Float) {
    val len = 18f + 10f * intensity
    drops.forEach { d ->
        val fall = (d.y + t * 40f * d.speed) % 1f
        val x = d.x * size.width - fall * 30f
        val y = fall * (size.height + len) - len
        drawLine(
            Color(0xFFBFD8F2).copy(alpha = 0.18f + 0.22f * d.size * intensity.coerceAtMost(1f)),
            start = Offset(x, y),
            end = Offset(x - 5f, y + len),
            strokeWidth = 1.6f + d.size,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.snowLayer(flakes: List<Particle>, t: Float) {
    flakes.forEach { f ->
        val fall = (f.y + t * 8f * f.speed) % 1f
        val sway = sin((t * 30f + f.phase * 6f) * PI.toFloat()) * 14f
        drawCircle(
            Color.White.copy(alpha = 0.45f + 0.4f * f.size),
            radius = 1.6f + f.size * 2.6f,
            center = Offset(f.x * size.width + sway, fall * size.height),
        )
    }
}

private fun DrawScope.lightning(t: Float) {
    // Deux éclairs brefs par cycle de 30 s.
    val phase = (t * 2f) % 1f
    val flash = when {
        phase in 0.400f..0.405f -> 0.35f
        phase in 0.412f..0.416f -> 0.22f
        else -> 0f
    }
    if (flash > 0f) drawRect(Color.White.copy(alpha = flash))
}
