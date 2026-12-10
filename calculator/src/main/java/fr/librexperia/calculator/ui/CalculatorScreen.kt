package fr.librexperia.calculator.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import fr.librexperia.calculator.CalculatorViewModel
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.calculator.engine.BinOp
import fr.librexperia.calculator.engine.CalcDisplay
import fr.librexperia.calculator.engine.UnaryFn
import fr.librexperia.design.InterFamily

/** Écran principal : clavier standard en portrait, scientifique en paysage. */
@Composable
fun CalculatorScreen(model: CalculatorViewModel) {
    val c = calcColors
    var showHistory by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val landscape = maxWidth > maxHeight
        LaunchedEffect(landscape) {
            model.maxDigits = if (landscape) 16 else 12
            if (landscape) model.markRotationHintSeen()
        }
        val insets = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
        if (landscape) {
            ScientificLayout(model, insets, onHistory = { showHistory = true })
        } else {
            StandardLayout(model, insets, onHistory = { showHistory = true })
        }
        HistorySheet(
            visible = showHistory,
            entries = model.history,
            onDismiss = { showHistory = false },
            onPick = { entry ->
                model.act { useValue(entry.value) }
                showHistory = false
            },
            onClear = { model.clearHistory() },
        )
    }
}

// ---------- Portrait ----------

@Composable
private fun StandardLayout(model: CalculatorViewModel, insets: Modifier, onHistory: () -> Unit) {
    val c = calcColors
    val d = model.display
    BoxWithConstraints(Modifier.fillMaxSize().then(insets)) {
        val side = 20.dp
        val gap = 16.dp
        val key = min((maxWidth - side * 2 - gap * 3) / 4, 88.dp)
        val rowGap = min(14.dp, gap)
        Column(Modifier.fillMaxSize().padding(horizontal = side)) {
            HistoryButton(onHistory, Modifier.padding(top = 12.dp))
            Spacer(Modifier.weight(1f))
            Display(
                display = d,
                model = model,
                expressionSize = 22.sp,
                maxSize = 84.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(20.dp))
            val font = (key.value * 0.4f).sp
            val keys: List<List<KeySpec>> = listOf(
                listOf(clearKey(d), KeySpec("±", KeyKind.Function) { negate() }, KeySpec("%", KeyKind.Function) { percent() }, opKey(BinOp.Div, d)),
                listOf(digitKey(7), digitKey(8), digitKey(9), opKey(BinOp.Mul, d)),
                listOf(digitKey(4), digitKey(5), digitKey(6), opKey(BinOp.Sub, d)),
                listOf(digitKey(1), digitKey(2), digitKey(3), opKey(BinOp.Add, d)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
                for (row in keys) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (k in row) KeyFor(k, model, font, Modifier.size(key))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    KeyFor(digitKey(0), model, font, Modifier.width(key * 2 + gap).height(key), startAligned = true, startPadding = key * 0.36f)
                    KeyFor(KeySpec(",", KeyKind.Digit) { decimal() }, model, font, Modifier.size(key))
                    KeyFor(KeySpec("=", KeyKind.Operator) { equals() }, model, font, Modifier.size(key))
                }
            }
            Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                if (!model.rotationHintSeen) {
                    Text("Tourner le téléphone : mode scientifique", color = c.secondary, fontSize = 12.sp, fontFamily = InterFamily)
                }
            }
        }
    }
}

// ---------- Paysage ----------

