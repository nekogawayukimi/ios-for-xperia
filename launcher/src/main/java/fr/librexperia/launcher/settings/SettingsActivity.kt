package fr.librexperia.launcher.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.GlassSlider
import fr.librexperia.design.IconTile
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.LibreTheme
import fr.librexperia.launcher.BuildConfig
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.IconStyle
import fr.librexperia.launcher.data.LauncherPrefs
import fr.librexperia.launcher.data.SwipeAction
import fr.librexperia.launcher.lock.LockScreenService
import fr.librexperia.launcher.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Réglages du launcher (ouverts aussi par un pincement sur l'accueil). */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = LibreLauncherApp.instance
        setContent {
            val prefs by app.settings.snapshot.collectAsState(initial = null)
            prefs?.let { p -> LibreTheme(p.themeMode) { SettingsScreen(p) { finish() } } }
        }
    }
}

@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell).padding(vertical = 10.dp)) {
            Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.padding(16.dp))
            options.forEachIndexed { i, o ->
                CellRow(
                    title = o,
                    showDivider = i < options.lastIndex,
                    trailing = { if (i == selected) Icon(LibreIcons.Check, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp)) },
                    onClick = { onPick(i); onDismiss() },
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(prefs: LauncherPrefs, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = LibreLauncherApp.instance
    val s = app.settings
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    @Suppress("UNUSED_VARIABLE") val t = tick
    var gestureDialog by remember { mutableStateOf<String?>(null) }
    var engineDialog by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = app.wallpapers.setCustom(uri)
            if (ok) s.setWallpaper("custom")
            else Toast.makeText(context, "Impossible d'utiliser cette image", Toast.LENGTH_SHORT).show()
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val json = JSONObject().put("app", "libre-xperia-launcher").put("version", 1)
                .put("settings", s.exportJson(prefs)).put("layout", app.layout.exportJson())
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toString(2).toByteArray()) } }.isSuccess
            }
            Toast.makeText(context, if (ok) "Sauvegarde enregistrée" else "Échec de la sauvegarde", Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = runCatching {
                val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { input ->
                    // Une sauvegarde de disposition fait quelques Ko : on refuse au-delà de 4 Mo.
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        require(out.size() <= 4 * 1024 * 1024) { "trop gros" }
                    }
                    out.toString(Charsets.UTF_8.name())
                } } ?: error("vide")
                val o = JSONObject(text)
                require(o.optString("app") == "libre-xperia-launcher")
                s.importJson(o.getJSONObject("settings"))
                app.layout.importJson(o.getJSONObject("layout"))
            }.isSuccess
            Toast.makeText(context, if (ok) "Disposition restaurée" else "Fichier de sauvegarde invalide", Toast.LENGTH_SHORT).show()
        }
    }

    fun open(intent: Intent) = LauncherActions.safeStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    Column(
        Modifier
            .fillMaxSize()
            .background(Libre.colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 32.dp),
    ) {
        Row(Modifier.padding(start = 8.dp, top = 6.dp).clickable(onClick = onBack).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(LibreIcons.ChevronLeft, null, tint = Libre.colors.accent, modifier = Modifier.size(20.dp))
            Text("Accueil", style = Libre.type.body, color = Libre.colors.accent)
        }
        LargeTitle("Réglages du launcher")

        Spacer(Modifier.height(8.dp))
        CellGroup {
            val isHome = Permissions.isDefaultHome(context)
            CellRow(
                "Launcher par défaut", value = if (isHome) "Activé" else "Désactivé", showChevron = true,
                leading = { IconTile(LibreIcons.Grid, Color(0xFF6C5CE7)) },
                onClick = { Permissions.homeRoleIntent(context)?.takeIf { !isHome }?.let { roleLauncher.launch(it) } ?: open(Intent(Settings.ACTION_HOME_SETTINGS)) },
            )
            CellRow(
                "Mode sombre", showDivider = false, leading = { IconTile(LibreIcons.Moon, Color(0xFF3A3F4B)) },
                trailing = {
                    SegmentedControl(
                        listOf("Toujours", "Clair", "Auto"),
                        selected = when (prefs.themeMode) { ThemeMode.Dark -> 0; ThemeMode.Light -> 1; ThemeMode.System -> 2 },
                        onSelect = { i -> scope.launch { s.setThemeMode(listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)[i]) } },
                        modifier = Modifier.width(190.dp),
                    )
                },
            )
        }

        SectionHeader("Écran d'accueil")
        CellGroup {
            CellRow(
                "Grille", leading = { IconTile(LibreIcons.Grid, Color(0xFF2F7BF6)) },
                trailing = {
                    SegmentedControl(listOf("4 × 6", "5 × 6"), if (prefs.columns == 5) 1 else 0, { i -> scope.launch { s.setColumns(if (i == 1) 5 else 4) } }, Modifier.width(140.dp))
                },
            )
            CellRow(
                "Icônes", leading = { IconTile(LibreIcons.Sparkle, Color(0xFFFF9F43)) },
                trailing = {
                    SegmentedControl(IconStyle.entries.map { it.label }, prefs.iconStyle.ordinal, { i ->
                        scope.launch { s.setIconStyle(IconStyle.entries[i]); app.icons.clear() }
                    }, Modifier.width(230.dp))
                },
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Verre liquide", style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
                    Text("${(prefs.glassAlpha * 100).toInt()} %", style = Libre.type.body, color = Libre.colors.textSecondary)
                }
                Spacer(Modifier.height(8.dp))
                GlassSlider(
                    value = (prefs.glassAlpha - 0.08f) / 0.62f,
                    onValueChange = { v -> scope.launch { s.setGlassAlpha(0.08f + v * 0.62f) } },
                    trackColor = Libre.colors.fill, fillColor = Libre.colors.accent,
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
            Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            Column(Modifier.padding(16.dp)) {
                Text("Fond d'écran", style = Libre.type.body, color = Libre.colors.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Wallpapers.builtins.forEach { w ->
                        val thumb = remember(w.id) { Wallpapers.render(w, 90, 190).asImageBitmap() }
                        Image(
                            thumb, w.name, contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 64.dp, height = 136.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(2.dp, if (prefs.wallpaper == w.id) Libre.colors.accent else Color.Transparent, RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        s.setWallpaper(w.id)
                                        app.wallpapers.load(w.id)
                                        app.wallpapers.applyBuiltinToSystem(w.id)
                                    }
                                },
                        )
                    }
                    Box(
                        Modifier
                            .size(width = 64.dp, height = 136.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Libre.colors.fill)
                            .border(2.dp, if (prefs.wallpaper == "custom") Libre.colors.accent else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(LibreIcons.Gallery, null, tint = Libre.colors.textSecondary, modifier = Modifier.size(24.dp))
                            Text("Photo", style = Libre.type.caption, color = Libre.colors.textSecondary)
                        }
                    }
                }
            }
            Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            CellRow("Nouvelles apps sur l'accueil", trailing = { LibreSwitch(prefs.newAppsOnHome, { v -> scope.launch { s.setNewAppsOnHome(v) } }) })
            CellRow("Pastilles de notification", trailing = { LibreSwitch(prefs.badges, { v -> scope.launch { s.setBadges(v) } }) })
            CellRow("Afficher le bouton Rechercher", showDivider = false, trailing = { LibreSwitch(prefs.showSearchButton, { v -> scope.launch { s.setShowSearchButton(v) } }) })
        }

        SectionHeader("Gestes")
        CellGroup {
            CellRow("Balayer au centre ↓", value = prefs.swipeCenter.label, showChevron = true, onClick = { gestureDialog = "center" })
            CellRow("Coin haut droit ↓", value = prefs.swipeRight.label, showChevron = true, onClick = { gestureDialog = "right" })
            CellRow("Coin haut gauche ↓", value = prefs.swipeLeft.label, showChevron = true, onClick = { gestureDialog = "left" })
            CellRow("Pincer", value = "Réglages")
            CellRow("Balayer vers le haut", value = "Apps récentes", showDivider = false)
        }

        SectionHeader("Recherche")
        CellGroup {
            CellRow("Moteur de recherche web", value = engines.firstOrNull { it.first == prefs.searchEngine }?.second ?: "Google", showChevron = true, showDivider = false, onClick = { engineDialog = true })
        }

        SectionHeader("Écran de verrouillage")
        CellGroup {
            CellRow(
                "Couche d'écran de verrouillage",
                subtitle = "S'affiche au-dessus du verrouillage Android. Code et empreinte restent ceux du système.",
                trailing = {
                    LibreSwitch(prefs.lockScreen, { v ->
                        scope.launch {
                            s.setLockScreen(v)
                            if (v) {
                                if (!Permissions.canDrawOverlays(context)) open(Permissions.overlay(context))
                                LockScreenService.start(context)
                            } else LockScreenService.stop(context)
                        }
                    })
                },
            )
            CellRow(
                "Exclure de l'optimisation de batterie", value = if (Permissions.ignoresBatteryOptimizations(context)) "Oui" else "Non",
                showChevron = true, showDivider = false,
                onClick = { open(Permissions.batteryOptimization(context)) },
            )
        }

        SectionHeader("Autorisations")
        CellGroup {
            CellRow("Accès aux notifications", value = yesNo(Permissions.hasNotificationAccess(context)), showChevron = true, onClick = { open(Permissions.notificationAccess()) })
            CellRow("Données d'utilisation", subtitle = "Écran « Apps récentes » et suggestions", value = yesNo(Permissions.hasUsageAccess(context)), showChevron = true, onClick = {
                open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            })
            CellRow("Affichage par-dessus les autres apps", value = yesNo(Permissions.canDrawOverlays(context)), showChevron = true, onClick = { open(Permissions.overlay(context)) })
            CellRow("Modifier les paramètres système", subtitle = "Luminosité depuis le centre de contrôle", value = yesNo(Settings.System.canWrite(context)), showChevron = true, onClick = {
                open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
            })
            CellRow("Paramètres restreints", subtitle = "Infos de l'appli › ⋮ › Autoriser les paramètres restreints", showChevron = true, showDivider = false, onClick = { open(Permissions.appDetails(context)) })
        }

        SectionHeader("Sauvegarder et restaurer")
        CellGroup {
            CellRow("Exporter la disposition (JSON)", showChevron = true, onClick = { exportLauncher.launch("libre-xperia-disposition.json") })
            CellRow("Restaurer depuis un fichier", showChevron = true, showDivider = false, onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
        }

        SectionHeader("À propos")
        CellGroup {
            CellRow("Version", value = BuildConfig.VERSION_NAME)
            CellRow(
                "Revenir au launcher Xperia", subtitle = "Réglages › Applis › Applis par défaut › Appli d'écran d'accueil",
                showChevron = true, showDivider = false, onClick = { open(Intent(Settings.ACTION_HOME_SETTINGS)) },
            )
        }
    }

    gestureDialog?.let { zone ->
        val current = when (zone) { "center" -> prefs.swipeCenter; "right" -> prefs.swipeRight; else -> prefs.swipeLeft }
        ChoiceDialog(
            title = "Action du geste", options = SwipeAction.entries.map { it.label }, selected = current.ordinal,
            onPick = { i -> scope.launch { s.setSwipe(zone, SwipeAction.entries[i]) } },
            onDismiss = { gestureDialog = null },
        )
    }
    if (engineDialog) {
        ChoiceDialog(
            title = "Moteur de recherche", options = engines.map { it.second }, selected = engines.indexOfFirst { it.first == prefs.searchEngine }.coerceAtLeast(0),
            onPick = { i -> scope.launch { s.setSearchEngine(engines[i].first) } },
            onDismiss = { engineDialog = false },
        )
    }
}

private val engines = listOf("google" to "Google", "duckduckgo" to "DuckDuckGo", "qwant" to "Qwant", "ecosia" to "Ecosia", "bing" to "Bing")

private fun yesNo(b: Boolean) = if (b) "Autorisé" else "Non autorisé"
