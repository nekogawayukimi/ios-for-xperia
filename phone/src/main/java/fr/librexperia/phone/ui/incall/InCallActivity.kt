package fr.librexperia.phone.ui.incall

import android.app.KeyguardManager
import android.os.Bundle
import android.os.PowerManager
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.telecom.CallManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Écran d'appel : entrant, en cours, double appel, deux appels, transfert.
 * S'affiche au-dessus de l'écran verrouillé ; capteur de proximité pendant les appels à l'oreille.
 */
class InCallActivity : ComponentActivity() {
    private var proximity: PowerManager.WakeLock? = null
    private var locked by mutableStateOf(false)
    private var hasCamera by mutableStateOf(false)
    private val cameraLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        hasCamera = it
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "librexperia:proximity")
        }
        val app = PhoneApp.instance
        setContent {
            val prefs by app.settings.prefs.collectAsState(initial = PhonePrefs())
            LibreTheme(ThemeMode.Dark) {
                InCallRoot(
                    prefs = prefs,
                    locked = locked,
                    onUnlockRequest = { requestUnlock() },
                    onFinish = { finishAndRemoveTask() },
                    hasCamera = hasCamera,
                    onNeedCamera = { cameraLauncher.launch(android.Manifest.permission.CAMERA) },
                )
            }
            LaunchedEffect(Unit) {
                // Ferme l'écran peu après la fin du dernier appel.
                CallManager.calls.collect { calls ->
                    if (calls.isEmpty()) {
                        delay(1300)
                        if (CallManager.calls.value.isEmpty()) {
                            CallManager.clearLastEnded()
                            finishAndRemoveTask()
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CallManager.calls.combine(CallManager.audio) { calls, audio -> calls to audio }.collect { (calls, audio) ->
                    val earpiece = audio.route == CallAudioState.ROUTE_EARPIECE
                    val talking = calls.any { it.isActive || it.isDialing || it.isHolding } && calls.none { it.isRinging }
                    setProximity(earpiece && talking)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        hasCamera = checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    override fun onStop() {
        super.onStop()
        setProximity(false)
    }

    override fun onDestroy() {
        setProximity(false)
        super.onDestroy()
    }

    private fun setProximity(on: Boolean) {
        val wl = proximity ?: return
        if (on && !wl.isHeld) wl.acquire(3 * 60 * 60 * 1000L)
        if (!on && wl.isHeld) wl.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    /** Demande le déverrouillage (code ou empreinte du système) pour ouvrir l'app ou un contact. */
    private fun requestUnlock() {
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { locked = false }
        })
    }
}
