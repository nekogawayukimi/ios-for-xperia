package fr.librexperia.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.LayoutOps

/** Où poser un widget : une page d'accueil, ou la page « Aujourd'hui ». */
sealed interface WidgetTarget {
    data class Page(val index: Int) : WidgetTarget
    data object Today : WidgetTarget
}

/**
 * Ajout et reconfiguration des widgets : allocation, autorisation d'Android
 * (« Autoriser Libre Xperia à créer des widgets »), écran de configuration de l'app.
 * À créer dans onCreate de l'activité (les lanceurs de résultat doivent l'être tôt).
 */
class WidgetController(private val activity: ComponentActivity) {
    private val widgets = LibreLauncherApp.instance.widgets
    private val layout = LibreLauncherApp.instance.layout

    private class Pending(val id: Int, val info: AppWidgetProviderInfo, val size: WidgetSize, val target: WidgetTarget, val cols: Int, val rows: Int)
    private var pending: Pending? = null

    private val bindLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val p = pending ?: return@registerForActivityResult
        if (res.resultCode == Activity.RESULT_OK) configureOrPlace(p) else cancel(p)
    }

    /** Ajoute le widget [info] à la taille [size]. */
    fun add(info: AppWidgetProviderInfo, size: WidgetSize, target: WidgetTarget, cols: Int, rows: Int) {
        val id = widgets.allocate()
        val p = Pending(id, info, size, target, cols, rows)
        pending = p
        if (widgets.bindIfAllowed(id, info.provider)) {
            configureOrPlace(p)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            runCatching { bindLauncher.launch(intent) }.onFailure { cancel(p) }
        }
    }

    private fun configureOrPlace(p: Pending) {
        if (widgets.needsConfiguration(p.info)) {
            val started = runCatching {
                widgets.host.startAppWidgetConfigureActivityForResult(activity, p.id, 0, REQUEST_CONFIGURE, null)
            }.isSuccess
            if (started) return
        }
        place(p)
    }

    private fun place(p: Pending) {
        pending = null
        val item = widgets.newItem(p.id, p.info, p.size)
        layout.update { l ->
            when (val t = p.target) {
                is WidgetTarget.Page -> LayoutOps.addWidget(l, item, t.index, p.cols, p.rows)
                WidgetTarget.Today -> LayoutOps.addTodayWidget(l, item)
            }
        }
    }

    private fun cancel(p: Pending) {
        pending = null
        widgets.delete(p.id)
    }

    /** Rouvre l'écran de réglage d'un widget déjà posé (« Modifier le widget »). */
    fun reconfigure(item: HomeItem.Widget) {
        runCatching {
            widgets.host.startAppWidgetConfigureActivityForResult(activity, item.appWidgetId, 0, REQUEST_RECONFIGURE, null)
        }.onFailure { Toast.makeText(activity, "Ce widget n'a pas de réglages", Toast.LENGTH_SHORT).show() }
    }

    /** À appeler depuis onActivityResult de l'activité. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode == REQUEST_RECONFIGURE) return true
        if (requestCode != REQUEST_CONFIGURE) return false
        val p = pending ?: return true
        if (resultCode == Activity.RESULT_OK) place(p) else cancel(p)
        return true
    }

    companion object {
        private const val REQUEST_CONFIGURE = 0x5701
        private const val REQUEST_RECONFIGURE = 0x5702
    }
}