@Composable
private fun ScientificLayout(model: CalculatorViewModel, insets: Modifier, onHistory: () -> Unit) {
    val c = calcColors
    val d = model.display
    val s = d.second
    fun fn(f: UnaryFn) = (if (s) f.second else f).let { g -> KeySpec(g.key, KeyKind.Scientific, active = s && g != f) { unary(g) } }
    fun sci(label: String, active: Boolean = false, action: fr.librexperia.calculator.engine.Calculator.() -> Unit) =
        KeySpec(label, KeyKind.Scientific, active = active, action = action)

    val rows: List<List<KeySpec>> = listOf(
        listOf(
            sci("(") { openParen() }, sci(")") { closeParen() },
            sci("mc") { memoryClear() }, sci("m+") { memoryAdd() }, sci("m−") { memorySubtract() }, sci("mr", active = d.hasMemory) { memoryRecall() },
            clearKey(d), KeySpec("±", KeyKind.Function) { negate() }, KeySpec("%", KeyKind.Function) { percent() }, opKey(BinOp.Div, d),
        ),
        listOf(
            sci("2nd", active = s) { toggleSecond() }, fn(UnaryFn.Square), fn(UnaryFn.Cube), opKey(BinOp.Pow, d, "xʸ", KeyKind.Scientific),
            fn(UnaryFn.Exp), fn(UnaryFn.Pow10),
            digitKey(7), digitKey(8), digitKey(9), opKey(BinOp.Mul, d),
        ),
        listOf(
            fn(UnaryFn.Reciprocal), fn(UnaryFn.Sqrt), fn(UnaryFn.Cbrt), opKey(BinOp.Root, d, "ʸ√x", KeyKind.Scientific),
            fn(UnaryFn.Ln), fn(UnaryFn.Log10),
            digitKey(4), digitKey(5), digitKey(6), opKey(BinOp.Sub, d),
        ),
        listOf(
            fn(UnaryFn.Factorial), fn(UnaryFn.Sin), fn(UnaryFn.Cos), fn(UnaryFn.Tan),
            sci("e") { e() }, opKey(BinOp.EE, d, "EE", KeyKind.Scientific),
            digitKey(1), digitKey(2), digitKey(3), opKey(BinOp.Add, d),
        ),
        listOf(
            sci(if (d.angle == AngleMode.Degrees) "Rad" else "Deg") { toggleAngle() },
            fn(UnaryFn.Sinh), fn(UnaryFn.Cosh), fn(UnaryFn.Tanh),
            sci("π") { pi() }, sci("Rand") { rand() },
        ),
    )

    Column(
        Modifier.fillMaxSize().then(insets).padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
            HistoryButton(onHistory)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(0.38f)) {
                if (d.angle == AngleMode.Radians) {
                    Text("Rad", color = c.secondary, fontSize = 12.sp, fontFamily = InterFamily, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    d.expression,
                    color = c.secondary,
                    fontSize = 15.sp,
                    fontFamily = InterFamily,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Display(
                display = d,
                model = model,
                expressionSize = null,
                maxSize = 60.sp,
                modifier = Modifier.weight(0.62f),
            )
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val vGap = 8.dp
            val hGap = 10.dp
            val keyH = min((maxHeight - vGap * 4) / 5, 60.dp)
            val keyW = (maxWidth - hGap * 9) / 10
            val sciFont = 15.sp
            val numFont = 19.sp
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(vGap, Alignment.CenterVertically),
            ) {
                rows.forEachIndexed { index, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(hGap)) {
                        for (k in row) {
                            KeyFor(k, model, if (k.kind == KeyKind.Scientific) sciFont else numFont, Modifier.width(keyW).height(keyH))
                        }
                        if (index == rows.lastIndex) {
                            KeyFor(digitKey(0), model, numFont, Modifier.width(keyW * 2 + hGap).height(keyH), startAligned = true, startPadding = keyW * 0.4f)
                            KeyFor(KeySpec(",", KeyKind.Digit) { decimal() }, model, numFont, Modifier.width(keyW).height(keyH))
                            KeyFor(KeySpec("=", KeyKind.Operator) { equals() }, model, numFont, Modifier.width(keyW).height(keyH))
                        }
                    }
                }
            }
        }
    }
}

// ---------- Éléments communs ----------

/** Description d'une touche : libellé, style, action sur la calculatrice. */
class KeySpec(
    val label: String,
    val kind: KeyKind,
    val selected: Boolean = false,
    val active: Boolean = false,
    val action: fr.librexperia.calculator.engine.Calculator.() -> Unit,
)

private fun digitKey(n: Int) = KeySpec(n.toString(), KeyKind.Digit) { digit(n) }

private fun clearKey(d: CalcDisplay) = KeySpec(d.clearLabel, KeyKind.Function) { clear() }

private fun opKey(op: BinOp, d: CalcDisplay, label: String = op.symbol, kind: KeyKind = KeyKind.Operator) =
    KeySpec(label, kind, selected = d.pendingOp == op && kind == KeyKind.Operator, active = d.pendingOp == op && kind != KeyKind.Operator) { operator(op) }

@Composable
private fun KeyFor(
    k: KeySpec,
    model: CalculatorViewModel,
    fontSize: TextUnit,
    modifier: Modifier,
    startAligned: Boolean = false,
    startPadding: Dp = 0.dp,
) {
    CalcKey(
        label = k.label,
        kind = k.kind,
        fontSize = fontSize,
        modifier = modifier,
        selected = k.selected,
        active = k.active,
        startAligned = startAligned,
        startPadding = startPadding,
        onClick = { model.act(k.action) },
    )
}

@Composable
private fun HistoryButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics { contentDescription = "Historique" }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        HistoryGlyph(calcColors.operator)
    }
}

/**
 * Affichage : ligne d'expression et nombre principal, réduit pour tenir sur une ligne.
 * Balayer à gauche ou à droite efface le dernier chiffre ; appui long : copier / coller.
 */
@Composable
private fun Display(
    display: CalcDisplay,
    model: CalculatorViewModel,
    expressionSize: TextUnit?,
    maxSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val c = calcColors
    val context = LocalContext.current
    val density = LocalDensity.current
    var menu by remember { mutableStateOf(false) }
    val swipeThreshold = with(density) { 36.dp.toPx() }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (kotlin.math.abs(total) > swipeThreshold) model.act { backspace() } },
                    ) { _, amount -> total += amount }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = { menu = true })
                },
            horizontalAlignment = Alignment.End,
        ) {
            if (expressionSize != null) {
                Text(
                    display.expression,
                    color = c.secondary,
                    fontSize = expressionSize,
                    fontFamily = InterFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BasicText(
                text = display.main,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = TextStyle(
                    color = c.text,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Light,
                    fontSize = maxSize,
                    letterSpacing = (-1).sp,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = maxSize, stepSize = 2.sp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.align(Alignment.BottomEnd)) {
            DropdownMenuItem(
                text = { Text("Copier") },
                onClick = {
                    menu = false
                    copyToClipboard(context, model.currentValueText())
                },
            )
            DropdownMenuItem(
                text = { Text("Coller") },
                onClick = {
                    menu = false
                    readClipboard(context)?.let { text -> model.act { paste(text) } }
                },
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Résultat", text))
}

private fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
}
