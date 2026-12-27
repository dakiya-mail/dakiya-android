package email.dakiya.android.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import email.dakiya.android.api.Account
import email.dakiya.android.api.AgentKey
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.GroupInput
import email.dakiya.android.api.MailImport
import email.dakiya.android.api.NewAgentKey
import email.dakiya.android.api.NewSubscription
import email.dakiya.android.api.NewSyncSource
import email.dakiya.android.api.NewTemporaryAddress
import email.dakiya.android.api.PictureSource
import email.dakiya.android.api.Rule
import email.dakiya.android.api.SyncSource
import email.dakiya.android.api.TemporaryAddress
import email.dakiya.android.api.User
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.serverText
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.longTime
import email.dakiya.android.ui.shortTime
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.ui.theme.dkSwitchColors

private fun said(context: android.content.Context, text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()

// ---- Rules ----

/**
 * One's rules, in the order they are tried: each turned on or off, moved up or down, or opened to change everything
 * about it (or run, or delete it); and new ones added, as on the web.
 */
@Composable
internal fun Rules(api: DakiyaApi, mail: email.dakiya.android.data.MailStore) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf<List<Rule>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Rule?>(null) }
    // The rule open to change, or a new one (null inside) while adding.
    var editing by remember { mutableStateOf<Pair<Rule?, Int>?>(null) }
    suspend fun load() { runCatching { rules = api.rules() }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    fun move(i: Int, by: Int) {
        val list = rules ?: return
        val ids = list.map { it.id }.toMutableList().apply { add(i + by, removeAt(i)) }
        rules = ids.map { id -> list.first { it.id == id } }
        scope.launch { runCatching { rules = api.reorderRules(ids) }.onFailure { problem = it.message; load() } }
    }
    Card {
        if (rules?.isEmpty() == true) Text(t("No rules yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        val list = rules.orEmpty()
        list.forEachIndexed { i, rule ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().clickable { editing = rule to i }.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.name, color = if (rule.enabled) c.text else c.text3, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val notes = listOfNotNull(
                        rule.accountId?.let { id -> mail.accounts.value.firstOrNull { it.id == id }?.address ?: t("A shared mailbox") },
                        t("Continues to later rules").takeIf { !rule.stopProcessing },
                    )
                    if (notes.isNotEmpty()) Text(notes.joinToString(" · "), color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(enabled = i > 0, onClick = { move(i, -1) }) { Icon(Icons.Outlined.ArrowUpward, t("Move \"{name}\" up", "name" to rule.name), tint = if (i > 0) c.text2 else c.text3.copy(alpha = 0.4f)) }
                IconButton(enabled = i < list.size - 1, onClick = { move(i, 1) }) { Icon(Icons.Outlined.ArrowDownward, t("Move \"{name}\" down", "name" to rule.name), tint = if (i < list.size - 1) c.text2 else c.text3.copy(alpha = 0.4f)) }
                Switch(rule.enabled, { on -> scope.launch { runCatching { api.setRuleEnabled(rule.id, on) }.onFailure { problem = it.message }; load() } }, colors = dkSwitchColors())
            }
        }
        if (rules != null) {
            if (list.isNotEmpty()) HorizontalDivider(color = c.line)
            SettingRow(t("Add a rule"), null, onClick = { editing = null to -1 })
        }
    }
    Note(t("Rules act on mail as it arrives in the inbox, on the Dakiya server, so they work while the app is closed. They are tried from the top, and a message normally stops at the first rule it matches."))
    Problem(problem)
    editing?.let { (rule, _) ->
        RuleEditorSheet(
            rule, mail,
            onDismiss = { editing = null },
            onSaved = { said -> editing = null; said(context, said); scope.launch { load() } },
            onDelete = rule?.let { r -> { editing = null; deleting = r } },
        )
    }
    deleting?.let { rule ->
        FormDialog(t("Delete {name}?", "name" to rule.name), saveLabel = t("Delete"), onDismiss = { deleting = null }, onSave = { api.deleteRule(rule.id); load() }) {
            Text(t("Mail it already moved stays where it is."), color = c.text2, fontSize = 13.sp)
        }
    }
}

// ---- Sender pictures ----

private val PICTURE_SOURCE_NAMES
    get() = mapOf(
        "contact" to t("Contact photo"), "domain" to t("Your domain pictures"), "bimi" to t("Brand logo (BIMI)"), "website" to t("Website icon"),
        "simpleicons" to t("Simple Icons"), "brandfetch" to t("Brandfetch"), "gravatar" to t("Gravatar"),
    )

/** Where senders' pictures come from, in the order tried, each on or off; the same on every device. */
@Composable
internal fun SenderPictures(api: DakiyaApi, start: User) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf(start.senderPictures.sources) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { api.me() }.getOrNull()?.let { sources = it.senderPictures.sources } }
    fun save(next: List<PictureSource>) {
        val before = sources
        sources = next
        scope.launch { runCatching { sources = api.setPictureSources(next).senderPictures.sources }.onFailure { sources = before; problem = it.message } }
    }
    Card {
        sources.forEachIndexed { i, source ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(PICTURE_SOURCE_NAMES[source.id] ?: source.id, color = if (source.on) c.text else c.text3, fontSize = 15.sp, modifier = Modifier.weight(1f))
                IconButton(enabled = i > 0, onClick = { save(sources.toMutableList().apply { add(i - 1, removeAt(i)) }) }) { Icon(Icons.Outlined.ArrowUpward, t("Earlier"), tint = c.text2) }
                IconButton(enabled = i < sources.size - 1, onClick = { save(sources.toMutableList().apply { add(i + 1, removeAt(i)) }) }) { Icon(Icons.Outlined.ArrowDownward, t("Later"), tint = c.text2) }
                Switch(source.on, { on -> save(sources.map { if (it.id == source.id) it.copy(on = on) else it }) }, colors = dkSwitchColors())
            }
        }
    }
    Note(t("Tried in this order; the first that has a picture is shown. Every source but the contact photo is used only for mail that passed its sender's checks. Gravatar and Brandfetch learn which addresses write to you."))
    Problem(problem)
    DomainPictures(api)
}

