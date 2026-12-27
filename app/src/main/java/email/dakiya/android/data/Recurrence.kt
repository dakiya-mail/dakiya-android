package email.dakiya.android.data

import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.EventRepeat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// The same rules as packages/shared/src/index.ts (repeatDays) and apps/web/src/lib/calendar.ts (occurrences), so the
// phone and the web put a repeating event on the same dates.

/** How far a repeat is followed before giving up. */
private const val MAX_REPEAT_STEPS = 50_000

/** 0 for Sunday to 6 for Saturday, as the web counts. */
private fun weekday(d: LocalDate) = d.dayOfWeek.value % 7

/** Days counted from Monday, which starts the week for "every other week". */
private fun fromMonday(weekday: Int) = (weekday + 6) % 7

/** The nth (1 to 4) or last (-1) of a weekday in a month. */
private fun nthWeekday(year: Int, month: Int, weekday: Int, nth: Int): LocalDate {
    val day = DayOfWeek.of(if (weekday == 0) 7 else weekday)
    val first = LocalDate.of(year, month, 1)
    return if (nth == -1) first.with(TemporalAdjusters.lastInMonth(day)) else first.with(TemporalAdjusters.dayOfWeekInMonth(nth, day))
}

/**
 * The days a repeating event happens on, in order, from its first day. A date the calendar does not have (the 31st
 * of a short month, 29 February in most years) is passed over and not counted, as in iCalendar. [notBefore] lets a
 * long-running daily or weekly repeat start close to where it is wanted; it is ignored when the repeat has a count.
 */
fun repeatDays(first: LocalDate, repeat: EventRepeat, notBefore: LocalDate? = null): Sequence<LocalDate> = sequence {
    val step = maxOf(1, repeat.interval)
    val jump = if (repeat.count == null && notBefore != null) maxOf(0L, ChronoUnit.DAYS.between(first, notBefore)) else 0L
    var produced = 0
    fun done() = repeat.count != null && produced >= repeat.count

    when (repeat.freq) {
        "daily" -> {
            var n = maxOf(0L, jump / step - 1)
            while (n < MAX_REPEAT_STEPS && !done()) {
                produced++
                yield(first.plusDays(n * step))
                n++
            }
        }
        "weekly" -> {
            val days = (repeat.weekdays?.takeIf { it.isNotEmpty() } ?: listOf(weekday(first))).distinct().filter { it in 0..6 }.sortedBy { fromMonday(it) }
            val weekStart = first.minusDays(fromMonday(weekday(first)).toLong())
            var k = maxOf(0L, jump / (7L * step) - 1)
            while (k < MAX_REPEAT_STEPS && !done()) {
                for (w in days) {
                    val day = weekStart.plusDays(k * 7 * step + fromMonday(w))
                    if (day.isBefore(first)) continue
                    produced++
                    yield(day)
                    if (done()) return@sequence
                }
                k++
            }
        }
        else -> {
            // Monthly and yearly: by months, from the first date's month.
            val months = if (repeat.freq == "yearly") 12 * step else step
            val byWeekday = repeat.freq == "monthly" && repeat.weekOfMonth != null
            var n = 0
            while (n < MAX_REPEAT_STEPS / 10 && !done()) {
                val anchor = first.withDayOfMonth(1).plusMonths(n.toLong() * months)
                n++
                val date = if (byWeekday) {
                    nthWeekday(anchor.year, anchor.monthValue, weekday(first), repeat.weekOfMonth!!)
                } else {
                    if (first.dayOfMonth > anchor.lengthOfMonth()) continue
                    anchor.withDayOfMonth(first.dayOfMonth)
                }
                if (date.isBefore(first)) continue
                produced++
                yield(date)
            }
        }
    }
}

/** One date on which an event happens. A repeating event has many. */
data class Occurrence(
    val event: CalendarEvent,
    val start: Instant,
    val end: Instant,
    val key: String,
    /** For a date of a repeating event changed by itself: when it would have started, and the series itself. */
    val original: Instant? = null,
    val source: CalendarEvent? = null,
)

