package fr.librexperia.calculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import fr.librexperia.calculator.ui.CalculatorScreen
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode

/** Calculatrice : standard en portrait, scientifique en paysage. */
class CalculatorActivity : ComponentActivity() {
    private val model: CalculatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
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
}
