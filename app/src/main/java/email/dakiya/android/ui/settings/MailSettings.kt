package email.dakiya.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.api.Account
import email.dakiya.android.api.AutoReply
import email.dakiya.android.api.AutoReplyInput
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.Identity
import email.dakiya.android.api.IdentityChange
import email.dakiya.android.api.NewIdentity
import email.dakiya.android.api.SenderEntry
import email.dakiya.android.api.Template
import email.dakiya.android.api.TemplateInput
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.compose.textToHtml
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.ui.theme.dkSwitchColors

/** A tappable row of a settings list: what it is, and a line about it. */
@Composable
internal fun SettingRow(title: String, detail: String?, onClick: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    val c = Dk.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            detail?.takeIf { it.isNotBlank() }?.let { Text(it, color = c.text3, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        }
        trailing?.let { Spacer(Modifier.width(8.dp)); it() }
    }
}

@Composable
internal fun Problem(text: String?) {
    text?.let { Text(it, color = Dk.colors.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
}

@Composable
internal fun Note(text: String) {
    Text(text, color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
}

/** A dialog of a few fields, with Save and Cancel; [onSave] runs and closes it when it succeeds, else says why. */
@Composable
internal fun FormDialog(title: String, saveLabel: String = t("Save"), canSave: Boolean = true, onDismiss: () -> Unit, onSave: suspend () -> Unit, content: @Composable () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
                Problem(problem)
            }
        },
        confirmButton = {
            TextButton(enabled = canSave && !busy, onClick = {
                busy = true
                problem = null
                scope.launch {
                    try {
                        onSave()
                        onDismiss()
                    } catch (e: Exception) {
                        problem = e.message ?: t("That could not be saved.")
                    } finally {
                        busy = false
                    }
                }
            }) { Text(saveLabel, color = c.text) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(t("Cancel"), color = c.text2) } },
        containerColor = c.panel,
    )
}

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit, lines: Int = 1, hint: String? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = lines == 1, minLines = lines, label = { Text(label) },
        supportingText = hint?.let { { Text(it) } }, modifier = Modifier.fillMaxWidth(),
    )
}

// ---- Sending addresses and signatures ----

