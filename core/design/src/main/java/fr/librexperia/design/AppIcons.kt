package fr.librexperia.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Icônes des apps Libre Xperia (générées par tools/gen_icons.py).
 *
 * Chaque app a un fond coloré, un pictogramme blanc et un calque monochrome pour les
 * icônes à thème. Les icônes restent en couleur en thème sombre : seul le fond change.
 * Dans le manifest d'une app : android:icon="@mipmap/ic_libre_<id>".
 */
enum class LibreApp(
    val id: String,
    val label: String,
    val packageName: String,
    @DrawableRes val background: Int,
    @DrawableRes val foreground: Int,
    @DrawableRes val monochrome: Int,
) {
    Launcher("launcher", "Libre Xperia", "fr.librexperia.launcher",
        R.drawable.ic_app_launcher_bg, R.drawable.ic_app_launcher_fg, R.drawable.ic_app_launcher_mono),
    Settings("settings", "Réglages", "fr.librexperia.launcher",
        R.drawable.ic_app_settings_bg, R.drawable.ic_app_settings_fg, R.drawable.ic_app_settings_mono),
    Phone("phone", "Téléphone", "fr.librexperia.phone",
        R.drawable.ic_app_phone_bg, R.drawable.ic_app_phone_fg, R.drawable.ic_app_phone_mono),
    Contacts("contacts", "Contacts", "fr.librexperia.contacts",
        R.drawable.ic_app_contacts_bg, R.drawable.ic_app_contacts_fg, R.drawable.ic_app_contacts_mono),
    Messages("messages", "Messages", "fr.librexperia.messages",
        R.drawable.ic_app_messages_bg, R.drawable.ic_app_messages_fg, R.drawable.ic_app_messages_mono),
    Weather("weather", "Météo", "fr.librexperia.weather",
        R.drawable.ic_app_weather_bg, R.drawable.ic_app_weather_fg, R.drawable.ic_app_weather_mono),
    Calculator("calculator", "Calculatrice", "fr.librexperia.calculator",
        R.drawable.ic_app_calculator_bg, R.drawable.ic_app_calculator_fg, R.drawable.ic_app_calculator_mono),
    Clock("clock", "Horloge", "fr.librexperia.clock",
        R.drawable.ic_app_clock_bg, R.drawable.ic_app_clock_fg, R.drawable.ic_app_clock_mono),
    Calendar("calendar", "Agenda", "fr.librexperia.calendar",
        R.drawable.ic_app_calendar_bg, R.drawable.ic_app_calendar_fg, R.drawable.ic_app_calendar_mono),
    Privacy("privacy", "Confidentialité", "fr.librexperia.privacy",
        R.drawable.ic_app_privacy_bg, R.drawable.ic_app_privacy_fg, R.drawable.ic_app_privacy_mono),
    Files("files", "Fichiers", "fr.librexperia.files",
        R.drawable.ic_app_files_bg, R.drawable.ic_app_files_fg, R.drawable.ic_app_files_mono);

    companion object {
        fun byPackage(pkg: String): LibreApp? = entries.firstOrNull { it.packageName == pkg && it != Settings }
    }
}

/**
 * Icône d'une app Libre Xperia dans l'interface (écrans d'accueil, réglages, à propos),
 * en couleur quel que soit le thème.
 * Les calques font 108 dp dont 72 visibles : on les agrandit de 1,5 et on découpe en squircle.
 */
@Composable
fun LibreAppIcon(
    app: LibreApp,
    size: Dp = 60.dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size).clip(AppIconShape), contentAlignment = Alignment.Center) {
        val layer = Modifier.requiredSize(size * 1.5f)
        Image(painterResource(app.background), null, layer)
        Image(painterResource(app.foreground), null, layer)
    }
}
