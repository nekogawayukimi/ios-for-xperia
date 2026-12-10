package fr.librexperia.files

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.ui.FilesRoot
import fr.librexperia.files.ui.PermissionScreen

/** Gestionnaire de fichiers Libre Xperia (onglets Récents, Partagés, Parcourir). */
class MainActivity : ComponentActivity() {
    private val vm: FilesViewModel by viewModels()

    private fun hasAccess() = Environment.isExternalStorageManager()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            val theme by vm.settings.themeMode.collectAsState(initial = ThemeMode.Dark)
            val prefs by vm.prefs.snapshot.collectAsState(initial = FilesPrefsSnapshot())
            var granted by remember { mutableStateOf(hasAccess()) }
            LifecycleResumeEffect(Unit) {
                granted = hasAccess()
                vm.bump()
                onPauseOrDispose { }
            }
            LibreTheme(theme) {
                if (granted) FilesRoot(vm, prefs, theme) else PermissionScreen(onGrant = ::requestAccess)
            }
        }
    }

    private fun requestAccess() {
        val specific = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        runCatching { startActivity(specific) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }
}
