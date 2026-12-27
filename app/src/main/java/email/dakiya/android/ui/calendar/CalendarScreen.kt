package email.dakiya.android.ui.calendar

import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.background
import email.dakiya.android.api.GuestInput
import email.dakiya.android.ui.FORM_INDENT
import email.dakiya.android.ui.FormDivider
import email.dakiya.android.ui.FormLine
import email.dakiya.android.ui.PlainField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.Attachment
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.Calendar
import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.data.Occurrence
import email.dakiya.android.data.Prefs
import email.dakiya.android.data.allOccurrences
import email.dakiya.android.data.daysOf
import email.dakiya.android.ui.list.parseColor
import email.dakiya.android.ui.theme.Dk
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import email.dakiya.android.i18n.t
import email.dakiya.android.api.BusyResponse
import email.dakiya.android.api.BusySpan
import email.dakiya.android.api.EventAttachment
import email.dakiya.android.api.EventInput
import email.dakiya.android.api.OccurrenceChange
import email.dakiya.android.data.occurrences
import email.dakiya.android.data.safeFileName
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.theme.dkSwitchColors

private class Picked(val name: String, val type: String, val bytes: ByteArray)

/** A file chosen in the phone's picker: its name, kind and bytes. */
private suspend fun readPicked(context: android.content.Context, uri: Uri): Picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "attachment"
    Picked(name, resolver.getType(uri) ?: "application/octet-stream", resolver.openInputStream(uri)!!.use { it.readBytes() })
}

private fun sizeLabel(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> tn(bytes.toInt(), "{n} byte", "{n} bytes")
}

