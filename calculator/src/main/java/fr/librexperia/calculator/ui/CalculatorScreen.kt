package fr.librexperia.calculator.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.semantics.Role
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
import fr.librexperia.calculator.engine.Calculator
import fr.librexperia.calculator.engine.UnaryFn
import fr.librexperia.calculator.engine.UnitCategory
import fr.librexperia.design.InterFamily
import fr.librexperia.design.LibreIcons

/** Écran principal : clavier standard en portrait (avec conversion d'unités), scientifique en paysage. */
@Composable
fun CalculatorScreen(model: CalculatorViewModel) {
    val c = calcColors
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var unitSlot by rememberSaveable { mutableStateOf<UnitSlot?>(null) }
    SideEffect { model.keyboardEnabled = !showHistory && !showSettings && unitSlot == null }
    CompositionLocalProvider(LocalKeyHaptics provides model.haptics) {
        BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
            val landscape = maxWidth > maxHeight
            LaunchedEffect(landscape) {
                model.maxDigits = if (landscape) 16 else 12
                if (landscape) model.markRotationHintSeen()
            }
            val insets = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            val topBar: @Composable (Modifier) -> Unit = { m ->
                TopBar(model, m, onHistory = { showHistory = true }, onSettings = { showSettings = true })
            }
            if (landscape) {
                ScientificLayout(model, insets, topBar)
            } else {
                StandardLayout(model, insets, topBar, onPickUnit = { unitSlot = it })
            }
            HistorySheet(
                visible = showHistory,
                entries = model.history,
                onDismiss = { showHistory = false },
                onPick = { entry ->
                    model.act { useValue(entry.value) }
                    showHistory = false
                },
                onDelete = model::deleteEntry,
                onClear = model::clearHistory,
            )
            UnitPicker(model, unitSlot, onDismiss = { unitSlot = null })
            SettingsSheet(model, showSettings, onDismiss = { showSettings = false })
        }
    }
}

/** Barre du haut : historique à gauche, menu (conversion, réglages) à droite. */
@Composable
private fun TopBar(model: CalculatorViewModel, modifier: Modifier, onHistory: () -> Unit, onSettings: () -> Unit) {
    val c = calcColors
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton("Historique", onHistory) { HistoryGlyph(c.operator) }
        Spacer(Modifier.weight(1f))
        Box {
            GlyphButton("Menu de la calculatrice", { menu = true }) { ModeGlyph(c.operator) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Conversion d'unités") },
                    trailingIcon = {
                        if (model.converterOn) Icon(LibreIcons.Check, contentDescription = "Activée", tint = c.operator, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        menu = false
                        model.setConverter(!model.converterOn)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Réglages") },
                    onClick = {
                        menu = false
                        onSettings()
                    },
                )
            }
        }
    }
}

// ---------- Portrait ----------

@Composable
private fun StandardLayout(
    model: CalculatorViewModel,
    insets: Modifier,
    topBar: @Composable (Modifier) -> Unit,
    onPickUnit: (UnitSlot) -> Unit,
) {
    val c = calcColors
    val d = model.display
    BoxWithConstraints(Modifier.fillMaxSize().then(insets)) {
        val side = 20.dp
        val gap = 16.dp
        // Touches rondes : la largeur fixe la taille, la hauteur la limite sur les écrans courts.
        val byWidth = (maxWidth - side * 2 - gap * 3) / 4
        val byHeight = (maxHeight - 300.dp - 14.dp * 4) / 5
        val key = min(min(byWidth, byHeight), 88.dp).coerceAtLeast(56.dp)
        val rowGap = 14.dp
        // Le 0 couvre deux touches et l'espace entre elles.
        val zeroWidth = (maxWidth - side * 2 + key * 2) / 3
        Column(Modifier.fillMaxSize().padding(horizontal = side)) {
            topBar(Modifier.padding(top = 4.dp))
            Spacer(Modifier.weight(1f))
            if (model.converterOn) {
                ConverterDisplay(model, onPickUnit, Modifier.fillMaxWidth())
            } else {
                Display(
                    display = d,
                    model = model,
                    expressionSize = 22.sp,
                    maxSize = 84.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
            }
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
                    KeyFor(digitKey(0), model, font, Modifier.width(zeroWidth).height(key), startAligned = true, startPadding = key * 0.36f)
                    KeyFor(KeySpec(",", KeyKind.Digit) { decimal() }, model, font, Modifier.size(key))
                    KeyFor(KeySpec("=", KeyKind.Operator) { equals() }, model, font, Modifier.size(key))
                }
            }
            Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
                if (!model.rotationHintSeen) {
                    Text("Tourner le téléphone : mode scientifique", color = c.secondary, fontSize = 12.sp, fontFamily = InterFamily)
                }
            }
        }
    }
}

