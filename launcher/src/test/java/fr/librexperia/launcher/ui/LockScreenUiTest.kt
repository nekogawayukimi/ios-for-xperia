package fr.librexperia.launcher.ui

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import fr.librexperia.design.LibreTheme
import fr.librexperia.launcher.data.LockWeather
import fr.librexperia.launcher.lock.WeatherGauge
import fr.librexperia.launcher.notifications.LibreNotification
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Écran de verrouillage : jauge météo ronde et contenu masqué des notifications. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockScreenUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun weatherGaugeShowsTemperatureAndRange() {
        val w = LockWeather("Lyon", 12, 8, 15, "Ensoleillé", System.currentTimeMillis())
        compose.setContent { LibreTheme { WeatherGauge(w) } }
        compose.onNodeWithText("12°").assertExists()
        compose.onNodeWithText("8 15").assertExists()
        compose.onNodeWithText("Lyon").assertExists()
        compose.onNodeWithContentDescription("Ensoleillé, 12 degrés, minimum 8, maximum 15").assertExists()
    }

    @Test fun weatherGaugeWithoutData() {
        compose.setContent { LibreTheme { WeatherGauge(null) } }
        compose.onNodeWithContentDescription("Météo indisponible").assertExists()
    }

    private fun notification(): LibreNotification {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pi = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        return LibreNotification(
            key = "k", packageName = "fr.exemple", appLabel = "Messages", title = "Alice",
            text = "Code secret 1234", time = System.currentTimeMillis(), clearable = true,
            contentIntent = pi, smallIcon = null,
            replyAction = Notification.Action.Builder(null, "Répondre", pi).build(),
            isSensitive = false,
        )
    }

    @Test fun lockedNotificationHidesContentAndReply() {
        compose.setContent { LibreTheme { NotificationCard(notification(), hideContent = true, allowReply = false) { } } }
        compose.onNodeWithText("Code secret 1234").assertDoesNotExist()
        compose.onNodeWithText("Notification").assertExists()
        compose.onNodeWithText("Répondre").assertDoesNotExist()
    }

    @Test fun unlockedNotificationOffersReply() {
        compose.setContent { LibreTheme { NotificationCard(notification()) { } } }
        compose.onNodeWithText("Code secret 1234").assertExists()
        compose.onNodeWithText("Répondre").assertExists()
    }
}
