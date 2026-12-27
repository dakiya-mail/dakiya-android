package email.dakiya.android.ui.calendar

import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.EventInput
import email.dakiya.android.api.EventRepeat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn

// As apps/web/src/lib/calendar.ts, so the phone and the web offer and describe the same things.

/** The six weeks shown for a month, Monday first, including the neighbouring months' days that fill the grid. */
fun monthGrid(month: YearMonth): List<LocalDate> {
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value - 1
    return List(42) { first.minusDays(lead.toLong()).plusDays(it.toLong()) }
}

/** The repeat choices the form offers; [Keep] stands for a pattern it cannot show, kept as it is. */
enum class RepeatChoice(val freq: String?, val interval: Int) {
    None(null, 0),
    Daily("daily", 1),
    Weekly("weekly", 1),
    Biweekly("weekly", 2),
    Monthly("monthly", 1),
    Yearly("yearly", 1),
    Keep(null, 0),
    ;

    val label: String
        get() = when (this) {
            None -> t("Does not repeat")
            Daily -> t("Every day")
            Weekly -> t("Every week")
            Biweekly -> t("Every two weeks")
            Monthly -> t("Every month")
            Yearly -> t("Every year")
            Keep -> t("As set on the web")
        }
}

fun choiceOf(repeat: EventRepeat?): RepeatChoice = when {
    repeat == null -> RepeatChoice.None
    // A weekly one on chosen days, a monthly one on "the second Tuesday", an end: the form cannot show those.
    repeat.weekdays != null || repeat.weekOfMonth != null || repeat.count != null || repeat.until != null -> RepeatChoice.Keep
    else -> RepeatChoice.entries.firstOrNull { it.freq == repeat.freq && it.interval == repeat.interval } ?: RepeatChoice.Keep
}

/** Weekday names, Sunday first, and the places of a weekday in its month, in the phone's language as each is read. */
private val WEEKDAY_NAMES get() = listOf(t("Sunday"), t("Monday"), t("Tuesday"), t("Wednesday"), t("Thursday"), t("Friday"), t("Saturday"))
private val ORDINALS get() = listOf("", t("first"), t("second"), t("third"), t("fourth"))

