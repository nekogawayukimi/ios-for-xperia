@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.notifications.NotificationRepository
import fr.librexperia.launcher.notifications.LibreNotification
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

fun relativeTime(t: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - t) / 60_000
    return when {
        m < 1 -> "maintenant"
        m < 60 -> "$m min"
        m < 24 * 60 -> "${m / 60} h"
        else -> frenchDate(t, "d MMM")
    }
}

/** Carte de notification : balayer pour effacer, toucher pour ouvrir, réponse rapide. */
@Composable
fun NotificationCard(n: LibreNotification, hideContent: Boolean = false, allowReply: Boolean = true, onOpen: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dx = remember(n.key) { Animatable(0f) }
    var replying by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    val icon = remember(n.key) {
        runCatching { n.smallIcon?.loadDrawable(context)?.toBitmap(48, 48)?.asImageBitmap() }.getOrNull()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(dx.value.roundToInt(), 0) }
            .pointerInput(n.key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (n.clearable && abs(dx.value) > size.width * 0.35f) {
                                dx.animateTo(if (dx.value > 0) size.width.toFloat() else -size.width.toFloat())
                                NotificationRepository.dismiss(n.key)
                            } else dx.animateTo(0f)
                        }
                    },
                ) { change, amount ->
                    change.consume()
                    scope.launch { dx.snapTo(dx.value + amount) }
                }
            }
            .glass(RoundedCornerShape(22.dp), GlassStyle.onWallpaper(0.18f))
            .clickable(onClick = onOpen)
            .padding(14.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                if (icon != null) Image(icon, null, Modifier.size(14.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
            }
            Text(n.appLabel.uppercase(), style = Libre.type.sectionHeader, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f), maxLines = 1)
            Text(relativeTime(n.time), style = Libre.type.footnote, color = Color.White.copy(alpha = 0.7f))
        }
        if (n.title.isNotEmpty()) Text(n.title, style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (hideContent) "Notification" else n.text,
            style = Libre.type.callout, color = Color.White.copy(alpha = 0.9f), maxLines = if (replying) 6 else 3, overflow = TextOverflow.Ellipsis,
        )
        val action = n.replyAction
        if (action != null && !hideContent && allowReply) {
            if (!replying) {
                Text("Répondre", style = Libre.type.callout.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF7FB2FF), modifier = Modifier.padding(top = 4.dp).clickable { replying = true })
            } else {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        value = reply, onValueChange = { reply = it },
                        textStyle = Libre.type.body.copy(color = Color.White),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF2F7BF6)).clickable {
                            val inputs = action.remoteInputs ?: return@clickable
                            val fill = Intent()
                            val results = Bundle()
                            inputs.forEach { results.putCharSequence(it.resultKey, reply) }
                            RemoteInput.addResultsToIntent(inputs, fill, results)
                            LauncherActions.sendPendingIntent(context, action.actionIntent, fill)
                            replying = false
                            reply = ""
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(LibreIcons.ArrowUp, "Envoyer", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
}

/** Centre de notifications du launcher : heure en grand, notifications groupées par app. */
@Composable
fun NotificationCenter(progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val list by NotificationRepository.notifications.collectAsState()
    val connected by NotificationRepository.connected.collectAsState()
    val now = rememberNow()
    val groups = remember(list) { list.groupBy { it.packageName }.values.toList() }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.55f, closeOnTap = false) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).windowInsetsPadding(WindowInsets.ime),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 80.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(frenchDate(now), style = Libre.type.headline, color = Color.White.copy(alpha = 0.9f))
                    Text(hhmm(now), style = Libre.type.display.copy(fontSize = 78.sp), color = Color.White)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Centre de notifications", style = Libre.type.title, color = Color.White, modifier = Modifier.weight(1f))
                    if (list.any { it.clearable }) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).glass(CircleShape).clickable { NotificationRepository.dismissAll() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(LibreIcons.Close, "Tout effacer", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
            if (!connected) {
                item {
                    Column(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), GlassStyle.onWallpaper(0.18f)).clickable {
                            LauncherActions.safeStart(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.padding(16.dp),
                    ) {
                        Text("Accès aux notifications requis", style = Libre.type.bodyStrong, color = Color.White)
                        Text(
                            "Autorisez Libre Xperia dans Réglages › Notifications › Accès aux notifications. Sur Android 13+, activez d'abord « Autoriser les paramètres restreints » dans Infos de l'appli.",
                            style = Libre.type.footnote, color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            } else if (list.isEmpty()) {
                item { Text("Aucune notification", style = Libre.type.body, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth().padding(top = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            groups.forEach { group ->
                val pkg = group.first().packageName
                val open = pkg in expanded || group.size == 1
                val shown = if (open) group else group.take(1)
                items(shown, key = { it.key }) { n ->
                    NotificationCard(n) {
                        onClose()
                        LauncherActions.sendPendingIntent(context, n.contentIntent)
                    }
                }
                if (!open) {
                    item(key = "more-$pkg") {
                        Text(
                            "${group.size - 1} notification${if (group.size > 2) "s" else ""} de plus",
                            style = Libre.type.footnote, color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.padding(start = 12.dp).clickable { expanded = expanded + pkg },
                        )
                    }
                }
            }
        }
    }
}