/** Each account's addresses: the name sent with them, reply-to, signature and automatic copies; adding and removing them. */
@Composable
internal fun SendingAddresses(api: DakiyaApi, accounts: List<Account>) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var identities by remember { mutableStateOf<List<Identity>?>(null) }
    var editing by remember { mutableStateOf<Identity?>(null) }
    var adding by remember { mutableStateOf<Account?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Aliases found for each account one may add addresses to (Microsoft's list, or where its mail arrives).
    var suggested by remember { mutableStateOf<Map<String, List<email.dakiya.android.api.SuggestedAddress>>>(emptyMap()) }
    suspend fun load() {
        identities = runCatching { api.identities() }.onFailure { problem = it.message }.getOrNull()
        suggested = accounts.filter { it.access == "full" && !it.shared }.associate { a -> a.id to runCatching { api.suggestedAddresses(a.id) }.getOrDefault(emptyList()) }
    }
    LaunchedEffect(Unit) { load() }
    // Only the accounts one owns take new addresses.
    for (account in accounts) {
        val own = identities.orEmpty().filter { it.accountId == account.id }
        Text(account.address, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Card {
            own.forEachIndexed { i, identity ->
                if (i > 0) HorizontalDivider(color = c.line)
                SettingRow(
                    identity.address + if (identity.isDefault && own.size > 1) " · " + t("Default") else "",
                    listOfNotNull(identity.displayName.takeIf { it.isNotBlank() }, identity.signature?.takeIf { it.isNotBlank() }?.let { t("Signature: {text}", "text" to it.replace(Regex("\\s+"), " ")) }).joinToString(" · "),
                    onClick = { editing = identity },
                )
            }
            if (account.access == "full" && !account.shared) {
                if (own.isNotEmpty()) HorizontalDivider(color = c.line)
                SettingRow(t("Add an address"), t("Another address this account may send from, such as an alias."), onClick = { adding = account })
                for (found in suggested[account.id].orEmpty()) {
                    HorizontalDivider(color = c.line)
                    SettingRow(
                        t("Add {address}", "address" to found.address),
                        if (found.source == "microsoft") t("Listed by Microsoft for this mailbox")
                        else tn(found.messages ?: 0, "Mail arrives here addressed to it ({n} message)", "Mail arrives here addressed to it ({n} messages)"),
                        onClick = {
                            scope.launch {
                                val name = own.firstOrNull { it.address == account.address }?.displayName?.takeIf { it.isNotBlank() } ?: account.displayName
                                problem = runCatching { api.addIdentity(NewIdentity(account.id, found.address, name.ifBlank { null })) }.exceptionOrNull()?.message
                                load()
                            }
                        },
                    )
                }
            }
        }
    }
    Problem(problem)

    editing?.let { identity ->
        var name by remember(identity.id) { mutableStateOf(identity.displayName) }
        var replyTo by remember(identity.id) { mutableStateOf(identity.replyTo.orEmpty()) }
        var signature by remember(identity.id) { mutableStateOf(identity.signature.orEmpty()) }
        var autoCc by remember(identity.id) { mutableStateOf(identity.autoCc.orEmpty()) }
        var autoBcc by remember(identity.id) { mutableStateOf(identity.autoBcc.orEmpty()) }
        var makeDefault by remember(identity.id) { mutableStateOf(identity.isDefault) }
        val account = accounts.firstOrNull { it.id == identity.accountId }
        FormDialog(identity.address, onDismiss = { editing = null }, onSave = {
            // A signature written here is plain text; its formatted copy is made from it, paragraph by paragraph.
            val signatureChanged = signature != identity.signature.orEmpty()
            api.updateIdentity(
                identity.id,
                IdentityChange(
                    displayName = name.trim(), replyTo = replyTo.trim(), autoCc = autoCc.trim(), autoBcc = autoBcc.trim(),
                    signature = signature.takeIf { signatureChanged }, signatureHtml = if (signatureChanged) (if (signature.isBlank()) "" else textToHtml(signature)) else null,
                    isDefault = true.takeIf { makeDefault && !identity.isDefault },
                ),
            )
            load()
        }) {
            Field(t("Name"), name, { name = it.take(200) }, hint = t("Shown to recipients beside the address."))
            Field(t("Replies go to"), replyTo, { replyTo = it.take(300) }, hint = t("Empty: replies come back to this address."))
            Field(t("Signature"), signature, { signature = it.take(5000) }, lines = 4, hint = if (identity.signatureHtml != null) t("Its formatting is kept unless you change it here.") else null)
            Field(t("Always copy (Cc)"), autoCc, { autoCc = it.take(1000) })
            Field(t("Always copy (Bcc)"), autoBcc, { autoBcc = it.take(1000) })
            if (!identity.isDefault) Row(Modifier.fillMaxWidth().clickable { makeDefault = !makeDefault }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(makeDefault, { makeDefault = it })
                Text(t("New messages from this account start from it"), color = c.text, fontSize = 14.sp)
            }
            if (!identity.isDefault && account?.access == "full" && !account.shared) TextButton(onClick = {
                scope.launch {
                    problem = runCatching { api.removeIdentity(identity.id) }.exceptionOrNull()?.message
                    editing = null
                    load()
                }
            }) { Text(t("Remove this address"), color = c.important) }
        }
    }
    adding?.let { account ->
        var address by remember { mutableStateOf("") }
        var name by remember { mutableStateOf(account.displayName) }
        FormDialog(t("Add an address"), canSave = "@" in address, onDismiss = { adding = null }, onSave = {
            api.addIdentity(NewIdentity(account.id, address.trim(), name.trim().ifEmpty { null }))
            load()
        }) {
            Text(t("Your mail server must let {account} send as it.", "account" to account.address), color = c.text3, fontSize = 12.sp)
            Field(t("Address"), address, { address = it.trim().take(300) })
            Field(t("Name"), name, { name = it.take(200) })
        }
    }
}

// ---- Automatic replies ----

/** Away messages: one for every account, or one per account, and which mail they answer and how often, as on the web. */
@Composable
internal fun AutoReplies(api: DakiyaApi, accounts: List<Account>) {
    val c = Dk.colors
    var data by remember { mutableStateOf<email.dakiya.android.api.AutoRepliesResponse?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<String, AutoReply>?>(null) }
    LaunchedEffect(Unit) { runCatching { data = api.autoReplies() }.onFailure { problem = it.message } }
    fun summary(reply: AutoReply): String = when {
        !reply.enabled -> t("Off")
        reply.endsAt != null -> t("On until {when}", "when" to email.dakiya.android.ui.longTime(reply.endsAt))
        else -> t("On")
    }
    data?.let { d ->
        Card {
            SettingRow(t("All accounts"), summary(d.all) + if (d.all.applyToAll) " · " + t("Used for every account") else "", onClick = { editing = "all" to d.all })
            for (account in accounts) {
                val own = d.autoReplies.firstOrNull { it.accountId == account.id } ?: continue
                HorizontalDivider(color = c.line)
                SettingRow(account.address, if (d.all.applyToAll && d.all.enabled) t("The reply for all accounts is used instead") else summary(own), onClick = { editing = account.id to own })
            }
        }
    }
    Problem(problem)
    editing?.let { (target, reply) ->
        var on by remember(target) { mutableStateOf(reply.enabled) }
        var message by remember(target) { mutableStateOf(reply.message) }
        var applyToAll by remember(target) { mutableStateOf(reply.applyToAll) }
        var starts by remember(target) { mutableStateOf(reply.startsAt) }
        var ends by remember(target) { mutableStateOf(reply.endsAt) }
        var match by remember(target) { mutableStateOf(reply.match) }
        var conditions by remember(target) { mutableStateOf(reply.conditions) }
        var exceptions by remember(target) { mutableStateOf(reply.exceptions) }
        var interval by remember(target) { mutableStateOf(reply.intervalDays.toString()) }
        // Who is answered and how often, as the web keeps them behind Advanced options; open when any is set.
        var advanced by remember(target) { mutableStateOf(reply.conditions.isNotEmpty() || reply.exceptions.isNotEmpty() || reply.intervalDays != 4) }
        FormDialog(if (target == "all") t("All accounts") else accounts.firstOrNull { it.id == target }?.address.orEmpty(), canSave = !on || message.isNotBlank(), onDismiss = { editing = null }, onSave = {
            val days = interval.toIntOrNull()
            if ((conditions + exceptions).any { it.value.isBlank() }) error(t("Fill in every condition and exception, or remove the empty ones."))
            if (days == null || days !in 1..30) error(t("Answer the same sender again after 1 to 30 days."))
            data = api.saveAutoReply(target, AutoReplyInput(on, message, starts, ends, match, conditions, exceptions, days, applyToAll.takeIf { target == "all" }))
        }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Reply automatically"), color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(on, { on = it }, colors = dkSwitchColors())
            }
            Field(t("Message"), message, { message = it.take(10_000) }, lines = 5)
            DateChoice(t("From"), starts, t("Now")) { starts = it }
            DateChoice(t("Until"), ends, t("Until turned off")) { ends = it }
            if (target == "all") Row(Modifier.fillMaxWidth().clickable { applyToAll = !applyToAll }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(applyToAll, { applyToAll = it })
                Text(t("Use it for every account, in place of their own"), color = c.text, fontSize = 14.sp)
            }
            Text(
                if (advanced) t("Hide advanced options") else t("Advanced options"), color = c.text, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                modifier = Modifier.clickable { advanced = !advanced }.padding(vertical = 8.dp),
            )
            if (advanced) {
                MatchLine(t("Reply only when"), match) { match = it }
                ConditionList(conditions, accounts, { conditions = it }, t("Add a condition"), t("Add another condition"), empty = t("No conditions: everyone who writes is answered."))
                Text(t("Never reply when any of these are true"), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                ConditionList(exceptions, accounts, { exceptions = it }, t("Add an exception"), t("Add another exception"))
                OutlinedTextField(
                    interval, { v -> interval = v.filter { it.isDigit() }.take(2) }, label = { Text(t("Days before the same sender is answered again")) }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A day picked with Android's calendar, or none ([none] says what none means); the start of that day, here. */
@Composable
private fun DateChoice(label: String, value: String?, none: String, onChange: (String?) -> Unit) {
    val c = Dk.colors
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.text2, fontSize = 14.sp, modifier = Modifier.width(64.dp))
        Text(
            value?.let { email.dakiya.android.ui.longTime(it) } ?: none, color = c.text, fontSize = 14.sp,
            modifier = Modifier.weight(1f).clickable {
                val zone = java.time.ZoneId.systemDefault()
                val day = value?.let { runCatching { java.time.Instant.parse(it).atZone(zone).toLocalDate() }.getOrNull() } ?: java.time.LocalDate.now()
                android.app.DatePickerDialog(context, { _, y, m, d -> onChange(java.time.LocalDate.of(y, m + 1, d).atStartOfDay(zone).toInstant().toString()) }, day.year, day.monthValue - 1, day.dayOfMonth).show()
            }.padding(vertical = 10.dp),
        )
        if (value != null) TextButton(onClick = { onChange(null) }) { Text(t("Clear"), color = c.text2) }
    }
}

// ---- Blocked and safe senders, and VIPs ----

/** Senders whose mail goes to Spam (or Trash), and those whose mail never does; by address or by whole domain. */
@Composable
internal fun Senders(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var senders by remember { mutableStateOf<List<SenderEntry>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { senders = api.senders() }.onFailure { problem = it.message } }
    for ((kind, title, empty) in listOf(Triple("blocked", t("Blocked"), t("No one is blocked.")), Triple("safe", t("Safe"), t("No safe senders yet.")))) {
        Text(title, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Card {
            val listed = senders.orEmpty().filter { it.kind == kind }
            if (senders != null && listed.isEmpty()) Text(empty, color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            listed.forEach { entry ->
                SettingRow(entry.value, if (entry.trash == true) t("To Trash") else null, onClick = null) {
                    IconButton(onClick = { scope.launch { runCatching { senders = api.removeSender(entry.value) }.onFailure { problem = it.message } } }) {
                        Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to entry.value), tint = c.text2)
                    }
                }
                HorizontalDivider(color = c.line)
            }
            SettingRow(if (kind == "blocked") t("Block someone") else t("Add a safe sender"), t("An address, or a whole domain such as example.com."), onClick = { adding = kind })
        }
    }
    Problem(problem)
    adding?.let { kind ->
        var value by remember { mutableStateOf("") }
        var trash by remember { mutableStateOf(false) }
        FormDialog(if (kind == "blocked") t("Block someone") else t("Add a safe sender"), canSave = value.contains('.'), onDismiss = { adding = null }, onSave = {
            senders = api.putSender(SenderEntry(kind, value.trim().lowercase(), trash.takeIf { kind == "blocked" && it }))
        }) {
            Field(t("Address or domain"), value, { value = it.trim().take(300) })
            if (kind == "blocked") Row(Modifier.fillMaxWidth().clickable { trash = !trash }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(trash, { trash = it })
                Text(t("Straight to Trash, not Spam"), color = c.text, fontSize = 14.sp)
            }
        }
    }
}

/** The people whose mail is marked, gathered under VIPs, and always announced. */
@Composable
internal fun Vips(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var vips by remember { mutableStateOf<List<String>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { vips = api.vips() }.onFailure { problem = it.message } }
    Card {
        if (vips?.isEmpty() == true) Text(t("No VIPs yet. Add one here, or from a message's menu."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        vips.orEmpty().forEach { value ->
            SettingRow(value, null, onClick = null) {
                IconButton(onClick = { scope.launch { runCatching { vips = api.removeVip(value) }.onFailure { problem = it.message } } }) {
                    Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to value), tint = c.text2)
                }
            }
            HorizontalDivider(color = c.line)
        }
        SettingRow(t("Add a VIP"), null, onClick = { adding = true })
    }
    Problem(problem)
    if (adding) {
        var value by remember { mutableStateOf("") }
        FormDialog(t("Add a VIP"), canSave = "@" in value, onDismiss = { adding = false }, onSave = { vips = api.addVip(value.trim().lowercase()) }) {
            Field(t("Address"), value, { value = it.trim().take(300) })
        }
    }
}

// ---- Templates ----

/** Messages of one's own to start others from, with fields such as {first name} filled in when used. */
@Composable
internal fun Templates(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var templates by remember { mutableStateOf<List<Template>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    // The one being changed; an empty id for a new one.
    var editing by remember { mutableStateOf<Template?>(null) }
    suspend fun load() { runCatching { templates = api.templates() }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    Card {
        if (templates?.isEmpty() == true) Text(t("No templates yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        templates.orEmpty().forEach { template ->
            SettingRow(template.name, template.subject.ifBlank { template.text }.replace(Regex("\\s+"), " "), onClick = { editing = template })
            HorizontalDivider(color = c.line)
        }
        SettingRow(t("New template"), null, onClick = { editing = Template("", "") })
    }
    Note(t("Fields such as {first name}, {name}, {company}, {my name} and {date} are filled in when a template is used."))
    Problem(problem)
    editing?.let { template ->
        var name by remember(template.id) { mutableStateOf(template.name) }
        var subject by remember(template.id) { mutableStateOf(template.subject) }
        // Its formatting, where it has any, is kept unless its words are changed here.
        val startText = template.text
        var text by remember(template.id) { mutableStateOf(template.text) }
        FormDialog(if (template.id.isEmpty()) t("New template") else template.name, canSave = name.isNotBlank() && text.isNotBlank(), onDismiss = { editing = null }, onSave = {
            val html = if (text == startText && template.html.isNotBlank()) template.html else textToHtml(text)
            val input = TemplateInput(name.trim(), subject.trim(), text, html)
            if (template.id.isEmpty()) api.saveTemplate(input) else api.updateTemplate(template.id, input)
            load()
        }) {
            Field(t("Name"), name, { name = it.take(100) })
            Field(t("Subject"), subject, { subject = it.take(300) })
            Field(t("Message"), text, { text = it.take(20_000) }, lines = 6)
            if (template.id.isNotEmpty()) TextButton(onClick = {
                scope.launch {
                    runCatching { api.deleteTemplate(template.id) }.onFailure { problem = it.message }
                    editing = null
                    load()
                }
            }) { Text(t("Delete template"), color = c.important) }
        }
    }
}

// ---- Which mail is announced, and quiet hours ----

/** All new mail, only VIPs and followed conversations, or none; and hours when nothing is pushed or sounds. */
@Composable
internal fun Announcing(api: DakiyaApi, user: email.dakiya.android.api.User) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mode by remember { mutableStateOf(user.notify.mode) }
    var quiet by remember { mutableStateOf(user.notify.quietHours) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { api.me() }.getOrNull()?.let { mode = it.notify.mode; quiet = it.notify.quietHours } }
    fun save(work: suspend () -> email.dakiya.android.api.User) {
        scope.launch { runCatching { work() }.onSuccess { mode = it.notify.mode; quiet = it.notify.quietHours; problem = null }.onFailure { problem = it.message ?: t("That could not be saved.") } }
    }
    Card {
        for ((value, label, hint) in listOf(
            Triple("all", t("All new mail"), t("Unread mail arriving in an inbox")),
            Triple("chosen", t("Only VIPs, mentions of me and conversations I follow"), t("Make someone a VIP, or follow a conversation, from a message's menu")),
            Triple("none", t("None"), t("No pop-ups, sounds or notifications for new mail")),
        )) {
            Row(Modifier.fillMaxWidth().clickable { mode = value; save { api.setNotifyMode(value) } }.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = mode == value, onClick = { mode = value; save { api.setNotifyMode(value) } })
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(label, color = c.text, fontSize = 15.sp)
                    Text(hint, color = c.text3, fontSize = 12.sp)
                }
            }
        }
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("Quiet hours"), color = c.text, fontSize = 15.sp)
                Text(t("Nothing is pushed or makes a sound then. Mail still arrives."), color = c.text3, fontSize = 12.sp)
            }
            Switch(quiet != null, { on -> save { api.setQuietHours(if (on) email.dakiya.android.api.QuietHours("22:00", "07:00", (0..6).toList()) else null) } }, colors = dkSwitchColors())
        }
        quiet?.let { hours ->
            fun pick(current: String, set: (String) -> email.dakiya.android.api.QuietHours) {
                val (h, m) = current.split(":").map { it.toIntOrNull() ?: 0 }.let { it[0] to it.getOrElse(1) { 0 } }
                android.app.TimePickerDialog(context, { _, hh, mm -> save { api.setQuietHours(set("%02d:%02d".format(hh, mm))) } }, h, m, android.text.format.DateFormat.is24HourFormat(context)).show()
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(onClick = { pick(hours.start) { hours.copy(start = it) } }) { Text(t("From {time}", "time" to hours.start), color = c.text) }
                TextButton(onClick = { pick(hours.end) { hours.copy(end = it) } }) { Text(t("Until {time}", "time" to hours.end), color = c.text) }
            }
            // Sunday first, as the server counts them, named in the phone's language.
            val names = (0..6).map { java.time.DayOfWeek.of(if (it == 0) 7 else it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) }
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                names.forEachIndexed { day, name ->
                    val on = day in hours.days
                    TextButton(onClick = { save { api.setQuietHours(hours.copy(days = if (on) hours.days - day else (hours.days + day).sorted())) } }) {
                        Text(name, color = if (on) c.text else c.text3, fontSize = 13.sp, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else null)
                    }
                }
            }
        }
    }
    Problem(problem)
}