fun repeatLabel(repeat: EventRepeat?, first: LocalDate? = null): String {
    if (repeat == null) return ""
    val n = repeat.interval.coerceAtLeast(1)
    var every = when (repeat.freq) {
        "daily" -> tn(n, "Every day", "Every {n} days")
        "weekly" -> tn(n, "Every week", "Every {n} weeks")
        "monthly" -> tn(n, "Every month", "Every {n} months")
        else -> tn(n, "Every year", "Every {n} years")
    }
    if (repeat.freq == "weekly" && !repeat.weekdays.isNullOrEmpty()) {
        every += t(" on {days}", "days" to repeat.weekdays.sortedBy { (it + 6) % 7 }.joinToString(", ") { java.time.DayOfWeek.of(if (it == 0) 7 else it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) })
    }
    if (repeat.freq == "monthly" && repeat.weekOfMonth != null && first != null) {
        every += t(" on {when}", "when" to t("the {place} {weekday}", "place" to (if (repeat.weekOfMonth == -1) t("last") else ORDINALS[repeat.weekOfMonth]), "weekday" to WEEKDAY_NAMES[first.dayOfWeek.value % 7]))
    }
    val ends = when {
        repeat.until != null -> t(", until ") + LocalDateTime.ofInstant(Instant.parse(repeat.until), ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        repeat.count != null -> t(", {count} times", "count" to repeat.count)
        else -> ""
    }
    return every + ends
}

/** Reminder choices: minutes before a timed event; for an all-day one, before the start of its day (-540 is 9:00 that morning). */
val TIMED_REMINDERS get() = listOf(0 to t("When it starts"), 5 to t("5 minutes before"), 10 to t("10 minutes before"), 30 to t("30 minutes before"), 60 to t("1 hour before"), 120 to t("2 hours before"), 1440 to t("1 day before"), 2880 to t("2 days before"), 10_080 to t("1 week before"))
val ALL_DAY_REMINDERS get() = listOf(-540 to t("On the day, at 9:00"), 900 to t("The day before, at 9:00"), 2340 to t("2 days before, at 9:00"), 3780 to t("3 days before, at 9:00"), 9540 to t("1 week before, at 9:00"))

fun reminderLabel(minutes: Int?, allDay: Boolean): String {
    if (minutes == null) return t("No reminder")
    (if (allDay) ALL_DAY_REMINDERS else TIMED_REMINDERS).firstOrNull { it.first == minutes }?.let { return it.second }
    return when {
        minutes < 0 -> tn(-minutes, "{n} minute after the start", "{n} minutes after the start")
        minutes % 1440 == 0 -> tn(minutes / 1440, "{n} day before", "{n} days before")
        minutes % 60 == 0 -> tn(minutes / 60, "{n} hour before", "{n} hours before")
        else -> tn(minutes, "{n} minute before", "{n} minutes before")
    }
}

/** What the event form holds: local dates and times. */
data class EventFields(
    val title: String = "",
    val allDay: Boolean = false,
    val startDate: LocalDate,
    val startTime: LocalTime = LocalTime.of(9, 0),
    val endDate: LocalDate = startDate,
    val endTime: LocalTime = LocalTime.of(10, 0),
    val location: String = "",
    val notes: String = "",
    val calendarId: String? = null,
    val repeat: RepeatChoice = RepeatChoice.None,
    val reminderMinutes: Int? = null,
)

/** A new event on a day: at the hour chosen, else the next whole hour today, else 9:00, for an hour. */
fun newFields(day: LocalDate, calendarId: String?, now: LocalDateTime = LocalDateTime.now(), hour: Int? = null): EventFields {
    // An hour tapped on the day's grid wins; it is kept short of midnight so the event ends the same day.
    val start = if (hour != null) LocalTime.of(hour.coerceIn(0, 22), 0)
        else if (day == now.toLocalDate() && now.hour < 23) LocalTime.of(now.hour + 1, 0) else LocalTime.of(9, 0)
    return EventFields(startDate = day, startTime = start, endDate = day, endTime = start.plusHours(1), calendarId = calendarId)
}

/** The form for an event as it is: an all-day one by its own dates, a timed one by this phone's clock. */
fun fieldsOf(event: CalendarEvent, zone: ZoneId = ZoneId.systemDefault()): EventFields {
    val start = Instant.parse(event.start)
    val end = Instant.parse(event.end)
    return if (event.allDay) {
        val first = LocalDateTime.ofInstant(start, ZoneOffset.UTC).toLocalDate()
        val last = LocalDateTime.ofInstant(end, ZoneOffset.UTC).toLocalDate().minusDays(1)
        EventFields(event.title, true, first, endDate = maxOf(first, last), location = event.location, notes = event.notes, calendarId = event.calendarId, repeat = choiceOf(event.repeat), reminderMinutes = event.reminderMinutes)
    } else {
        val s = LocalDateTime.ofInstant(start, zone)
        val e = LocalDateTime.ofInstant(end, zone)
        EventFields(event.title, false, s.toLocalDate(), s.toLocalTime(), e.toLocalDate(), e.toLocalTime(), event.location, event.notes, event.calendarId, choiceOf(event.repeat), event.reminderMinutes)
    }
}

/**
 * What the form sends, or a problem to show. An all-day event is whole days in UTC, ending the day after its last;
 * a timed one is this phone's clock. A pattern the form could not show is kept as it was.
 */
fun inputOf(fields: EventFields, original: EventRepeat? = null, zone: ZoneId = ZoneId.systemDefault()): Result<EventInput> {
    if (fields.title.isBlank()) return Result.failure(IllegalArgumentException(t("Give the event a title.")))
    val (start, end) = if (fields.allDay) {
        if (fields.endDate.isBefore(fields.startDate)) return Result.failure(IllegalArgumentException(t("It cannot end before it starts.")))
        fields.startDate.atStartOfDay(ZoneOffset.UTC).toInstant() to fields.endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
    } else {
        val s = fields.startDate.atTime(fields.startTime).atZone(zone).toInstant()
        val e = fields.endDate.atTime(fields.endTime).atZone(zone).toInstant()
        if (e.isBefore(s)) return Result.failure(IllegalArgumentException(t("It cannot end before it starts.")))
        s to e
    }
    val repeat = when (fields.repeat) {
        RepeatChoice.None -> null
        RepeatChoice.Keep -> original
        else -> EventRepeat(freq = fields.repeat.freq!!, interval = fields.repeat.interval)
    }
    // A reminder kept from the other kind of event (minutes before a time, or a time on the day) no longer fits.
    val reminders = if (fields.allDay) ALL_DAY_REMINDERS else TIMED_REMINDERS
    val reminder = fields.reminderMinutes?.takeIf { m -> reminders.any { it.first == m } || m >= 0 && !fields.allDay }
    return Result.success(
        EventInput(fields.title.trim(), start.toString(), end.toString(), fields.allDay, fields.location.trim(), fields.notes.trim(), fields.calendarId, repeat, reminder),
    )
}

/** When an occurrence happens, in words, as a list shows it. */
fun whenLabel(start: Instant, end: Instant, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
    val date = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    if (allDay) {
        val first = LocalDateTime.ofInstant(start, ZoneOffset.UTC).toLocalDate()
        val last = LocalDateTime.ofInstant(end, ZoneOffset.UTC).toLocalDate().minusDays(1)
        return if (last <= first) t("All day · {date}", "date" to first.format(date)) else t("All day · {first} – {last}", "first" to first.format(date), "last" to last.format(date))
    }
    val s = LocalDateTime.ofInstant(start, zone)
    val e = LocalDateTime.ofInstant(end, zone)
    return if (s.toLocalDate() == e.toLocalDate()) "${s.format(date)} · ${s.format(time)} – ${e.format(time)}"
    else "${s.format(date)} ${s.format(time)} – ${e.format(date)} ${e.format(time)}"
}

/** The calendar's ways of showing time. There is no week: seven columns are too narrow on a phone. */
enum class CalendarView {
    Agenda, Day, ThreeDay, Month;

    val label: String
        get() = when (this) {
            Agenda -> t("Agenda")
            Day -> t("Day")
            ThreeDay -> t("3 days")
            Month -> t("Month")
        }
}

/** How far the agenda looks ahead at first, and how much more each "Show more" adds. */
const val AGENDA_DAYS = 60L

/** The days a view loads, first included and last left out. */
fun viewSpan(view: CalendarView, anchor: LocalDate, agendaDays: Long = AGENDA_DAYS): Pair<LocalDate, LocalDate> = when (view) {
    CalendarView.Month -> monthGrid(YearMonth.from(anchor)).let { it.first() to it.last().plusDays(1) }
    CalendarView.Day -> anchor to anchor.plusDays(1)
    CalendarView.ThreeDay -> anchor to anchor.plusDays(3)
    CalendarView.Agenda -> anchor to anchor.plusDays(agendaDays)
}

/**
 * Whether an occurrence goes in the strip above the hours: all day, or a day long or more. A shorter one that runs past
 * midnight (11:30 PM to 12:30 AM) stays a block, cut at midnight and carried on at the top of the next day.
 */
fun isBanner(o: email.dakiya.android.data.Occurrence, zone: ZoneId): Boolean =
    o.event.allDay || o.end.toEpochMilli() - o.start.toEpochMilli() >= 86_400_000L

/** A timed occurrence placed in one day's column: minutes from midnight, and which of how many side-by-side columns. */
data class Block(val occurrence: email.dakiya.android.data.Occurrence, val top: Int, val height: Int, val column: Int = 0, val columns: Int = 1)

/** Places a day's timed events down the day, side by side where they overlap, as layoutDay in the web's calendar.ts. */
fun layoutDay(items: List<email.dakiya.android.data.Occurrence>, day: LocalDate, zone: ZoneId): List<Block> {
    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val timed = items.filter { !isBanner(it, zone) && day in email.dakiya.android.data.daysOf(it, zone) }
        .map { o ->
            val top = ((o.start.toEpochMilli() - dayStart) / 60_000).toInt().coerceIn(0, 1440)
            val bottom = ((o.end.toEpochMilli() - dayStart) / 60_000).toInt().coerceIn(0, 1440)
            // Short events still need room for their title.
            Block(o, top, maxOf(bottom - top, 24))
        }
        .sortedWith(compareBy<Block>({ it.top }, { -it.height }))
    // Events that overlap, directly or through others, share the width between them.
    val placed = ArrayList<Block>()
    var group = ArrayList<Block>()
    var groupEnd = -1
    fun close() {
        val columns = (group.maxOfOrNull { it.column } ?: -1) + 1
        group.forEach { placed += it.copy(columns = columns) }
        group = ArrayList()
    }
    for (block in timed) {
        if (block.top >= groupEnd) close()
        val used = group.filter { it.top + it.height > block.top }.map { it.column }.toSet()
        var column = 0
        while (column in used) column++
        group += block.copy(column = column)
        groupEnd = maxOf(groupEnd, block.top + block.height)
    }
    close()
    return placed
}

/** The days of the agenda that have something on them, in order, each with its occurrences; empty days are left out. */
fun agendaDays(byDay: Map<LocalDate, List<email.dakiya.android.data.Occurrence>>, from: LocalDate, until: LocalDate, zone: ZoneId): List<Pair<LocalDate, List<email.dakiya.android.data.Occurrence>>> =
    byDay.filterKeys { !it.isBefore(from) && it.isBefore(until) }.toSortedMap().mapNotNull { (day, list) ->
        // Something shorter than a day is listed once, on the day it starts, even when it ends after midnight.
        val kept = list.filter { isBanner(it, zone) || email.dakiya.android.data.daysOf(it, zone).start == day }
        // All-day items first, then by time.
        if (kept.isEmpty()) null else day to kept.sortedWith(compareBy({ !it.event.allDay }, { it.start }, { it.event.title }))
    }
