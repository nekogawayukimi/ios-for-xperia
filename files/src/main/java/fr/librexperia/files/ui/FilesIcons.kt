package fr.librexperia.files.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Pictogrammes propres à Fichiers, dans le même trait que LibreIcons (grille 24, trait 1,9). */
object FilesIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun icon(name: String, vararg paths: String, stroke: Float = 1.9f, filled: Boolean = false): ImageVector {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Recents by lazy { icon("recents", circle(12f, 12f, 8.5f), "M12 7.5V12l3 2") }
    val Shared by lazy { icon("shared", "M4 7.5A1.5 1.5 0 0 1 5.5 6h4l2 2h7A1.5 1.5 0 0 1 20 9.5v8A1.5 1.5 0 0 1 18.5 19h-13A1.5 1.5 0 0 1 4 17.5z", circle(10f, 12.5f, 1.6f), "M7.3 16.5c.5-1.3 1.5-2 2.7-2s2.2.7 2.7 2M15 12h2.5M15 15h2.5") }
    val Browse by lazy { icon("browse", "M3.5 7A1.5 1.5 0 0 1 5 5.5h4.5l2 2H19A1.5 1.5 0 0 1 20.5 9v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z") }
    val FolderFilled by lazy { icon("folderFilled", "M3.5 7A1.5 1.5 0 0 1 5 5.5h4.5l2 2H19A1.5 1.5 0 0 1 20.5 9v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z", filled = true) }
    val Phone by lazy { icon("phoneDevice", "M8 3.5h8a1.5 1.5 0 0 1 1.5 1.5v14a1.5 1.5 0 0 1-1.5 1.5H8A1.5 1.5 0 0 1 6.5 19V5A1.5 1.5 0 0 1 8 3.5zM10.5 17.5h3") }
    val SdCard by lazy { icon("sdcard", "M9 3.5h7.5A1.5 1.5 0 0 1 18 5v14a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 19V6.5zM10 7v2.5M12.5 7v2.5M15 7v2.5") }
    val Cloud by lazy { icon("cloud", "M7 18.5a4 4 0 0 1-.5-8 5.5 5.5 0 0 1 10.6-1.2A4.2 4.2 0 0 1 17.5 18.5z") }
    val Trash by lazy { icon("trash", "M5 7h14M10 7V4.5h4V7M7 7l1 13h8l1-13M10.5 11v5M13.5 11v5") }
    val More by lazy { icon("more", "M7 12h.01M12 12h.01M17 12h.01", stroke = 2.8f) }
    val MoreCircle by lazy { icon("moreCircle", circle(12f, 12f, 8.5f), "M8.5 12h.01M12 12h.01M15.5 12h.01", stroke = 2f) }
    val Grid by lazy { icon("gridView", "M5 5h5.5v5.5H5zM13.5 5H19v5.5h-5.5zM5 13.5h5.5V19H5zM13.5 13.5H19V19h-5.5z") }
    val ListView by lazy { icon("listView", "M9 7h11M9 12h11M9 17h11M4.5 7h.01M4.5 12h.01M4.5 17h.01") }
    val FolderPlus by lazy { icon("folderPlus", "M3.5 7A1.5 1.5 0 0 1 5 5.5h4.5l2 2H19A1.5 1.5 0 0 1 20.5 9v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5zM12 10.5v5M9.5 13h5") }
    val Copy by lazy { icon("copy", "M9 9h10.5v10.5H9zM15 9V4.5H4.5V15H9") }
    val Cut by lazy { icon("cut", circle(6.5f, 17f, 2.5f), circle(17.5f, 17f, 2.5f), "M8.5 15.5 18 4M15.5 15.5 6 4") }
    val Paste by lazy { icon("paste", "M9 4.5h6v3H9zM9 6H6.5v14h11V6H15") }
    val Duplicate by lazy { icon("duplicate", "M8 8h11v11H8zM16 8V5H5v11h3M13.5 11v5M11 13.5h5") }
    val Rename by lazy { icon("rename", "M4 20h4l10.5-10.5-4-4L4 16zM13 7l4 4") }
    val Tag by lazy { icon("tag", "M4 12.5V5a1 1 0 0 1 1-1h7.5L20 11.5 12.5 19z", circle(8.5f, 8.5f, 1.3f)) }
    val Star by lazy { icon("star", "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7L12 16.8l-5.1 2.7 1-5.7-4.1-4 5.7-.8z") }
    val StarFilled by lazy { icon("starFilled", "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7L12 16.8l-5.1 2.7 1-5.7-4.1-4 5.7-.8z", filled = true) }
    val Zip by lazy { icon("zip", "M6 3.5h8l4 4v13H6zM14 3.5v4h4M11 6h1M11 8.5h1M11 11h1M10.5 13.5h2v3h-2z") }
    val Unzip by lazy { icon("unzip", "M6 3.5h8l4 4v13H6zM14 3.5v4h4M12 10v7M9 14l3 3 3-3") }
    val Info by lazy { icon("info", circle(12f, 12f, 8.5f), "M12 11v5M12 8h.01") }
    val Share by lazy { icon("share", "M12 3.5v11M8 7.5l4-4 4 4M5 12v7.5h14V12") }
    val Restore by lazy { icon("restore", "M4 12a8 8 0 1 0 2.3-5.6M4 4v4h4") }
    val Check by lazy { icon("check", "M5 12.5l4.5 4.5L19 7.5", stroke = 2.2f) }
    val Select by lazy { icon("select", circle(12f, 12f, 8.5f), "M8 12.3l2.7 2.7L16 9.5") }
    val Sort by lazy { icon("sort", "M7 5v14M4 16l3 3 3-3M17 19V5M14 8l3-3 3 3") }
    val Eye by lazy { icon("eye", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", circle(12f, 12f, 3f)) }
    val Open by lazy { icon("open", "M14 4.5h5.5V10M19.5 4.5 11 13M17 14v5.5H4.5V7H10") }
    val Install by lazy { icon("install", "M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14") }
    val Moon by lazy { icon("moon", "M19 14.5A7.5 7.5 0 1 1 9.5 5a6 6 0 0 0 9.5 9.5z") }
    val Download by lazy { icon("download", "M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14") }
}
