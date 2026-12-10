package fr.librexperia.calculator

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import fr.librexperia.calculator.engine.BinOp
import fr.librexperia.calculator.ui.CalculatorScreen
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode

/** Calculatrice : standard en portrait, scientifique en paysage. */
class CalculatorActivity : ComponentActivity() {
    private val model: CalculatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            val settings = remember { LibreSettings(applicationContext) }
            val mode by settings.themeMode.collectAsState(initial = ThemeMode.Dark)
            LibreTheme(mode) {
                CalculatorScreen(model)
            }
        }
    }

    /** Clavier physique ou Bluetooth : chiffres, opérateurs, Entrée, Retour arrière, Échap. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (model.keyboardEnabled && event.action == KeyEvent.ACTION_DOWN && !event.isCtrlPressed && !event.isAltPressed) {
            val handled = when (event.keyCode) {
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_NUMPAD_EQUALS -> model.act { equals() }
                KeyEvent.KEYCODE_DEL -> model.act { backspace() }
                KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_CLEAR -> model.act { clear() }
                else -> when (val ch = event.unicodeChar.toChar()) {
                    in '0'..'9' -> model.act { digit(ch - '0') }
                    '.', ',' -> model.act { decimal() }
                    '+' -> model.act { operator(BinOp.Add) }
                    '-' -> model.act { operator(BinOp.Sub) }
                    '*', 'x', 'X' -> model.act { operator(BinOp.Mul) }
                    '/', ':' -> model.act { operator(BinOp.Div) }
                    '^' -> model.act { operator(BinOp.Pow) }
                    '%' -> model.act { percent() }
                    '(' -> model.act { openParen() }
                    ')' -> model.act { closeParen() }
                    '=' -> model.act { equals() }
                    else -> null
                }
            }
            if (handled != null) return true
        }
        return super.dispatchKeyEvent(event)
    }
}
