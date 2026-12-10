@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.delay

/**
 * Barre d'état de l'accueil, façon iOS : heure à gauche, réseau, Wi-Fi et batterie à
 * droite. La barre d'Android est masquée sur l'accueil (elle réapparaît en balayant
 * depuis le haut) ; dans les autres apps, c'est toujours celle d'Android.
 */
@Composable
fun StatusHeader(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now = rememberNow()
    val battery = rememberBattery()
    val tm = remember { context.getSystemService(TelephonyManager::class.java) }
    val cm = remember { context.getSystemService(ConnectivityManager::class.java) }
    var signal by remember { mutableIntStateOf(0) }
    var hasSim by remember { mutableStateOf(true) }
    var wifi by remember { mutableStateOf(false) }

    // Niveau de signal (0 à 4) : lu toutes les 10 s, sans autorisation particulière.
    LaunchedEffect(Unit) {
        while (true) {
            runCatching {
                hasSim = tm.simState == TelephonyManager.SIM_STATE_READY
                signal = tm.signalStrength?.level ?: 0
            }
            delay(10_000)
        }
    }
    // Wi-Fi : suivi du réseau par défaut.
    DisposableEffect(Unit) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }
            override fun onLost(network: Network) { wifi = false }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }

    val top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    Row(
        modifier
            .fillMaxWidth()
            .height(maxOf(top, 30.dp))
            .padding(start = 30.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(hhmm(now), style = Libre.type.callout.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp), color = Color.White)
        Spacer(Modifier.weight(1f))
        if (hasSim) SignalBars(signal) else Text("Pas de SIM", style = Libre.type.caption, color = Color.White)
        if (wifi) Icon(LibreIcons.Wifi, "Wi-Fi", tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(17.dp))
        BatteryGlyph(battery.percent, battery.charging, Modifier.padding(start = 7.dp))
    }
}

/** Quatre barres croissantes, pleines selon le niveau. */
@Composable
private fun SignalBars(level: Int) {
    Canvas(Modifier.size(width = 18.dp, height = 12.dp)) {
        val w = size.width / 4.6f
        for (i in 0 until 4) {
            val h = size.height * (0.4f + 0.2f * i)
            drawRoundRect(
                color = if (i < level.coerceIn(0, 4)) Color.White else Color.White.copy(alpha = 0.32f),
                topLeft = Offset(i * w * 1.2f, size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 3),
            )
        }
    }
}

/** Batterie avec le pourcentage à l'intérieur, verte en charge, rouge sous 20 %. */
@Composable
private fun BatteryGlyph(percent: Int, charging: Boolean, modifier: Modifier = Modifier) {
    val fill = when {
        charging -> Color(0xFF34C77B)
        percent <= 20 -> Color(0xFFE8484C)
        else -> Color.White
    }
    androidx.compose.foundation.layout.Box(modifier.width(29.dp).height(13.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(29.dp).height(13.dp)) {
            val body = Size(size.width - 3.dp.toPx(), size.height)
            drawRoundRect(Color.White.copy(alpha = 0.45f), size = body, cornerRadius = CornerRadius(4.dp.toPx()), style = Stroke(1.dp.toPx()))
            val inset = 2.dp.toPx()
            drawRoundRect(
                fill,
                topLeft = Offset(inset, inset),
                size = Size((body.width - inset * 2) * (percent.coerceIn(0, 100) / 100f), body.height - inset * 2),
                cornerRadius = CornerRadius(2.5.dp.toPx()),
            )
            drawRoundRect(
                Color.White.copy(alpha = 0.45f),
                topLeft = Offset(body.width + 1.dp.toPx(), size.height * 0.32f),
                size = Size(2.dp.toPx(), size.height * 0.36f),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
        Text(
            "$percent",
            style = Libre.type.caption.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, lineHeight = 10.sp),
            color = if (fill == Color.White) Color.Black else Color.White,
            modifier = Modifier.padding(end = 3.dp),
        )
    }
}
