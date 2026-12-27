package email.dakiya.android.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.ui.theme.Dk
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import email.dakiya.android.i18n.t

/** A time offered in a list of them: its name, and when that is. */
data class WhenChoice(val label: String, val at: LocalDateTime)

private fun LocalDateTime.daysAt(days: Long, hour: Int) = toLocalDate().plusDays(days).atTime(hour, 0)

/** Days until the coming [day], counting a full week when today is that day. */
private fun LocalDateTime.untilNext(day: DayOfWeek): Long = ((day.value - dayOfWeek.value + 7) % 7).let { if (it == 0) 7 else it }.toLong()

/** Times offered for snoozing a message, as the web offers them. */
fun snoozeChoices(now: LocalDateTime): List<WhenChoice> = listOfNotNull(
    WhenChoice(t("In three hours"), now.plusHours(3).withSecond(0).withNano(0)),
    if (now.hour < 17) WhenChoice(t("This evening"), now.daysAt(0, 18)) else null,
    WhenChoice(t("Tomorrow morning"), now.daysAt(1, 8)),
    WhenChoice(t("This weekend"), now.daysAt(now.untilNext(DayOfWeek.SATURDAY), 9)),
    WhenChoice(t("Next week"), now.daysAt(now.untilNext(DayOfWeek.MONDAY), 8)),
)

/** Times offered for sending a message later, as the web offers them. */
fun sendLaterChoices(now: LocalDateTime): List<WhenChoice> = listOfNotNull(
    WhenChoice(t("In one hour"), now.plusHours(1).withSecond(0).withNano(0)),
    if (now.hour < 17) WhenChoice(t("This evening"), now.daysAt(0, 18)) else null,
    WhenChoice(t("Tomorrow morning"), now.daysAt(1, 8)),
    WhenChoice(t("Tomorrow afternoon"), now.daysAt(1, 13)),
    WhenChoice(t("Monday morning"), now.daysAt(now.untilNext(DayOfWeek.MONDAY), 8)),
)

private val DAY_AND_TIME = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val CLOCK = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/** A day and a clock time, such as "Thu, Oct 8, 8:00 AM". */
fun dayAndTime(at: LocalDateTime): String = at.format(DAY_AND_TIME) + ", " + at.format(CLOCK)

/** An ISO time from the server as a day and clock time here, or "" when it cannot be read. */
fun dayAndTime(iso: String): String = runCatching { dayAndTime(LocalDateTime.ofInstant(Instant.parse(iso), ZoneId.systemDefault())) }.getOrDefault("")

/** A local time as the server takes it: an instant, in ISO. */
fun LocalDateTime.toIso(): String = atZone(ZoneId.systemDefault()).toInstant().toString()

/**
 * The choice of when: the set times, each with the day and time it falls on, and a date and time of one's own,
 * picked with Android's own pickers. [onChoose] gets the time chosen, always in the future.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhenSheet(title: String, choices: (LocalDateTime) -> List<WhenChoice>, onChoose: (LocalDateTime) -> Unit, onDismiss: () -> Unit, note: String? = null,
    /** The button that uses a time typed in words ("tomorrow 9am"), as the web's box beneath the choices. */
    action: String = t("Choose"),
) {
    val c = Dk.colors
    val context = LocalContext.current
    val now = remember { LocalDateTime.now() }
    val offered = remember(now) { choices(now) }

    // A date first, then its time; a time already gone today is refused, as the server would.
    fun pickOwn() {
        val start = now.plusHours(1)
        DatePickerDialog(context, { _, y, m, d ->
            val day = LocalDate.of(y, m + 1, d)
            TimePickerDialog(context, { _, h, min ->
                val at = day.atTime(LocalTime.of(h, min))
                if (at.isAfter(LocalDateTime.now())) onChoose(at)
                else android.widget.Toast.makeText(context, t("Choose a time in the future."), android.widget.Toast.LENGTH_LONG).show()
            }, start.hour, 0, DateFormat.is24HourFormat(context)).show()
        }, start.year, start.monthValue - 1, start.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = email.dakiya.android.ui.sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.navigationBarsPadding().imePadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 12.dp)) {
            Text(title, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp))
            note?.let { Text(it, color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp)) }
            Spacer(Modifier.size(8.dp))
            for (choice in offered) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onChoose(choice.at) }.padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(choice.label, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(dayAndTime(choice.at), color = c.text3, fontSize = 13.sp)
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = c.line)
            // Or typed, as on the web: what it is understood as is said before it is used.
            var typed by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
            val understood = if (typed.isBlank()) null else parseWhen(typed, LocalDateTime.now(), dayFirst(), email.dakiya.android.i18n.reportedLanguage())
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedTextField(
                    typed, { typed = it.take(100) }, singleLine = true, modifier = Modifier.weight(1f),
                    label = { Text(t("Or type when")) }, placeholder = { Text(t("tomorrow 9am, friday 14:30, in 2 hours"), color = c.text3) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { understood?.let(onChoose) }),
                )
                androidx.compose.material3.TextButton(enabled = understood != null, onClick = { understood?.let(onChoose) }, modifier = Modifier.padding(start = 6.dp)) {
                    Text(action, color = if (understood != null) c.text else c.text3, fontWeight = FontWeight.Medium)
                }
            }
            if (typed.isNotBlank()) Text(
                understood?.let { dayAndTime(it) } ?: t("Not a time Dakiya understands yet, or it has passed."),
                color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = ::pickOwn).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = c.text2, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(t("Pick a date and time"), color = c.text, fontSize = 15.sp)
            }
        }
    }
}
