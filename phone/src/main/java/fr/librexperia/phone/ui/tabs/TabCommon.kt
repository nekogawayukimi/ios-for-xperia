package fr.librexperia.phone.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.GlassStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.Route
import fr.librexperia.phone.ui.SmallRoundIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Hauteur réservée en bas des listes pour la barre d'onglets flottante. */
val TabBarClearance = 16.dp

@Composable
fun TabTitle(title: String, nav: Nav, leading: (@Composable () -> Unit)? = null) {
    Column(Modifier.statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) { leading?.invoke() }
            SettingsButton(nav)
        }
        LargeTitle(title)
    }
}

/** Bouton « Réglages » visible en haut à droite de chaque onglet. */
@Composable
fun SettingsButton(nav: Nav) {
    GlassPillButton(
        "Réglages",
        onClick = { nav.push(Route.Settings) },
        icon = PhoneIcons.Gear,
        style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light(),
        contentColor = Libre.colors.accent,
    )
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
        Text(text, style = Libre.type.callout, color = Libre.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

private val FR = Locale.FRENCH
private val TIME = DateTimeFormatter.ofPattern("HH:mm", FR)
private val DAY = DateTimeFormatter.ofPattern("EEEE", FR)
private val DATE = DateTimeFormatter.ofPattern("dd/MM/yy", FR)
private val FULL = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", FR)

/** « 09:02 », « hier », « mardi » ou « 03/12/26 », comme dans les Récents. */
fun shortDate(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(millis).atZone(zone)
    val days = ChronoUnit.DAYS.between(dt.toLocalDate(), LocalDate.now(zone))
    return when {
        days <= 0L -> dt.format(TIME)
        days == 1L -> "hier"
        days < 7L -> dt.format(DAY)
        else -> dt.format(DATE)
    }
}

fun timeOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIME)

fun fullDate(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(FULL)
    .replaceFirstChar { it.uppercase() }

fun durationText(sec: Long): String = when {
    sec <= 0 -> ""
    sec < 60 -> "$sec s"
    sec < 3600 -> "${sec / 60} min ${sec % 60} s"
    else -> "${sec / 3600} h ${(sec / 60) % 60} min"
}
