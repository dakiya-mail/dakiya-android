package email.dakiya.android.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import email.dakiya.android.data.Occurrence
import email.dakiya.android.ui.theme.Dk
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn

private val HOUR = 56.dp
private val GUTTER = 52.dp

private val clock: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/** What an occurrence's line under its title says: "All day", or its hours, and where. */
private fun whenText(o: Occurrence, zone: ZoneId): String {
    val time = if (o.event.allDay) t("All day") else "${o.start.atZone(zone).format(clock)} – ${o.end.atZone(zone).format(clock)}"
    return if (o.event.location.isBlank()) time else "$time · ${o.event.location}"
}

/**
 * What is coming, day by day, from today: days with nothing on them are left out. Each day's date stands at the left
 * and opens that day by the hour; a month's name heads its first day.
 */
@Composable
fun AgendaView(
    days: List<Pair<LocalDate, List<Occurrence>>>, until: LocalDate, loading: Boolean, list: LazyListState,
    colorOf: (Occurrence) -> Color, zone: ZoneId, onOpen: (Occurrence) -> Unit, onDay: (LocalDate) -> Unit, onMore: () -> Unit,
) {
    val c = Dk.colors
    val today = LocalDate.now()
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        var lastMonth: java.time.YearMonth? = null
        for ((day, items) in days) {
            val month = java.time.YearMonth.from(day)
            if (month != lastMonth) {
                val first = lastMonth == null
                lastMonth = month
                // The first month is named only when it is not this one, as the title bar already says where you are.
                if (!first || month != java.time.YearMonth.from(today)) item(key = "m$month") {
                    Text(day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "MMMM" else "MMMM yyyy", Locale.getDefault())),
                        color = c.text2, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 6.dp))
                }
            }
            item(key = day.toString()) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)) {
                    val isToday = day == today
                    Column(
                        Modifier.width(56.dp).clip(RoundedCornerShape(10.dp)).clickable { onDay(day) }.padding(vertical = 6.dp)
                            .semantics { contentDescription = t("Open ") + day.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())) + t(" by the hour") },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), color = if (isToday) c.text else c.text3, fontSize = 12.sp)
                        Box(Modifier.padding(top = 2.dp).size(32.dp).clip(CircleShape).background(if (isToday) c.primaryBg else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text("${day.dayOfMonth}", color = if (isToday) c.primaryFg else c.text, fontSize = 17.sp, fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (o in items) AgendaItem(o, colorOf(o), zone) { onOpen(o) }
                    }
                }
            }
        }
        // No key of its own: one would keep the list held at this row when the days arrive above it, instead of at today.
        item {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    loading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = c.text3)
                    else -> {
                        val last = until.minusDays(1).format(DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault()))
                        Text(if (days.isEmpty()) t("Nothing planned until {last}.", "last" to last) else t("Nothing more until {last}.", "last" to last), color = c.text3, fontSize = 13.sp)
                        TextButton(onClick = onMore) { Text(t("Show more"), color = c.text) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaItem(o: Occurrence, color: Color, zone: ZoneId, onClick: () -> Unit) {
    val c = Dk.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.12f))
            .clickable(onClick = onClick).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = 8.dp, end = 10.dp).width(3.dp).height(32.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(o.event.title.ifBlank { t("(No title)") }, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whenText(o, zone), color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

/**
 * One or three days by the hour. All-day and multi-day items sit in a strip above the hours; timed ones are placed as
 * on the web, side by side where they overlap. A swipe sideways moves on or back; a tap on an empty hour starts a new
 * event then.
 */
@Composable
fun TimeGrid(
    days: List<LocalDate>, byDay: Map<LocalDate, List<Occurrence>>, colorOf: (Occurrence) -> Color, zone: ZoneId,
    onOpen: (Occurrence) -> Unit, onNewAt: ((LocalDate, Int) -> Unit)?, onSwipe: (Int) -> Unit,
) {
    val c = Dk.colors
    val today = LocalDate.now()
    val density = LocalDensity.current
    val swipeFar = with(density) { 72.dp.toPx() }
    Column(
        Modifier.fillMaxSize().pointerInput(days.first()) {
            var travelled = 0f
            detectHorizontalDragGestures(
                onDragStart = { travelled = 0f },
                onDragEnd = { if (abs(travelled) > swipeFar) onSwipe(if (travelled < 0) 1 else -1) },
            ) { _, dx -> travelled += dx }
        },
    ) {
        // The days' names and dates.
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Spacer(Modifier.width(GUTTER))
            for (day in days) {
                val isToday = day == today
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), color = if (isToday) c.text else c.text3, fontSize = 13.sp)
                    Box(Modifier.padding(start = 6.dp).size(30.dp).clip(CircleShape).background(if (isToday) c.primaryBg else Color.Transparent), contentAlignment = Alignment.Center) {
                        Text("${day.dayOfMonth}", color = if (isToday) c.primaryFg else c.text, fontSize = 15.sp, fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        // All day, and anything that runs past midnight.
        val banners = days.map { d -> byDay[d].orEmpty().filter { isBanner(it, zone) } }
        if (banners.any { it.isNotEmpty() }) {
            val most = if (days.size == 1) 6 else 3
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Box(Modifier.width(GUTTER).padding(top = 4.dp, end = 8.dp), contentAlignment = Alignment.TopEnd) { Text(t("All day"), color = c.text3, fontSize = 11.sp) }
                for (list in banners) Column(Modifier.weight(1f).padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (o in list.take(most)) {
                        val tint = colorOf(o)
                        Text(o.event.title.ifBlank { t("(No title)") }, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.24f)).clickable { onOpen(o) }.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                    if (list.size > most) Text(tn(list.size - most, "+{n} more", "+{n} more"), color = c.text3, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        HorizontalDivider(color = c.line)

        val scroll = rememberScrollState()
        val hourPx = with(density) { HOUR.toPx() }
        // Opens near now on a span holding today, else at the start of a working day.
        LaunchedEffect(days.first()) {
            val hour = if (today in days) (LocalTime.now().hour - 1).coerceAtLeast(0) else 7
            scroll.scrollTo((hour * hourPx).toInt())
        }
        // The line for now moves on with the clock.
        val now by produceState(LocalDateTime.now()) { while (true) { delay(60_000); value = LocalDateTime.now() } }
        Row(Modifier.fillMaxSize().verticalScroll(scroll)) {
            // Short hour names, "1 AM" or "01:00", so they fit the gutter on one line.
            val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
            val hourName = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h a", Locale.getDefault()) }
            Box(Modifier.width(GUTTER).height(HOUR * 24)) {
                for (h in 1..23) Text(LocalTime.of(h, 0).format(hourName), color = c.text3, fontSize = 11.sp, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = HOUR * h - 7.dp).padding(end = 8.dp))
            }
            for (day in days) {
                val blocks = remember(byDay[day], day) { layoutDay(byDay[day].orEmpty(), day, zone) }
                val line = c.line
                BoxWithConstraints(
                    Modifier.weight(1f).height(HOUR * 24)
                        .drawBehind {
                            drawLine(line, Offset(0f, 0f), Offset(0f, size.height), 1f)
                            for (h in 1..23) drawLine(line, Offset(0f, h * hourPx), Offset(size.width, h * hourPx), 1f)
                        }
                        .then(if (onNewAt != null) Modifier.pointerInput(day) { detectTapGestures { at -> onNewAt(day, (at.y / hourPx).toInt().coerceIn(0, 23)) } } else Modifier),
                ) {
                    val width = maxWidth
                    for (b in blocks) {
                        val tint = colorOf(b.occurrence)
                        val tall = b.height >= 45
                        Row(
                            Modifier.offset(x = width * b.column / b.columns + 1.dp, y = HOUR * b.top / 60 + 1.dp)
                                .size(width / b.columns - 2.dp, HOUR * b.height / 60 - 2.dp)
                                .clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.24f)).clickable { onOpen(b.occurrence) },
                        ) {
                            Box(Modifier.width(3.dp).fillMaxHeight().background(tint))
                            Column(Modifier.padding(horizontal = 5.dp, vertical = 3.dp)) {
                                Text(b.occurrence.event.title.ifBlank { t("(No title)") }, color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                    maxLines = if (tall) 2 else 1, overflow = TextOverflow.Ellipsis)
                                if (tall) Text(b.occurrence.start.atZone(zone).format(clock), color = c.text2, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                    if (day == now.toLocalDate()) {
                        val y = HOUR * (now.hour * 60 + now.minute) / 60
                        Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.important))
                        Box(Modifier.offset(x = (-4).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(c.important))
                    }
                }
            }
        }
    }
}
