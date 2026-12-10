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
import fr.librexperia.calendar.data.AgendaCalendar
import fr.librexperia.calendar.data.Alerts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.calendar.widget.AgendaWidgets
import kotlinx.coroutines.launch

private enum class SettingsPage { DefaultAlert, DefaultAllDayAlert, DefaultCalendar, DefaultDuration, EditCalendar }

/** Couleurs proposées pour un agenda local. */
private val calendarPalette = listOf(
    0xFFFF4D5E, 0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF64D2FF, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFAC8E68,
).map { it.toInt() }

private val durations = listOf(15, 30, 45, 60, 90, 120)

private fun durationLabel(m: Int): String = when {
    m < 60 -> "$m minutes"
    m == 60 -> "1 heure"
    m % 60 == 0 -> "${m / 60} heures"
    else -> "${m / 60} h ${m % 60}"
}

/** Agendas affichés (par compte) et réglages de l'app. */
@Composable
fun CalendarsScreen(env: AgendaEnv, onClose: () -> Unit) {
    var page by remember { mutableStateOf<SettingsPage?>(null) }
    /** Agenda local en cours de modification (null = création). */
    var editing by remember { mutableStateOf<AgendaCalendar?>(null) }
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
                            onClick = if (c.accountType == CalendarContract.ACCOUNT_TYPE_LOCAL) ({ editing = c; page = SettingsPage.EditCalendar }) else null,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            CellGroup {
                CellRow(
                    "Ajouter un agenda local",
                    subtitle = "Stocké uniquement sur ce téléphone",
                    titleColor = AgendaColors.accent(),
                    showDivider = false,
                    onClick = { editing = null; page = SettingsPage.EditCalendar },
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
                CellRow("Durée par défaut", value = durationLabel(s.defaultDuration), showChevron = true, onClick = { page = SettingsPage.DefaultDuration })
                CellRow("Alerte par défaut", value = Alerts.label(s.defaultAlert, false), showChevron = true, onClick = { page = SettingsPage.DefaultAlert })
                CellRow("Alerte « toute la journée »", value = Alerts.label(s.defaultAllDayAlert, true), showChevron = true, showDivider = false, onClick = { page = SettingsPage.DefaultAllDayAlert })
            }

            SectionHeader("Affichage")
            CellGroup {
                CellRow("La semaine commence le", trailing = {
                    SegmentedControl(
                        options = listOf("Lundi", "Dimanche"),
                        selected = if (s.weekStartsSunday) 1 else 0,
                        onSelect = { i -> env.scope.launch { env.prefs.setWeekStartsSunday(i == 1); AgendaWidgets.refresh(env.context) } },
                        modifier = Modifier.width(170.dp),
                    )
                })
                CellRow("Numéros de semaine", trailing = {
                    LibreSwitch(s.showWeekNumbers, { on -> env.scope.launch { env.prefs.setWeekNumbers(on) } })
                })
                CellRow("Mois : titres des événements", subtitle = "Plutôt qu'un point sous chaque jour", trailing = {
                    LibreSwitch(s.monthDetails, { on -> env.scope.launch { env.prefs.setMonthDetails(on) } })
                })
                CellRow("Événements refusés", showDivider = false, trailing = {
                    LibreSwitch(s.showDeclined, { on -> env.scope.launch { env.prefs.setShowDeclined(on) } })
                })
            }

            SectionHeader("Rappels")
            CellGroup {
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
                SettingsPage.DefaultDuration -> OptionsPage("Durée par défaut", durations.map(::durationLabel), durations.indexOf(s.defaultDuration), { page = null }) { i ->
                    env.scope.launch { env.prefs.setDefaultDuration(durations[i]) }
                    page = null
                }
                SettingsPage.EditCalendar -> CalendarEditPage(env, editing, onBack = { page = null })
                null -> Unit
            }
        }
    }
}

/** Création ou modification d'un agenda local : nom, couleur, suppression. */
@Composable
private fun CalendarEditPage(env: AgendaEnv, cal: AgendaCalendar?, onBack: () -> Unit) {
    var name by remember(cal) { mutableStateOf(cal?.name ?: "") }
    var color by remember(cal) { mutableStateOf(cal?.color ?: calendarPalette[0]) }
    var confirm by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        SubPage(if (cal == null) "Nouvel agenda" else "Modifier l'agenda", onBack) {
            CellGroup {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp)) {
                    if (name.isEmpty()) Text("Nom de l'agenda", style = Libre.type.body, color = Libre.colors.textTertiary)
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        singleLine = true,
                        textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                        cursorBrush = SolidColor(AgendaColors.accent()),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            SectionHeader("Couleur")
            CellGroup {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    calendarPalette.forEach { c ->
                        val selected = c == color
                        Box(
                            Modifier.size(34.dp).clip(CircleShape)
                                .border(2.dp, if (selected) Libre.colors.textPrimary else Color.Transparent, CircleShape)
                                .padding(4.dp).clip(CircleShape).background(Color(c))
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(LibreIcons.Check, "Couleur choisie", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            CellGroup {
                Text(
                    if (cal == null) "Créer l'agenda" else "Enregistrer",
                    style = Libre.type.bodyStrong,
                    color = if (name.isNotBlank()) AgendaColors.accent() else Libre.colors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(enabled = name.isNotBlank()) {
                        val n = name.trim()
                        if (cal == null) env.write("Agenda « $n » créé") { createLocalCalendar(n, color) != null }
                        else env.write("Agenda modifié") { updateLocalCalendar(cal, n, color) }
                        onBack()
                    }.padding(vertical = 15.dp),
                )
            }
            if (cal != null) {
                Spacer(Modifier.height(24.dp))
                CellGroup {
                    Text(
                        "Supprimer l'agenda",
                        style = Libre.type.body, color = Libre.colors.red, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable { confirm = true }.padding(vertical = 15.dp),
                    )
                }
            }
        }
        ActionSheet(
            visible = confirm && cal != null,
            title = "Tous les événements de « ${cal?.name.orEmpty()} » seront supprimés de ce téléphone. Cette action est définitive.",
            actions = listOf(
                SheetAction("Supprimer l'agenda", destructive = true) {
                    confirm = false
                    cal?.let { c -> env.write("Agenda supprimé") { deleteLocalCalendar(c) } }
                    onBack()
                },
            ),
            onDismiss = { confirm = false },
        )
    }
}
