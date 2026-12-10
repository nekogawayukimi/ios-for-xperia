@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.librexperia.data.QuickMath
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.IconTile
import fr.librexperia.design.SearchField
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppEntry
import fr.librexperia.launcher.data.LauncherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Raccourci vers un écran de réglages Android. */
data class SettingShortcut(val label: String, val keywords: String, val action: String, val icon: ImageVector, val color: Color)

val androidSettings = listOf(
    SettingShortcut("Wi-Fi", "wifi internet réseau", Settings.ACTION_WIFI_SETTINGS, LibreIcons.Wifi, Color(0xFF2F7BF6)),
    SettingShortcut("Bluetooth", "bluetooth casque écouteurs", Settings.ACTION_BLUETOOTH_SETTINGS, LibreIcons.Bluetooth, Color(0xFF2F7BF6)),
    SettingShortcut("Réseau mobile", "données cellulaire 4g 5g sim opérateur", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, LibreIcons.Cellular, Color(0xFF34C77B)),
    SettingShortcut("Mode avion", "avion", Settings.ACTION_AIRPLANE_MODE_SETTINGS, LibreIcons.Airplane, Color(0xFFFF9F43)),
    SettingShortcut("Affichage et luminosité", "écran luminosité affichage sombre", Settings.ACTION_DISPLAY_SETTINGS, LibreIcons.Sun, Color(0xFF2F7BF6)),
    SettingShortcut("Sons et vibrations", "son sonnerie volume vibreur", Settings.ACTION_SOUND_SETTINGS, LibreIcons.Volume, Color(0xFFEB3B3B)),
    SettingShortcut("Notifications", "notifications alertes", Settings.ACTION_APP_NOTIFICATION_SETTINGS, LibreIcons.Bell, Color(0xFFEB3B3B)),
    SettingShortcut("Ne pas déranger", "ne pas déranger concentration silence", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, LibreIcons.Moon, Color(0xFF6C5CE7)),
    SettingShortcut("Batterie", "batterie autonomie", Intent.ACTION_POWER_USAGE_SUMMARY, LibreIcons.Battery, Color(0xFF34C77B)),
    SettingShortcut("Mode économie d'énergie", "économie énergie batterie", Settings.ACTION_BATTERY_SAVER_SETTINGS, LibreIcons.Leaf, Color(0xFF34C77B)),
    SettingShortcut("Stockage", "stockage mémoire espace", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, LibreIcons.Folder, Color(0xFF8E96A6)),
    SettingShortcut("Applications", "applis applications", Settings.ACTION_APPLICATION_SETTINGS, LibreIcons.Grid, Color(0xFF8E96A6)),
    SettingShortcut("Applis par défaut", "défaut launcher accueil sms téléphone", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, LibreIcons.Grid, Color(0xFF8E96A6)),
    SettingShortcut("Localisation", "position gps localisation", Settings.ACTION_LOCATION_SOURCE_SETTINGS, LibreIcons.Pin, Color(0xFF2F7BF6)),
    SettingShortcut("Sécurité", "sécurité verrouillage empreinte code", Settings.ACTION_SECURITY_SETTINGS, LibreIcons.Lock, Color(0xFF8E96A6)),
    SettingShortcut("Confidentialité", "confidentialité autorisations", Settings.ACTION_PRIVACY_SETTINGS, LibreIcons.Lock, Color(0xFF2F7BF6)),
    SettingShortcut("Accessibilité", "accessibilité animations", Settings.ACTION_ACCESSIBILITY_SETTINGS, LibreIcons.Person, Color(0xFF2F7BF6)),
    SettingShortcut("Date et heure", "date heure fuseau", Settings.ACTION_DATE_SETTINGS, LibreIcons.Clock, Color(0xFF8E96A6)),
    SettingShortcut("Langues", "langue clavier", Settings.ACTION_LOCALE_SETTINGS, LibreIcons.Globe, Color(0xFF8E96A6)),
    SettingShortcut("Comptes", "comptes google synchronisation", Settings.ACTION_SYNC_SETTINGS, LibreIcons.Person, Color(0xFF8E96A6)),
    SettingShortcut("À propos du téléphone", "à propos version android modèle", Settings.ACTION_DEVICE_INFO_SETTINGS, LibreIcons.Info, Color(0xFF8E96A6)),
)