/**
 * Pictures for whole domains, as the web's: each shown with its picture and taken away with its bin; a new one is the
 * domain typed (an address will do: what follows the @), then a picture chosen, cut square as a contact's photo is.
 */
@Composable
internal fun DomainPictures(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var domains by remember { mutableStateOf<List<email.dakiya.android.api.DomainPicture>>(emptyList()) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { api.domainPictures() }.onSuccess { domains = it }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    val name = typed.trim().lowercase().substringAfterLast('@')
    val choose = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        problem = null
        scope.launch {
            val photo = email.dakiya.android.ui.squarePicture(context, uri)
            if (photo == null) problem = t("That picture could not be read.")
            else runCatching { api.setDomainPicture(name, photo) }.onSuccess { typed = ""; load() }.onFailure { problem = it.message }
            busy = false
        }
    }
    Text(t("Pictures for whole domains"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
    Card {
        domains.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                email.dakiya.android.ui.Avatar(api, d.domain, d.url, size = 28.dp)
                Text(d.domain, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                IconButton(onClick = { scope.launch { runCatching { api.removeDomainPicture(d.domain) }.onFailure { problem = it.message }; load() } }) {
                    Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to d.domain), tint = c.text2)
                }
            }
            HorizontalDivider(color = c.line)
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(typed, { typed = it.take(254) }, singleLine = true, label = { Text(t("Domain")) }, placeholder = { Text(t("example.com"), color = c.text3) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri), modifier = Modifier.weight(1f))
            TextButton(enabled = !busy && '.' in name, onClick = { choose.launch("image/*") }, modifier = Modifier.padding(start = 6.dp)) {
                Text(t("Choose picture"), color = c.text)
            }
        }
    }
    Note(t("Shown for everyone who writes from that domain or the domains inside it, where Your domain pictures is on."))
    Problem(problem)
}

// ---- Quarantine ----

