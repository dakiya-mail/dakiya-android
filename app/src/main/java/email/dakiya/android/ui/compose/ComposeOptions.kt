package email.dakiya.android.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.api.Template
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.theme.Dk

/** How a message goes, besides what it says: as the web's More sending options. */
data class SendOptions(
    val important: Boolean = false,
    /** Days after sending to be reminded if nobody replied; null for no reminder. */
    val followUpDays: Int? = null,
    val readReceipt: Boolean = false,
    val deliveryReceipt: Boolean = false,
    /** Kept on Dakiya and sent as a link that works this many days; null sends it as mail. */
    val protectDays: Int? = null,
    val protectPassword: String = "",
) {
    /** Anything other than plain sending, to mark the menu item. */
    val any: Boolean get() = important || followUpDays != null || readReceipt || deliveryReceipt || protectDays != null
}

/** How long a protected message can be read, as the web offers. */
private val LINK_DAYS get() = listOf(1 to t("A day"), 7 to t("A week"), 30 to t("A month"), 90 to t("Three months"))

/** Reminders when nobody replies, as the web offers. */
private val REMINDERS get() = listOf(null to t("No reminder"), 1 to t("Remind if no reply in 1 day"), 3 to t("Remind if no reply in 3 days"), 7 to t("Remind if no reply in a week"), 14 to t("Remind if no reply in 2 weeks"))

/** More sending options: importance, a reminder, receipts, and protecting the message. [canProtect]: the server knows its own address. */
@Composable
internal fun SendOptionsDialog(options: SendOptions, canProtect: Boolean, onDismiss: () -> Unit, onDone: (SendOptions) -> Unit) {
    val c = Dk.colors
    var now by remember { mutableStateOf(options) }
    @Composable
    fun Choice(checked: Boolean, title: String, hint: String?, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                Text(title, color = if (enabled) c.text else c.text3, fontSize = 14.sp)
                hint?.let { Text(it, color = c.text3, fontSize = 12.sp) }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("More sending options")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Choice(now.important, t("Mark as important"), null) { now = now.copy(important = it) }
                Text(t("Remind me if nobody replies"), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                for ((days, label) in REMINDERS) {
                    Row(Modifier.fillMaxWidth().clickable { now = now.copy(followUpDays = days) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = now.followUpDays == days, onClick = { now = now.copy(followUpDays = days) })
                        Text(label, color = c.text, fontSize = 14.sp)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.line)
                Choice(now.readReceipt, t("Ask for a read receipt"), t("Their mail app may say when it was opened. Many never do, and people can decline.")) { now = now.copy(readReceipt = it) }
                Choice(now.deliveryReceipt, t("Ask for delivery reports"), t("Mail servers that offer them report back when the message reaches the recipient's server.")) { now = now.copy(deliveryReceipt = it) }
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.line)
                Choice(
                    now.protectDays != null, t("Protect this message"),
                    if (canProtect) t("Recipients get a link and read it on Dakiya, where it stops working after a while. No attachments; send files as links.") else t("Not available: the server needs to know its own web address first."),
                    enabled = canProtect,
                ) { on -> now = now.copy(protectDays = if (on) 7 else null) }
                if (now.protectDays != null) {
                    Text(t("Readable for"), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    for ((days, label) in LINK_DAYS) {
                        Row(Modifier.fillMaxWidth().clickable { now = now.copy(protectDays = days) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = now.protectDays == days, onClick = { now = now.copy(protectDays = days) })
                            Text(label, color = c.text, fontSize = 14.sp)
                        }
                    }
                    OutlinedTextField(
                        value = now.protectPassword, onValueChange = { now = now.copy(protectPassword = it.take(200)) }, singleLine = true,
                        label = { Text(t("Password to open it (optional)")) }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    Text(t("Give them the password some other way: by phone or a message, never in this email."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(now) }) { Text(t("Done"), color = c.text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel"), color = c.text2) } },
        containerColor = c.panel,
    )
}

/** One's templates to start from, and saving what is written as another. */
@Composable
internal fun TemplatesDialog(templates: List<Template>?, canSave: Boolean, onDismiss: () -> Unit, onUse: (Template) -> Unit, onSave: (String) -> Unit) {
    val c = Dk.colors
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Templates")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (templates == null) Text(t("Loading"), color = c.text3, fontSize = 13.sp)
                else if (templates.isEmpty()) Text(t("No templates yet. Save this message as one below, or add them in Settings, under Mail."), color = c.text3, fontSize = 13.sp)
                templates?.forEach { template ->
                    Column(Modifier.fillMaxWidth().clickable { onUse(template) }.padding(vertical = 10.dp)) {
                        Text(template.name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val shown = template.subject.ifBlank { template.text }.replace(Regex("\\s+"), " ").trim()
                        if (shown.isNotEmpty()) Text(shown, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (canSave) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.line)
                    Text(t("Save this message as a template"), color = c.text2, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, singleLine = true, label = { Text(t("Name")) }, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(t("Save"), color = c.text) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Close"), color = c.text2) } },
        containerColor = c.panel,
    )
}

/** A template's fields, by the names written in it. */
private val FIELDS = Regex("\\{(first name|name|email|company|my name|my first name|date)\\}", RegexOption.IGNORE_CASE)

/** Fills a template's fields ({first name}, {my name}, {date}…) from [values]; one with no value stays as written. */
fun fillTemplate(text: String, values: Map<String, String>, html: Boolean): String = FIELDS.replace(text) { m ->
    val value = values[m.groupValues[1].lowercase()]?.trim().orEmpty()
    if (value.isEmpty()) m.value else if (html) value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;") else value
}

/** What a template's fields are filled with, from the first address on the To line, the contacts known, the sender and the date. */
fun templateValues(toLine: String, senderName: String?, contacts: List<Triple<String, String, String>>, today: java.time.LocalDate = java.time.LocalDate.now()): Map<String, String> {
    val first = toLine.split(Regex("[,;\\n]+")).map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    val typed = Regex("^(.*?)\\s*<([^<>]+)>\\s*$").find(first)
    val email = (typed?.groupValues?.get(2) ?: first).trim()
    // Contacts as (email, name, company).
    val contact = if (email.isEmpty()) null else contacts.firstOrNull { it.first.equals(email, ignoreCase = true) }
    val name = (typed?.groupValues?.get(1)?.trim()?.removeSurrounding("\"")?.trim()?.takeIf { it.isNotEmpty() } ?: contact?.second.orEmpty()).trim()
    val mine = senderName?.trim().orEmpty()
    return buildMap {
        if (name.isNotEmpty()) { put("name", name); put("first name", name.split(Regex("\\s+")).first()) }
        if ("@" in email) put("email", email)
        contact?.third?.takeIf { it.isNotBlank() }?.let { put("company", it) }
        if (mine.isNotEmpty()) { put("my name", mine); put("my first name", mine.split(Regex("\\s+")).first()) }
        put("date", today.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(java.util.Locale.getDefault())))
    }
}