data class ContactHit(val name: String, val lookupUri: Uri)

fun searchContacts(context: Context, q: String, limit: Int = 4): List<ContactHit> {
    if (q.isBlank() || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
    val proj = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
    return runCatching {
        context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext() && size < limit) {
                    add(ContactHit(c.getString(2) ?: "", ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}

/** Recherche « Rechercher ou demander » : apps, contacts, réglages, calculs, web, assistant. */
@Composable
fun SearchOverlay(prefs: LauncherPrefs, entries: List<AppEntry>, progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    var contacts by remember { mutableStateOf<List<ContactHit>>(emptyList()) }
    var contactsGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contactsGranted = it }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query, contactsGranted) {
        contacts = withContext(Dispatchers.IO) { searchContacts(context, query.trim()) }
    }
    var filesGranted by remember { mutableStateOf(fr.librexperia.launcher.data.FileSearch.hasAccess(context)) }
    val askFiles = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        filesGranted = fr.librexperia.launcher.data.FileSearch.hasAccess(context)
    }
    var files by remember { mutableStateOf<List<fr.librexperia.launcher.data.FileHit>>(emptyList()) }
    LaunchedEffect(query, filesGranted) {
        // Petite attente : on ne lance la recherche de fichiers qu'une fois la frappe posée.
        kotlinx.coroutines.delay(120)
        val q = query.trim()
        files = withContext(Dispatchers.IO) { fr.librexperia.launcher.data.FileSearch.search(context, q, if (q.isEmpty()) 4 else 5) }
    }
    fun openFile(f: fr.librexperia.launcher.data.FileHit) {
        onClose()
        LauncherActions.safeStart(
            context,
            Intent(Intent.ACTION_VIEW).setDataAndType(f.uri, f.mime)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }
    @Composable
    fun FilesCard(title: String) {
        ResultCard(title) {
            files.forEach { f ->
                val (icon, color) = when (f.kind) {
                    fr.librexperia.launcher.data.FileHit.Kind.Image -> LibreIcons.Gallery to Color(0xFFFF9F43)
                    fr.librexperia.launcher.data.FileHit.Kind.Video -> LibreIcons.Video to Color(0xFFE8484C)
                    fr.librexperia.launcher.data.FileHit.Kind.Audio -> LibreIcons.Music to Color(0xFFB46CF0)
                    fr.librexperia.launcher.data.FileHit.Kind.Other -> LibreIcons.Folder to Color(0xFF5B9DFF)
                }
                ResultRow(title = f.name, subtitle = relativeTime(f.modified), leading = { IconTile(icon, color) }) { openFile(f) }
            }
        }
    }

    val q = normalized(query.trim())
    val appHits = remember(q, entries) {
        if (q.isEmpty()) emptyList()
        else entries.filter { normalized(it.label).contains(q) }
            .sortedBy { val n = normalized(it.label); if (n.startsWith(q)) 0 else if (n.split(' ').any { w -> w.startsWith(q) }) 1 else 2 }
            .take(8)
    }
    val settingHits = remember(q) {
        if (q.length < 2) emptyList() else androidSettings.filter { normalized(it.label).contains(q) || normalized(it.keywords).contains(q) }.take(4)
    }
    val calc = remember(query) {
        fr.librexperia.launcher.data.UnitConvert.convert(query) ?: QuickMath.evaluateOrNull(query)?.let { QuickMath.format(it) }?.let { "= $it" }
    }
    val suggestions = remember(entries, prefs.launchCounts) { libraryGroups(entries, prefs).first().apps.take(4) }

    fun launch(e: AppEntry) {
        onClose()
        LauncherActions.launch(context, e.key, view, null)
        scope.launch { LibreLauncherApp.instance.settings.recordLaunch(e.key) }
    }

    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.5f, closeOnTap = false) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).windowInsetsPadding(WindowInsets.ime)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Rechercher ou demander",
                    glassStyle = GlassStyle.onWallpaper(0.2f),
                    contentColor = Color.White,
                    placeholderColor = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                Text("Annuler", style = Libre.type.body, color = Color.White, modifier = Modifier.padding(start = 12.dp).clickable(onClick = onClose))
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (q.isEmpty()) {
                    item {
                        ResultCard("Suggestions d'apps") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                suggestions.forEach { e ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { launch(e) }) {
                                        AppIconImage(e.key, 56.dp, prefs)
                                        Text(e.label, style = Libre.type.caption, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp).padding(top = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (files.isNotEmpty()) item { FilesCard("Fichiers récents") }
                    if (!filesGranted) {
                        item {
                            ResultCard("Fichiers") {
                                ResultRow(
                                    title = "Rechercher aussi dans les fichiers",
                                    subtitle = "Autoriser l'accès aux photos, vidéos et musique",
                                    leading = { IconTile(LibreIcons.Folder, Color(0xFF5B9DFF)) },
                                ) { askFiles.launch(fr.librexperia.launcher.data.FileSearch.permissions) }
                            }
                        }
                    }
                    if (!contactsGranted) {
                        item {
                            ResultCard("Contacts") {
                                ResultRow(
                                    title = "Rechercher aussi dans les contacts",
                                    subtitle = "Autoriser l'accès aux contacts",
                                    leading = { IconTile(LibreIcons.Person, Color(0xFF8E96A6)) },
                                ) { askContacts.launch(Manifest.permission.READ_CONTACTS) }
                            }
                        }
                    }
                } else {
                    calc?.let { result ->
                        item {
                            ResultCard("Calcul") {
                                ResultRow(title = result, subtitle = query.trim(), leading = { IconTile(LibreIcons.Calculator, Color(0xFFFF9F43)) }) {
                                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Résultat", result))
                                }
                            }
                        }
                    }
                    appHits.firstOrNull()?.let { best ->
                        item {
                            ResultCard("Meilleur résultat") {
                                ResultRow(title = best.label, subtitle = "Application", leading = { AppIconImage(best.key, 44.dp, prefs) }) { launch(best) }
                            }
                        }
                    }
                    if (appHits.size > 1) {
                        item {
                            ResultCard("Apps") {
                                appHits.drop(1).forEach { e ->
                                    ResultRow(title = e.label, subtitle = null, leading = { AppIconImage(e.key, 36.dp, prefs) }) { launch(e) }
                                }
                            }
                        }
                    }
                    if (contacts.isNotEmpty()) {
                        item {
                            ResultCard("Contacts") {
                                contacts.forEach { c ->
                                    ResultRow(title = c.name, subtitle = "Contact", leading = { Initials(c.name) }) {
                                        onClose()
                                        LauncherActions.safeStart(context, Intent(Intent.ACTION_VIEW, c.lookupUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            }
                        }
                    }
                    if (files.isNotEmpty()) item { FilesCard("Fichiers") }
                    if (settingHits.isNotEmpty()) {
                        item {
                            ResultCard("Réglages Android") {
                                settingHits.forEach { s ->
                                    ResultRow(title = s.label, subtitle = null, leading = { IconTile(s.icon, s.color) }) {
                                        onClose()
                                        LauncherActions.openSettingsPanel(context, s.action)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        ResultCard("Demander") {
                            ResultRow(
                                title = "« ${query.trim()} »",
                                subtitle = "Réponse de l'assistant du téléphone",
                                leading = { IconTile(LibreIcons.Sparkle, Color(0xFF6C5CE7)) },
                            ) { onClose(); LauncherActions.ask(context, query.trim()) }
                        }
                    }
                    item {
                        ResultCard("Web") {
                            ResultRow(title = query.trim(), subtitle = "Rechercher sur le web", leading = { IconTile(LibreIcons.Globe, Color(0xFF2F7BF6)) }) {
                                onClose(); LauncherActions.webSearch(context, query.trim(), prefs.searchEngine)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResultCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = Libre.type.headline, color = Color.White, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), GlassStyle.onWallpaper(0.14f)).padding(vertical = 6.dp, horizontal = 4.dp)) { content() }
    }
}

@Composable
fun ResultRow(title: String, subtitle: String?, leading: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = Libre.type.body, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Initials(name: String, size: androidx.compose.ui.unit.Dp = 36.dp) {
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Box(
        Modifier.size(size).clip(CircleShape).background(
            androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFA3ABBB), Color(0xFF5C6474))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = Libre.type.bodyStrong, color = Color.White)
    }
}