/** Opens an attached file: a link in the browser; a file is downloaded into the cache first. Returns an error to show, or null. */
private suspend fun openEventFile(context: android.content.Context, store: CalendarStore, eventId: String, file: EventAttachment): String? = try {
    if (file.url != null) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(file.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } else {
        val dir = java.io.File(context.cacheDir, "attachments/event-$eventId").apply { mkdirs() }
        val out = java.io.File(dir, safeFileName(file.name))
        if (!out.exists() || (file.size > 0 && out.length() != file.size)) store.download(eventId, file.id, out)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", out)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.contentType.ifBlank { "application/octet-stream" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    null
} catch (e: Exception) {
    e.message ?: t("Could not open the file.")
}

/** Whether the user may change an event: their own, in a calendar they may edit (not a subscription or someone else's invitation). */
fun editable(event: CalendarEvent, calendars: List<Calendar>) = event.organizer == null && calendars.firstOrNull { it.id == event.calendarId }?.access == "edit"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(store: CalendarStore, prefs: Prefs, onMenu: () -> Unit, onOpen: (Occurrence) -> Unit, onNew: (LocalDate, Int?) -> Unit) {
    val c = Dk.colors
    val zone = remember { ZoneId.systemDefault() }
    val calendars by store.calendars.collectAsStateWithLifecycle()
    val events by store.events.collectAsStateWithLifecycle()
    val p by prefs.value.collectAsStateWithLifecycle()
    val view = p.calendarView
    // A new calendar asked for from the menu.
    val adding by store.newCalendarAsked.collectAsStateWithLifecycle()
    adding?.let { kind -> NewCalendarDialog(fromLink = kind == "link", store = store) { store.newCalendarAsked.value = null } }
    val changing by store.changeCalendarAsked.collectAsStateWithLifecycle()
    changing?.let { id ->
        calendars.firstOrNull { it.id == id }?.let { cal ->
            CalendarEditDialog(cal, onlyOne = calendars.size == 1, store = store) { store.changeCalendarAsked.value = null }
        }
    }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    // The day chosen: the one under the month, and the first one shown by the hour.
    var selected by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var agendaLength by rememberSaveable { mutableStateOf(AGENDA_DAYS) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val agendaList = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    // Looking for events by their words, as the web's search: from a year ago to two years ahead.
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val looking = searching && query.isNotBlank()
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false; query = "" }
    val span = remember(view, month, selected, agendaLength) {
        when (view) {
            CalendarView.Month -> viewSpan(view, month.atDay(1))
            CalendarView.Agenda -> viewSpan(view, today, agendaLength)
            else -> viewSpan(view, selected)
        }
    }

    val searchSpan = remember(today) { today.minusDays(365) to today.plusDays(730) }
    LaunchedEffect(span, looking) {
        loading = true
        error = null
        val (from, to) = if (looking) searchSpan else span
        runCatching { store.load(from.atStartOfDay(zone).toInstant(), to.atStartOfDay(zone).toInstant()) }.onFailure { error = it.message }
        loading = false
    }

    val shown = remember(events, p.hiddenCalendars) { events.filter { it.calendarId !in p.hiddenCalendars } }
    val colorOf = remember(calendars) { calendars.associate { it.id to (parseColor(it.color) ?: Color.Gray) } }
    val colour: (Occurrence) -> Color = { colorOf[it.event.calendarId] ?: c.text3 }
    // Each day of the span with what happens on it.
    val byDay = remember(shown, span) {
        val list = allOccurrences(shown, span.first.atStartOfDay(zone).toInstant(), span.second.atStartOfDay(zone).toInstant(), zone)
        val map = HashMap<LocalDate, MutableList<Occurrence>>()
        for (o in list) {
            val days = daysOf(o, zone)
            var d = days.start
            while (!d.isAfter(days.endInclusive)) { map.getOrPut(d) { mutableListOf() } += o; d = d.plusDays(1) }
        }
        map
    }
    fun show(next: CalendarView) { prefs.update { it.copy(calendarView = next) } }
    // Back or on by one step of the view: a month, a day, or three days.
    fun step(by: Int) = when (view) {
        CalendarView.Month -> month = month.plusMonths(by.toLong())
        CalendarView.Day -> selected = selected.plusDays(by.toLong())
        CalendarView.ThreeDay -> selected = selected.plusDays(3L * by)
        CalendarView.Agenda -> Unit
    }
    val canCreate = calendars.any { it.access == "edit" }
    val title = when (view) {
        CalendarView.Agenda -> t("Agenda")
        CalendarView.Month -> month.atDay(1).format(DateTimeFormatter.ofPattern(if (month.year == today.year) "MMMM" else "MMMM yyyy", Locale.getDefault()))
        CalendarView.Day -> selected.format(DateTimeFormatter.ofPattern(if (selected.year == today.year) "EEE, MMM d" else "MMM d, yyyy", Locale.getDefault()))
        CalendarView.ThreeDay -> {
            val last = selected.plusDays(2)
            val first = selected.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
            first + " – " + last.format(DateTimeFormatter.ofPattern(if (last.month == selected.month) "d" else "MMM d", Locale.getDefault()))
        }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.text, navigationIconContentColor = c.text2, actionIconContentColor = c.text2),
                navigationIcon = {
                    if (searching) IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Stop searching")) }
                    else IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, t("Menu")) }
                },
                // The title names what is shown and, tapped, offers the other views.
                title = {
                    if (searching) {
                        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        androidx.compose.material3.TextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text(t("Search events"), color = c.text3, fontSize = 16.sp) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, color = c.text),
                            colors = androidx.compose.material3.TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                        return@TopAppBar
                    }
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable { picking = true }.padding(start = 4.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                                .semantics { contentDescription = t("{title}, change view", "title" to title) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Filled.ArrowDropDown, null, tint = c.text3)
                        }
                        DkMenu(expanded = picking, onDismissRequest = { picking = false }) {
                            for (v in CalendarView.entries) DkMenuItem(v.label, viewIcon(v), checked = v == view, onClick = { picking = false; if (v == CalendarView.Month) month = YearMonth.from(selected); show(v) })
                        }
                    }
                },
                actions = {
                    if (searching) return@TopAppBar
                    IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, t("Search events")) }
                    IconButton(onClick = {
                        selected = today; month = YearMonth.now(); agendaLength = AGENDA_DAYS
                        scope.launch { agendaList.scrollToItem(0) }
                    }) { Icon(Icons.Outlined.Today, t("Today")) }
                    if (view != CalendarView.Agenda) {
                        IconButton(onClick = { step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("Back")) }
                        IconButton(onClick = { step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, t("On")) }
                    }
                    IconButton(onClick = { choosing = true }) { Icon(Icons.Filled.Tune, t("Calendars shown")) }
                },
            )
        },
        floatingActionButton = {
            // As Mail's Write: quiet, in the graphite of the panels, with its word.
            if (canCreate) androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = { onNew(if (view == CalendarView.Agenda) today else selected, null) }, containerColor = c.selected, contentColor = c.text,
                shape = RoundedCornerShape(16.dp),
                elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
                icon = { Icon(Icons.Outlined.Add, null) }, text = { Text(t("New event"), fontWeight = FontWeight.Medium) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            error?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            if (searching) {
                if (looking) {
                    val found = remember(shown, query, searchSpan) { searchEvents(shown, query, searchSpan.first.atStartOfDay(zone).toInstant(), searchSpan.second.atStartOfDay(zone).toInstant(), zone) }
                    SearchResults(found, query.trim(), loading, colour, zone, onOpen)
                }
                return@Column
            }
            when (view) {
                CalendarView.Agenda -> AgendaView(
                    days = remember(byDay, span) { agendaDays(byDay, span.first, span.second, zone) }, until = span.second, loading = loading, list = agendaList,
                    colorOf = colour, zone = zone, onOpen = onOpen,
                    onDay = { d -> selected = d; show(CalendarView.Day) }, onMore = { agendaLength += AGENDA_DAYS },
                )
                CalendarView.Day, CalendarView.ThreeDay -> TimeGrid(
                    days = List(if (view == CalendarView.Day) 1 else 3) { selected.plusDays(it.toLong()) }, byDay = byDay, colorOf = colour, zone = zone,
                    onOpen = onOpen, onNewAt = if (canCreate) { d, h -> onNew(d, h) } else null, onSwipe = ::step,
                )
                CalendarView.Month -> MonthView(month, selected, byDay, colour, zone, loading && events.isEmpty(), onOpen) { day ->
                    selected = day
                    if (day.month != month.month) month = YearMonth.from(day)
                }
            }
        }
    }

    if (choosing) CalendarsShownSheet(calendars, p.hiddenCalendars, { hidden -> prefs.update { it.copy(hiddenCalendars = hidden) } }, onDismiss = { choosing = false })
}

