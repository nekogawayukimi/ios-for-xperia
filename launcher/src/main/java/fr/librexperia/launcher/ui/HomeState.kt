package fr.librexperia.launcher.ui

import android.graphics.Rect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.HomeItem

enum class Overlay { None, Search, ControlCenter, Notifications, Customize, WidgetPicker, Recents }

/** Menu contextuel ouvert par un appui long sur une icône. */
data class ContextMenuRequest(
    val item: HomeItem,
    val bounds: ComposeRect,
    val inDock: Boolean,
    val fromLibrary: Boolean = false,
    val fromToday: Boolean = false,
)

/** Numéro de page donné aux widgets de « Aujourd'hui » (hors grille). */
const val TODAY_PAGE = -2

/** Ouverture d'une app depuis une icône (bornes de l'icône dans la fenêtre). */
data class LaunchRecord(val id: String, val key: AppKey, val bounds: ComposeRect)

/** Glisser-déposer d'une icône en mode édition. */
@Stable
class DragState(
    val item: HomeItem,
    val fromDock: Boolean,
    val sourcePage: Int,
    val iconSize: Float,
    start: Offset,
    val grab: Offset,
    /** Taille de l'aperçu soulevé (celle de l'icône, ou du widget). */
    val width: Float = iconSize,
    val height: Float = iconSize,
) {
    /** Position du doigt dans la fenêtre. */
    var finger by mutableStateOf(start)
    /** Page d'accueil visée (index dans la disposition) et place d'insertion. */
    var targetPage by mutableIntStateOf(sourcePage)
    var targetIndex by mutableIntStateOf(-1)
    var targetDock by mutableIntStateOf(-1)
    /** Élément survolé en son centre : un dépôt crée ou remplit un dossier. */
    var folderTarget by mutableStateOf<String?>(null)
}

@Stable
class HomeState {
    var editMode by mutableStateOf(false)
    var overlay by mutableStateOf(Overlay.None)
    var openFolderId by mutableStateOf<String?>(null)
    var libraryFolder by mutableStateOf<String?>(null)
    var contextMenu by mutableStateOf<ContextMenuRequest?>(null)
    var drag by mutableStateOf<DragState?>(null)
    var pendingRemoval by mutableStateOf<HomeItem?>(null)

    /** Dernière app ouverte depuis une icône : sert au zoom inverse au retour. */
    var lastLaunch by mutableStateOf<LaunchRecord?>(null)
    /** Incrémenté à chaque ouverture d'app : déclenche le zoom de l'accueil. */
    var launchTick by mutableIntStateOf(0)
    /** Icône vers laquelle l'app se referme (masquée le temps de l'animation). */
    var zoomBack by mutableStateOf<LaunchRecord?>(null)

    fun recordLaunch(id: String, key: AppKey) {
        val b = iconBounds[id] ?: return
        lastLaunch = LaunchRecord(id, key, b)
        launchTick++
    }

    /** L'app n'a pas pu s'ouvrir : l'accueil revient à 100 %. */
    fun cancelLaunch() {
        if (lastLaunch == null) return
        lastLaunch = null
        launchTick++
    }

    /** Widget d'« Aujourd'hui » en cours de déplacement, et son décalage vertical (px). */
    var todayDragId by mutableStateOf<String?>(null)
    var todayDragOffset by androidx.compose.runtime.mutableFloatStateOf(0f)

    /** Élément en cours de suppression (il rétrécit avant de disparaître). */
    var removingId by mutableStateOf<String?>(null)

    /** Incrémenté à chaque retour sur l'accueil : déclenche la cascade des icônes. */
    var returnTick by mutableIntStateOf(0)

    /** Taille d'une case de la grille (pour dimensionner les widgets). Pas un état observé. */
    var cellSize = androidx.compose.ui.unit.DpSize(androidx.compose.ui.unit.Dp(90f), androidx.compose.ui.unit.Dp(110f))

    /** Bornes (fenêtre) des grilles de chaque page d'accueil et du dock. */
    val pageGridBounds = mutableStateMapOf<Int, ComposeRect>()
    var dockBounds by mutableStateOf<ComposeRect?>(null)

    /** Bornes des icônes, pour lancer l'animation d'ouverture depuis l'icône. */
    val iconBounds = HashMap<String, ComposeRect>()

    fun boundsRect(id: String): Rect? = iconBounds[id]?.let {
        Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
    }

    fun closeAll() {
        overlay = Overlay.None
        openFolderId = null
        libraryFolder = null
        contextMenu = null
        editMode = false
        pendingRemoval = null
    }

    val anyOverlay: Boolean
        get() = overlay != Overlay.None || openFolderId != null || contextMenu != null || libraryFolder != null
}

fun HomeItem.appKeyOrNull(): AppKey? = (this as? HomeItem.App)?.key
