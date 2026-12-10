package fr.librexperia.files

import android.app.Activity
import android.content.ClipData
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
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.ui.FilesRoot
import fr.librexperia.files.ui.PermissionScreen

/** Gestionnaire de fichiers Libre Xperia (onglets Récents, Partagés, Parcourir). */
open class MainActivity : ComponentActivity() {
    protected val vm: FilesViewModel by viewModels()

    private fun hasAccess() = Environment.isExternalStorageManager()

    /** Mode choix de fichier pour une autre app ; null en usage normal. */
    protected open fun pickMode(intent: Intent?): PickMode? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        vm.pick = pickMode(intent)
        vm.onPicked = { items -> deliver(items) }
        vm.onPickCancelled = { setResult(Activity.RESULT_CANCELED); finish() }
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

    override fun onDestroy() {
        vm.onPicked = null
        vm.onPickCancelled = null
        super.onDestroy()
    }

    /** Renvoie les fichiers choisis à l'app appelante, en lecture seule et temporairement. */
    private fun deliver(items: List<FileItem>) {
        val uris = items.map { vm.repo.uri(it.file) }
        val result = Intent().apply {
            data = uris.first()
            if (uris.size > 1) {
                clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        setResult(Activity.RESULT_OK, result)
        finish()
    }

    private fun requestAccess() {
        val specific = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        runCatching { startActivity(specific) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }
}

/** « Choisir un fichier » depuis une autre app (pièce jointe, import…). */
class PickActivity : MainActivity() {
    override fun pickMode(intent: Intent?): PickMode {
        val types = buildList {
            intent?.type?.let { add(it) }
            intent?.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.let { addAll(it) }
        }.distinct()
        return PickMode(types, intent?.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) == true)
    }
}