/** The occurrences between two moments whose title, place or notes hold the words looked for, soonest first. */
fun searchEvents(events: List<CalendarEvent>, query: String, from: java.time.Instant, to: java.time.Instant, zone: ZoneId): List<Occurrence> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptyList()
    return allOccurrences(events, from, to, zone)
        .filter { o -> listOf(o.event.title, o.event.location, o.event.notes).any { it.lowercase().contains(needle) } }
        .sortedBy { it.start }
}

/** What a search found, as a list by date. */
@Composable
private fun SearchResults(items: List<Occurrence>, query: String, loading: Boolean, colour: (Occurrence) -> Color, zone: ZoneId, onOpen: (Occurrence) -> Unit) {
    val c = Dk.colors
    when {
        loading && items.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.text3) }
        items.isEmpty() -> Text(t("No events match \"{query}\" between a year ago and two years from now.", "query" to query), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(items.take(300), key = { it.key }) { o ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(o) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colour(o)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.event.title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (o.event.location.isNotBlank()) Text(o.event.location, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val year = o.start.atZone(zone).year
                    Text(
                        whenLabel(o.start, o.end, o.event.allDay, zone) + if (year != LocalDate.now().year) ", $year" else "",
                        color = c.text3, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.padding(start = 10.dp).widthIn(max = 160.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

/** A video call's link in an event's place or notes: Teams, Meet, Zoom, Webex, Whereby or Jitsi, as the web finds it. */
private val MEETING = Regex("https?://(?:[\\w-]+\\.)*(?:teams\\.microsoft\\.com|teams\\.live\\.com|meet\\.google\\.com|zoom\\.us|webex\\.com|whereby\\.com|meet\\.jit\\.si)/[^\\s<>\"')\\]]+", RegexOption.IGNORE_CASE)

/** The link, without a sentence's last stop after it ("Join at https://meet.google.com/abc."). */
fun meetingLink(event: CalendarEvent): String? = MEETING.find(event.location + "\n" + event.notes)?.value?.trimEnd('.', ',', ';', ':', '!', '?')

/** The six weeks of a month with a dot for each thing on a day, and the chosen day's list beneath. */
@Composable
private fun MonthView(
    month: YearMonth, selected: LocalDate, byDay: Map<LocalDate, List<Occurrence>>, colour: (Occurrence) -> Color, zone: ZoneId,
    loading: Boolean, onOpen: (Occurrence) -> Unit, onPick: (LocalDate) -> Unit,
) {
    val c = Dk.colors
    val grid = remember(month) { monthGrid(month) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            for (name in listOf(t("Mon"), t("Tue"), t("Wed"), t("Thu"), t("Fri"), t("Sat"), t("Sun"))) Text(name, color = c.text3, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        Column(Modifier.padding(horizontal = 8.dp)) {
            for (week in grid.chunked(7)) {
                Row(Modifier.fillMaxWidth()) {
                    for (day in week) {
                        val inMonth = day.month == month.month
                        val today = day == LocalDate.now()
                        val isSelected = day == selected
                        Column(
                            Modifier.weight(1f).aspectRatio(1.1f).clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) c.selected else Color.Transparent)
                                .clickable { onPick(day) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(if (today) c.primaryBg else Color.Transparent), contentAlignment = Alignment.Center) {
                                Text("${day.dayOfMonth}", fontSize = 14.sp, color = when { today -> c.primaryFg; inMonth -> c.text; else -> c.text3 }, fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(8.dp).padding(top = 3.dp)) {
                                for (o in byDay[day].orEmpty().take(3)) Box(Modifier.size(5.dp).clip(CircleShape).background(colour(o)))
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = c.line, modifier = Modifier.padding(top = 4.dp))
        Text(selected.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())), color = c.text2, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
        val onDay = byDay[selected].orEmpty()
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.text3) }
            onDay.isEmpty() -> Text(t("Nothing on this day."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(onDay, key = { it.key }) { o -> OccurrenceRow(o, colour(o), zone, selected) { onOpen(o) } }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

@Composable
private fun OccurrenceRow(o: Occurrence, color: Color, zone: ZoneId, day: java.time.LocalDate, onClick: () -> Unit) {
    val c = Dk.colors
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.width(72.dp)) {
            if (o.event.allDay) Text(t("All day"), color = c.text2, fontSize = 13.sp)
            else {
                // On a day an event runs into or past, as the day sees it: until when, from when, or all of it.
                val from = o.start.atZone(zone)
                val to = o.end.atZone(zone)
                val began = from.toLocalDate() < day
                val goesOn = to.toLocalDate() > day && !(to.toLocalDate() == day.plusDays(1) && to.toLocalTime() == java.time.LocalTime.MIDNIGHT)
                when {
                    began && goesOn -> Text(t("All day"), color = c.text2, fontSize = 13.sp)
                    began -> {
                        Text(t("Until"), color = c.text3, fontSize = 12.sp)
                        Text(to.format(time), color = c.text, fontSize = 13.sp)
                    }
                    else -> {
                        Text(from.format(time), color = c.text, fontSize = 13.sp)
                        Text(if (goesOn) t("Continues") else to.format(time), color = c.text3, fontSize = 12.sp)
                    }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(o.event.title, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (o.event.location.isNotBlank()) Text(o.event.location, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val STATUS get() = mapOf("accepted" to t("Going"), "declined" to t("Not going"), "tentative" to t("Maybe"), "needs-action" to t("No answer yet"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventScreen(eventId: String, startMillis: Long, store: CalendarStore, onBack: () -> Unit, onEdit: (Long?) -> Unit) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val calendars by store.calendars.collectAsStateWithLifecycle()
    val events by store.events.collectAsStateWithLifecycle()
    val event = events.firstOrNull { it.id == eventId }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var answering by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, navigationIconContentColor = c.text2, actionIconContentColor = c.text2),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) } },
                title = {},
                actions = {
                    if (event != null && editable(event, calendars)) {
                        IconButton(onClick = { onEdit(startMillis.takeIf { event.repeat != null && it > 0 }) }) { Icon(Icons.Outlined.Edit, t("Edit")) }
                        IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, t("Delete")) }
                    }
                },
            )
        },
    ) { padding ->
        if (event == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { Text(t("This event is no longer there."), color = c.text3) }
            return@Scaffold
        }
        val calendar = calendars.firstOrNull { it.id == event.calendarId }
        val start = java.time.Instant.ofEpochMilli(startMillis)
        val length = java.time.Instant.parse(event.end).toEpochMilli() - java.time.Instant.parse(event.start).toEpochMilli()
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 8.dp).size(14.dp).clip(RoundedCornerShape(4.dp)).background(parseColor(calendar?.color) ?: c.text3))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(event.title, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(whenLabel(start, start.plusMillis(length), event.allDay), color = c.text2, fontSize = 14.sp)
                    if (event.repeat != null) Text(repeatLabel(event.repeat, fieldsOf(event).startDate), color = c.text3, fontSize = 13.sp)
                }
            }
            error?.let { Text(it, color = c.important, fontSize = 13.sp) }
            // Someone else's invitation in one's own calendar is answered here; the organiser is told.
            val invited = event.organizer != null && calendar != null && !calendar.shared && calendar.subscription == null &&
                event.organizer != calendar.syncedWith?.account?.lowercase()
            if (invited) {
                val mine = event.myStatus
                Text(
                    if (mine != null && mine != "needs-action") when (mine) { "accepted" -> t("You accepted. The organiser has been told."); "declined" -> t("You declined. The organiser has been told."); else -> t("You answered maybe. The organiser has been told.") } else t("Going?"),
                    color = c.text2, fontSize = 14.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((response, label) in listOf("accepted" to t("Accept"), "tentative" to t("Maybe"), "declined" to t("Decline"))) {
                        val chosen = mine == response
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(if (chosen) c.primaryBg else Color.Transparent)
                                .border(1.dp, if (chosen) c.primaryBg else c.lineStrong, RoundedCornerShape(10.dp))
                                .clickable(enabled = !answering) {
                                    answering = true
                                    error = null
                                    scope.launch {
                                        runCatching { store.respond(event.id, response) }
                                            .onSuccess { if (response == "declined") onBack() }
                                            .onFailure { error = it.message ?: t("Your answer could not be given.") }
                                        answering = false
                                    }
                                }
                                .semantics { selected = chosen; role = Role.RadioButton }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (chosen) c.primaryFg else c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
            meetingLink(event)?.let { link ->
                Row(
                    Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(c.primaryBg).clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Videocam, null, tint = c.primaryFg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Join the call"), color = c.primaryFg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (event.location.isNotBlank()) {
                Text(event.location, color = c.text, fontSize = 15.sp, modifier = Modifier.clickable {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(event.location))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
            }
            Text(calendar?.name ?: "", color = c.text3, fontSize = 13.sp)
            Text(reminderLabel(event.reminderMinutes, event.allDay), color = c.text3, fontSize = 13.sp)
            if (event.organizer != null) Text(t("Organised by {organizer}. It is theirs to change.", "organizer" to event.organizer), color = c.text3, fontSize = 13.sp)
            if (event.attendees.isNotEmpty()) {
                Text(t("Guests"), color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                for (guest in event.attendees) {
                    Row {
                        Text(guest.name?.takeIf { it.isNotBlank() } ?: guest.email, color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((STATUS[guest.status] ?: guest.status) + if (guest.optional) t(" · optional") else "", color = c.text3, fontSize = 13.sp)
                    }
                }
            }
            if (event.notes.isNotBlank()) Text(event.notes, color = c.text2, fontSize = 14.sp)
            // Files: each opens in whatever app takes its kind; where the calendar may be changed, files can be added and taken off.
            val canChange = calendar?.access == "edit"
            if (event.attachments.isNotEmpty() || canChange) {
                Text(t("Files"), color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                for (file in event.attachments) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable {
                            scope.launch { error = openEventFile(context, store, event.id, file) }
                        }.padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Attachment, null, tint = c.text3, modifier = Modifier.size(18.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(file.name, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val about = listOfNotNull(file.size.takeIf { it > 0 }?.let { sizeLabel(it) }, if (file.url != null) "link" else null).joinToString(" · ")
                            if (about.isNotEmpty()) Text(about, color = c.text3, fontSize = 12.sp)
                        }
                        if (canChange) IconButton(onClick = {
                            scope.launch { runCatching { store.removeFile(event.id, file.id) }.onFailure { error = it.message } }
                        }) { Icon(Icons.Filled.Close, t("Take {name} off", "name" to file.name), tint = c.text3, modifier = Modifier.size(18.dp)) }
                    }
                }
                if (canChange) {
                    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                        scope.launch {
                            for (uri in uris) {
                                val picked = runCatching { readPicked(context, uri) }.getOrNull()
                                when {
                                    picked == null -> error = t("A file could not be read.")
                                    picked.bytes.size > 10 * 1024 * 1024 -> error = t("{name} is larger than 10 MB, the most a file on an event can be.", "name" to picked.name)
                                    else -> runCatching { store.attach(event.id, picked.name, picked.type, picked.bytes) }.onFailure { error = it.message }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                            .clickable { pick.launch(arrayOf("*/*")) }.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(t("Attach files"), color = c.text, fontSize = 14.sp) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (deleting && event != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = c.panel,
            title = { Text(t("Delete “{title}”?", "title" to event.title)) },
            text = {
                Text(
                    listOfNotNull(
                        if (event.repeat != null) t("It repeats: delete this date alone, or every date.") else null,
                        if (event.attendees.isNotEmpty()) t("Your guests are emailed that it is called off.") else null,
                    ).joinToString(" ").ifBlank { t("This cannot be undone.") },
                )
            },
            confirmButton = {
                Row {
                    // One date of a repeating event, by when it falls in the series, wherever it was moved to.
                    if (event.repeat != null) TextButton(onClick = {
                        deleting = false
                        val original = occurrenceAt(event, startMillis)?.let { it.original ?: it.start } ?: java.time.Instant.ofEpochMilli(startMillis)
                        scope.launch { runCatching { store.skip(event.id, original.toString()) }.onSuccess { onBack() }.onFailure { error = it.message } }
                    }) { Text(t("Delete this date"), color = c.important) }
                    TextButton(onClick = {
                        deleting = false
                        scope.launch { runCatching { store.delete(event.id) }.onSuccess { onBack() }.onFailure { error = it.message } }
                    }) { Text(if (event.repeat != null) t("Delete every date") else t("Delete"), color = c.important) }
                }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(eventId: String?, day: LocalDate, store: CalendarStore, onClose: () -> Unit, onSaved: () -> Unit, hour: Int? = null,
    /** The date of a repeating event opened, by when it starts: it may be changed alone, with those after, or every date. */
    startMillis: Long? = null,
) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val calendars by store.calendars.collectAsStateWithLifecycle()
    val events by store.events.collectAsStateWithLifecycle()
    val before = remember(eventId) { eventId?.let { id -> store.events.value.firstOrNull { it.id == id } } }
    val writable = calendars.filter { it.access == "edit" }
    // The date of a repeating event being changed, as it shows (moved, renamed) and when it falls in the series.
    val occurrence = remember(before, startMillis) { if (before?.repeat != null && startMillis != null) occurrenceAt(before, startMillis) else null }
    // With guests, every date changes, so they all hear of it.
    val canSplit = occurrence != null && before?.attendees.isNullOrEmpty() && before?.organizer == null
    var dates by remember { mutableStateOf(if (canSplit) DateScope.One else DateScope.All) }
    var fields by remember {
        mutableStateOf(
            occurrence?.let { o -> fieldsOf(o.event.copy(start = o.start.toString(), end = o.end.toString())) }
                ?: before?.let { fieldsOf(it) } ?: newFields(day, (writable.firstOrNull { it.isDefault } ?: writable.firstOrNull())?.id, hour = hour),
        )
    }
    // Guests are the organiser's: one's own event lists them to change; someone else's invitation only says who sent it.
    val ownEvent = before?.organizer == null
    var guests by remember { mutableStateOf(before?.attendees?.joinToString(", ") { it.email }.orEmpty()) }
    // Files picked here go on when the event is saved; attached ones taken off here go then too.
    var pending by remember { mutableStateOf(listOf<Picked>()) }
    var dropped by remember { mutableStateOf(setOf<String>()) }
    val attached = (events.firstOrNull { it.id == eventId }?.attachments ?: before?.attachments.orEmpty()).filter { it.id !in dropped }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val is24 = DateFormat.is24HourFormat(context)
    val dateText = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    val timeText = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            for (uri in uris) {
                val picked = runCatching { readPicked(context, uri) }.getOrNull()
                when {
                    picked == null -> error = t("A file could not be read.")
                    picked.bytes.size > 10 * 1024 * 1024 -> error = t("{name} is larger than 10 MB, the most a file on an event can be.", "name" to picked.name)
                    else -> pending = pending + picked
                }
            }
        }
    }

    fun pickDate(current: LocalDate, set: (LocalDate) -> Unit) =
        DatePickerDialog(context, { _, y, m, d -> set(LocalDate.of(y, m + 1, d)) }, current.year, current.monthValue - 1, current.dayOfMonth).show()
    fun pickTime(current: LocalTime, set: (LocalTime) -> Unit) =
        TimePickerDialog(context, { _, h, min -> set(LocalTime.of(h, min)) }, current.hour, current.minute, is24).show()

    fun save() {
        val base = inputOf(fields, before?.repeat).getOrElse { error = it.message; return }
        val addresses = guests.split(',', ';', ' ', '\n').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        addresses.firstOrNull { !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(it) }?.let { error = t("\"{it}\" is not an email address.", "it" to it); return }
        val input = if (ownEvent) base.copy(attendees = addresses.map { GuestInput(it) }) else base
        saving = true
        error = null
        scope.launch {
            try {
                suspend fun files(id: String) {
                    for (fileId in dropped) store.removeFile(id, fileId)
                    for (file in pending) store.attach(id, file.name, file.type, file.bytes)
                }
                if (before == null) {
                    // With files and guests, it is made first without its guests, given its files, then its guests,
                    // so the invitations they are sent carry the files.
                    val withGuestsLater = pending.isNotEmpty() && addresses.isNotEmpty()
                    val made = store.create(if (withGuestsLater) input.copy(attendees = emptyList()) else input)
                    files(made.id)
                    if (withGuestsLater) store.update(made.id, input)
                } else {
                    // Files go on first, so an invitation the change sends carries them.
                    files(before.id)
                    val o = occurrence
                    if (o == null) store.update(before.id, input)
                    else saveDate(store, before, o, input, if (canSplit) dates else DateScope.All)
                }
                onSaved()
            } catch (e: Exception) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.text, navigationIconContentColor = c.text2),
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Close without saving")) } },
                title = {},
                actions = {
                    Box(
                        Modifier.padding(end = 12.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(c.primaryBg)
                            .clickable(enabled = !saving, onClick = ::save).padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (saving) t("Saving") else t("Save"), color = c.primaryFg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            // The title, large and without a box, as the first thing to type.
            PlainField(fields.title, { v -> fields = fields.copy(title = v) }, t("Add title"), fontSize = 24.sp, singleLine = true,
                modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, top = 4.dp, bottom = 14.dp),
                caps = KeyboardCapitalization.Sentences)
            error?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 10.dp)) }
            FormDivider()

            // When.
            FormLine(Icons.Outlined.Schedule) {
                Text(t("All day"), color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(fields.allDay, { on -> fields = fields.copy(allDay = on, reminderMinutes = null) }, colors = dkSwitchColors())
            }
            WhenRow(fields.startDate.format(dateText), if (fields.allDay) null else fields.startTime.format(timeText),
                onDate = { pickDate(fields.startDate) { d -> val shift = java.time.temporal.ChronoUnit.DAYS.between(fields.startDate, d); fields = fields.copy(startDate = d, endDate = fields.endDate.plusDays(shift)) } },
                onTime = { pickTime(fields.startTime) { t -> val length = java.time.Duration.between(fields.startTime, fields.endTime); fields = fields.copy(startTime = t, endTime = if (fields.startDate == fields.endDate) t.plus(length) else fields.endTime) } })
            WhenRow(fields.endDate.format(dateText), if (fields.allDay) null else fields.endTime.format(timeText),
                onDate = { pickDate(fields.endDate) { d -> fields = fields.copy(endDate = d) } },
                onTime = { pickTime(fields.endTime) { t -> fields = fields.copy(endTime = t) } })
            Choice(Icons.Outlined.Repeat, fields.repeat.label, RepeatChoice.entries.filter { it != RepeatChoice.Keep || before?.repeat != null && choiceOf(before.repeat) == RepeatChoice.Keep }.map { it.label to it }) { v -> fields = fields.copy(repeat = v) }
            if (canSplit) {
                Choice(Icons.Outlined.EventRepeat, dates.label, DateScope.entries.map { it.label to it }) { v -> dates = v }
                if (dates == DateScope.One) Text(t("Only this date changes; its repeating, guests and calendar stay as the series has them."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 8.dp))
            } else if (before?.repeat != null) Text(
                if (occurrence != null && before.attendees.isNotEmpty()) t("It has guests, so a change applies to every date and they are all told.") else t("Changes apply to every date of the series."),
                color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 8.dp),
            )
            FormDivider()

            // Who.
            if (ownEvent) {
                FormLine(Icons.Outlined.People, top = true) {
                    PlainField(guests, { guests = it }, t("Add guests by email"), modifier = Modifier.weight(1f), keyboard = KeyboardType.Email)
                }
                if (guests.isNotBlank()) Text(t("Each guest is emailed an invitation when you save."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 10.dp))
                GuestsBusy(store, guests, fields)
            } else {
                FormLine(Icons.Outlined.People) { Text(t("Organised by {value}. Its guests are theirs to change.", "value" to before?.organizer), color = c.text2, fontSize = 14.sp) }
            }
            FormDivider()

            // Where, and how to be reminded.
            FormLine(Icons.Outlined.Place) { PlainField(fields.location, { v -> fields = fields.copy(location = v) }, t("Add location"), singleLine = true, modifier = Modifier.weight(1f)) }
            Choice(Icons.Outlined.Notifications, reminderLabel(fields.reminderMinutes, fields.allDay), listOf<Pair<String, Int?>>(t("No reminder") to null) + (if (fields.allDay) ALL_DAY_REMINDERS else TIMED_REMINDERS).map { it.second to it.first }) { v -> fields = fields.copy(reminderMinutes = v) }
            val chosen = writable.firstOrNull { it.id == fields.calendarId }
            if (writable.size > 1) Choice(Icons.Outlined.CalendarMonth, chosen?.name ?: "", writable.map { it.name to it.id }, mark = parseColor(chosen?.color)) { v -> fields = fields.copy(calendarId = v) }
            FormDivider()

            // Notes and files.
            FormLine(Icons.Outlined.Notes, top = true) {
                PlainField(fields.notes, { v -> fields = fields.copy(notes = v) }, t("Add notes"), modifier = Modifier.weight(1f), minLines = 3, caps = KeyboardCapitalization.Sentences)
            }
            FormLine(Icons.Outlined.AttachFile, top = attached.isNotEmpty() || pending.isNotEmpty()) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (file in attached) FileLine(file.name, file.size.takeIf { it > 0 }?.let { sizeLabel(it) }) { dropped = dropped + file.id }
                    for (file in pending) FileLine(file.name, sizeLabel(file.bytes.size.toLong()) + t(" · added when saved")) { pending = pending - file }
                    Text(t("Attach files"), color = c.text, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { pick.launch(arrayOf("*/*")) }.padding(vertical = 10.dp))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun WhenRow(date: String, time: String?, onDate: () -> Unit, onTime: () -> Unit) {
    val c = Dk.colors
    FormLine(null) {
        Text(date, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDate).padding(vertical = 12.dp))
        if (time != null) Text(time, color = c.text, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTime).padding(vertical = 12.dp, horizontal = 8.dp))
    }
}

@Composable
private fun <T> Choice(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, options: List<Pair<String, T>>, mark: Color? = null, onPick: (T) -> Unit) {
    val c = Dk.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }) {
            FormLine(icon) {
                if (mark != null) Box(Modifier.padding(end = 10.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(mark))
                Text(value, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((text, v) in options) DkMenuItem(text, checked = text == value, onClick = { onPick(v); open = false })
        }
    }
}

@Composable
private fun FileLine(name: String, about: String?, onRemove: () -> Unit) {
    val c = Dk.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (about != null) Text(about, color = c.text3, fontSize = 12.sp)
        }
        IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, t("Take {name} off", "name" to name), tint = c.text3, modifier = Modifier.size(18.dp)) }
    }
}

/** Each view's icon in the menu that changes it. */
private fun viewIcon(view: CalendarView) = when (view) {
    CalendarView.Agenda -> Icons.Outlined.ViewAgenda
    CalendarView.Day -> Icons.Outlined.CalendarViewDay
    CalendarView.ThreeDay -> Icons.Outlined.ViewWeek
    CalendarView.Month -> Icons.Outlined.CalendarMonth
}

/** Which dates of a repeating event a change is for. */
enum class DateScope {
    One, Following, All;

    val label: String get() = when (this) {
        One -> t("This date only")
        Following -> t("This and later dates")
        All -> t("Every date")
    }
}

/** The date of an event that starts at a moment, as shown: moved or renamed by itself, it says when it fell in the series. */
fun occurrenceAt(event: CalendarEvent, startMillis: Long): Occurrence? {
    val at = java.time.Instant.ofEpochMilli(startMillis)
    return occurrences(event, at.minus(java.time.Duration.ofDays(2)), at.plus(java.time.Duration.ofDays(2))).firstOrNull { it.start.toEpochMilli() == startMillis }
}

/** The series as it is, to send back with only its end changed. */
private fun seriesInput(event: CalendarEvent) = EventInput(
    event.title, event.start, event.end, event.allDay, event.location, event.notes, event.calendarId, event.repeat, event.reminderMinutes,
)

/**
 * A change to one date of a repeating event, as the web makes it: that date alone; that date and the ones after, as a
 * new series beginning there, the old one ended the moment before; or every date, moved by as much as this one was.
 */
internal suspend fun saveDate(store: CalendarStore, event: CalendarEvent, occurrence: Occurrence, input: EventInput, dates: DateScope) {
    val original = occurrence.original ?: occurrence.start
    val isFirst = original == java.time.Instant.parse(event.start)
    when {
        dates == DateScope.One -> {
            store.api.changeOccurrence(event.id, OccurrenceChange(original.toString(), input.start, input.end, input.title, input.location, input.notes))
            store.reload()
        }
        dates == DateScope.Following && !isFirst -> {
            val repeat = event.repeat ?: return store.update(event.id, input)
            store.update(event.id, seriesInput(event).copy(repeat = repeat.copy(count = null, until = original.minusSeconds(1).toString())))
            store.create(input.copy(repeat = (input.repeat ?: repeat).copy(count = null)))
        }
        else -> {
            // Every date: moved by as much as this one was, the series keeping its own first date.
            val shift = java.time.Instant.parse(input.start).toEpochMilli() - occurrence.start.toEpochMilli()
            val length = java.time.Instant.parse(input.end).toEpochMilli() - java.time.Instant.parse(input.start).toEpochMilli()
            val first = java.time.Instant.parse(event.start).plusMillis(shift)
            store.update(event.id, input.copy(start = first.toString(), end = first.plusMillis(length).toString()))
        }
    }
}

/** Whether a guest's busy times, on the event's day, overlap the time chosen; an all-day event clashes with nothing. */
internal fun clashes(spans: List<BusySpan>, fields: EventFields, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Boolean {
    if (fields.allDay) return false
    val start = fields.startDate.atTime(fields.startTime).atZone(zone).toInstant()
    val end = fields.endDate.atTime(fields.endTime).atZone(zone).toInstant()
    return spans.any { java.time.Instant.parse(it.start).isBefore(end) && java.time.Instant.parse(it.end).isAfter(start) }
}

/**
 * Under the guests, as on the web: when those who use this Dakiya are busy on the event's day, and whether the time
 * chosen clashes. Only times are shown, never what they are doing; guests from elsewhere are not looked up.
 */
@Composable
private fun GuestsBusy(store: CalendarStore, guests: String, fields: EventFields) {
    val c = Dk.colors
    val emails = remember(guests) { guests.split(',', ';', ' ', '\n').map { it.trim().lowercase() }.filter { Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(it) }.distinct() }
    var found by remember { mutableStateOf<BusyResponse?>(null) }
    LaunchedEffect(emails, fields.startDate) {
        found = null
        if (emails.isEmpty()) return@LaunchedEffect
        // A moment's pause, so each letter typed is not a question.
        kotlinx.coroutines.delay(400)
        val day = fields.startDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
        found = runCatching { store.api.busy(emails, day, day.plus(java.time.Duration.ofDays(1))) }.getOrNull()
    }
    val busy = found?.busy.orEmpty()
    if (busy.isEmpty()) return
    val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    fun at(iso: String) = java.time.LocalDateTime.ofInstant(java.time.Instant.parse(iso), java.time.ZoneId.systemDefault()).format(clock)
    Column(Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(t("When guests are busy"), color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        for ((email, spans) in busy) {
            val clash = clashes(spans, fields)
            Text(
                email + (if (spans.isEmpty()) t(" is free that day") else t(": busy {value}", "value" to spans.joinToString(", ") { at(it.start) + "–" + at(it.end) })) +
                    if (clash) " " + t("· busy at the time you chose") else "",
                color = if (clash) c.text else c.text3, fontSize = 12.sp, fontWeight = if (clash) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}
