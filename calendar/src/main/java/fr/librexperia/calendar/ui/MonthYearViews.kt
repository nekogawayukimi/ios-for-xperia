package fr.librexperia.calendar.ui

import fr.librexperia.design.BottomBarSpacer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.design.glass
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.design.InterFamily
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private val BASE_MONTH: YearMonth = YearMonth.of(1950, 1)
private const val MONTH_PAGES = 12 * 150

private fun monthIndex(m: YearMonth) = ChronoUnit.MONTHS.between(BASE_MONTH, m).toInt().coerceIn(0, MONTH_PAGES - 1)
private fun monthAt(i: Int): YearMonth = BASE_MONTH.plusMonths(i.toLong())

/** Barre du haut commune : retour à gauche, actions en verre à droite. */
@Composable
fun AgendaTopBar(env: AgendaEnv, back: String?, onBack: () -> Unit, showToday: Boolean = true) {
    val state = env.state
    val today = rememberToday()
    Row(
        Modifier.windowInsetsPadding(WindowInsets.statusBars).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (back != null) GlassTextPill(back, onBack, back = true)
        Spacer(Modifier.weight(1f))
        if (showToday) TodayButton(today.dayOfMonth) { state.goTo(today) }
        GlassCircleButton(AgendaIcons.Stack, "Agendas et réglages", { state.calendarsOpen = true })
        GlassCircleButton(LibreIcons.Search, "Rechercher", {
            state.tab = 1
            state.searchRequest++
        })
        GlassCircleButton(LibreIcons.Plus, "Nouvel événement", { env.newEvent(state.selected) })
    }
}

// --------------------------------------------------------------------- Mois

@Composable
fun MonthScreen(env: AgendaEnv) {
    val state = env.state
    val today = rememberToday()
    val pager = rememberPagerState(initialPage = monthIndex(state.month)) { MONTH_PAGES }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { p ->
            val m = monthAt(p)
            if (m != state.month) {
                state.month = m
                state.selected = if (YearMonth.from(today) == m) today else m.atDay(1)
            }
        }
    }
    LaunchedEffect(state.month) {
        val p = monthIndex(state.month)
        if (pager.currentPage != p) {
            if (kotlin.math.abs(pager.currentPage - p) <= 2) pager.animateScrollToPage(p) else pager.scrollToPage(p)
        }
    }
    Column(Modifier.fillMaxSize()) {
        AgendaTopBar(env, back = state.month.year.toString(), onBack = { state.mode = ViewMode.Year })
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1, key = { it }) { page ->
            MonthPage(env, monthAt(page), today)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthPage(env: AgendaEnv, month: YearMonth, today: LocalDate) {
    val state = env.state
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    val occurrences = rememberOccurrences(env, first, last)
    val days = remember(occurrences) { byDay(occurrences, first, last) }
    val cells = remember(month) { DateMath.monthCells(month) }
    val selected = state.selected.takeIf { YearMonth.from(it) == month } ?: if (YearMonth.from(today) == month) today else first
    val accent = AgendaColors.accent()
    val weekNumbers = env.settings.showWeekNumbers
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
    ) {
        Text(
            DateMath.monthName(month) + if (month.year != today.year) " ${month.year}" else "",
            style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
            color = if (YearMonth.from(today) == month) accent else Libre.colors.textPrimary,
            modifier = Modifier.padding(start = 6.dp, top = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
            if (weekNumbers) Spacer(Modifier.width(26.dp))
            DateMath.dayLetters.forEachIndexed { i, l ->
                Text(
                    l, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                    color = if (DateMath.isWeekend(DateMath.weekOrder()[i])) Libre.colors.textTertiary else Libre.colors.textSecondary,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                if (weekNumbers) {
                    val d = week.firstOrNull { it != null }
                    Text(
                        d?.let { DateMath.weekNumber(it).toString() } ?: "",
                        style = Libre.type.caption, color = Libre.colors.textTertiary,
                        modifier = Modifier.width(26.dp).padding(top = 10.dp), textAlign = TextAlign.Center,
                    )
                }
                week.forEach { d ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        if (d != null) {
                            DayCell(
                                day = d,
                                isToday = d == today,
                                isSelected = d == selected,
                                events = days[d].orEmpty(),
                                details = env.settings.monthDetails,
                                onClick = {
                                    if (d == state.selected) state.goTo(d, ViewMode.Day) else state.selected = d
                                },
                                onLongClick = { env.newEvent(d) },
                            )
                        }
                    }
                }
            }
        }
        Text(
            DateMath.longDate(selected, today),
            style = Libre.type.headline.copy(fontWeight = FontWeight.Bold),
            color = Libre.colors.textPrimary,
            modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
        )
        DayEventList(env, days[selected].orEmpty(), selected)
        BottomBarSpacer()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayCell(
    day: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    events: List<Occurrence>,
    details: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val fill = when {
        isToday -> AgendaColors.TodayFill
        isSelected -> Libre.colors.textPrimary
        else -> Color.Transparent
    }
    val textColor = when {
        isToday -> Color.White
        isSelected -> Libre.colors.background
        DateMath.isWeekend(day.dayOfWeek) -> Libre.colors.textSecondary
        else -> Libre.colors.textPrimary
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onClickLabel = DateMath.longDate(day))
            .then(if (details) Modifier.fillMaxWidth().heightIn(min = 92.dp) else Modifier)
            .padding(horizontal = if (details) 1.dp else 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Text(
                day.dayOfMonth.toString(),
                style = Libre.type.headline.copy(fontSize = 18.sp, fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal),
                color = textColor,
            )
        }
        Spacer(Modifier.height(3.dp))
        if (!details) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(if (events.isNotEmpty()) Libre.colors.textTertiary else Color.Transparent))
        } else {
            // Mode « détails » : les titres des premiers événements, puis « +N ».
            val shown = if (events.size > 3) events.take(2) else events
            shown.forEach { o ->
                val c = AgendaColors.event(o.color)
                Text(
                    o.title.ifBlank { "Sans titre" },
                    style = Libre.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    color = if (o.allDay) Color.White else c,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (o.allDay) c.copy(alpha = 0.85f) else c.copy(alpha = 0.16f))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
            if (events.size > 3) {
                Text("+${events.size - 2}", style = Libre.type.caption.copy(fontSize = 10.sp), color = Libre.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Liste des événements d'une journée, dans une cellule arrondie. */
@Composable
fun DayEventList(env: AgendaEnv, events: List<Occurrence>, day: LocalDate) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
        if (events.isEmpty()) {
            Text(
                "Aucun événement",
                style = Libre.type.body,
                color = Libre.colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { env.newEvent(day) }.padding(vertical = 18.dp),
            )
        }
        events.forEachIndexed { i, o ->
            val (time, end) = occurrenceTimes(o, day)
            EventRow(
                title = o.title,
                subtitle = o.location,
                trailing = time,
                trailing2 = end,
                color = AgendaColors.event(o.color),
                showDivider = i < events.lastIndex,
                onClick = { env.open(o) },
            )
        }
    }
}

/** Heure de début et de fin affichées pour une occurrence un jour donné. */
fun occurrenceTimes(o: Occurrence, day: LocalDate): Pair<String, String?> = when {
    o.allDay -> "Journée" to null
    o.startDay != day && o.endDay != day -> "Journée" to null
    o.startDay != day -> "Jusqu'à" to DateMath.time(o.end)
    o.endDay != day -> DateMath.time(o.begin) to "→"
    else -> DateMath.time(o.begin) to DateMath.time(o.end)
}

// --------------------------------------------------------------------- Année

@Composable
fun YearScreen(env: AgendaEnv) {
    val state = env.state
    val today = rememberToday()
    val firstYear = 1950
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (state.month.year - firstYear).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        AgendaTopBar(env, back = null, onBack = {}, showToday = false)
        LazyColumn(state = list, modifier = Modifier.weight(1f)) {
            items(150, key = { it }) { i ->
                val year = firstYear + i
                YearBlock(year, today) { m ->
                    state.month = m
                    state.selected = if (YearMonth.from(today) == m) today else m.atDay(1)
                    state.mode = ViewMode.Month
                }
            }
            item { BottomBarSpacer() }
        }
    }
    // « Aujourd'hui » depuis une autre vue : revient sur l'année en cours.
    LaunchedEffect(state.month.year) {
        val idx = state.month.year - firstYear
        if (idx in 0 until 150 && list.firstVisibleItemIndex != idx) scope.launch { list.scrollToItem(idx) }
    }
}

@Composable
private fun YearBlock(year: Int, today: LocalDate, onMonth: (YearMonth) -> Unit) {
    val accent = AgendaColors.accent()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            year.toString(),
            style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
            color = if (year == today.year) accent else Libre.colors.textPrimary,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
        )
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
        for (row in 0 until 4) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (col in 0 until 3) {
                    val m = YearMonth.of(year, row * 3 + col + 1)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onMonth(m) }.padding(2.dp),
                    ) {
                        Text(
                            DateMath.monthShort(m),
                            style = Libre.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = if (YearMonth.from(today) == m) accent else Libre.colors.textPrimary,
                        )
                        MiniMonth(m, today)
                    }
                }
            }
        }
    }
}

