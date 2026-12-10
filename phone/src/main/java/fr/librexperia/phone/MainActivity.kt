package fr.librexperia.phone

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import fr.librexperia.design.LibreTheme
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.GsmCodes
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.PhoneHome
import fr.librexperia.phone.ui.Tab
import kotlinx.coroutines.launch

/** App Téléphone : onglets, intentions DIAL/CALL et demande du rôle d'app d'appel par défaut. */
class MainActivity : ComponentActivity() {
    private var tab by mutableStateOf(Tab.Keypad)
    private var dialNumber by mutableStateOf("")
    private var addCallMode by mutableStateOf(false)
    private var isDefaultDialer by mutableStateOf(false)
    private var isScreening by mutableStateOf(false)
    /** Incrémenté pour que les listes se rechargent au retour dans l'app. */
    private var refreshTick by mutableIntStateOf(0)
    /** Incrémenté pour ouvrir les réglages (raccourci de l'icône, infos de l'app). */
    private var openSettings by mutableIntStateOf(0)

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshRoles()
        if (isDefaultDialer) requestMissingPermissions()
    }
    private val screeningLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshRoles()
    }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshTick++
        if (isDefaultDialer && !isScreening) requestScreeningRole()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = PhoneApp.instance
        refreshRoles()
        // Pas de nouvel appel quand l'activité est recréée ou rouverte depuis les récents
        // (Android redonne alors l'intention d'origine).
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handleIntent(intent)
        setContent {
            val prefs by app.settings.prefs.collectAsState(initial = PhonePrefs())
            LibreTheme(prefs.themeMode) {
                PhoneHome(
                    prefs = prefs,
                    tab = tab,
                    onTab = { tab = it; if (it != Tab.Keypad) addCallMode = false },
                    dialNumber = dialNumber,
                    onDialNumber = { dialNumber = it },
                    addCallMode = addCallMode,
                    isDefaultDialer = isDefaultDialer,
                    isScreening = isScreening,
                    refreshTick = refreshTick,
                    onRequestDialerRole = { requestDialerRole() },
                    onRequestScreeningRole = { requestScreeningRole() },
                    onRequestPermissions = { requestMissingPermissions() },
                    onCallPlaced = { addCallMode = false },
                    openSettings = openSettings,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshRoles()
        refreshTick++
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val number = intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart.orEmpty()
        when (intent.action) {
            Intent.ACTION_DIAL, Intent.ACTION_VIEW -> {
                if (intent.type == "vnd.android.cursor.dir/calls") {
                    tab = Tab.Recents
                } else {
                    tab = Tab.Keypad
                    if (number.isNotEmpty()) dialNumber = number
                }
            }
            // Appel direct seulement via l'alias protégé par CALL_PHONE ; un ACTION_CALL envoyé
            // explicitement à MainActivity (par une app sans ce droit) ne fait que remplir le clavier.
            Intent.ACTION_CALL -> if (intent.component?.className != CALL_ALIAS) {
                tab = Tab.Keypad
                if (number.isNotEmpty()) dialNumber = number
            } else {
                if (number.isNotEmpty()) {
                    if (GsmCodes.isServiceCode(number)) CallActions.sendServiceCode(this, number)
                    else CallActions.placeCall(this, number)
                }
            }
            ACTION_SETTINGS, Intent.ACTION_APPLICATION_PREFERENCES -> openSettings++
            ACTION_ADD_CALL -> {
                tab = Tab.Keypad
                dialNumber = ""
                addCallMode = true
            }
        }
    }

    private fun refreshRoles() {
        val rm = getSystemService(RoleManager::class.java)
        isDefaultDialer = rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        isScreening = rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    }

    private fun requestDialerRole() {
        val rm = getSystemService(RoleManager::class.java) ?: return
        if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        } else {
            // Repli : ancien écran « app par défaut » de Telecom.
            runCatching {
                startActivity(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName))
            }
        }
    }

    private fun requestScreeningRole() {
        val rm = getSystemService(RoleManager::class.java) ?: return
        if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            screeningLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        }
    }

    private fun requestMissingPermissions() {
        val wanted = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.POST_NOTIFICATIONS,
        ).filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
        else if (isDefaultDialer && !isScreening) requestScreeningRole()
        lifecycleScope.launch { PhoneApp.instance.settings.setOnboardingDone() }
    }

    companion object {
        const val ACTION_ADD_CALL = "fr.librexperia.phone.ADD_CALL"
        const val ACTION_SETTINGS = "fr.librexperia.phone.SETTINGS"
        /** Alias exporté protégé par CALL_PHONE (voir le manifeste). */
        const val CALL_ALIAS = "fr.librexperia.phone.CallAlias"
    }
}
