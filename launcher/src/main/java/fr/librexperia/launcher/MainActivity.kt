package fr.librexperia.launcher

import android.content.Intent
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import fr.librexperia.design.LibreTheme
import fr.librexperia.launcher.lock.LockScreenService
import fr.librexperia.launcher.settings.OnboardingScreen
import fr.librexperia.launcher.settings.SettingsActivity
import fr.librexperia.launcher.ui.HomeEvent
import fr.librexperia.launcher.ui.HomeScreen
import fr.librexperia.launcher.ui.HomeState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Écran d'accueil (rôle HOME). */
class MainActivity : ComponentActivity() {
    private val events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 8)
    private var stopped = false
    private lateinit var widgetController: fr.librexperia.launcher.widgets.WidgetController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = LibreLauncherApp.instance
        widgetController = fr.librexperia.launcher.widgets.WidgetController(this)
        // Libère les widgets alloués mais jamais posés (ajout interrompu).
        lifecycleScope.launch {
            kotlinx.coroutines.delay(3000)
            if (app.layout.readCleanly) app.widgets.deleteOrphans(app.layout.layout.value.widgetIds())
        }
        setContent {
            val prefs by app.settings.snapshot.collectAsState(initial = null)
            val state = remember { HomeState() }
            val p = prefs
            if (p == null) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else {
                LibreTheme(p.themeMode) {
                    if (!p.onboardingDone) {
                        OnboardingScreen(onDone = { lifecycleScope.launch { app.settings.setOnboardingDone(true) } })
                    } else {
                        HomeScreen(p, state, events, widgetController, openSettings = {
                            startActivity(Intent(this, SettingsActivity::class.java))
                        })
                    }
                    LaunchedEffect(p.lockScreen) {
                        if (p.lockScreen) LockScreenService.start(this@MainActivity) else LockScreenService.stop(this@MainActivity)
                    }
                }
            }
        }
    }

    /** Masque la barre d'état d'Android sur l'accueil : elle réapparaît en balayant depuis le haut. */
    private fun hideSystemStatusBar() {
        window.insetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.statusBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemStatusBar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            events.tryEmit(HomeEvent.HomePressed)
        }
    }

    override fun onStart() {
        super.onStart()
        LibreLauncherApp.instance.widgets.startListening()
    }

    @Deprecated("Requis par AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgetController.onActivityResult(requestCode, resultCode)) {
            @Suppress("DEPRECATION")
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onStop() {
        super.onStop()
        LibreLauncherApp.instance.widgets.stopListening()
        stopped = true
    }

    override fun onResume() {
        super.onResume()
        if (stopped) {
            stopped = false
            events.tryEmit(HomeEvent.ReturnedFromApp)
        }
        lifecycleScope.launch {
            val p = LibreLauncherApp.instance.settings.snapshot.first()
            if (p.lockScreen) LockScreenService.start(this@MainActivity)
        }
    }
}