/** Petit mois dessiné sur un Canvas (léger, pour faire défiler les années sans à-coups). */
@Composable
private fun MiniMonth(month: YearMonth, today: LocalDate) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val color = Libre.colors.textPrimary
    val style = remember { TextStyle(fontFamily = InterFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Medium) }
    val layouts = remember(measurer) { (1..31).map { measurer.measure(it.toString(), style) } }
    val boldLayouts = remember(measurer) { (1..31).map { measurer.measure(it.toString(), style.copy(fontWeight = FontWeight.Bold)) } }
    val cells = remember(month) { DateMath.monthCells(month) }
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 4.dp)) {
        val cw = size.width / 7f
        val rh = size.height / 6f
        cells.forEachIndexed { i, d ->
            if (d == null) return@forEachIndexed
            val cx = cw * (i % 7) + cw / 2f
            val cy = rh * (i / 7) + rh / 2f
            val isToday = d == today
            val layout = if (isToday) boldLayouts[d.dayOfMonth - 1] else layouts[d.dayOfMonth - 1]
            if (isToday) drawCircle(AgendaColors.TodayFill, radius = minOf(cw, rh) * 0.52f, center = Offset(cx, cy))
            drawText(
                layout,
                color = if (isToday) Color.White else color,
                topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f),
            )
        }
    }
}

/** Bouton rond « aujourd'hui » : affiche le numéro du jour (prend moins de place qu'une gélule). */
@Composable
fun TodayButton(day: Int, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(40.dp)
            .pressScaleEffect(interaction)
            .glass(CircleShape, AgendaColors.glassStyle())
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Aller à aujourd'hui", onClick = onClick)
            .semantics { contentDescription = "Aujourd'hui" },
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), style = Libre.type.bodyStrong, color = AgendaColors.accent())
    }
}
