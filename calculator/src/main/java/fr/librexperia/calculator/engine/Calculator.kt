package fr.librexperia.calculator.engine

import java.math.BigDecimal
import kotlin.random.Random

/** Un calcul terminé, gardé dans l'historique. */
data class HistoryEntry(
    val expression: String,
    val result: String,
    val value: BigDecimal,
    /** Heure du calcul (ms depuis 1970), pour grouper l'historique par jour. */
    val time: Long = 0L,
)

/** Ce que l'écran doit afficher. */
data class CalcDisplay(
    /** Ligne principale (saisie ou résultat), ou « Erreur ». */
    val main: String,
    /** Ligne d'expression au-dessus (« 1 250 × 12 »). */
    val expression: String,
    /** « ⌫ » pendant une saisie au clavier, « C » sur un résultat de fonction, « AC » sinon. */
    val clearLabel: String,
    /** Opérateur en attente d'un second nombre (sa touche est mise en évidence). */
    val pendingOp: BinOp?,
    val isError: Boolean,
    val angle: AngleMode,
    val second: Boolean,
    val hasMemory: Boolean,
    val openParens: Int,
)

/**
 * Machine à états de la calculatrice, indépendante d'Android (testée en JVM).
 * L'expression complète est gardée et calculée avec les priorités usuelles
 * (2 + 3 × 4 = 14) ; les fonctions scientifiques s'appliquent à la valeur affichée.
 */
