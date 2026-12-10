package fr.librexperia.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Pictogrammes originaux du projet, au trait (grille 24, trait 1,9, bouts ronds).
 * Aucun pictogramme d'Apple (SF Symbols) n'est utilisé.
 */
object LibreIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}" +
            "h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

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

    val Phone by lazy { icon("phone", "M6.6 3.5h2.6l1.4 4-2 1.3a12 12 0 0 0 6.6 6.6l1.3-2 4 1.4v2.6a2 2 0 0 1-2.2 2A17 17 0 0 1 4.6 5.7a2 2 0 0 1 2-2.2z") }
    val PhoneFilled by lazy { icon("phoneFilled", "M6.6 3.5h2.6l1.4 4-2 1.3a12 12 0 0 0 6.6 6.6l1.3-2 4 1.4v2.6a2 2 0 0 1-2.2 2A17 17 0 0 1 4.6 5.7a2 2 0 0 1 2-2.2z", filled = true) }
    val Globe by lazy { icon("globe", circle(12f, 12f, 8.5f), "M3.5 12h17M12 3.5c2.6 2.4 3.8 5.4 3.8 8.5s-1.2 6.1-3.8 8.5c-2.6-2.4-3.8-5.4-3.8-8.5s1.2-6.1 3.8-8.5z") }
    val Message by lazy { icon("message", "M12 4c4.6 0 8 3 8 6.8s-3.4 6.7-8 6.7c-1 0-2-.1-2.9-.4L5 19l1-3.4C4.8 14.4 4 12.7 4 10.8 4 7 7.4 4 12 4z") }
    val Music by lazy { icon("music", "M9 17V6l10-2v11", circle(7f, 17f, 2f), circle(17f, 15f, 2f)) }
    val Calendar by lazy { icon("calendar", rect(4f, 5.5f, 16f, 14.5f, 2f), "M4 10h16M8.5 3.5v4M15.5 3.5v4") }
    val Gallery by lazy { icon("gallery", rect(3.5f, 5f, 17f, 14f, 2f), "M3.5 16l5-5 4 4 3-3 5 5", circle(16f, 9f, 1.5f)) }
    val Camera by lazy { icon("camera", "M4 8h3l2-2.5h6L17 8h3v11H4z", circle(12f, 13f, 3.5f)) }
    val Mail by lazy { icon("mail", rect(3.5f, 6f, 17f, 12f, 2f), "M4 7l8 6 8-6") }
    val Clock by lazy { icon("clock", circle(12f, 12f, 8.5f), "M12 7.5V12l3 2") }
    val Alarm by lazy { icon("alarm", circle(12f, 13f, 7.5f), "M12 9.5V13l2.5 1.5M4 5.5 6.5 3M20 5.5 17.5 3") }
    val Stopwatch by lazy { icon("stopwatch", circle(12f, 13f, 7.5f), "M12 13V9M9.5 3.5h5") }
    val Timer by lazy { icon("timer", "M7 3.5h10M7 20.5h10M8 3.5c0 4.5 8 4.5 8 8.5s-8 4-8 8.5M16 3.5c0 4.5-8 4.5-8 8.5") }
    val Pin by lazy { icon("pin", "M12 21s-6-5.6-6-10.5a6 6 0 0 1 12 0C18 15.4 12 21 12 21z", circle(12f, 10.5f, 2.2f)) }
    val Sun by lazy { icon("sun", circle(12f, 12f, 4f), "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4") }
    val Moon by lazy { icon("moon", "M19 14.5A7.5 7.5 0 1 1 9.5 5a6 6 0 0 0 9.5 9.5z") }
    val Notes by lazy { icon("notes", rect(5f, 3.5f, 14f, 17f, 2f), "M8.5 8h7M8.5 12h7M8.5 16h4") }
    val Video by lazy { icon("video", rect(3.5f, 7f, 12f, 10f, 2f), "M15.5 10.5 20.5 8v8l-5-2.5") }
    val Bag by lazy { icon("bag", "M5 8h14l-1 12H6zM9 8V6.5a3 3 0 0 1 6 0V8") }
    val Wallet by lazy { icon("wallet", rect(3.5f, 6f, 17f, 13f, 2.5f), "M14 12.5h6.5") }
    val Heart by lazy { icon("heart", "M12 19s-7-4.4-7-9.3A3.7 3.7 0 0 1 12 8a3.7 3.7 0 0 1 7 1.7C19 14.6 12 19 12 19z") }
    val Folder by lazy { icon("folder", "M3.5 7A1.5 1.5 0 0 1 5 5.5h4.5l2 2H19A1.5 1.5 0 0 1 20.5 9v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z") }
    val Calculator by lazy { icon("calculator", rect(5f, 3.5f, 14f, 17f, 2.5f), "M8 7.5h8M8.5 12h.01M12 12h.01M15.5 12h.01M8.5 16h.01M12 16h.01M15.5 16h.01") }
    val Gear by lazy { icon("gear", circle(12f, 12f, 3f), "M12 3.5v3M12 17.5v3M3.5 12h3M17.5 12h3M6 6l2.1 2.1M15.9 15.9 18 18M6 18l2.1-2.1M15.9 8.1 18 6") }
    val Search by lazy { icon("search", circle(11f, 11f, 6f), "M15.5 15.5 20 20", stroke = 2.2f) }
    val Plus by lazy { icon("plus", "M12 5v14M5 12h14", stroke = 2.2f) }
    val Minus by lazy { icon("minus", "M6 12h12", stroke = 2.6f) }
    val Close by lazy { icon("close", "M7 7l10 10M17 7 7 17", stroke = 2.2f) }
    val Check by lazy { icon("check", "M5 12.5l4.5 4.5L19 7.5", stroke = 2.2f) }
    val ChevronRight by lazy { icon("chevronRight", "M9 6l6 6-6 6", stroke = 2.2f) }
    val ChevronLeft by lazy { icon("chevronLeft", "M15 6l-6 6 6 6", stroke = 2.4f) }
    val ChevronDown by lazy { icon("chevronDown", "M6 9l6 6 6-6", stroke = 2.2f) }
    val Flashlight by lazy { icon("flashlight", "M9 3.5h6l-1 5h-4zM10 8.5h4v12h-4z") }
    val Wifi by lazy { icon("wifi", "M3.5 9.5a12 12 0 0 1 17 0M6.5 12.7a7.5 7.5 0 0 1 11 0M9.5 15.8a3 3 0 0 1 5 0M12 18.5h.01") }
    val Bluetooth by lazy { icon("bluetooth", "M7.5 7.5l9 9L12 21V3l4.5 4.5-9 9") }
    val Airplane by lazy { icon("airplane", "M3.5 13.5 10 11V5.5a2 2 0 0 1 4 0V11l6.5 2.5V15.5L14 14v4l2 1.5V21l-4-1-4 1v-1.5l2-1.5v-4l-6.5 1.5z") }
    val Cellular by lazy { icon("cellular", "M6 18v-3M10 18v-6M14 18V9M18 18V6", stroke = 2.4f) }
    val Battery by lazy { icon("battery", rect(3.5f, 8f, 15f, 8f, 2f), "M21 11v2") }
    val Bell by lazy { icon("bell", "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5h4") }
    val Lock by lazy { icon("lock", "M8 11V9a4 4 0 0 1 8 0v2M6.5 11h11v8.5h-11z") }
    val Share by lazy { icon("share", "M12 3.5v11M8 7.5l4-4 4 4M5 12v7.5h14V12") }
    val Info by lazy { icon("info", circle(12f, 12f, 8.5f), "M12 11v5M12 8h.01") }
    val Trash by lazy { icon("trash", "M5 7h14M10 7V4.5h4V7M7 7l1 13h8l1-13") }
    val Edit by lazy { icon("edit", "M14 4l6 6-8 8H6v-6z") }
    val Grid by lazy { icon("grid", "M6 6h.01M12 6h.01M18 6h.01M6 12h.01M12 12h.01M18 12h.01M6 18h.01M12 18h.01M18 18h.01", stroke = 2.6f) }
    val Play by lazy { icon("play", "M8 5.5v13l11-6.5z", filled = true) }
    val Pause by lazy { icon("pause", "M8 5.5v13M16 5.5v13", stroke = 3f) }
    val Next by lazy { icon("next", "M5 6v12l8.5-6zM18 6v12") }
    val Previous by lazy { icon("previous", "M19 6v12l-8.5-6zM6 6v12") }
    val Volume by lazy { icon("volume", "M4 9.5h3.5L12 5.5v13l-4.5-4H4zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11") }
    val Person by lazy { icon("person", circle(12f, 9f, 3.5f), "M5 20c1-3.6 3.8-5.5 7-5.5s6 1.9 7 5.5") }
    val Shuffle by lazy { icon("shuffle", "M4 7h3l10 10h3M4 17h3l3-3M14 10l3-3h3M18 5l2 2-2 2M18 15l2 2-2 2") }
    val Refresh by lazy { icon("refresh", "M20 12a8 8 0 1 1-2.3-5.6M20 4v4h-4") }
    val Focus by lazy { icon("focus", circle(12f, 12f, 8.5f), circle(12f, 12f, 3.5f)) }
    val Star by lazy { icon("star", "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7L12 16.8l-5.1 2.7 1-5.7-4.1-4 5.7-.8z") }
    val Mic by lazy { icon("mic", "M9 6.5a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0zM6 11.5a6 6 0 0 0 12 0M12 17.5v3") }
    val ArrowUp by lazy { icon("arrowUp", "M12 19V5M6 11l6-6 6 6", stroke = 2.2f) }
    val Contacts by lazy { icon("contacts", rect(4.5f, 3.5f, 15f, 17f, 2.5f), circle(12f, 10f, 2.8f), "M7.8 17c.8-2.2 2.3-3.4 4.2-3.4s3.4 1.2 4.2 3.4") }
    val Sparkle by lazy { icon("sparkle", "M12 3.5c.6 4.2 2.3 5.9 6.5 6.5-4.2.6-5.9 2.3-6.5 6.5-.6-4.2-2.3-5.9-6.5-6.5 4.2-.6 5.9-2.3 6.5-6.5zM18.5 15.5c.3 1.6.9 2.2 2.5 2.5-1.6.3-2.2.9-2.5 2.5-.3-1.6-.9-2.2-2.5-2.5 1.6-.3 2.2-.9 2.5-2.5z") }
    val Rotate by lazy { icon("rotate", rect(7f, 3.5f, 10f, 17f, 2f), "M3 9a9 9 0 0 1 3-4.5M21 15a9 9 0 0 1-3 4.5") }
    val Leaf by lazy { icon("leaf", "M5 19c0-8 5-13 14-13 0 9-5 14-13 14M5 19l7-7") }
}
