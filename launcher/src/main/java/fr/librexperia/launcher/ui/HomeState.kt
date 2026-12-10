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

enum class Overlay { None, Search, ControlCenter, Notifications, Customize }

/** Menu contextuel ouvert par un appui long sur une icône. */
data class ContextMenuRequest(val item: HomeItem, val bounds: ComposeRect, val inDock: Boolean, val fromLibrary: Boolean = false)

/** Glisser-déposer d'une icône en mode édition. */
@Stable
class DragState(
    val item: HomeItem,
    val fromDock: Boolean,
    val sourcePage: Int,
    val iconSize: Float,
    start: Offset,
    val grab: Offset,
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

    /** Incrémenté à chaque retour sur l'accueil : déclenche la cascade des icônes. */
    var returnTick by mutableIntStateOf(0)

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