/**
 * Mail the mailcow server held back for the reader's mailboxes, as on the web: each with its subject, sender, mailbox,
 * when and its spam score; let through (not one with a virus) or deleted for good.
 */
@Composable
internal fun Quarantine(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<Boolean?>(null) }
    var items by remember { mutableStateOf<List<email.dakiya.android.api.QuarantineItem>?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { api.quarantine() }.onSuccess { items = it }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) {
        available = api.mailcowAvailable()
        if (available == true) load()
    }
    if (available == false) {
        Card { Text(t("This server is not connected to a mailcow mail server, which holds back spam."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
        return
    }
    fun act(id: String, block: suspend () -> Unit) {
        busy = id
        problem = null
        scope.launch { runCatching { block() }.onFailure { problem = it.message }; load(); busy = null }
    }
    Card {
        when {
            items == null -> Text(t("Asking mailcow."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            items!!.isEmpty() -> Text(t("Nothing is held for your mailboxes."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        }
        items.orEmpty().forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(color = c.line)
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.subject.ifBlank { t("(no subject)") }, color = c.text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (item.virus) Text(t("Virus"), color = c.important, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    t("From {sender} to {recipient} · {value}", "sender" to item.sender, "recipient" to item.recipient, "value" to longTime(item.at)) +
                        (item.score?.let { t(" · spam score {value}", "value" to "%.1f".format(java.util.Locale.ROOT, it)) } ?: ""),
                    color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = busy == null && !item.virus, onClick = { act(item.id) { api.releaseQuarantined(item.id) } }) { Text(t("Let it through"), color = c.text) }
                    if (item.virus) Text(t("It carries a virus, so it is not let through from here."), color = c.text3, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    else androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    IconButton(enabled = busy == null, onClick = { act(item.id) { api.deleteQuarantined(item.id) } }) {
                        Icon(Icons.Outlined.Delete, t("Delete \"{subject}\"", "subject" to item.subject), tint = c.text2)
                    }
                }
            }
        }
    }
    Note(t("Let through, a message is delivered to its mailbox and shows in the inbox after the next sync. Deleted, it is gone for good."))
    Problem(problem)
}

// ---- Temporary addresses ----

/** Addresses on the mail server (mailcow) that forward to a mailbox until they run out, to give out instead of one's own. */
@Composable
internal fun TemporaryAddresses(api: DakiyaApi, accounts: List<Account>) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<Boolean?>(null) }
    var lists by remember { mutableStateOf<Map<String, List<TemporaryAddress>>>(emptyMap()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<Account?>(null) }
    // Only mailboxes on the mailcow server answer; others are left out.
    suspend fun load() {
        lists = accounts.mapNotNull { a -> runCatching { a.id to api.temporaryAddresses(a.id) }.getOrNull() }.toMap()
    }
    LaunchedEffect(Unit) {
        available = api.mailcowAvailable()
        if (available == true) load()
    }
    if (available == false) {
        Card { Text(t("This server is not connected to a mailcow mail server, which makes temporary addresses."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
        return
    }
    for (account in accounts.filter { it.id in lists }) {
        Text(account.address, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Card {
            lists[account.id].orEmpty().forEach { alias ->
                SettingRow(alias.address, listOfNotNull(alias.description?.takeIf { it.isNotBlank() }, t("Until {when}", "when" to longTime(alias.expiresAt))).joinToString(" · "), onClick = {
                    (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("address", alias.address))
                    android.widget.Toast.makeText(context, t("Copied."), android.widget.Toast.LENGTH_SHORT).show()
                }) {
                    IconButton(onClick = { scope.launch { runCatching { api.removeTemporaryAddress(account.id, alias.address) }.onFailure { problem = it.message }; load() } }) {
                        Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to alias.address), tint = c.text2)
                    }
                }
                HorizontalDivider(color = c.line)
            }
            SettingRow(t("Make a temporary address"), null, onClick = { adding = account })
        }
    }
    Note(t("Tap an address to copy it."))
    Problem(problem)
    adding?.let { account ->
        var hours by remember { mutableStateOf(24) }
        var what by remember { mutableStateOf("") }
        FormDialog(t("Make a temporary address"), saveLabel = t("Make"), onDismiss = { adding = null }, onSave = {
            api.addTemporaryAddress(NewTemporaryAddress(account.id, hours, what.trim()))
            load()
        }) {
            Field(t("What it is for"), what, { what = it.take(100) })
            for ((h, label) in listOf(1 to t("An hour"), 24 to t("A day"), 168 to t("A week"), 720 to t("A month"))) {
                Row(Modifier.fillMaxWidth().clickable { hours = h }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(hours == h, { hours = h })
                    Text(label, color = c.text, fontSize = 14.sp)
                }
            }
        }
    }
}

// ---- Import ----

/** Mail copied in from a file (mbox, .eml or Outlook .pst) chosen on the phone, and how each copy went. */
@Composable
internal fun Import(api: DakiyaApi, accounts: List<Account>) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var imports by remember { mutableStateOf<List<MailImport>?>(null) }
    var into by remember { mutableStateOf(accounts.firstOrNull { it.access == "full" }?.id) }
    var uploading by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { imports = api.imports() }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) {
        while (true) {
            load()
            // Followed while one runs.
            delay(if (imports.orEmpty().any { it.status == "running" }) 3000 else 30_000)
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = into
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        var name = "mail.mbox"
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cursor.getString(it) ?: name }
                cursor.getColumnIndex(android.provider.OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = cursor.getLong(it) }
            }
        }
        uploading = name
        problem = null
        scope.launch {
            runCatching { api.importFile(target, name, size) { resolver.openInputStream(uri) ?: error(t("A file could not be read.")) } }
                .onFailure { problem = it.message ?: t("A file could not be read.") }
            uploading = null
            load()
        }
    }
    val own = accounts.filter { it.access == "full" }
    Text(t("Into"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    Card {
        own.forEach { account ->
            Row(Modifier.fillMaxWidth().clickable { into = account.id }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(into == account.id, { into = account.id })
                Text(account.address, color = c.text, fontSize = 15.sp)
            }
        }
        HorizontalDivider(color = c.line)
        SettingRow(
            uploading?.let { t("Sending {name}…", "name" to it) } ?: t("Choose a mail file"),
            t("An mbox file, a single .eml, or an Outlook .pst. It goes to the server first, then its mail is copied in."),
            onClick = if (uploading == null && into != null) ({ choose.launch(arrayOf("*/*")) }) else null,
        )
    }
    if (!imports.isNullOrEmpty()) {
        Heading(t("Imports"))
        Card {
            imports.orEmpty().forEachIndexed { i, job ->
                if (i > 0) HorizontalDivider(color = c.line)
                val where = accounts.firstOrNull { it.id == job.toAccountId }?.address.orEmpty()
                val state = when (job.status) {
                    "running" -> t("Copying: {copied} of {total}", "copied" to job.copied, "total" to job.total)
                    "done" -> tn(job.copied, "Done: one message copied", "Done: {n} messages copied")
                    "cancelled" -> t("Stopped")
                    else -> job.error ?: t("Did not finish")
                }
                SettingRow(job.file?.name ?: t("Mail file"), "$where · $state", onClick = null) {
                    if (job.status == "running") TextButton(onClick = { scope.launch { runCatching { api.cancelImport(job.id) }; load() } }) { Text(t("Stop"), color = c.important) }
                }
            }
        }
    }
    Problem(problem)
}

// ---- Shared links ----

/** Files sent as links and messages sent protected, until they run out; each can be taken back sooner. */
@Composable
internal fun SharedLinks(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<email.dakiya.android.api.LinksResponse?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { data = api.links() }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    Heading(t("Files sent as links"))
    Card {
        if (data?.files?.isEmpty() == true) Text(t("None now."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        data?.files.orEmpty().forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = c.line)
            SettingRow(f.filename, t("{downloads} downloads · until {when}", "downloads" to f.downloads, "when" to longTime(f.expiresAt)), onClick = null) {
                IconButton(onClick = { scope.launch { runCatching { api.removeSharedFile(f.id) }.onFailure { problem = it.message }; load() } }) { Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to f.filename), tint = c.text2) }
            }
        }
    }
    Heading(t("Protected messages"))
    Card {
        if (data?.messages?.isEmpty() == true) Text(t("None now."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        data?.messages.orEmpty().forEachIndexed { i, m ->
            if (i > 0) HorizontalDivider(color = c.line)
            SettingRow(m.subject.ifBlank { t("(no subject)") }, t("To {to} · opened {opened} times · until {when}", "to" to m.to, "opened" to m.opened, "when" to longTime(m.expiresAt)), onClick = null) {
                IconButton(onClick = { scope.launch { runCatching { api.removeProtectedMessage(m.id) }.onFailure { problem = it.message }; load() } }) { Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to m.subject), tint = c.text2) }
            }
        }
    }
    Note(t("Taken back, a link stops working at once."))
    Problem(problem)
}

// ---- AI agents ----

private val SCOPES
    get() = listOf(
        Triple("read", t("Read"), t("Search and read mail, and see folders. Always included.")),
        Triple("draft", t("Write drafts"), t("Save drafts in Drafts, for you to check and send yourself.")),
        Triple("send", t("Send"), t("Send mail from your addresses, at once.")),
        Triple("organize", t("File and mark"), t("Archive, delete and move messages, mark them read, flag them.")),
    )

/** Keys an AI agent (Claude or another) works with one's mail by, over MCP, each within the scopes given. */
@Composable
internal fun Agents(api: DakiyaApi) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keys by remember { mutableStateOf<List<AgentKey>?>(null) }
    var mayManage by remember { mutableStateOf(true) }
    var problem by remember { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { api.agentKeys() }.onSuccess { keys = it.agents; mayManage = it.mayManage }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    Card {
        if (keys?.isEmpty() == true) Text(t("No agent keys yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        keys.orEmpty().forEach { key ->
            val names = SCOPES.filter { it.first in key.scopes }.joinToString(", ") { it.second }
            SettingRow(key.name, names + (key.lastUsedAt?.let { " · " + t("Last used {when}", "when" to shortTime(it)) } ?: "") + (key.expiresAt?.let { t(" · stops working {value}", "value" to longTime(it)) } ?: ""), onClick = null) {
                IconButton(onClick = { scope.launch { runCatching { api.removeAgentKey(key.id) }.onFailure { problem = it.message }; load() } }) { Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to key.name), tint = c.text2) }
            }
            HorizontalDivider(color = c.line)
        }
        if (mayManage) SettingRow(t("Make a key"), null, onClick = { making = true })
    }
    Note(t("Dakiya is an MCP server at") + " " + (api.serverUrl.orEmpty() + "/mcp") + t(", over HTTP, with the key as a Bearer token. Add it as a remote MCP server in the agent's settings. The agent acts as you, within the key's limits and your own; what it does is yours."))
    Note(t("Mail is written by other people. An agent reading it can be misled by what a message says, so give a key only what the agent needs, and prefer drafts to sending."))
    Problem(problem)
    if (making) {
        var name by remember { mutableStateOf("") }
        var chosen by remember { mutableStateOf(setOf("read", "draft")) }
        var days by remember { mutableStateOf<Int?>(90) }
        FormDialog(t("Make a key"), saveLabel = t("Make"), canSave = name.isNotBlank(), onDismiss = { making = false }, onSave = {
            val result = api.addAgentKey(NewAgentKey(name.trim(), chosen.toList(), days))
            keys = result.agents
            made = result.key
        }) {
            Field(t("What it is for"), name, { name = it.take(60) })
            for ((id, label, hint) in SCOPES) {
                Row(Modifier.fillMaxWidth().clickable(enabled = id != "read") { chosen = if (id in chosen) chosen - id else chosen + id }, verticalAlignment = Alignment.Top) {
                    Checkbox(id in chosen, { chosen = if (it) chosen + id else chosen - id }, enabled = id != "read")
                    Column(Modifier.padding(top = 12.dp)) {
                        Text(label, color = c.text, fontSize = 14.sp)
                        Text(hint, color = c.text3, fontSize = 12.sp)
                    }
                }
            }
            Text(t("Stops working after"), color = c.text2, fontSize = 13.sp)
            for ((d, label) in listOf(7 to t("A week"), 30 to t("A month"), 90 to t("Three months"), 365 to t("A year"), null to t("Never"))) {
                Row(Modifier.fillMaxWidth().clickable { days = d }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(days == d, { days = d })
                    Text(label, color = c.text, fontSize = 14.sp)
                }
            }
        }
    }
    made?.let { key ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text(t("Your agent key")) },
            text = {
                Column {
                    Text(t("Give it to the agent now. It is not shown again."), color = c.text2, fontSize = 13.sp)
                    Text(key, color = c.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { made = null }) { Text(t("Done"), color = c.text) } },
            dismissButton = {
                TextButton(onClick = {
                    email.dakiya.android.data.copySecret(context, key)
                    android.widget.Toast.makeText(context, t("Copied."), android.widget.Toast.LENGTH_SHORT).show()
                }) { Text(t("Copy"), color = c.text2) }
            },
            containerColor = c.panel,
        )
    }
}

