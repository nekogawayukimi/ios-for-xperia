package fr.librexperia.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.calculator.engine.CalcDisplay
import fr.librexperia.calculator.engine.CalcFormat
import fr.librexperia.calculator.engine.Calculator
import fr.librexperia.calculator.engine.HistoryEntry
import fr.librexperia.calculator.engine.MeasureUnit
import fr.librexperia.calculator.engine.UnitCategory
import fr.librexperia.calculator.engine.Units
import fr.librexperia.calculator.widget.CalculatorWidget
import kotlinx.coroutines.launch

/** Garde la calculatrice à travers les rotations, enregistre l'historique et l'état de la conversion. */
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

    /** Faux quand une feuille est ouverte (la recherche d'unités reçoit alors le clavier physique). */
    var keyboardEnabled = true

    var rotationHintSeen by mutableStateOf(store.rotationHintSeen)
        private set
    var haptics by mutableStateOf(store.haptics)
        private set
    var keepHistory by mutableStateOf(store.keepHistory)
        private set

    // ---------- Conversion d'unités ----------

    var converterOn by mutableStateOf(store.converterOn)
        private set
    var category by mutableStateOf(store.category)
        private set
    var fromId by mutableStateOf(store.units(store.category).first)
        private set
    var toId by mutableStateOf(store.units(store.category).second)
        private set
    var rates by mutableStateOf(store.ratesJson?.let(RatesClient::parse))
        private set
    var ratesLoading by mutableStateOf(false)
        private set

    val currencyUnits: List<MeasureUnit> get() = rates?.let { Units.currencies(it.values) } ?: emptyList()
    val categoryUnits: List<MeasureUnit> get() = Units.of(category, currencyUnits)
    val fromUnit: MeasureUnit? get() = Units.byId(fromId, currencyUnits)?.takeIf { it.category == category }
    val toUnit: MeasureUnit? get() = Units.byId(toId, currencyUnits)?.takeIf { it.category == category }

    init {
        val saved = if (store.keepHistory) store.load() else emptyList()
        calc.history.addAll(saved)
        history.addAll(saved)
        if (store.angle != calc.angle) calc.toggleAngle()
        calc.onHistory = { entry ->
            history.add(0, entry)
            while (history.size > HistoryStore.MAX) history.removeAt(history.lastIndex)
            persistHistory()
        }
        if (converterOn && category == UnitCategory.Currency) loadRates()
        refresh()
    }

    /** Exécute une action sur la calculatrice puis rafraîchit l'affichage. */
    fun act(block: Calculator.() -> Unit) {
        calc.block()
        if (calc.angle != store.angle) store.angle = calc.angle
        refresh()
    }

    fun currentValueText(): String = calc.currentValue().stripTrailingZeros().toPlainString().replace('.', ',')

    /** Valeur convertie dans l'unité du bas, ou null (erreur, unités indisponibles). */
    fun convertedText(): String? {
        if (display.isError) return null
        val from = fromUnit ?: return null
        val to = toUnit ?: return null
        return runCatching { CalcFormat.value(Units.convert(calc.currentValue(), from, to), maxDigits) }.getOrNull()
    }

    fun setConverter(on: Boolean) {
        converterOn = on
        store.converterOn = on
        if (on && category == UnitCategory.Currency) loadRates()
    }

    fun selectCategory(cat: UnitCategory) {
        category = cat
        store.category = cat
        val (f, t) = store.units(cat)
        fromId = f
        toId = t
        if (cat == UnitCategory.Currency) loadRates()
    }

    fun setFrom(id: String) {
        if (id == toId) toId = fromId
        fromId = id
        store.setUnits(category, fromId, toId)
    }

    fun setTo(id: String) {
        if (id == fromId) fromId = toId
        toId = id
        store.setUnits(category, fromId, toId)
    }

    /** Inverse les unités : la valeur convertie devient la valeur saisie. */
    fun swapUnits() {
        val from = fromUnit
        val to = toUnit
        val converted = if (from != null && to != null && !display.isError) {
            runCatching { Units.convert(calc.currentValue(), from, to) }.getOrNull()
        } else {
            null
        }
        val f = fromId
        fromId = toId
        toId = f
        store.setUnits(category, fromId, toId)
        if (converted != null) act { useValue(converted) }
    }

    fun loadRates(force: Boolean = false) {
        if (ratesLoading) return
        ratesLoading = true
        viewModelScope.launch {
            try {
                RatesClient.get(store, force)?.let { rates = it }
            } finally {
                ratesLoading = false
            }
        }
    }

    // ---------- Historique et réglages ----------

    fun deleteEntry(entry: HistoryEntry) {
        calc.history.remove(entry)
        history.remove(entry)
        persistHistory()
    }

    fun clearHistory() {
        calc.history.clear()
        history.clear()
        persistHistory()
    }

    fun updateHaptics(on: Boolean) {
        haptics = on
        store.haptics = on
    }

    fun updateKeepHistory(on: Boolean) {
        keepHistory = on
        store.keepHistory = on
        persistHistory()
    }

    fun setAngle(mode: AngleMode) {
        if (calc.angle != mode) act { toggleAngle() }
    }

    fun markRotationHintSeen() {
        if (!rotationHintSeen) {
            rotationHintSeen = true
            store.rotationHintSeen = true
        }
    }

    private fun persistHistory() {
        store.save(if (keepHistory) history else emptyList())
        CalculatorWidget.update(getApplication())
    }

    private fun refresh() {
        display = calc.display(maxDigits)
    }
}
