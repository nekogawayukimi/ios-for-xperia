package fr.librexperia.calculator.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.calculator.engine.HistoryEntry
import fr.librexperia.design.InterFamily
import fr.librexperia.design.Libre
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Feuille montant du bas (historique, unités, réglages) : voile, poignée, barre de titre
 * avec action à gauche et « OK » à droite. Retour ou toucher le voile la ferme.
 */
@Composable
fun CalcSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    val colors = Libre.colors
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 16.dp)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(colors.background)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(colors.separator))
                }
                Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(title, style = Libre.type.headline, color = colors.textPrimary, textAlign = TextAlign.Center)
                    Box(Modifier.align(Alignment.CenterStart)) { leading?.invoke() }
                    Box(Modifier.align(Alignment.CenterEnd)) {
                        TextAction("OK", calcColors.operator, bold = true, onClick = onDismiss)
                    }
                }
                content()
            }
        }
    }
}

/** Feuille « Historique » : touchez un calcul pour reprendre son résultat, appui long pour copier ou supprimer. */
@Composable
fun HistorySheet(
    visible: Boolean,
    entries: List<HistoryEntry>,
    onDismiss: () -> Unit,
    onPick: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onClear: () -> Unit,
) {
    val colors = Libre.colors
    CalcSheet(
        visible = visible,
        title = "Historique",
        onDismiss = onDismiss,
        leading = {
            TextAction("Effacer", if (entries.isEmpty()) colors.textTertiary else colors.red, enabled = entries.isNotEmpty(), onClick = onClear)
        },
    ) {
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aucun calcul", style = Libre.type.body, color = colors.textSecondary)
            }
        } else {
            val groups = remember(entries.toList()) { groupByDay(entries) }
            LazyColumn(Modifier.fillMaxSize()) {
                for ((label, group) in groups) {
                    item(key = "h-$label") {
                        Text(
                            label.uppercase(Locale.FRENCH),
                            style = Libre.type.sectionHeader,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
                        )
                    }
                    items(group) { entry ->
                        HistoryRow(entry, onPick, onDelete)
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(entry: HistoryEntry, onPick: (HistoryEntry) -> Unit, onDelete: (HistoryEntry) -> Unit) {
    val colors = Libre.colors
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = "Reprendre le résultat",
                    onLongClickLabel = "Options",
                    onLongClick = { menu = true },
                ) { onPick(entry) }
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                entry.expression,
                color = colors.textSecondary,
                fontSize = 15.sp,
                fontFamily = InterFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
            Text(
                entry.result,
                color = colors.textPrimary,
                fontSize = 28.sp,
                fontFamily = InterFamily,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(colors.separator))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.align(Alignment.CenterEnd)) {
            DropdownMenuItem(text = { Text("Copier le résultat") }, onClick = {
                menu = false
                copyText(context, entry.value.stripTrailingZeros().toPlainString().replace('.', ','))
            })
            DropdownMenuItem(text = { Text("Copier le calcul") }, onClick = {
                menu = false
                copyText(context, "${entry.expression} = ${entry.result}")
            })
            DropdownMenuItem(text = { Text("Supprimer", color = colors.red) }, onClick = {
                menu = false
                onDelete(entry)
            })
        }
    }
}

private val DAY_FORMAT = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

/** Groupes « Aujourd'hui », « Hier », puis par date ; les anciens calculs sans heure à la fin. */
internal fun groupByDay(entries: List<HistoryEntry>, today: LocalDate = LocalDate.now()): List<Pair<String, List<HistoryEntry>>> {
    val zone = ZoneId.systemDefault()
    return entries.groupBy { e ->
        if (e.time <= 0L) {
            "Plus ancien"
        } else {
            val day = Instant.ofEpochMilli(e.time).atZone(zone).toLocalDate()
            when (day) {
                today -> "Aujourd'hui"
                today.minusDays(1) -> "Hier"
                else -> DAY_FORMAT.format(day).replaceFirstChar { it.titlecase(Locale.FRENCH) }
            }
        }
    }.toList()
}

@Composable
fun TextAction(label: String, color: Color, enabled: Boolean = true, bold: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = color,
            fontSize = 16.sp,
            fontFamily = InterFamily,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Calculatrice", text))
}

fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
}
