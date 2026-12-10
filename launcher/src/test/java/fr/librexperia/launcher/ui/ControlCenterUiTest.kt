package fr.librexperia.launcher.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.robolectric.annotation.Config
import fr.librexperia.design.LibreTheme
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.CcModule
import fr.librexperia.launcher.data.ControlCenterLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Centre de contrôle : disposition par défaut, mode modification, retrait et ajout de modules. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Écran du Xperia 10 IV (1080 × 2520, ~411 × 958 dp) : la liste d'ajout reste sous la grille.
@Config(qualifiers = "w411dp-h958dp-xxhdpi")
class ControlCenterUiTest {
    @get:Rule val compose = createComposeRule()

    // Méthode JUnit : elle doit renvoyer Unit (runBlocking renverrait les préférences écrites).
    @Before fun reset() {
        runBlocking { LibreLauncherApp.instance.settings.setControlCenter(ControlCenterLayout.DEFAULT) }
    }

    private fun show() {
        compose.setContent { LibreTheme { ControlCenter(progress = { 1f }, onClose = {}) } }
        compose.waitForIdle()
    }

    @Test fun defaultModulesAreShown() {
        show()
        ControlCenterLayout.DEFAULT.forEach { compose.onNodeWithTag("cc:${it.name}").assertExists() }
        compose.onNodeWithTag("cc:${CcModule.Alarm.name}").assertDoesNotExist()
    }

    @Test fun editRemoveAddAndSave() {
        show()
        compose.onNodeWithContentDescription("Modifier le centre de contrôle").performClick()
        compose.onNodeWithText("OK").assertIsDisplayed()

        compose.onNodeWithTag("cc-remove:${CcModule.Camera.name}").performClick()
        compose.onNodeWithTag("cc:${CcModule.Camera.name}").assertDoesNotExist()
        compose.onNodeWithTag("cc-add:${CcModule.Camera.name}").assertExists()

        compose.onNodeWithTag("cc-add:${CcModule.Alarm.name}").performScrollTo().performClick()
        compose.onNodeWithTag("cc:${CcModule.Alarm.name}").assertExists()

        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").assertDoesNotExist()

        val expected = ControlCenterLayout.DEFAULT - CcModule.Camera + CcModule.Alarm
        compose.waitUntil(5_000) { runBlocking { LibreLauncherApp.instance.settings.snapshot.first().controlCenter } == expected }
        assertEquals(expected, runBlocking { LibreLauncherApp.instance.settings.snapshot.first().controlCenter })
    }
}
