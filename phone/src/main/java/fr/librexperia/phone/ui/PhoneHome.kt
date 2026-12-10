package fr.librexperia.phone.ui

import fr.librexperia.design.LibreBottomBarLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.data.RecentGroup
import fr.librexperia.phone.logic.BlockRule
import fr.librexperia.phone.ui.settings.BlockedCallsScreen
import fr.librexperia.phone.ui.settings.BlockingScreen
import fr.librexperia.phone.ui.settings.ForwardingScreen
import fr.librexperia.phone.ui.settings.QuickRepliesScreen
import fr.librexperia.phone.ui.settings.RingtonesScreen
import fr.librexperia.phone.ui.settings.RuleEditScreen
import fr.librexperia.phone.ui.settings.SettingsScreen
import fr.librexperia.phone.ui.tabs.ContactsTab
import fr.librexperia.phone.ui.tabs.FavoritesTab
import fr.librexperia.phone.ui.tabs.KeypadTab
import fr.librexperia.phone.ui.tabs.RecentDetailScreen
import fr.librexperia.phone.ui.tabs.RecentsTab
import fr.librexperia.phone.ui.tabs.VoicemailTab

enum class Tab(val label: String) { Favorites("Favoris"), Recents("Récents"), Contacts("Contacts"), Keypad("Clavier"), Voicemail("Messagerie") }

/** Écrans empilés au-dessus des onglets. */
sealed interface Route {
    data object Settings : Route
    data object Blocking : Route
    data class RuleEdit(val rule: BlockRule?) : Route
    data object BlockedCalls : Route
    data object Forwarding : Route
    data object Ringtones : Route
    data object QuickReplies : Route
    data class RecentDetail(val group: RecentGroup) : Route
}

/** Navigation simple partagée par les écrans de l'app. */
class Nav {
    val stack = mutableStateListOf<Route>()
    fun push(r: Route) { stack.add(r) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
}

@Composable
fun PhoneHome(
    prefs: PhonePrefs,
    tab: Tab,
    onTab: (Tab) -> Unit,
    dialNumber: String,
    onDialNumber: (String) -> Unit,
    addCallMode: Boolean,
    isDefaultDialer: Boolean,
    isScreening: Boolean,
    refreshTick: Int,
    onRequestDialerRole: () -> Unit,
    onRequestScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onCallPlaced: () -> Unit,
    openSettings: Int = 0,
) {
    val nav = remember { Nav() }
    androidx.compose.runtime.LaunchedEffect(openSettings) {
        if (openSettings > 0 && nav.stack.lastOrNull() != Route.Settings) {
            nav.stack.clear()
            nav.push(Route.Settings)
        }
    }
    var missedBadge by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(refreshTick, tab) {
        if (tab != Tab.Recents) missedBadge = fr.librexperia.phone.PhoneApp.instance.callLog.countNewMissed()
    }
    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.pop() }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        val top = nav.stack.size to nav.stack.lastOrNull()
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                if (targetState.first > initialState.first) {
                    slideInHorizontally(tween(260)) { it } togetherWith fadeOut(tween(200))
                } else {
                    fadeIn(tween(200)) togetherWith slideOutHorizontally(tween(260)) { it }
                }
            },
            label = "nav",
        ) { (_, route) ->
            when (route) {
                null -> TabsContent(
                    prefs, tab, onTab, dialNumber, onDialNumber, addCallMode, isDefaultDialer, refreshTick,
                    nav, onRequestDialerRole, onRequestPermissions, onCallPlaced,
                    onMissedCount = { missedBadge = it }, missedBadge = missedBadge,
                )
                Route.Settings -> SettingsScreen(prefs, nav, isScreening, onRequestScreeningRole)
                Route.Blocking -> BlockingScreen(prefs, nav, isScreening, onRequestScreeningRole)
                is Route.RuleEdit -> RuleEditScreen(route.rule, nav)
                Route.BlockedCalls -> BlockedCallsScreen(nav)
                Route.Forwarding -> ForwardingScreen(prefs, nav)
                Route.Ringtones -> RingtonesScreen(nav)
                Route.QuickReplies -> QuickRepliesScreen(prefs, nav)
                is Route.RecentDetail -> RecentDetailScreen(route.group, nav)
            }
        }
    }
}

@Composable
private fun TabsContent(
    prefs: PhonePrefs,
    tab: Tab,
    onTab: (Tab) -> Unit,
    dialNumber: String,
    onDialNumber: (String) -> Unit,
    addCallMode: Boolean,
    isDefaultDialer: Boolean,
    refreshTick: Int,
    nav: Nav,
    onRequestDialerRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onCallPlaced: () -> Unit,
    onMissedCount: (Int) -> Unit,
    missedBadge: Int,
) {
    // Le contenu s'arrête au-dessus de la barre d'onglets (mesurée, barre de navigation comprise) : rien ne passe dessous.
    LibreBottomBarLayout(
        bottomBar = {
            FloatingTabBar(
                items = listOf(
                    TabItem(Tab.Favorites.label, PhoneIcons.StarFilled),
                    TabItem(Tab.Recents.label, PhoneIcons.Recents, badge = missedBadge),
                    TabItem(Tab.Contacts.label, PhoneIcons.Contacts),
                    TabItem(Tab.Keypad.label, PhoneIcons.Keypad),
                    TabItem(Tab.Voicemail.label, PhoneIcons.Voicemail),
                ),
                selected = tab.ordinal,
                onSelect = { onTab(Tab.entries[it]) },
            )
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            val context = androidx.compose.ui.platform.LocalContext.current
            // Android 14 : sans l'autorisation « plein écran », un appel reçu écran éteint ne s'affiche pas.
            val fullScreenOk = androidx.compose.runtime.remember(refreshTick) {
                android.os.Build.VERSION.SDK_INT < 34 ||
                    context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
            }
            if (!isDefaultDialer) {
                DefaultDialerBanner(onRequestDialerRole)
            } else if (!fullScreenOk) {
                DefaultDialerBanner(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    android.net.Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    },
                    title = "Appels écran éteint",
                    text = "Autorisez l'affichage plein écran pour répondre quand le téléphone est verrouillé.",
                    button = "Autoriser",
                )
            }
            Box(Modifier.weight(1f).clipToBounds()) {
                when (tab) {
                    Tab.Favorites -> FavoritesTab(refreshTick, nav)
                    Tab.Recents -> RecentsTab(refreshTick, nav, onMissedCount)
                    Tab.Contacts -> ContactsTab(refreshTick, nav)
                    Tab.Keypad -> KeypadTab(prefs, dialNumber, onDialNumber, addCallMode, nav, onCallPlaced)
                    Tab.Voicemail -> VoicemailTab(refreshTick, nav)
                }
            }
        }
    }
    if (isDefaultDialer && !prefs.onboardingDone) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onRequestPermissions() }
    }
}

@Composable
private fun DefaultDialerBanner(
    onClick: () -> Unit,
    title: String = "App d'appel par défaut",
    text: String = "Nécessaire pour recevoir et passer les appels avec Libre Xperia.",
    button: String = "Activer",
) {
    Row(
        Modifier
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Libre.colors.accent)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = Libre.type.bodyStrong)
            Text(text, color = Color.White.copy(alpha = 0.85f), style = Libre.type.footnote)
        }
        fr.librexperia.design.GlassPillButton(button, onClick = onClick, icon = LibreIcons.Check)
    }
}
