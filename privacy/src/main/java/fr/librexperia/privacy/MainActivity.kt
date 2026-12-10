package fr.librexperia.privacy

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.ui.PrivacyRoot
import fr.librexperia.privacy.vpn.PrivacyVpnService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = PrivacyApp.instance
        setContent {
            val mode by app.settings.themeMode.collectAsState(initial = ThemeMode.Dark)
            val scope = rememberCoroutineScope()
            val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                if (r.resultCode == Activity.RESULT_OK) {
                    PrivacyVpnService.start(this)
                } else {
                    app.repository.setState(ProtectionState.Error("Autorisation VPN refusée : la protection ne peut pas filtrer."))
                }
            }
            LibreTheme(mode) {
                PrivacyRoot(
                    repo = app.repository,
                    themeMode = mode,
                    onThemeMode = { m -> scope.launch { app.settings.setThemeMode(m) } },
                    onToggle = { on ->
                        if (on) {
                            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            val consent = VpnService.prepare(this)
                            if (consent != null) vpnConsent.launch(consent) else PrivacyVpnService.start(this)
                        } else {
                            PrivacyVpnService.stop(this)
                        }
                    },
                )
            }
        }
    }
}
