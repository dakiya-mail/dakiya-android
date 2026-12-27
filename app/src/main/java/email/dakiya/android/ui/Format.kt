package email.dakiya.android.ui

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import email.dakiya.android.i18n.t

private fun local(iso: String): ZonedDateTime? = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull()

// Made once: building a formatter is far slower than using one, and a list formats a date for every row it draws.
private val TIME = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
private val FULL = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val NOT_LETTERS = Regex("[^\\p{L}\\p{N} ]")
private val SPACES = Regex("\\s+")

/** As a list shows it: the time today, the weekday this week, the day this year, else the date. */
fun shortTime(iso: String): String {
    val at = local(iso) ?: return ""
    val now = ZonedDateTime.now()
    val days = ChronoUnit.DAYS.between(at.toLocalDate(), now.toLocalDate())
    return when {
        days == 0L -> at.format(TIME)
        days in 1..6 -> at.format(WEEKDAY)
        at.year == now.year -> at.format(DAY)
        else -> at.format(DATE)
    }
}

private val WEEKDAY_LONG = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())
private val MONTH = DateTimeFormatter.ofPattern("LLLL", Locale.getDefault())
private val MONTH_YEAR = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())

/**
 * The heading a message falls under in a list, as the web's: Today, Yesterday, the weekday within the week, then the
 * month, with its year when it is not this one.
 */
fun dayLabel(iso: String, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    val at = local(iso) ?: return ""
    val day = at.toLocalDate()
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> t("Today")
        days == 1L -> t("Yesterday")
        days < 7L -> at.format(WEEKDAY_LONG).replaceFirstChar { it.titlecase(Locale.getDefault()) }
        day.year == today.year -> at.format(MONTH).replaceFirstChar { it.titlecase(Locale.getDefault()) }
        else -> at.format(MONTH_YEAR).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}

/** As a message shows it: day and time in full. */
fun longTime(iso: String): String {
    val at = local(iso) ?: return ""
    return at.format(FULL)
}

fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
}

/** Up to two letters for an avatar. */
fun initials(name: String): String {
    val words = name.replace(NOT_LETTERS, " ").trim().split(SPACES).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(1).uppercase()
        else -> (words[0].take(1) + words.last().take(1)).uppercase()
    }
}

/** Runs of separator marks, such as "________" or "-----", that newsletters draw lines with. */
private val RULES = Regex("""[_=*~#\-]{3,}""")
private val GAPS = Regex("""\s+""")

/** A message preview with drawn lines taken out, or "" when nothing but lines was left. */
fun cleanPreview(text: String): String = text.replace(RULES, " ").replace(GAPS, " ").trim().trimStart('|', '.', ':', ' ').trim()

/** A steady hue for someone's initials, from their address or name: the same person always gets the same one. */
fun nameHue(key: String): Float {
    var h = 0
    for (ch in key.lowercase()) h = h * 31 + ch.code
    return ((h % 360) + 360) % 360f
}

/** A mailbox size for people: "640 MB", "2.1 GB", "15 GB". */
fun storageSize(bytes: Long): String {
    // One decimal for small numbers, dropped when it is nothing.
    fun shown(n: Double, decimalBelow: Int): String {
        val rounded = if (n < decimalBelow) Math.round(n * 10) / 10.0 else Math.round(n).toDouble()
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 1024) "${shown(mb, 10)} MB" else "${shown(mb / 1024, 100)} GB"
}

/** "2.1 GB of 15 GB used", or "2.1 GB used" where the server sets no limit. */
fun storageText(used: Long, limit: Long?): String =
    if (limit != null && limit > 0) t("{used} of {limit} used", "used" to storageSize(used), "limit" to storageSize(limit)) else t("{used} used", "used" to storageSize(used))