/**
 * The dates an event happens on between two moments. Times repeat by the clock on the wall in [zone], so a 9:00
 * weekly meeting stays at 9:00 when the clocks change; all-day events repeat by their date in UTC.
 */
fun occurrences(event: CalendarEvent, from: Instant, to: Instant, zone: ZoneId = ZoneId.systemDefault()): List<Occurrence> {
    val start = Instant.parse(event.start)
    val end = Instant.parse(event.end)
    val length = end.toEpochMilli() - start.toEpochMilli()
    fun reaches(s: Instant) = s.isBefore(to) && s.toEpochMilli() + length >= from.toEpochMilli()
    val repeat = event.repeat ?: return if (reaches(start)) listOf(Occurrence(event, start, end, "${event.id}:${start.toEpochMilli()}")) else emptyList()

    val until = repeat.until?.let { Instant.parse(it).toEpochMilli() } ?: Long.MAX_VALUE
    val skipped = event.skipped.mapTo(HashSet()) { Instant.parse(it).toEpochMilli() }
    val wallZone = if (event.allDay) ZoneOffset.UTC else zone
    val local = LocalDateTime.ofInstant(start, wallZone)
    val time: LocalTime = local.toLocalTime()
    fun at(d: LocalDate): Instant = if (event.allDay) d.atStartOfDay(ZoneOffset.UTC).toInstant() else d.atTime(time).atZone(zone).toInstant()
    // Started a day early, so an occurrence still running at `from` is found.
    val notBefore = LocalDateTime.ofInstant(from.minusMillis(length).minus(1, ChronoUnit.DAYS), wallZone).toLocalDate()
    val changed = event.overrides.associateBy { Instant.parse(it.original).toEpochMilli() }

    val found = mutableListOf<Occurrence>()
    for (day in repeatDays(local.toLocalDate(), repeat, notBefore)) {
        val at0 = at(day)
        if (at0.toEpochMilli() > until || !at0.isBefore(to)) break
        if (at0.toEpochMilli() in skipped) continue
        val override = changed[at0.toEpochMilli()]
        if (override != null) {
            val movedStart = Instant.parse(override.start)
            if (!reaches(movedStart)) continue
            val shown = event.copy(title = override.title ?: event.title, location = override.location ?: event.location, notes = override.notes ?: event.notes)
            found += Occurrence(shown, movedStart, Instant.parse(override.end), "${event.id}:${at0.toEpochMilli()}", original = at0, source = event)
            continue
        }
        if (reaches(at0)) found += Occurrence(event, at0, at0.plusMillis(length), "${event.id}:${at0.toEpochMilli()}")
    }
    return found
}

/** Every occurrence of every event in a span, earliest first. */
fun allOccurrences(events: List<CalendarEvent>, from: Instant, to: Instant, zone: ZoneId = ZoneId.systemDefault()): List<Occurrence> =
    events.flatMap { occurrences(it, from, to, zone) }.sortedWith(compareBy<Occurrence>({ it.start }, { it.event.title }))

/** The local days an occurrence covers, first and last: an all-day event by its own dates, a timed one by the clock. */
fun daysOf(o: Occurrence, zone: ZoneId = ZoneId.systemDefault()): ClosedRange<LocalDate> {
    if (o.event.allDay) {
        val first = LocalDateTime.ofInstant(o.start, ZoneOffset.UTC).toLocalDate()
        // An all-day event ends at midnight after its last day.
        val last = LocalDateTime.ofInstant(o.end, ZoneOffset.UTC).toLocalDate().minusDays(1)
        return first..maxOf(first, last)
    }
    val first = LocalDateTime.ofInstant(o.start, zone).toLocalDate()
    // One ending exactly at midnight does not reach into the next day.
    val endLocal = LocalDateTime.ofInstant(o.end.minusMillis(1).coerceAtLeast(o.start), zone).toLocalDate()
    return first..maxOf(first, endLocal)
}

private fun Instant.coerceAtLeast(other: Instant) = if (isBefore(other)) other else this
