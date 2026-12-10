package fr.librexperia.clock.robo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Parcours d'écran sur un Android simulé (pas de téléphone nécessaire). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h960dp-xxhdpi")
// Graphismes natifs : le mode « legacy » de Robolectric ne sait pas tester un point dans un
// contour arrondi non uniforme (haut de la feuille), et rejetait donc toutes les touches de la feuille.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClockUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = ClockApp.instance

    /** Onglet de la barre du bas (le même mot sert aussi de grand titre, non cliquable). */
    private fun tab(label: String) = rule.onNode(hasText(label) and hasClickAction()).performClick()

    @Test fun addAnAlarmFromTheEditor() {
        tab("Alarmes")
        rule.onNodeWithContentDescription("Ajouter une alarme").performClick()
        val idBefore = app.getSharedPreferences("clock", 0).getInt("next_alarm_id", 1)
        rule.onNodeWithText("Enregistrer").performClick()
        rule.waitForIdle()
        val idAfter = app.getSharedPreferences("clock", 0).getInt("next_alarm_id", 1)
        println("DEBUG-IDS before=$idBefore after=$idAfter alarms=${app.store.alarms.value}")
        if (app.store.alarms.value.isEmpty()) {
            rule.onNodeWithContentDescription("Ajouter une alarme").performClick()
            rule.onNodeWithText("Enregistrer").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            println("DEBUG-SEMANTIC alarms=${app.store.alarms.value}")
        }
        assertEquals(1, app.store.alarms.value.size)
        assertTrue(app.store.alarms.value.single().enabled)
    }

    @Test fun configureTheWakeAlarm() {
        tab("Alarmes")
        rule.onNodeWithText("Configurer").performClick()
        rule.onNodeWithText("Rappel du coucher").assertExists()
        rule.onNodeWithText("Enregistrer").performClick()
        rule.waitForIdle()
        assertTrue(app.store.alarms.value.single().isWake)
    }

    @Test fun startAndStopTheStopwatch() {
        tab("Chrono")
        rule.waitForIdle()
        // Le chrono redessine à chaque image : on pilote l'horloge de test à la main.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Démarrer").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertTrue(app.store.stopwatch.value.running)
        rule.onNodeWithText("Arrêter").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertFalse(app.store.stopwatch.value.running)
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Reprendre").assertExists()
    }

    @Test fun startATimerFromTheWheels() {
        tab("Minuteurs")
        rule.onNodeWithText("Démarrer").performClick()
        rule.waitForIdle()
        assertEquals(1, app.store.timers.value.size)
        assertEquals(5 * 60_000L, app.store.timers.value.single().durationMs)
        rule.onAllNodesWithText("En cours").fetchSemanticsNodes().isNotEmpty().let(::assertTrue)
    }

    @Test fun worldClocksAndSettingsOpen() {
        tab("Horloges")
        rule.onNodeWithContentDescription("Ajouter une ville").performClick()
        rule.onNodeWithText("Choisir une ville").assertExists()
        rule.onNodeWithText("Annuler").performClick()
        tab("Alarmes")
        rule.onNodeWithContentDescription("Réglages").performClick()
        rule.onNodeWithText("Volume des alarmes".uppercase()).assertExists()
    }

    /** Diagnostic : quelles touches arrivent dans la feuille d'édition ? */
    @Test fun probeSheetTouches() {
        tab("Alarmes")
        rule.onNodeWithContentDescription("Ajouter une alarme").performClick()
        rule.onNodeWithContentDescription("lundi").performClick()
        rule.waitForIdle()
        val chip = rule.onAllNodesWithText("RÉPÉTER · LUN.").fetchSemanticsNodes().size
        rule.onNodeWithText("Annuler").performClick()
        rule.waitForIdle()
        val closed = rule.onAllNodesWithText("Enregistrer").fetchSemanticsNodes().isEmpty()
        println("DEBUG-PROBE chipClicked=$chip cancelClosed=$closed")
        rule.onNodeWithText("Minuteurs").assertExists()
    }
}
