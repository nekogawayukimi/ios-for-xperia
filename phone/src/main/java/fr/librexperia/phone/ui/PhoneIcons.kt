package fr.librexperia.phone.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Pictogrammes originaux propres à l'app Téléphone (même grille que LibreIcons : 24, trait 1,9). */
object PhoneIcons {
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

    private const val HANDSET = "M6.6 3.5h2.6l1.4 4-2 1.3a12 12 0 0 0 6.6 6.6l1.3-2 4 1.4v2.6a2 2 0 0 1-2.2 2A17 17 0 0 1 4.6 5.7a2 2 0 0 1 2-2.2z"

    val Handset by lazy { icon("handset", HANDSET, filled = true) }
    /** Combiné horizontal (raccrocher / refuser). */
    val HangUp by lazy { icon("hangup", "M3 13.2c5-4.6 13-4.6 18 0l-1.6 2.6-3.6-1.2V12a10 10 0 0 0-7.6 0v2.6l-3.6 1.2z", filled = true) }
    val Speaker by lazy { icon("speaker", "M4 9.5h3.5L12 5.5v13l-4.5-4H4zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11") }
    val MicOff by lazy { icon("micOff", "M9 6.5a3 3 0 0 1 6 0v5a3 3 0 0 1-.6 1.8M9 9v2.5a3 3 0 0 0 4.3 2.7M6 11.5a6 6 0 0 0 9.6 4.8M18 11.5a6 6 0 0 1-.6 2.6M12 17.5v3M4 4l16 16") }
    val Keypad by lazy { icon("keypad", "M6 5h.01M12 5h.01M18 5h.01M6 10h.01M12 10h.01M18 10h.01M6 15h.01M12 15h.01M18 15h.01M12 20h.01", stroke = 3.2f) }
    val AddCall by lazy { icon("addCall", "M12 5v14M5 12h14", stroke = 2.2f) }
    val Video by lazy { icon("video", "M3.5 8.5a1.5 1.5 0 0 1 1.5-1.5h9a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1-1.5 1.5H5a1.5 1.5 0 0 1-1.5-1.5zM15.5 10.5 20.5 8v8l-5-2.5") }
    val Transfer by lazy { icon("transfer", "M4 8h13M13 4l4 4-4 4M20 16H7M11 12l-4 4 4 4") }
    val Swap by lazy { icon("swap", "M7 4v16M3.5 7.5 7 4l3.5 3.5M17 20V4M13.5 16.5 17 20l3.5-3.5") }
    val Merge by lazy { icon("merge", "M6 4v4a6 6 0 0 0 6 6M18 4v4a6 6 0 0 1-6 6v6M9 17l3 3 3-3") }
    val Contacts by lazy { icon("contacts", circle(12f, 8.5f, 3.5f), "M5 20c1-3.6 3.8-5.5 7-5.5s6 1.9 7 5.5") }
    val Star by lazy { icon("star", "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7L12 16.8l-5.1 2.7 1-5.7-4.1-4 5.7-.8z") }
    val StarFilled by lazy { icon("starFilled", "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7L12 16.8l-5.1 2.7 1-5.7-4.1-4 5.7-.8z", filled = true) }
    val Recents by lazy { icon("recents", circle(12f, 12f, 8.5f), "M12 7.5V12l3 2") }
    val Voicemail by lazy { icon("voicemail", circle(6.5f, 12f, 3.5f), circle(17.5f, 12f, 3.5f), "M6.5 15.5h11") }
    val Message by lazy { icon("message", "M12 4c4.6 0 8 3 8 6.8s-3.4 6.7-8 6.7c-1 0-2-.1-2.9-.4L5 19l1-3.4C4.8 14.4 4 12.7 4 10.8 4 7 7.4 4 12 4z") }
    val Reminder by lazy { icon("reminder", circle(12f, 13f, 7.5f), "M12 9.5V13l2.5 1.5M4 5.5 6.5 3M20 5.5 17.5 3") }
    val Forward by lazy { icon("forward", "M14 5l6 6-6 6M20 11H9a5 5 0 0 0-5 5v3") }
    val Info by lazy { icon("info", circle(12f, 12f, 8.5f), "M12 11v5M12 8h.01") }
    val Block by lazy { icon("block", circle(12f, 12f, 8.5f), "M6 6l12 12") }
    val Delete by lazy { icon("delete", "M20 6H9l-5 6 5 6h11zM12 9.5l5 5M17 9.5l-5 5") }
    val Bell by lazy { icon("bell", "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5h4") }
    val Sim by lazy { icon("sim", "M7 3.5h7l4 4v13H7zM10 12h5v5h-5z") }
    val Bluetooth by lazy { icon("bluetooth", "M7.5 7.5l9 9L12 21V3l4.5 4.5-9 9") }
    val Earpiece by lazy { icon("earpiece", HANDSET) }
    val Pause by lazy { icon("pause", "M9 6v12M15 6v12", stroke = 2.6f) }
    val Play by lazy { icon("play", "M8 5.5v13l11-6.5z", filled = true) }
    val Gear by lazy { icon("gear", circle(12f, 12f, 3f), "M12 3.5v3M12 17.5v3M3.5 12h3M17.5 12h3M6 6l2.1 2.1M15.9 15.9 18 18M6 18l2.1-2.1M15.9 8.1 18 6") }
}
