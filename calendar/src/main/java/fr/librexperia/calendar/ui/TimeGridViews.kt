package fr.librexperia.calendar.ui

import fr.librexperia.design.bottomBarClearance
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.DayLayout
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.design.Libre
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private val BASE_DAY: LocalDate = LocalDate.of(1950, 1, 1)
private const val DAY_PAGES = 150 * 366
private const val WEEK_PAGES = DAY_PAGES / 7
private val GUTTER: Dp = 48.dp

private fun baseWeek(): LocalDate = DateMath.weekStart(BASE_DAY.plusDays(7))
private fun dayIndex(d: LocalDate) = ChronoUnit.DAYS.between(BASE_DAY, d).toInt().coerceIn(0, DAY_PAGES - 1)
private fun dayAt(i: Int): LocalDate = BASE_DAY.plusDays(i.toLong())
private fun weekIndex(d: LocalDate) = (ChronoUnit.DAYS.between(baseWeek(), DateMath.weekStart(d)) / 7).toInt().coerceIn(0, WEEK_PAGES - 1)
private fun weekAt(i: Int): LocalDate = baseWeek().plusWeeks(i.toLong())

/** Vrai si l'occurrence se place dans la grille horaire du jour [d] (sinon : bandeau « journée »). */
private fun Occurrence.inGrid(d: LocalDate): Boolean = !allDay && !(startDay.isBefore(d) && endDay.isAfter(d))