// ---- Address books and calendars elsewhere ----

private val PROVIDERS = listOf("icloud", "yahoo", "mailcow", "other")

/** Address books ([kind] "contact") or calendars ("calendar") kept in step with another service: iCloud, Yahoo, a mail server's. */
/**
 * Asks the server, as often as Microsoft allows, whether the code was approved, while [waiting]. Null once connected
 * (the server says "connected" for address books and calendars, as "done" for a mailbox); otherwise why it failed.
 */
internal suspend fun waitForMicrosoft(api: DakiyaApi, kind: String, started: email.dakiya.android.api.MicrosoftStart, pause: Long = started.interval.coerceAtLeast(2) * 1000L, waiting: () -> Boolean): String? {
    while (waiting()) {
        delay(pause)
        val result = api.microsoftSourcePoll(kind, started.flowId)
        if (result.status == "connected" || result.status == "done") return null
        if (result.status == "failed") return result.message ?: t("Microsoft did not let Dakiya in.")
    }
    return null
}

@Composable
internal fun SyncSources(api: DakiyaApi, kind: String) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var sources by remember { mutableStateOf<List<SyncSource>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var subscribing by remember { mutableStateOf(false) }
    // An account whose password stopped working, being given a new one.
    var repassing by remember { mutableStateOf<SyncSource?>(null) }
    // Whether this server can connect Google's and Microsoft's; and Microsoft's code while it is being approved.
    var googleOn by remember { mutableStateOf(false) }
    var microsoftOn by remember { mutableStateOf(false) }
    var microsoft by remember { mutableStateOf<email.dakiya.android.api.MicrosoftStart?>(null) }
    suspend fun load() { runCatching { api.syncSourcesInfo(kind) }.onSuccess { sources = it.sources; googleOn = it.google; microsoftOn = it.microsoft }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load() }
    Card {
        if (sources?.isEmpty() == true) Text(t("None yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        sources.orEmpty().forEach { s ->
            val counts = if (kind == "contact") tn(s.contacts, "{n} contact", "{n} contacts") else tn(s.events, "{n} event", "{n} events")
            SettingRow(
                "${s.name} · ${s.account}",
                s.lastError?.let { t("Sync problem") + ": " + serverText(it) } ?: (counts + (s.lastSyncAt?.let { " · " + t("synced {when}", "when" to shortTime(it)) } ?: "")),
                onClick = null,
            ) {
                Row {
                    // One whose password stopped working takes a new one, as on the web; Google's and Microsoft's sign in again above.
                    if (s.lastError != null && (s.kind == "carddav" || s.kind == "caldav")) IconButton(onClick = { repassing = s }) { Icon(Icons.Outlined.Key, t("New password"), tint = c.text2) }
                    IconButton(onClick = { scope.launch { runCatching { api.syncSourceNow(kind, s.id) }.onFailure { problem = it.message }; load() } }) { Icon(Icons.Outlined.Sync, t("Sync now"), tint = c.text2) }
                    IconButton(onClick = { scope.launch { runCatching { api.removeSyncSource(kind, s.id) }.onFailure { problem = it.message }; load() } }) { Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to s.name), tint = c.text2) }
                }
            }
            HorizontalDivider(color = c.line)
        }
        if (googleOn) {
            SettingRow(t("Connect Google"), t("Google's page opens in the browser to allow Dakiya, then comes back here."), onClick = {
                val app = context.applicationContext as email.dakiya.android.DakiyaApp
                scope.launch {
                    runCatching {
                        val url = api.googleSourceStart(kind, app.google.begin())
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure { problem = it.message }
                }
            })
            HorizontalDivider(color = c.line)
        }
        if (microsoftOn) {
            SettingRow(t("Connect Microsoft"), t("With a code typed on Microsoft's page."), onClick = {
                scope.launch {
                    runCatching {
                        val started = api.microsoftSourceStart(kind)
                        microsoft = started
                        val failed = waitForMicrosoft(api, kind, started) { microsoft === started }
                        if (microsoft === started) {
                            microsoft = null
                            if (failed != null) problem = failed else load()
                        }
                    }.onFailure { microsoft = null; problem = it.message }
                }
            })
            HorizontalDivider(color = c.line)
        }
        SettingRow(t("Connect iCloud, Yahoo or another server"), t("With your user name and an app password."), onClick = { adding = true })
        if (kind == "calendar") {
            HorizontalDivider(color = c.line)
            SettingRow(t("Add a calendar from a link"), t("A published calendar's address (.ics or webcal://). It is read-only here."), onClick = { subscribing = true })
        }
    }
    Problem(problem)
    repassing?.let { source ->
        var password by remember(source.id) { mutableStateOf("") }
        var busy by remember(source.id) { mutableStateOf(false) }
        var refused by remember(source.id) { mutableStateOf<String?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { repassing = null }, containerColor = c.panel,
            title = { Text(t("New password")) },
            text = {
                Column {
                    Text("${source.name} · ${source.account}", color = c.text2, fontSize = 14.sp)
                    androidx.compose.material3.OutlinedTextField(password, { password = it }, singleLine = true, label = { Text(t("New app password")) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    refused?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && password.isNotEmpty(), onClick = {
                    busy = true
                    refused = null
                    scope.launch {
                        runCatching { api.newSyncSourcePassword(kind, source.id, password) }
                            .onSuccess { repassing = null; load() }.onFailure { refused = it.message }
                        busy = false
                    }
                }) { Text(t("Save"), color = c.text) }
            },
            dismissButton = { TextButton(onClick = { repassing = null }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
    microsoft?.let { f ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { microsoft = null },
            title = { Text(t("Connect Microsoft")) },
            text = {
                Column {
                    Text(t("Open Microsoft's page, enter this code, and approve Dakiya. This window carries on by itself."), color = c.text2, fontSize = 14.sp)
                    Text(f.userCode, color = c.text, fontSize = 26.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("code", f.userCode))
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(f.verificationUri)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text(t("Copy code and open Microsoft"), color = c.text) }
            },
            dismissButton = { TextButton(onClick = { microsoft = null }) { Text(t("Cancel"), color = c.text2) } },
            containerColor = c.panel,
        )
    }
    if (adding) {
        var provider by remember { mutableStateOf("icloud") }
        var name by remember { mutableStateOf("") }
        var server by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        val needsServer = provider == "mailcow" || provider == "other"
        FormDialog(t("Connect"), saveLabel = t("Connect"), canSave = user.isNotBlank() && password.isNotEmpty() && (!needsServer || server.startsWith("http")), onDismiss = { adding = false }, onSave = {
            api.addSyncSource(kind, NewSyncSource(provider, name.trim().ifEmpty { null }, server.trim().ifEmpty { null }, user.trim(), password))
            load()
        }) {
            for (p in PROVIDERS) {
                val label = when (p) { "icloud" -> "iCloud"; "yahoo" -> "Yahoo"; "mailcow" -> t("Your mail server (mailcow)"); else -> if (kind == "contact") t("Another CardDAV server") else t("Another CalDAV server") }
                Row(Modifier.fillMaxWidth().clickable { provider = p }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(provider == p, { provider = p })
                    Text(label, color = c.text, fontSize = 14.sp)
                }
            }
            if (needsServer) Field(t("Server address"), server, { server = it.trim().take(500) })
            Field(t("Name"), name, { name = it.take(60) })
            Field(t("User name"), user, { user = it.trim().take(254) })
            androidx.compose.material3.OutlinedTextField(password, { password = it }, singleLine = true, label = { Text(t("App password")) }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        }
    }
    if (subscribing) {
        var url by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        FormDialog(t("Add a calendar from a link"), saveLabel = t("Add"), canSave = url.length >= 8 && name.isNotBlank(), onDismiss = { subscribing = false }, onSave = {
            api.subscribe(NewSubscription(name.trim(), ACCOUNT_COLORS[(sources?.size ?: 0) % ACCOUNT_COLORS.size], url.trim()))
        }) {
            Field(t("Link"), url, { url = it.trim().take(2000) })
            Field(t("Name"), name, { name = it.take(60) })
        }
    }
}

// ---- Contact groups ----

/** Groups of one's contacts, to write to all at once: named, and who is in them. */
@Composable
internal fun Groups(api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<ContactGroup>?>(null) }
    var contacts by remember { mutableStateOf<List<email.dakiya.android.api.Contact>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    // The group being changed; an empty id for a new one.
    var editing by remember { mutableStateOf<ContactGroup?>(null) }
    suspend fun load() { runCatching { groups = api.contactGroups() }.onFailure { problem = it.message } }
    LaunchedEffect(Unit) { load(); contacts = runCatching { api.contacts() }.getOrDefault(emptyList()) }
    Card {
        if (groups?.isEmpty() == true) Text(t("No groups yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        groups.orEmpty().forEach { g ->
            SettingRow(g.name, tn(g.contactIds.size, "{n} person", "{n} people"), onClick = { editing = g })
            HorizontalDivider(color = c.line)
        }
        SettingRow(t("New group"), null, onClick = { editing = ContactGroup("", "") })
    }
    Note(t("A group's name written on the To line sends to everyone in it."))
    Problem(problem)
    editing?.let { group ->
        var name by remember(group.id) { mutableStateOf(group.name) }
        var members by remember(group.id) { mutableStateOf(group.contactIds.toSet()) }
        FormDialog(if (group.id.isEmpty()) t("New group") else group.name, canSave = name.isNotBlank(), onDismiss = { editing = null }, onSave = {
            if (group.id.isEmpty()) api.addContactGroup(name.trim(), members.toList()) else api.updateContactGroup(group.id, GroupInput(name.trim(), members.toList()))
            load()
        }) {
            Field(t("Name"), name, { name = it.take(80) })
            Text(t("Who is in it"), color = c.text2, fontSize = 13.sp)
            contacts.filter { it.email.isNotBlank() }.sortedBy { it.name.ifBlank { it.email }.lowercase() }.forEach { person ->
                Row(Modifier.fillMaxWidth().clickable { members = if (person.id in members) members - person.id else members + person.id }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(person.id in members, { members = if (it) members + person.id else members - person.id })
                    Column {
                        Text(person.name.ifBlank { person.email }, color = c.text, fontSize = 14.sp)
                        if (person.name.isNotBlank()) Text(person.email, color = c.text3, fontSize = 12.sp)
                    }
                }
            }
            if (group.id.isNotEmpty()) TextButton(onClick = {
                scope.launch { runCatching { api.deleteContactGroup(group.id) }.onFailure { problem = it.message }; editing = null; load() }
            }) { Text(t("Delete group"), color = c.important) }
        }
    }
}
