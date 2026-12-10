package fr.librexperia.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.calculator.engine.CalcDisplay
import fr.librexperia.calculator.engine.Calculator
import fr.librexperia.calculator.engine.HistoryEntry
import fr.librexperia.calculator.widget.CalculatorWidget

/** Garde la calculatrice à travers les rotations et enregistre l'historique. */
class CalculatorViewModel(app: Application) : AndroidViewModel(app) {
    private val store = HistoryStore(app)
    private val calc = Calculator()

    val history = mutableStateListOf<HistoryEntry>()

    var display: CalcDisplay by mutableStateOf(calc.display())
        private set

    /** Nombre de chiffres significatifs affichés : 12 en portrait, 16 en paysage. */
    var maxDigits: Int = 12
        set(value) {
            field = value
            refresh()
        }

    var rotationHintSeen by mutableStateOf(store.rotationHintSeen)
        private set

    init {
        val saved = store.load()
        calc.history.addAll(saved)
        history.addAll(saved)
        if (store.angle != calc.angle) calc.toggleAngle()
        calc.onHistory = { entry ->
            history.add(0, entry)
            while (history.size > HistoryStore.MAX) history.removeAt(history.lastIndex)
            store.save(history)
            CalculatorWidget.update(getApplication())
        }
        refresh()
    }

    /** Exécute une action sur la calculatrice puis rafraîchit l'affichage. */
    fun act(block: Calculator.() -> Unit) {
        calc.block()
        if (calc.angle != store.angle) store.angle = calc.angle
        refresh()
    }

    fun currentValueText(): String = calc.currentValue().stripTrailingZeros().toPlainString().replace('.', ',')

    fun clearHistory() {
        calc.history.clear()
        history.clear()
        store.save(emptyList())
        CalculatorWidget.update(getApplication())
    }

    fun markRotationHintSeen() {
        if (!rotationHintSeen) {
            rotationHintSeen = true
            store.rotationHintSeen = true
        }
    }

    val angle: AngleMode get() = calc.angle

    private fun refresh() {
        display = calc.display(maxDigits)
    }
}