/** Vues Jour et Semaine : grille horaire avec ligne de l'heure actuelle, glisser pour déplacer, pincer pour zoomer. */
@Composable
fun TimeGridScreen(env: AgendaEnv, week: Boolean) {
    val state = env.state
    val today = rememberToday()
    val pages = if (week) WEEK_PAGES else DAY_PAGES
    val pager = rememberPagerState(initialPage = if (week) weekIndex(state.selected) else dayIndex(state.selected)) { pages }

    LaunchedEffect(pager, week) {
        snapshotFlow { pager.settledPage }.collect { p ->
            val offset = DateMath.weekOrder().indexOf(state.selected.dayOfWeek).toLong()
            val target = if (week) weekAt(p).plusDays(offset) else dayAt(p)
            val inPage = if (week) weekIndex(state.selected) == p else state.selected == target
            if (!inPage) {
                state.selected = target
                state.month = YearMonth.from(target)
            }
        }
    }
    LaunchedEffect(state.selected, week) {
        val p = if (week) weekIndex(state.selected) else dayIndex(state.selected)
        if (pager.currentPage != p) {
            if (kotlin.math.abs(pager.currentPage - p) <= 3) pager.animateScrollToPage(p) else pager.scrollToPage(p)
        }
    }

    val visibleFrom = if (week) DateMath.weekStart(state.selected) else state.selected
    val visibleTo = if (week) visibleFrom.plusDays(6) else state.selected
    val visible = rememberOccurrences(env, visibleFrom, visibleTo)
    val visibleByDay = remember(visible) { byDay(visible, visibleFrom, visibleTo) }

    // Hauteur d'une heure : réglée en pinçant, mémorisée dans les réglages.
    var hourDp by remember { mutableFloatStateOf(env.settings.hourHeight.toFloat()) }
    val hour = hourDp.dp
    val envState by rememberUpdatedState(env)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .glass(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp), AgendaColors.glassStyle())
                .padding(bottom = 10.dp),
        ) {
            AgendaTopBar(env, back = DateMath.monthName(YearMonth.from(state.selected)), onBack = { state.mode = ViewMode.Month })
            SegmentedControl(
                options = listOf("Jour", "Semaine", "Mois"),
                selected = if (week) 1 else 0,
                onSelect = { i -> state.mode = when (i) { 0 -> ViewMode.Day; 1 -> ViewMode.Week; else -> ViewMode.Month } },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
            )
            WeekStrip(env, week, today)
            AllDayRow(env, week, visibleFrom, visibleByDay)
            Text(
                if (week) "Semaine ${DateMath.weekNumber(visibleFrom)} · " + DateMath.monthName(YearMonth.from(visibleFrom)) + " " + visibleFrom.year
                else DateMath.longDate(state.selected, today),
                style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = Libre.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        val scroll = rememberScrollState()
        val density = LocalDensity.current
        LaunchedEffect(Unit) {
            val now = java.time.LocalTime.now()
            val startHour = if (state.selected == today || week) (now.hour - 1).coerceIn(0, 16) else 7
            scroll.scrollTo(with(density) { (hour * startHour).roundToPx() })
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    // Pincer à deux doigts pour agrandir ou réduire les heures.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var zoomed = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                val z = event.calculateZoom()
                                if (z != 1f) {
                                    hourDp = (hourDp * z).coerceIn(36f, 140f)
                                    zoomed = true
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoomed) envState.scope.launch { envState.prefs.setHourHeight(hourDp.roundToInt()) }
                    }
                }
                .verticalScroll(scroll)
                .padding(top = 12.dp, bottom = bottomBarClearance()),
        ) {
            HourLabels(hour)
            HorizontalPager(pager, Modifier.weight(1f).height(hour * 24), beyondViewportPageCount = 1, key = { it }) { page ->
                if (week) {
                    val start = weekAt(page)
                    val list = rememberOccurrences(env, start, start.plusDays(6))
                    val map = remember(list) { byDay(list, start, start.plusDays(6)) }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val colW = maxWidth / 7
                        Row(Modifier.fillMaxSize()) {
                            for (i in 0 until 7) {
                                val d = start.plusDays(i.toLong())
                                DayColumn(env, d, map[d].orEmpty().filter { it.inGrid(d) }, today, hour, compact = true, columnWidth = colW, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    val d = dayAt(page)
                    val list = rememberOccurrences(env, d, d)
                    val ofDay = remember(list) { byDay(list, d, d)[d].orEmpty().filter { it.inGrid(d) } }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        DayColumn(env, d, ofDay, today, hour, compact = false, columnWidth = maxWidth, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(env: AgendaEnv, week: Boolean, today: LocalDate) {
    val state = env.state
    val days = DateMath.weekDays(state.selected)
    val letters = DateMath.dayLetters
    Row(Modifier.fillMaxWidth().padding(horizontal = if (week) 0.dp else 10.dp, vertical = 4.dp)) {
        if (week) Spacer(Modifier.width(GUTTER))
        days.forEachIndexed { i, d ->
            val isToday = d == today
            val isSel = !week && d == state.selected
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = DateMath.longDate(d, today)) {
                        if (week) state.goTo(d, ViewMode.Day) else state.selected = d
                    }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(letters[i], style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (DateMath.isWeekend(d.dayOfWeek)) Libre.colors.textTertiary else Libre.colors.textSecondary)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.size(if (week) 32.dp else 36.dp).clip(CircleShape).background(
                        when {
                            isToday && (isSel || week) -> AgendaColors.TodayFill
                            isSel -> Libre.colors.textPrimary
                            else -> Color.Transparent
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        d.dayOfMonth.toString(),
                        style = Libre.type.headline.copy(fontSize = if (week) 15.sp else 17.sp, fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal),
                        color = when {
                            isToday && (isSel || week) -> Color.White
                            isSel -> Libre.colors.background
                            isToday -> AgendaColors.accent()
                            else -> Libre.colors.textPrimary
                        },
                    )
                }
            }
        }
    }
}

/** Événements « toute la journée » (et sur plusieurs jours) au-dessus de la grille. */
@Composable
private fun AllDayRow(env: AgendaEnv, week: Boolean, from: LocalDate, map: Map<LocalDate, List<Occurrence>>) {
    if (week) {
        val any = (0 until 7).any { i -> from.plusDays(i.toLong()).let { d -> map[d].orEmpty().any { !it.inGrid(d) } } }
        if (!any) return
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("journée", style = Libre.type.caption.copy(fontSize = 9.5.sp), color = Libre.colors.textTertiary, modifier = Modifier.width(GUTTER).padding(top = 3.dp), textAlign = TextAlign.Center)
            for (i in 0 until 7) {
                val d = from.plusDays(i.toLong())
                val list = map[d].orEmpty().filter { !it.inGrid(d) }
                Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    list.take(2).forEach { AllDayChip(env, it, compact = true) }
                    if (list.size > 2) Text("+${list.size - 2}", style = Libre.type.caption, color = Libre.colors.textSecondary)
                }
            }
        }
    } else {
        val list = map[from].orEmpty().filter { !it.inGrid(from) }
        if (list.isEmpty()) return
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            list.take(3).forEach { AllDayChip(env, it, compact = false) }
            if (list.size > 3) Text("+ ${list.size - 3} autres", style = Libre.type.caption, color = Libre.colors.textSecondary)
        }
    }
}

@Composable
private fun AllDayChip(env: AgendaEnv, o: Occurrence, compact: Boolean) {
    val c = AgendaColors.event(o.color)
    Text(
        o.title,
        style = if (compact) Libre.type.caption.copy(fontSize = 10.sp) else Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold),
        color = Libre.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(c.copy(alpha = 0.28f))
            .clickable { env.open(o) }
            .padding(horizontal = if (compact) 3.dp else 8.dp, vertical = if (compact) 3.dp else 5.dp),
    )
}

@Composable
private fun HourLabels(hour: Dp) {
    Box(Modifier.width(GUTTER).height(hour * 24)) {
        for (h in 1..23) {
            Text(
                DateMath.hourLabel(h),
                style = Libre.type.caption,
                color = Libre.colors.textSecondary,
                textAlign = TextAlign.End,
                modifier = Modifier.offset(y = hour * h - 7.dp).width(GUTTER - 8.dp),
            )
        }
    }
}

/** Colonne d'une journée : lignes des heures, blocs d'événements, heure actuelle. */
@Composable
private fun DayColumn(
    env: AgendaEnv,
    day: LocalDate,
    events: List<Occurrence>,
    today: LocalDate,
    hour: Dp,
    compact: Boolean,
    columnWidth: Dp,
    modifier: Modifier,
) {
    val separator = Libre.colors.separator
    val now = rememberNow()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val envState by rememberUpdatedState(env)
    val hourState by rememberUpdatedState(hour)
    val slots = remember(events, day) { DayLayout.layout(events.map { it.minutesOn(day) }) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .pointerInput(day) {
                detectTapGestures(onLongPress = { off ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val minutes = (off.y / with(density) { hourState.toPx() } * 60).toInt()
                    val snapped = ((minutes / 15) * 15).coerceIn(0, 23 * 60 + 45)
                    envState.newEvent(day, day.atStartOfDay().plusMinutes(snapped.toLong()))
                })
            },
    ) {
        val width = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val hourPx = hour.toPx()
            for (h in 0..24) {
                drawLine(separator, Offset(0f, hourPx * h), Offset(size.width, hourPx * h), strokeWidth = 1f)
            }
            if (compact) drawLine(separator, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1f)
        }
        events.forEachIndexed { i, o ->
            val (s, e) = o.minutesOn(day)
            val slot = slots[i]
            val top = hour * (s / 60f)
            val height = hour * ((e - s).coerceAtLeast(20) / 60f)
            val colW = (width - 4.dp) / slot.columns
            DraggableEvent(
                env, o, day, s, compact, hour, columnWidth,
                Modifier
                    .offset(x = 2.dp + colW * slot.column, y = top)
                    .width(colW - 2.dp)
                    .height(height - 2.dp),
            )
        }
        if (day == today) {
            val y = hour * ((now.hour * 60 + now.minute) / 60f)
            val red = AgendaColors.TodayFill
            Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(red))
            if (!compact) Box(Modifier.offset(x = (-5).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(red))
        }
    }
}

