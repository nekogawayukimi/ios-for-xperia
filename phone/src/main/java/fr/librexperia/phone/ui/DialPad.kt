@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package fr.librexperia.phone.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.phone.logic.T9

private val ROWS = listOf("123", "456", "789", "*0#")

private fun subLabel(c: Char): String = when (c) {
    '0' -> "+"
    '1' -> "◦◦"
    else -> T9.LETTERS[c] ?: ""
}

/**
 * Clavier rond (touches de 80 dp, lettres dessous). Appui long sur 0 : « + » ;
 * appui long sur 1 : [onLongOne] (messagerie vocale) si fourni.
 */
@Composable
fun DialPad(
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    onLongZero: (() -> Unit)? = { onKey('+') },
    onLongOne: (() -> Unit)? = null,
    onLongStar: (() -> Unit)? = null,
    onLongHash: (() -> Unit)? = null,
    keySize: Dp = 80.dp,
    keyColor: Color = Libre.colors.fill,
    textColor: Color = Libre.colors.textPrimary,
    gap: Dp = 16.dp,
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
        ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap * 1.6f)) {
                row.forEach { c ->
                    val interaction = remember { MutableInteractionSource() }
                    val long: (() -> Unit)? = when (c) {
                        '0' -> onLongZero
                        '1' -> onLongOne
                        '*' -> onLongStar
                        '#' -> onLongHash
                        else -> null
                    }
                    Box(
                        Modifier
                            .pressScaleEffect(interaction, 0.92f)
                            .size(keySize)
                            .clip(CircleShape)
                            .background(keyColor)
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = c.toString(),
                                onLongClick = long?.let { l -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); l() } },
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onKey(c) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                c.toString(),
                                color = textColor,
                                fontSize = if (c == '*') 40.sp else 34.sp,
                                fontWeight = FontWeight.Normal,
                                fontFamily = Libre.type.body.fontFamily,
                                lineHeight = 36.sp,
                            )
                            val sub = subLabel(c)
                            if (sub.isNotEmpty()) {
                                Text(sub, color = textColor.copy(alpha = 0.75f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, lineHeight = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Tonalités DTMF locales du clavier, si « Tonalité des touches » est activée dans Android. */
@Composable
fun rememberDtmfPlayer(enabled: Boolean): (Char) -> Unit {
    val context = LocalContext.current
    val systemOn = remember {
        Settings.System.getInt(context.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1
    }
    val generator = remember {
        if (enabled && systemOn) runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() else null
    }
    DisposableEffect(generator) { onDispose { generator?.release() } }
    return remember(generator) {
        { c: Char ->
            val tone = when (c) {
                in '0'..'9' -> ToneGenerator.TONE_DTMF_0 + (c - '0')
                '*' -> ToneGenerator.TONE_DTMF_S
                '#' -> ToneGenerator.TONE_DTMF_P
                else -> -1
            }
            if (tone >= 0) generator?.startTone(tone, 120)
        }
    }
}
