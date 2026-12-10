package fr.librexperia.calendar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import fr.librexperia.calendar.data.Alerts
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.calendar.widget.AgendaWidgets
import kotlinx.coroutines.launch

private enum class SettingsPage { DefaultAlert, DefaultAllDayAlert, DefaultCalendar }

/** Agendas affichés (par compte) et réglages de l'app. */
@Composable
fun CalendarsScreen(env: AgendaEnv, onClose: () -> Unit) {
    var page by remember { mutableStateOf<SettingsPage?>(null) }
    BackHandler { if (page != null) page = null else onClose() }
    val s = env.settings
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        env.scope.launch { env.prefs.setReminderNotifications(ok) }
        if (!ok) env.toaster.show("Autorisez les notifications pour recevoir les rappels.")
    }
    Box(Modifier.fillMaxSize()) {
        SubPage("Agendas", onClose) {
            if (env.calendars.isEmpty()) {
                Text(
                    "Aucun agenda sur le téléphone. Ajoutez un compte (Google, Exchange) dans les Paramètres d'Android, ou créez un agenda local.",
                    style = Libre.type.body, color = Libre.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
            env.calendars.groupBy { it.accountName }.forEach { (account, list) ->
                SectionHeader(account.ifBlank { "Sur le téléphone" })
                CellGroup {
                    list.forEachIndexed { i, c ->
                        val shown = c.id !in s.hidden
                        CellRow(
                            c.name,
                            subtitle = when {
                                c.accountType == CalendarContract.ACCOUNT_TYPE_LOCAL -> "Local, non synchronisé"
                                !c.writable -> "Lecture seule"
                                else -> null
                            },
                            leading = { Box(Modifier.size(14.dp).clip(CircleShape).background(AgendaColors.event(c.color))) },
                            trailing = {
                                LibreSwitch(shown, { on ->
                                    env.scope.launch {
                                        env.prefs.setHidden(c.id, !on)
                                        AgendaWidgets.refresh(env.context)
                                    }
                                })
                            },
                            showDivider = i < list.lastIndex,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            CellGroup {
                CellRow(
                    "Créer un agenda local",
                    subtitle = "Stocké uniquement sur ce téléphone",
                    titleColor = AgendaColors.accent(),
                    showDivider = false,
                    onClick = { env.write("Agenda « Perso » créé") { createLocalCalendar() != null } },
                )
            }

            SectionHeader("Apparence")
            SegmentedControl(
                options = listOf("Sombre", "Clair", "Système"),
                selected = when (s.themeMode) { ThemeMode.Dark -> 0; ThemeMode.Light -> 1; ThemeMode.System -> 2 },
                onSelect = { i -> env.scope.launch { env.prefs.setTheme(listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)[i]) } },
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            )

            SectionHeader("Nouveaux événements")
            CellGroup {
                CellRow("Agenda par défaut", value = env.calendar(env.defaultCalendarId())?.name ?: "Aucun", showChevron = true, onClick = { page = SettingsPage.DefaultCalendar })
                CellRow("Alerte par défaut", value = Alerts.label(s.defaultAlert, false), showChevron = true, onClick = { page = SettingsPage.DefaultAlert })
                CellRow("Alerte « toute la journée »", value = Alerts.label(s.defaultAllDayAlert, true), showChevron = true, showDivider = false, onClick = { page = SettingsPage.DefaultAllDayAlert })
            }

            SectionHeader("Affichage et rappels")
            CellGroup {
                CellRow("Numéros de semaine", trailing = {
                    LibreSwitch(s.showWeekNumbers, { on -> env.scope.launch { env.prefs.setWeekNumbers(on) } })
                })
                CellRow(
                    "Notifications de rappel",
                    subtitle = "À activer si aucune autre app d'agenda n'affiche déjà les rappels",
                    showDivider = false,
                    trailing = {
                        LibreSwitch(s.reminderNotifications, { on ->
                            val needs = Build.VERSION.SDK_INT >= 33 &&
                                env.context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            if (on && needs) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else env.scope.launch { env.prefs.setReminderNotifications(on) }
                        })
                    },
                )
            }
            Text(
                "Masquer un agenda ne le supprime pas : il reste visible dans les autres apps.",
                style = Libre.type.footnote, color = Libre.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp),
            )
        }

        AnimatedVisibility(page != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
            when (page) {
                SettingsPage.DefaultAlert -> OptionsPage("Alerte par défaut", Alerts.timed.map { Alerts.label(it, false) }, Alerts.timed.indexOf(s.defaultAlert), { page = null }) { i ->
                    env.scope.launch { env.prefs.setDefaultAlert(Alerts.timed[i], allDay = false) }
                    page = null
                }
                SettingsPage.DefaultAllDayAlert -> OptionsPage("Alerte « toute la journée »", Alerts.allDay.map { Alerts.label(it, true) }, Alerts.allDay.indexOf(s.defaultAllDayAlert), { page = null }) { i ->
                    env.scope.launch { env.prefs.setDefaultAlert(Alerts.allDay[i], allDay = true) }
                    page = null
                }
                SettingsPage.DefaultCalendar -> {
                    val list = env.writableCalendars
                    OptionsPage("Agenda par défaut", list.map { "${it.name} · ${it.accountName}" }, list.indexOfFirst { it.id == env.defaultCalendarId() }, { page = null }) { i ->
                        env.scope.launch { env.prefs.setDefaultCalendar(list[i].id) }
                        page = null
                    }
                }
                null -> Unit
            }
        }
    }
}
