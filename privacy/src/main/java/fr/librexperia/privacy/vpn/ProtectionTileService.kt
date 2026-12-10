package fr.librexperia.privacy.vpn

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import fr.librexperia.privacy.MainActivity
import fr.librexperia.privacy.PrivacyApp
import fr.librexperia.privacy.R
import fr.librexperia.privacy.data.ProtectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Tuile des réglages rapides : active ou coupe la protection d'un geste. */
class ProtectionTileService : TileService() {
    private var job: Job? = null

    override fun onStartListening() {
        val repo = PrivacyApp.instance.repository
        job?.cancel()
        job = CoroutineScope(Dispatchers.Main).launch {
            combine(repo.state, repo.pausedUntil) { s, p -> s to p }.collect { (s, _) -> render(s, repo.isPaused()) }
        }
    }

    override fun onStopListening() {
        job?.cancel()
        job = null
    }

    private fun render(state: ProtectionState, paused: Boolean) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_shield)
        tile.label = getString(R.string.tile_label)
        tile.state = if (state == ProtectionState.On) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            state == ProtectionState.On && paused -> getString(R.string.tile_paused)
            state == ProtectionState.On -> getString(R.string.tile_on)
            state == ProtectionState.Starting -> getString(R.string.tile_starting)
            else -> getString(R.string.tile_off)
        }
        tile.updateTile()
    }

    override fun onClick() {
        val repo = PrivacyApp.instance.repository
        if (repo.state.value == ProtectionState.On) {
            PrivacyVpnService.stop(this)
            return
        }
        // Première fois : l'autorisation VPN se donne dans l'app.
        if (VpnService.prepare(this) != null || runCatching { PrivacyVpnService.start(this) }.isFailure) {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }
}