/** Bloc d'événement : toucher pour ouvrir, appui long puis glisser pour déplacer (pas de 15 min). */
@Composable
private fun DraggableEvent(env: AgendaEnv, o: Occurrence, day: LocalDate, startMinute: Int, compact: Boolean, hour: Dp, columnWidth: Dp, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var drag by remember(o.eventId, o.begin) { mutableStateOf(Offset.Zero) }
    var dragging by remember(o.eventId, o.begin) { mutableStateOf(false) }
    val envState by rememberUpdatedState(env)
    val hourPx = with(density) { hour.toPx() }
    val colPx = with(density) { columnWidth.toPx() }
    // Si la base ne renvoie rien (échec ou annulation), le bloc revient à sa place.
    LaunchedEffect(drag, dragging) {
        if (!dragging && drag != Offset.Zero) {
            delay(2500)
            drag = Offset.Zero
        }
    }
    val canDrag = o.startDay == day
    val minutesShift = ((drag.y / hourPx * 60f) / 15f).roundToInt() * 15
    val dayShift = if (compact && colPx > 0f) (drag.x / colPx).roundToInt() else 0
    Box(
        modifier
            .graphicsLayer {
                translationY = drag.y
                translationX = drag.x
                if (dragging) {
                    scaleX = 1.03f
                    scaleY = 1.03f
                }
            }
            .then(if (dragging) Modifier.shadow(10.dp, RoundedCornerShape(10.dp)) else Modifier)
            .pointerInput(o.eventId, o.begin, canDrag, hourPx, colPx) {
                if (!canDrag) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragging = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        drag = Offset(if (compact) drag.x + amount.x else 0f, drag.y + amount.y)
                    },
                    onDragEnd = {
                        dragging = false
                        val shift = ((drag.y / hourPx * 60f) / 15f).roundToInt() * 15
                        val days = if (compact && colPx > 0f) (drag.x / colPx).roundToInt() else 0
                        if (shift == 0 && days == 0) {
                            drag = Offset.Zero
                        } else {
                            val minutes = (startMinute + shift).coerceIn(0, 24 * 60 - 15)
                            val newStart: LocalDateTime = day.plusDays(days.toLong()).atStartOfDay().plusMinutes(minutes.toLong())
                            // Le bloc reste aligné sur le pas de 15 min en attendant le rechargement.
                            drag = Offset(days * colPx, (minutes - startMinute) / 60f * hourPx)
                            if (o.recurring) envState.state.pendingMove = PendingMove(o, newStart) else envState.move(o, newStart, single = false)
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        drag = Offset.Zero
                    },
                )
            },
    ) {
        EventBlock(o, compact, Modifier.fillMaxSize(), onClick = { env.open(o) })
        if (dragging) {
            val m = (startMinute + minutesShift).coerceIn(0, 24 * 60 - 15)
            val target = day.plusDays(dayShift.toLong())
            Text(
                (if (dayShift != 0) DateMath.dayName(target).take(3) + ". " else "") + "%02d:%02d".format(m / 60, m % 60),
                style = Libre.type.caption.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).clip(RoundedCornerShape(6.dp)).background(AgendaColors.TodayFill).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun EventBlock(o: Occurrence, compact: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = AgendaColors.event(o.color)
    val declined = o.selfStatus == android.provider.CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
    Row(
        modifier
            .clip(RoundedCornerShape(if (compact) 6.dp else 10.dp))
            .background(c.copy(alpha = if (declined) 0.10f else 0.22f))
            .clickable(onClickLabel = o.title, onClick = onClick),
    ) {
        Box(Modifier.width(if (compact) 3.dp else 4.dp).fillMaxHeight().background(c))
        Column(Modifier.padding(horizontal = if (compact) 3.dp else 8.dp, vertical = if (compact) 2.dp else 5.dp)) {
            Text(
                o.title,
                style = if (compact) Libre.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) else Libre.type.callout.copy(fontWeight = FontWeight.Bold),
                color = if (declined) Libre.colors.textSecondary else Libre.colors.textPrimary,
                maxLines = if (compact) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!compact) {
                val line = DateMath.time(o.begin) + " – " + DateMath.time(o.end) + (o.location?.let { " · $it" } ?: "")
                Text(line, style = Libre.type.footnote.copy(fontSize = 12.5.sp), color = Libre.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