class Calculator(
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Nombre en cours : saisi au clavier ([typed] non nul) ou issu d'une fonction/constante. */
    private data class Operand(val value: BigDecimal, val label: String, val typed: String? = null)

    private val tokens = mutableListOf<Tok>()
    private var operand: Operand? = null
    private var shown: BigDecimal = BigDecimal.ZERO
    private var result: HistoryEntry? = null
    private var repeat: Pair<BinOp, BigDecimal>? = null
    private var error = false

    var angle: AngleMode = AngleMode.Degrees
        private set
    var second: Boolean = false
        private set
    var memory: BigDecimal? = null
        private set

    /** Calculs terminés, du plus récent au plus ancien. */
    val history = ArrayDeque<HistoryEntry>()

    /** Appelé à chaque nouvel élément d'historique (pour l'enregistrer). */
    var onHistory: (HistoryEntry) -> Unit = {}

    val maxDigits = 16

    companion object {
        const val BACKSPACE = "⌫"
    }

    // ---------- Touches ----------

    fun digit(d: Int) {
        require(d in 0..9)
        startFreshIfNeeded()
        val current = operand?.typed
        val next = when {
            current == null -> d.toString()
            current == "0" -> d.toString()
            current == "-0" -> "-$d"
            current.count { it.isDigit() } >= maxDigits -> return
            else -> current + d
        }
        setTyped(next)
    }

    fun decimal() {
        startFreshIfNeeded()
        val current = operand?.typed
        val next = when {
            current == null -> "0."
            '.' in current -> return
            else -> "$current."
        }
        setTyped(next)
    }

    fun operator(op: BinOp) {
        if (error) return
        result?.let { r ->
            tokens.clear()
            tokens += Tok.Num(r.value, CalcFormat.value(r.value))
            result = null
        }
        val o = operand
        when {
            o != null -> {
                pushImplicitMultiply()
                tokens += Tok.Num(o.value, o.label)
                operand = null
            }
            tokens.lastOrNull() is Tok.Op -> tokens.removeAt(tokens.lastIndex)
            tokens.isEmpty() -> tokens += Tok.Num(shown, CalcFormat.value(shown))
            tokens.last() == Tok.LParen -> {
                if (op == BinOp.Sub) setTyped("-0")
                return
            }
        }
        tokens += Tok.Op(op)
        preview()
    }

    fun openParen() {
        if (error) reset()
        startFreshIfNeeded()
        val o = operand
        if (o != null) {
            pushImplicitMultiply()
            tokens += Tok.Num(o.value, o.label)
            operand = null
            tokens += Tok.Op(BinOp.Mul)
        } else if (tokens.lastOrNull() == Tok.RParen || tokens.lastOrNull() is Tok.Num) {
            tokens += Tok.Op(BinOp.Mul)
        }
        tokens += Tok.LParen
    }

    fun closeParen() {
        if (error || openParens() == 0) return
        val o = operand
        if (o != null) {
            pushImplicitMultiply()
            tokens += Tok.Num(o.value, o.label)
            operand = null
        } else if (tokens.last() is Tok.Op || tokens.last() == Tok.LParen) {
            return
        }
        tokens += Tok.RParen
        preview()
    }

    fun unary(fn: UnaryFn) {
        if (error) return
        val (value, label) = takeTarget() ?: return
        guard {
            val v = fn.apply(value, angle)
            setValue(v, fn.label(label))
        }
        second = false
    }

    fun percent() {
        if (error) return
        val (value, label) = takeTarget() ?: return
        guard {
            val last = tokens.lastOrNull()
            val v = if (last is Tok.Op && (last.op == BinOp.Add || last.op == BinOp.Sub)) {
                // 200 + 10 % = 220 : le pourcentage porte sur ce qui précède.
                val base = CalcMath.evaluate(tokens.subList(groupStart(), tokens.size - 1).toList())
                base.multiply(value, CalcMath.MC).divide(BigDecimal(100), CalcMath.MC)
            } else {
                value.divide(BigDecimal(100), CalcMath.MC)
            }
            setValue(CalcMath.clean(v), "$label %")
        }
    }

    fun negate() {
        if (error) return
        val o = operand
        when {
            o?.typed != null -> setTyped(if (o.typed.startsWith("-")) o.typed.removePrefix("-") else "-${o.typed}")
            o != null -> setValue(o.value.negate(), "−(${o.label})")
            result != null -> {
                val r = result!!.value.negate()
                tokens.clear()
                result = null
                setValue(r, CalcFormat.value(r))
            }
            else -> setTyped("-0")
        }
    }

    fun constant(name: String, value: BigDecimal) {
        if (error) reset()
        startFreshIfNeeded()
        setValue(value, name)
    }

    fun pi() = constant("π", BigDecimal(Math.PI).round(CalcMath.RESULT_MC))
    fun e() = constant("e", BigDecimal(Math.E).round(CalcMath.RESULT_MC))
    fun rand() {
        val v = CalcMath.clean(BigDecimal(random.nextDouble()).round(CalcMath.RESULT_MC))
        constant(CalcFormat.value(v), v)
    }

    fun equals() {
        if (error) return
        if (result != null) {
            val (op, b) = repeat ?: return
            val a = result!!.value
            guard {
                val v = CalcMath.clean(CalcMath.binary(op, a, b))
                finish("${CalcFormat.value(a)} ${op.symbol} ${CalcFormat.value(b)}", v)
            }
            return
        }
        val o = operand
        if (o != null) {
            pushImplicitMultiply()
            tokens += Tok.Num(o.value, o.label)
            operand = null
        }
        while (tokens.isNotEmpty() && (tokens.last() is Tok.Op || tokens.last() == Tok.LParen)) tokens.removeAt(tokens.lastIndex)
        if (tokens.isEmpty()) return
        repeat(openParens()) { tokens += Tok.RParen }
        val n = tokens.size
        repeat = if (n >= 3 && tokens[n - 1] is Tok.Num && tokens[n - 2] is Tok.Op && depthAt(n - 2) == 0) {
            (tokens[n - 2] as Tok.Op).op to (tokens[n - 1] as Tok.Num).value
        } else {
            null
        }
        guard {
            val v = CalcMath.evaluate(tokens)
            finish(expressionText(), v)
        }
    }

    /** Touche d'effacement : ⌫ efface un chiffre, C la valeur en cours, AC tout. */
    fun clearKey() {
        if (display().clearLabel == BACKSPACE) backspace() else clear()
    }

    /** C : efface la saisie en cours ; AC : remet tout à zéro (mémoire et unité d'angle gardées). */
    fun clear() {
        if (operand != null && result == null && !error) {
            operand = null
            preview()
        } else {
            reset()
        }
    }

    /** Efface le dernier chiffre saisi (balayage sur l'affichage). */
    fun backspace() {
        val t = operand?.typed ?: return
        if (result != null || error) return
        val next = t.dropLast(1)
        if (next.isEmpty() || next == "-") {
            operand = null
            preview()
        } else {
            setTyped(next)
        }
    }

    fun toggleSecond() { second = !second }

    fun toggleAngle() {
        angle = if (angle == AngleMode.Degrees) AngleMode.Radians else AngleMode.Degrees
    }

    fun memoryClear() { memory = null }
    fun memoryAdd() { if (!error) memory = CalcMath.clean((memory ?: BigDecimal.ZERO).add(currentValue(), CalcMath.MC)) }
    fun memorySubtract() { if (!error) memory = CalcMath.clean((memory ?: BigDecimal.ZERO).subtract(currentValue(), CalcMath.MC)) }
    fun memoryRecall() { memory?.let { constant(CalcFormat.value(it), it) } }

    /** Colle un nombre ; renvoie false si le texte n'en est pas un. */
    fun paste(text: String): Boolean {
        val v = CalcFormat.parse(text) ?: return false
        if (error) reset()
        startFreshIfNeeded()
        val plain = v.stripTrailingZeros().toPlainString()
        if (plain.count { it.isDigit() } <= maxDigits && !plain.contains('E')) setTyped(plain) else setValue(v, CalcFormat.value(v))
        return true
    }

    /** Reprend une valeur de l'historique comme nombre en cours. */
    fun useValue(v: BigDecimal) = constant(CalcFormat.value(v), v)

    /** Valeur affichée (copiée dans le presse-papiers, ajoutée à la mémoire). */
    fun currentValue(): BigDecimal = operand?.value ?: result?.value ?: shown

    // ---------- Affichage ----------

    fun display(maxDigits: Int = 12): CalcDisplay {
        val o = operand
        val main = when {
            error -> "Erreur"
            o?.typed != null -> CalcFormat.typed(o.typed)
            o != null -> CalcFormat.value(o.value, maxDigits)
            result != null -> CalcFormat.value(result!!.value, maxDigits)
            else -> CalcFormat.value(shown, maxDigits)
        }
        val expr = when {
            result != null -> result!!.expression
            else -> expressionText()
        }
        return CalcDisplay(
            main = main,
            expression = expr,
            clearLabel = when {
                o == null || result != null || error -> "AC"
                o?.typed != null -> BACKSPACE
                else -> "C"
            },
            pendingOp = if (o == null && result == null) (tokens.lastOrNull() as? Tok.Op)?.op else null,
            isError = error,
            angle = angle,
            second = second,
            hasMemory = memory != null,
            openParens = openParens(),
        )
    }

    // ---------- Interne ----------

    private fun reset() {
        tokens.clear()
        operand = null
        shown = BigDecimal.ZERO
        result = null
        repeat = null
        error = false
    }

    /** Après « = » ou une erreur, un nouveau nombre commence un nouveau calcul. */
    private fun startFreshIfNeeded() {
        if (error || result != null) reset()
        if (operand?.typed == null && operand != null) operand = null
    }

    private fun setTyped(text: String) {
        operand = Operand(BigDecimal(text.trimEnd('.').let { if (it == "-" || it.isEmpty()) "0" else it }), CalcFormat.typed(text), text)
    }

    private fun setValue(v: BigDecimal, label: String) {
        operand = Operand(v, label)
    }

    /** Valeur visée par une fonction : saisie en cours, résultat, ou groupe entre parenthèses. */
    private fun takeTarget(): Pair<BigDecimal, String>? {
        operand?.let { return it.value to it.label }
        result?.let { r ->
            tokens.clear()
            result = null
            return r.value to CalcFormat.value(r.value)
        }
        if (tokens.lastOrNull() == Tok.RParen) {
            var depth = 0
            var i = tokens.lastIndex
            while (i >= 0) {
                when (tokens[i]) {
                    Tok.RParen -> depth++
                    Tok.LParen -> { depth--; if (depth == 0) break }
                    else -> {}
                }
                i--
            }
            val group = tokens.subList(i, tokens.size).toList()
            val label = expressionOf(group)
            return guardValue { CalcMath.evaluate(group) }?.also {
                repeat(group.size) { tokens.removeAt(tokens.lastIndex) }
            }?.let { it to label }
        }
        return shown to CalcFormat.value(shown)
    }

    private fun pushImplicitMultiply() {
        if (tokens.lastOrNull() == Tok.RParen || tokens.lastOrNull() is Tok.Num) tokens += Tok.Op(BinOp.Mul)
    }

    private fun finish(expression: String, v: BigDecimal) {
        val entry = HistoryEntry(expression, CalcFormat.value(v), v, now())
        result = entry
        shown = v
        tokens.clear()
        history.addFirst(entry)
        while (history.size > 100) history.removeLast()
        onHistory(entry)
    }

    /** Montre le résultat partiel pendant la saisie (2 + 3 × → 5). */
    private fun preview() {
        if (operand != null) return
        guardValue { CalcMath.evaluate(tokens) }?.let { shown = it }
    }

    private fun openParens(): Int = tokens.count { it == Tok.LParen } - tokens.count { it == Tok.RParen }

    private fun depthAt(index: Int): Int {
        var d = 0
        for (i in 0 until index) {
            if (tokens[i] == Tok.LParen) d++ else if (tokens[i] == Tok.RParen) d--
        }
        return d
    }

    /** Début du groupe courant (après la dernière parenthèse ouverte non fermée). */
    private fun groupStart(): Int {
        var depth = 0
        for (i in tokens.indices.reversed()) {
            when (tokens[i]) {
                Tok.RParen -> depth++
                Tok.LParen -> if (depth == 0) return i + 1 else depth--
                else -> {}
            }
        }
        return 0
    }

    private fun expressionText(): String {
        val base = expressionOf(tokens)
        val o = operand ?: return base
        return when {
            base.isEmpty() -> o.label
            base.endsWith("(") -> base + o.label
            else -> "$base ${o.label}"
        }
    }

    private fun expressionOf(list: List<Tok>): String = buildString {
        for (t in list) {
            when (t) {
                is Tok.Num -> { if (isNotEmpty() && !endsWith("(")) append(' '); append(t.label) }
                is Tok.Op -> append(' ').append(t.op.symbol)
                Tok.LParen -> { if (isNotEmpty() && !endsWith("(")) append(' '); append('(') }
                Tok.RParen -> append(')')
            }
        }
    }.trim()

    private inline fun guard(block: () -> Unit) {
        try {
            block()
        } catch (_: ArithmeticException) {
            error = true
            operand = null
            result = null
            tokens.clear()
        }
    }

    private inline fun <T> guardValue(block: () -> T): T? = try {
        block()
    } catch (_: ArithmeticException) {
        null
    }
}