/** Conversion : valeur saisie dans l'unité du haut, résultat dans l'unité du bas, bouton d'échange. */
@Composable
private fun ConverterDisplay(model: CalculatorViewModel, onPickUnit: (UnitSlot) -> Unit, modifier: Modifier) {
    val c = calcColors
    val d = model.display
    val from = model.fromUnit
    val to = model.toUnit
    val converted = model.convertedText()
    Column(modifier) {
        if (d.expression.isNotEmpty() && !d.isError) {
            Text(
                d.expression,
                color = c.secondary,
                fontSize = 18.sp,
                fontFamily = InterFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            UnitButton(from?.symbol ?: "—", from?.name, onClick = { onPickUnit(UnitSlot.From) })
            Spacer(Modifier.width(8.dp))
            Display(
                display = d,
                model = model,
                expressionSize = null,
                maxSize = 64.sp,
                modifier = Modifier.weight(1f).padding(end = 6.dp),
            )
        }
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(c.digit)
                    .semantics { contentDescription = "Inverser les unités" }
                    .clickable(role = Role.Button, onClick = model::swapUnits),
                contentAlignment = Alignment.Center,
            ) { SwapGlyph(c.operator) }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).height(0.5.dp).background(c.secondary.copy(alpha = 0.4f)))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            UnitButton(to?.symbol ?: "—", to?.name, onClick = { onPickUnit(UnitSlot.To) })
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = converted ?: "—",
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = TextStyle(
                    color = c.text,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Light,
                    fontSize = 64.sp,
                    letterSpacing = (-1).sp,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 64.sp, stepSize = 2.sp),
            )
        }
        if (model.category == UnitCategory.Currency) {
            Spacer(Modifier.height(4.dp))
            RatesNote(model)
        }
    }
}

/** Bouton d'unité (symbole + chevron) qui ouvre le choix des unités. */
@Composable
private fun UnitButton(symbol: String, name: String?, onClick: () -> Unit) {
    val c = calcColors
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .widthIn(max = 140.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.digit)
            .semantics { contentDescription = "Unité : ${name ?: symbol}. Modifier" }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            symbol,
            color = c.digitText,
            fontSize = 17.sp,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(4.dp))
        Icon(LibreIcons.ChevronDown, contentDescription = null, tint = c.operator, modifier = Modifier.size(16.dp))
    }
}

// ---------- Paysage ----------

@Composable
private fun ScientificLayout(model: CalculatorViewModel, insets: Modifier, topBar: @Composable (Modifier) -> Unit) {
    val c = calcColors
    val d = model.display
    val s = d.second
    fun fn(f: UnaryFn) = (if (s) f.second else f).let { g -> KeySpec(g.key, KeyKind.Scientific, active = s && g != f) { unary(g) } }
    fun sci(label: String, active: Boolean = false, action: Calculator.() -> Unit) =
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
            Box(Modifier.width(96.dp)) { topBar(Modifier) }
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
    val action: Calculator.() -> Unit,
)

private fun digitKey(n: Int) = KeySpec(n.toString(), KeyKind.Digit) { digit(n) }

private fun clearKey(d: CalcDisplay) = KeySpec(d.clearLabel, KeyKind.Function) { clearKey() }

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
private fun GlyphButton(description: String, onClick: () -> Unit, glyph: @Composable () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { glyph() }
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
                    copyText(context, model.currentValueText())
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
