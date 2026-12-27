package email.dakiya.android.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Link
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.api.Calendar
import email.dakiya.android.ui.list.parseColor
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.ui.settings.ACCOUNT_COLORS
import email.dakiya.android.ui.settings.ColorChoice
import email.dakiya.android.ui.sheetBelowStatusBar

/** Calendars gathered by where they come from: Dakiya's own, each account kept in step, and those read from a link. */
data class CalendarGroup(val key: String, val title: String, val subtitle: String?, val calendars: List<Calendar>)

fun calendarGroups(calendars: List<Calendar>): List<CalendarGroup> {
    val own = calendars.filter { it.syncedWith == null && it.subscription == null }
    val synced = calendars.filter { it.syncedWith != null && it.subscription == null }.groupBy { it.syncedWith!!.sourceId }
        .map { (id, list) -> CalendarGroup(id, list.first().syncedWith!!.name, list.first().syncedWith!!.account.ifBlank { null }, list) }
        .sortedBy { it.title.lowercase() }
    val links = calendars.filter { it.subscription != null }
    return buildList {
        if (own.isNotEmpty()) add(CalendarGroup("dakiya", t("Dakiya"), null, own))
        addAll(synced)
        if (links.isNotEmpty()) add(CalendarGroup("links", t("From links"), t("Read-only"), links))
    }
}

/**
 * Which calendars the month shows, as a sheet from the bottom. Each one is a row to tap: its colour is a filled
 * square while shown and an empty one while hidden, so the list reads at a glance. A group can be shown or hidden whole.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarsShownSheet(calendars: List<Calendar>, hidden: Set<String>, onChange: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    val groups = remember(calendars) { calendarGroups(calendars) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        val shownCount = calendars.count { it.id !in hidden }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 10.dp)) {
            Text(t("Calendars"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            Text(if (shownCount == calendars.size) t("All {size} shown", "size" to calendars.size) else t("{shownCount} of {size} shown", "shownCount" to shownCount, "size" to calendars.size),
                color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            calendarRows(groups, hidden, onChange)
        }
    }
}

/** The calendars, under their accounts, each shown or hidden with a tap; whole groups hidden or shown at once. */
fun androidx.compose.foundation.lazy.LazyListScope.calendarRows(groups: List<CalendarGroup>, hidden: Set<String>, onChange: (Set<String>) -> Unit, onEdit: ((Calendar) -> Unit)? = null) {
    for (group in groups) {
        item(key = "head-" + group.key) {
            val c = Dk.colors
            val ids = group.calendars.map { it.id }
            val anyShown = ids.any { it !in hidden }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(group.title, color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    if (group.subtitle != null) Text(group.subtitle, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (group.calendars.size > 1) Text(
                    if (anyShown) t("Hide all") else t("Show all"), color = c.text3, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onChange(if (anyShown) hidden + ids else hidden - ids.toSet()) }.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
        items(group.calendars, key = { it.id }) { cal ->
            val on = cal.id !in hidden
            CalendarRow(cal, on, onEdit?.let { edit -> { edit(cal) } }) { onChange(if (on) hidden + cal.id else hidden - cal.id) }
        }
    }
}

@Composable
private fun CalendarRow(cal: Calendar, on: Boolean, onEdit: (() -> Unit)?, toggle: () -> Unit) {
    val c = Dk.colors
    val tint = parseColor(cal.color) ?: c.text3
    val fill by animateColorAsState(if (on) tint else Color.Transparent, label = "calendar swatch")
    val note = when {
        cal.isDefault -> t("Default")
        cal.shared && cal.access == "view" -> t("Shared with you · view only")
        cal.shared -> t("Shared with you")
        cal.access == "view" -> t("View only")
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = toggle)
            .semantics { role = Role.Checkbox; stateDescription = if (on) t("Shown") else t("Hidden") }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(fill).border(2.dp, tint, RoundedCornerShape(5.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(cal.name, color = if (on) c.text else c.text3, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
        }
        if (on) Icon(Icons.Filled.Check, null, tint = c.text2, modifier = Modifier.size(18.dp))
        // Its own form, as the web's: renamed, recoloured, made the default, imported into, saved as a file or deleted.
        if (onEdit != null) androidx.compose.material3.IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
            Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, t("Change {name}", "name" to cal.name), tint = c.text3, modifier = Modifier.size(18.dp))
        }
    }
}

/** Calendar's rows in the side menu. */
object Menus {
    fun androidx.compose.foundation.lazy.LazyListScope.calendars(calendars: List<Calendar>, hidden: Set<String>, onChange: (Set<String>) -> Unit, onAdd: ((String) -> Unit)? = null, onEdit: ((Calendar) -> Unit)? = null) {
        calendarRows(calendarGroups(calendars), hidden, onChange, onEdit)
        // A calendar of one's own, or one read from a link, as the web's calendar sidebar adds them.
        if (onAdd != null) {
            item("new-calendar") { AddRow(t("New calendar"), Icons.Outlined.Add) { onAdd("own") } }
            item("link-calendar") { AddRow(t("Add a calendar from a link"), Icons.Outlined.Link) { onAdd("link") } }
        }
    }
}

@Composable
private fun AddRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val c = Dk.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.text3, modifier = Modifier.size(18.dp))
        Text(label, color = c.text2, fontSize = 14.sp, modifier = Modifier.padding(start = 11.dp))
    }
}

/** A new calendar: its name and colour, and for one read from a link, the link (an .ics file, or webcal://). */
@Composable
fun NewCalendarDialog(fromLink: Boolean, store: CalendarStore, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by remember { androidx.compose.runtime.mutableStateOf("") }
    var link by remember { androidx.compose.runtime.mutableStateOf("") }
    var color by remember { androidx.compose.runtime.mutableStateOf(ACCOUNT_COLORS[3]) }
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    var problem by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone, containerColor = c.panel,
        title = { Text(if (fromLink) t("Add a calendar from a link") else t("New calendar"), fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                if (fromLink) {
                    androidx.compose.material3.OutlinedTextField(link, { link = it.trim().take(2000) }, singleLine = true, label = { Text(t("Link")) },
                        placeholder = { Text("https://calendar.google.com/…/basic.ics", color = c.text3) }, modifier = Modifier.fillMaxWidth())
                    Text(t("A link to an .ics file, or webcal://. In Google Calendar: the calendar's settings, then \"Secret address in iCal format\" (or the public address of a public calendar). Dakiya keeps a copy, read-only."), color = c.text3, fontSize = 12.sp)
                }
                androidx.compose.material3.OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text(t("Calendar name")) }, modifier = Modifier.fillMaxWidth())
                ColorChoice(color) { color = it }
                problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = !busy && name.isNotBlank() && (!fromLink || link.length >= 8), onClick = {
                busy = true
                problem = null
                scope.launch {
                    runCatching { store.addCalendar(name.trim(), color, link.takeIf { fromLink }) }
                        .onSuccess { onDone() }.onFailure { problem = it.message }
                    busy = false
                }
            }) { Text(if (busy && fromLink) t("Reading the link") else t("Add"), color = c.text) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDone) { Text(t("Cancel"), color = c.text2) } },
    )
}
