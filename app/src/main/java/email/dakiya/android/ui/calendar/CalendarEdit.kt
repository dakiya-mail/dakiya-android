package email.dakiya.android.ui.calendar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import email.dakiya.android.api.Calendar
import email.dakiya.android.api.CalendarChange
import email.dakiya.android.api.CalendarImportResult
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.i18n.serverText
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.longTime
import email.dakiya.android.ui.theme.Dk

/** How often a calendar from a link is fetched again, as the web offers it. */
private val REFRESH_CHOICES: List<Pair<Int, () -> String>> = listOf(
    15 to { t("Every 15 minutes") },
    60 to { t("Every hour") },
    360 to { t("Every 6 hours") },
    1440 to { t("Once a day") },
)

/** What importing a calendar file did, in words: as many added, brought up to date, and given a simpler repeat. */
fun importSaid(r: CalendarImportResult): String =
    if (r.added + r.updated == 0) t("No events were found in that file.")
    else tn(r.added, "{n} event added", "{n} events added") +
        (if (r.updated > 0) t(", {updated} brought up to date", "updated" to r.updated) else "") + "." +
        (if (r.simplified > 0) t(" {simplified} repeat in a way Dakiya cannot show exactly, and were given a simpler pattern.", "simplified" to r.simplified) else "")

/**
 * A calendar changed, as the web's form for it: the name and colour of one's own (a shared one is the organisation's),
 * how often one from a link is fetched and Fetch it now, the calendar new events go in, a calendar file brought into it,
 * the whole of it saved as a calendar file, and deleting it after asking. [onlyOne]: it is the only calendar, which stays.
 */
@Composable
fun CalendarEditDialog(calendar: Calendar, onlyOne: Boolean, store: CalendarStore, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val own = !calendar.shared
    val linked = calendar.subscription
    var name by remember { mutableStateOf(calendar.name) }
    var color by remember { mutableStateOf(calendar.color) }
    var refreshMinutes by remember { mutableStateOf(linked?.refreshMinutes ?: 60) }
    var busy by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }

    fun act(what: String, block: suspend () -> Unit) {
        busy = what
        problem = null
        said = null
        scope.launch {
            runCatching { block() }.onFailure { problem = it.message }
            busy = null
        }
    }

    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        act("import") {
            val ics = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error(t("Could not open the file."))
            }
            said = importSaid(store.importInto(calendar.id, ics))
        }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        act("export") {
            val bytes = store.api.exportCalendar(calendar.id)
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error(t("Could not save.")) }
            said = t("Saved.")
        }
    }

    AlertDialog(
        onDismissRequest = onDone, containerColor = c.panel,
        title = { Text(if (own) t("Change {name}", "name" to calendar.name) else calendar.name, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (own) {
                    OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text(t("Calendar name")) }, modifier = Modifier.fillMaxWidth())
                    email.dakiya.android.ui.settings.ColorChoice(color) { color = it }
                }
                if (linked != null) {
                    Text(t("How often to fetch it again"), color = c.text2, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        REFRESH_CHOICES.forEach { (minutes, label) ->
                            val on = refreshMinutes == minutes
                            androidx.compose.material3.FilterChip(
                                selected = on, onClick = { refreshMinutes = minutes }, label = { Text(label(), fontSize = 12.sp) },
                                modifier = Modifier.semantics { role = Role.RadioButton; selected = on },
                            )
                        }
                    }
                    Text(t("From {url}", "url" to linked.url), color = c.text3, fontSize = 12.sp)
                    Text(
                        (linked.syncedAt?.let { t("Last fetched {when}", "when" to longTime(it)) } ?: t("Not fetched yet")) +
                            (linked.error?.let { ": " + serverText(it) } ?: "."),
                        color = if (linked.error != null) c.important else c.text3, fontSize = 12.sp,
                    )
                    TextButton(enabled = busy == null, onClick = { act("fetch") { store.refreshCalendar(calendar.id) } }) {
                        Text(if (busy == "fetch") t("Fetching") else t("Fetch it now"), color = c.text2)
                    }
                }
                HorizontalDivider(color = c.line)
                Column(horizontalAlignment = Alignment.Start) {
                    if (calendar.access == "edit" && !calendar.isDefault && linked == null) {
                        TextButton(enabled = busy == null, onClick = { act("default") { store.makeDefault(calendar.id); said = t("Your default calendar: new events go here") } }) {
                            Text(t("Make this the calendar new events go in"), color = c.text2)
                        }
                    }
                    if (own && linked == null && calendar.access == "edit") {
                        TextButton(enabled = busy == null, onClick = { chooseFile.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain")) }) {
                            Text(if (busy == "import") t("Importing") else t("Import a calendar file (.ics) into it"), color = c.text2)
                        }
                    }
                    TextButton(enabled = busy == null, onClick = { saveFile.launch(calendar.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "calendar" } + ".ics") }) {
                        Text(t("Download it as a calendar file (.ics)"), color = c.text2)
                    }
                    calendar.syncedWith?.let {
                        Text(t("Kept in step with {name} ({account}). Its name and colour here are your own; to remove it, disconnect the account under Calendar accounts.", "name" to it.name, "account" to it.account),
                            color = c.text3, fontSize = 12.sp)
                    }
                    if (own && calendar.syncedWith == null && (!onlyOne || linked != null)) {
                        if (confirming) {
                            Text(t("Delete it and all its events?"), color = c.text2, fontSize = 13.sp)
                            Row {
                                TextButton(enabled = busy == null, onClick = { act("delete") { store.deleteCalendar(calendar.id); onDone() } }) { Text(t("Delete"), color = c.important) }
                                TextButton(onClick = { confirming = false }) { Text(t("Keep"), color = c.text2) }
                            }
                        } else {
                            TextButton(enabled = busy == null, onClick = { confirming = true }) { Text(t("Delete this calendar"), color = c.text2) }
                        }
                    }
                }
                said?.let { Text(it, color = c.text3, fontSize = 13.sp) }
                problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            if (own) TextButton(enabled = busy == null && name.isNotBlank(), onClick = {
                act("save") {
                    store.changeCalendar(calendar.id, CalendarChange(name.trim(), color, refreshMinutes.takeIf { linked != null }))
                    onDone()
                }
            }) { Text(if (busy == "save") t("Saving") else t("Save"), color = c.text) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(if (own) t("Cancel") else t("Close"), color = c.text2) } },
    )
}
