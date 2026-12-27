package email.dakiya.android.ui.contacts

import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import email.dakiya.android.ui.initials
import email.dakiya.android.ui.PlainField
import email.dakiya.android.ui.FormLine
import email.dakiya.android.ui.FormDivider
import email.dakiya.android.ui.FORM_INDENT
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Delete
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactInput
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.data.ContactsStore
import email.dakiya.android.ui.Avatar
import email.dakiya.android.ui.theme.Dk
import java.text.Normalizer
import email.dakiya.android.i18n.t
import email.dakiya.android.api.ContactImportResult
import email.dakiya.android.api.ContactPlace
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.backingColor
import email.dakiya.android.ui.backingOf
import email.dakiya.android.ui.dataPicture
import email.dakiya.android.ui.shortTime
import email.dakiya.android.ui.squarePicture

/** The letter a contact is filed under: the first letter of their name, accents taken off, or # for anything else. */
fun letterOf(contact: Contact): String {
    val first = Normalizer.normalize(contact.shown.trim(), Normalizer.Form.NFD).firstOrNull { !Character.isWhitespace(it) } ?: return "#"
    return if (first.isLetter()) first.uppercaseChar().toString() else "#"
}

/** Contacts matching a search (by name, address, phone or company), filed by letter, A to Z, then #. */
fun contactGroups(contacts: List<Contact>, query: String): List<Pair<String, List<Contact>>> {
    val q = query.trim().lowercase()
    val digits = q.filter { it.isDigit() }
    val found = if (q.isEmpty()) contacts else contacts.filter { c ->
        c.name.lowercase().contains(q) || c.company.lowercase().contains(q) || c.emails.any { it.lowercase().contains(q) } ||
            (digits.length >= 3 && c.phones.any { it.filter(Char::isDigit).contains(digits) })
    }
    return found.sortedBy { it.shown.lowercase() }.groupBy { letterOf(it) }.toList().sortedWith(compareBy({ it.first == "#" }, { it.first }))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen(
    api: DakiyaApi, store: ContactsStore, onMenu: () -> Unit, onOpen: (String) -> Unit,
    /** A new contact, kept where the scope on show says ("b:" a book), or where new contacts go (null). */
    onNew: (String?) -> Unit,
    /** Starts a message to everyone in a group; null for a role that may not send. */
    onWrite: ((String) -> Unit)? = null,
    /** The role may add and change contacts (and so import them, and choose where new ones go). */
    mayChange: Boolean = true,
    /** The role may take contacts away as a file. */
    mayExport: Boolean = true,
) {
    val c = Dk.colors
    val contacts by store.contacts.collectAsStateWithLifecycle()
    val loaded by store.loaded.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { store.refresh() }.onFailure { error = it.message } }
    BackHandler(enabled = searching) { searching = false; query = "" }
    val books by store.books.collectAsStateWithLifecycle()
    val readOnly by store.readOnlyBooks.collectAsStateWithLifecycle()
    val teams by store.groups.collectAsStateWithLifecycle()
    val asked by store.shown.collectAsStateWithLifecycle()
    val shown = ContactScope.valid(asked, books, teams)
    val group = ContactScope.groupOf(shown)?.let { id -> teams.firstOrNull { it.id == id } }
    val book = ContactScope.bookOf(shown)?.let { id -> books.firstOrNull { it.id == id } }
    val inScope = remember(contacts, shown, teams) { ContactScope.filter(shown, contacts, teams) }
    val groups = remember(inScope, query) { contactGroups(inScope, query) }
    // A group's name being chosen: a new one (no id), or the one shown renamed.
    var naming by remember { mutableStateOf<Pair<String?, String>?>(null) }
    var deletingGroup by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    val askedNew by store.newGroupAsked.collectAsStateWithLifecycle()
    LaunchedEffect(askedNew) { if (askedNew) { naming = null to ""; store.newGroupAsked.value = false } }
    // A shared book given to be read only takes no new contacts.
    val locked = book != null && book.id in readOnly
    // Contacts in and out as vCard files, and where new ones go, as on the web.
    val context = androidx.compose.ui.platform.LocalContext.current
    var fileMenu by remember { mutableStateOf(false) }
    var choosingDefault by remember { mutableStateOf(false) }
    val say = { message: String? -> android.widget.Toast.makeText(context, message ?: t("Could not connect."), android.widget.Toast.LENGTH_LONG).show() }
    val chooseVcard = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val vcard = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error(t("Could not open the file."))
                }
                store.importFile(vcard, book?.id)
            }.onSuccess { say(contactsImportSaid(it)) }.onFailure { say(it.message) }
        }
    }
    val saveVcard = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/vcard")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = api.exportContacts(book?.id)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error(t("Could not save.")) }
            }.onSuccess { say(t("Saved.")) }.onFailure { say(it.message) }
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
                title = {
                    if (searching) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        TextField(
                            value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text(t("Search contacts"), color = c.text3) },
                            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    } else Column {
                        Text(group?.name ?: book?.name ?: if (shown == ContactScope.MINE) t("My contacts") else t("Contacts"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (book != null && locked) Text(t("Shared, view only"), color = c.text3, fontSize = 12.sp)
                        else if (book != null) Text(t("Shared address book"), color = c.text3, fontSize = 12.sp)
                    }
                },
                actions = {
                    if (!searching) {
                        // A group's own actions: write to everyone in it, rename it, or delete it (its people stay).
                        if (group != null && onWrite != null && inScope.isNotEmpty()) IconButton(onClick = { onWrite(inScope.map { it.email }.filter(String::isNotBlank).joinToString(", ")) }) {
                            Icon(Icons.Outlined.Email, t("Write to group"))
                        }
                        IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, t("Search")) }
                        if (group == null && (mayChange || mayExport)) Box {
                            IconButton(onClick = { fileMenu = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                            DkMenu(expanded = fileMenu, onDismissRequest = { fileMenu = false }) {
                                if (mayChange && !locked) DkMenuItem(t("Import a vCard file"), null, onClick = {
                                    fileMenu = false
                                    chooseVcard.launch(arrayOf("text/vcard", "text/x-vcard", "text/directory", "application/octet-stream", "text/plain"))
                                })
                                if (mayExport) DkMenuItem(if (book != null) t("Export this address book") else t("Export my contacts"), null, onClick = {
                                    fileMenu = false
                                    saveVcard.launch((book?.name?.replace(Regex("[\\\\/:*?\"<>|]"), "_")?.take(60) ?: "dakiya-contacts") + ".vcf")
                                })
                                if (mayChange) DkMenuItem(t("Where new contacts go"), null, onClick = { fileMenu = false; choosingDefault = true })
                            }
                        }
                        if (group != null) Box {
                            IconButton(onClick = { groupMenu = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                            DkMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                                DkMenuItem(t("Rename"), Icons.Outlined.Edit, onClick = { groupMenu = false; naming = group.id to group.name })
                                DkMenuItem(t("Delete group"), Icons.Outlined.Delete, onClick = { groupMenu = false; deletingGroup = true })
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            // As Mail's Write: quiet, in the graphite of the panels, with its word.
            if (!locked) androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = { onNew(book?.let { ContactScope.book(it.id) }) }, containerColor = c.selected, contentColor = c.text, shape = RoundedCornerShape(16.dp),
                elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
                icon = { Icon(Icons.Outlined.PersonAdd, null) }, text = { Text(t("New contact"), fontWeight = FontWeight.Medium) },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true; scope.launch { runCatching { store.refresh() }.onFailure { error = it.message }; refreshing = false } },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                !loaded && error == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.text3) }
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(error ?: "", color = c.text2) }
                groups.isEmpty() -> Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            query.isNotBlank() -> t("Nobody matches.")
                            group != null -> t("Nobody in this group yet. Open a contact and tick the group to add them.")
                            book != null -> t("Nothing in this address book yet.")
                            else -> t("No contacts yet.")
                        },
                        color = c.text3, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    for ((letter, people) in groups) {
                        stickyHeader(key = "h:$letter") {
                            Text(letter, color = c.text3, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().background(c.bg).padding(start = 20.dp, top = 10.dp, bottom = 4.dp))
                        }
                        items(people, key = { it.id }) { person ->
                            Row(Modifier.fillMaxWidth().clickable { onOpen(person.id) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(api, person.shown, person.photoUrl)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(person.shown, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val second = if (person.name.isNotBlank()) person.email else person.company
                                    if (second.isNotBlank()) Text(second, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }

    naming?.let { (id, start) ->
        var name by remember(id) { mutableStateOf(start) }
        var saving by remember { mutableStateOf(false) }
        var problem by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { naming = null },
            containerColor = c.panel,
            title = { Text(if (id == null) t("New group") else t("Rename")) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it.take(80) }, singleLine = true, placeholder = { Text(t("Family, Book club…"), color = c.text3) }, modifier = Modifier.fillMaxWidth())
                    problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !saving, onClick = {
                    saving = true
                    scope.launch {
                        runCatching {
                            if (id == null) {
                                store.addGroup(name.trim())
                                // The new group is shown, empty, to fill from its people's cards.
                                store.groups.value.lastOrNull { it.name == name.trim() }?.let { store.shown.value = ContactScope.group(it.id) }
                            } else store.renameGroup(id, name.trim())
                        }.onSuccess { naming = null }.onFailure { problem = it.message }
                        saving = false
                    }
                }) { Text(if (id == null) t("Create") else t("Save"), color = c.text) }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
    if (deletingGroup && group != null) {
        AlertDialog(
            onDismissRequest = { deletingGroup = false },
            containerColor = c.panel,
            title = { Text(t("Delete this group? Its people stay.")) },
            confirmButton = {
                TextButton(onClick = {
                    deletingGroup = false
                    scope.launch { runCatching { store.deleteGroup(group.id) }.onSuccess { store.shown.value = ContactScope.ALL }.onFailure { error = it.message } }
                }) { Text(t("Delete"), color = c.important) }
            },
            dismissButton = { TextButton(onClick = { deletingGroup = false }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
    if (choosingDefault) DefaultPlaceDialog(store) { choosingDefault = false }
}

/** What importing a vCard file did, in words: as many added, and those already in one's contacts. */
fun contactsImportSaid(r: ContactImportResult): String =
    if (r.added + r.skipped == 0) t("No contacts with an email address were found in that file.")
    else tn(r.added, "{n} contact added", "{n} contacts added") +
        (if (r.skipped > 0) t(", {skipped} already in your contacts", "skipped" to r.skipped) else "") + "."

/** Where new contacts go, chosen from the places they can be kept, as the web's menu of them: the chosen one ticked. */
@Composable
fun DefaultPlaceDialog(store: ContactsStore, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val books by store.books.collectAsStateWithLifecycle()
    val sources by store.sources.collectAsStateWithLifecycle()
    val chosen by store.defaultPlace.collectAsStateWithLifecycle()
    var problem by remember { mutableStateOf<String?>(null) }
    // Each place: its key, its name, and what it is.
    val places = listOf(Triple(ContactPlace(), t("Dakiya"), t("Kept in Dakiya only"))) +
        sources.map { Triple(ContactPlace(sourceId = it.id), it.account.ifBlank { it.name }, it.name) } +
        books.filter { it.access == "edit" }.map { Triple(ContactPlace(bookId = it.id), it.name, t("Shared address book")) }
    val current = places.firstOrNull { it.first == chosen }?.first ?: ContactPlace()
    AlertDialog(
        onDismissRequest = onDone, containerColor = c.panel,
        title = { Text(t("Where new contacts go"), fontSize = 18.sp) },
        text = {
            Column {
                for ((place, name, what) in places) {
                    val on = place == current
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                            if (on) onDone() else scope.launch { runCatching { store.chooseDefault(place) }.onSuccess { onDone() }.onFailure { problem = it.message } }
                        }.semantics { selected = on }.padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(what, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (on) Icon(Icons.Filled.Check, null, tint = c.text2, modifier = Modifier.size(18.dp))
                    }
                }
                problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(t("Close"), color = c.text2) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactScreen(
    id: String, api: DakiyaApi, store: ContactsStore, onBack: () -> Unit, onEdit: () -> Unit, onWrite: (String) -> Unit,
    /** Opens a message from the person's recent mail. */
    onOpenMail: ((String) -> Unit)? = null,
) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by store.contacts.collectAsStateWithLifecycle()
    val person = contacts.firstOrNull { it.id == id }
    val readOnly by store.readOnlyBooks.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun open(uri: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, navigationIconContentColor = c.text2, actionIconContentColor = c.text2),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) } },
                title = {},
                actions = {
                    // A book shared to be read, or kept by the directory, is not changed from here.
                    if (person != null && person.bookId !in readOnly) {
                        IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, t("Edit")) }
                        IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, t("Delete")) }
                    }
                },
            )
        },
    ) { padding ->
        if (person == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { Text(t("This contact is no longer there."), color = c.text3) }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Avatar(api, person.shown, person.photoUrl, size = 88.dp)
            Spacer(Modifier.height(12.dp))
            Text(person.shown, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            val work = listOf(person.jobTitle, person.company).filter { it.isNotBlank() }.joinToString(" · ")
            if (work.isNotBlank()) Text(work, color = c.text3, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                QuickAction(Icons.Outlined.Email, t("Email")) { onWrite(person.email) }
                if (person.phones.isNotEmpty()) QuickAction(Icons.Outlined.Phone, t("Call")) { open("tel:" + person.phones.first()) }
                if (person.address.isNotBlank()) QuickAction(Icons.Outlined.Place, t("Map")) { open("geo:0,0?q=" + Uri.encode(person.address)) }
            }
            Spacer(Modifier.height(20.dp))
            error?.let { Text(it, color = c.important, fontSize = 13.sp) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.panel)) {
                person.emails.forEachIndexed { i, address ->
                    Detail(Icons.Outlined.Email, address, labelText(person.emailLabels.getOrNull(i).orEmpty()).ifBlank { t("Email") }) { onWrite(address) }
                }
                person.phones.forEachIndexed { i, number ->
                    Detail(Icons.Outlined.Phone, number, labelText(person.phoneLabels.getOrNull(i).orEmpty()).ifBlank { t("Phone") }) { open("tel:$number") }
                }
                if (person.address.isNotBlank()) Detail(Icons.Outlined.Place, person.address, t("Address")) { open("geo:0,0?q=" + Uri.encode(person.address)) }
                if (person.website.isNotBlank()) Detail(null, person.website, t("Website")) { open(if (person.website.startsWith("http")) person.website else "https://" + person.website) }
                if (person.birthday.isNotBlank()) Detail(null, person.birthday, t("Birthday"), null)
                if (person.notes.isNotBlank()) Detail(null, person.notes, t("Notes"), null)
            }
            // Which address book they are in, as the web says under their name.
            val books by store.books.collectAsStateWithLifecycle()
            val sources by store.sources.collectAsStateWithLifecycle()
            val kept = person.bookId?.let { b -> t("In {book}", "book" to (books.firstOrNull { it.id == b }?.name ?: t("a shared address book"))) }
                ?: sources.firstOrNull { it.id == person.sourceId }?.let { t("In {name} · {account}", "name" to it.name, "account" to it.account) }
            if (kept != null || books.isNotEmpty()) Text(kept ?: t("In Dakiya"), color = c.text3, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp))

            // The groups they are in, ticked; a tick puts them in or takes them out.
            val groups by store.groups.collectAsStateWithLifecycle()
            if (groups.isNotEmpty()) {
                Text(t("Groups"), color = c.text3, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 6.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.panel)) {
                    for (group in groups) {
                        val inIt = person.id in group.contactIds
                        Row(
                            Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Checkbox) {
                                scope.launch { runCatching { store.setInGroup(group.id, person.id, !inIt) }.onFailure { error = it.message } }
                            }.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(inIt, null)
                            Text(group.name, color = c.text, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }

            // The latest mail from or to them, newest first, to open with a tap.
            if (onOpenMail != null && person.email.isNotBlank()) RecentMail(api, person.email, onOpenMail)
            Spacer(Modifier.height(32.dp))
        }
    }

    if (deleting && person != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = c.panel,
            title = { Text(t("Delete {shown}?", "shown" to person.shown)) },
            text = { Text(if (person.sourceId != null) t("It is also deleted from the address book it is kept in step with.") else t("This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch { runCatching { store.delete(person.id) }.onSuccess { onBack() }.onFailure { error = it.message } }
                }) { Text(t("Delete"), color = c.important) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
}

/** The latest mail from or to an address: looked for across every folder, as the web's contact card does. */
@Composable
private fun RecentMail(api: DakiyaApi, address: String, onOpen: (String) -> Unit) {
    val c = Dk.colors
    var found by remember(address) { mutableStateOf<List<EmailSummary>>(emptyList()) }
    LaunchedEffect(address) {
        val wanted = address.lowercase()
        found = runCatching { api.emails("inbox", query = address).emails }.getOrDefault(emptyList())
            .filter { e -> (e.from + e.to).any { it.address.lowercase() == wanted } }.take(6)
    }
    if (found.isEmpty()) return
    Text(t("Recent mail"), color = c.text3, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.panel)) {
        for (email in found) {
            val fromThem = email.from.any { it.address.equals(address, ignoreCase = true) }
            Row(Modifier.fillMaxWidth().clickable { onOpen(email.id) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (fromThem) t("From") else t("To"), color = c.text3, fontSize = 12.sp, modifier = Modifier.width(44.dp))
                Text(
                    email.subject.ifBlank { t("(no subject)") }, color = if (email.isUnread) c.text else c.text2, fontSize = 14.sp,
                    fontWeight = if (email.isUnread) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text(shortTime(email.receivedAt), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = Dk.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(8.dp)) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.selected), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c.text) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = c.text2, fontSize = 12.sp)
    }
}

@Composable
private fun Detail(icon: ImageVector?, value: String, label: String, onClick: (() -> Unit)?) {
    val c = Dk.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(32.dp)) { if (icon != null) Icon(icon, null, tint = c.text3, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(value, color = c.text, fontSize = 15.sp)
            Text(label, color = c.text3, fontSize = 12.sp)
        }
    }
}

/** What the form holds, one field per line; extra addresses and numbers as lists. */
internal fun inputOf(
    name: String, emails: List<String>, phones: List<String>, company: String, jobTitle: String, address: String, website: String, birthday: String, notes: String,
    emailLabels: List<String>, phoneLabels: List<String>,
): ContactInput {
    // Each label stays with its address or number; empty lines go, with theirs.
    val mailPairs = emails.mapIndexed { i, e -> e.trim() to emailLabels.getOrNull(i).orEmpty() }.filter { it.first.isNotEmpty() }
    val numberPairs = phones.mapIndexed { i, n -> n.trim() to phoneLabels.getOrNull(i).orEmpty() }.filter { it.first.isNotEmpty() }
    val mails = mailPairs.map { it.first }
    val numbers = numberPairs.map { it.first }
    return ContactInput(
        name = name.trim(), email = mails.firstOrNull().orEmpty(), moreEmails = mails.drop(1),
        phone = numbers.firstOrNull().orEmpty(), morePhones = numbers.drop(1),
        company = company.trim(), jobTitle = jobTitle.trim(), address = address.trim(), website = website.trim(), birthday = birthday.trim(), notes = notes.trim(),
        // Sent even when all are empty, so labels taken off are taken off on the server too.
        emailLabels = mailPairs.map { it.second },
        phoneLabels = numberPairs.map { it.second },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactEditScreen(id: String?, store: ContactsStore, onClose: () -> Unit, onSaved: (String) -> Unit, place: String? = null) {
    val c = Dk.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val before = remember(id) { id?.let { i -> store.contacts.value.firstOrNull { it.id == i } } }
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    val emails = remember { mutableStateListOf<String>().apply { addAll(before?.emails?.ifEmpty { listOf("") } ?: listOf("")) } }
    val phones = remember { mutableStateListOf<String>().apply { addAll(before?.phones?.ifEmpty { listOf("") } ?: listOf("")) } }
    // What each address and number is (home, work, mobile, other), beside it, as on the web.
    val emailLabels = remember { mutableStateListOf<String>().apply { addAll(emails.indices.map { before?.emailLabels?.getOrNull(it).orEmpty() }) } }
    val phoneLabels = remember { mutableStateListOf<String>().apply { addAll(phones.indices.map { before?.phoneLabels?.getOrNull(it).orEmpty() }) } }
    var company by rememberSaveable { mutableStateOf(before?.company.orEmpty()) }
    var jobTitle by rememberSaveable { mutableStateOf(before?.jobTitle.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(before?.address.orEmpty()) }
    var website by rememberSaveable { mutableStateOf(before?.website.orEmpty()) }
    var birthday by rememberSaveable { mutableStateOf(before?.birthday.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(before?.notes.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // For a new contact, where it is kept: "local" (Dakiya only), "s:" an address book kept in step, "b:" a shared book.
    val books by store.books.collectAsStateWithLifecycle()
    val sources by store.sources.collectAsStateWithLifecycle()
    val places = listOf("local" to t("My contacts, in Dakiya only")) +
        sources.map { "s:${it.id}" to "${it.name} (${it.account})" } +
        books.filter { it.access == "edit" }.map { "b:${it.id}" to it.name }
    val usual = store.defaultPlace.value.let { d -> d.sourceId?.let { "s:$it" } ?: d.bookId?.let { "b:$it" } ?: "local" }
    var where by rememberSaveable { mutableStateOf(place?.takeIf { p -> places.any { it.first == p } } ?: usual.takeIf { u -> places.any { it.first == u } } ?: "local") }
    var choosingPlace by remember { mutableStateOf(false) }
    // The picture: unchanged (null), a new one chosen (a data: address), or taken away ("").
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var photoMenu by remember { mutableStateOf(false) }
    val choosePhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val made = squarePicture(context, uri)
            if (made == null) error = t("That picture could not be read.") else { photo = made; error = null }
        }
    }

    fun save() {
        val input = inputOf(name, emails, phones, company, jobTitle, address, website, birthday, notes, emailLabels, phoneLabels).let { i ->
            when (photo) {
                null -> i
                "" -> i.copy(photo = kotlinx.serialization.json.JsonNull)
                else -> i.copy(photo = kotlinx.serialization.json.JsonPrimitive(photo))
            }
        }
        if (input.email.isBlank()) { error = t("Add an email address: Dakiya keeps contacts by their address."); return }
        saving = true
        error = null
        scope.launch {
            try {
                val placed = when {
                    where.startsWith("b:") -> input.copy(bookId = where.removePrefix("b:"))
                    where.startsWith("s:") -> input.copy(sourceId = where.removePrefix("s:"))
                    else -> input.copy(local = true)
                }
                val saved = if (id == null) store.create(placed) else store.update(id, input)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }

    // The birthday is chosen on a calendar, and kept as year-month-day.
    fun pickBirthday() {
        val now = runCatching { java.time.LocalDate.parse(birthday) }.getOrNull() ?: java.time.LocalDate.now().minusYears(30)
        android.app.DatePickerDialog(context, { _, y, m, d -> birthday = java.time.LocalDate.of(y, m + 1, d).toString() }, now.year, now.monthValue - 1, now.dayOfMonth).show()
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
            // Who it is: their picture, tapped to choose another or take it away; else their initials, filled in as the name is typed.
            val chosen = photo?.takeIf { it.isNotEmpty() }?.let { remember(it) { dataPicture(it) } }
            val hasPicture = chosen != null || (photo == null && before?.photoUrl != null)
            Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Box(
                        Modifier.size(88.dp).clip(CircleShape).clickable(onClickLabel = t("Change the picture")) { if (hasPicture) photoMenu = true else choosePhoto.launch("image/*") },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            chosen != null -> {
                                val behind = backingColor(backingOf(chosen), c, c.selected)
                                androidx.compose.foundation.Image(chosen.asImageBitmap(), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(88.dp).background(behind))
                            }
                            photo == null && before?.photoUrl != null -> Avatar(store.api, name, before.photoUrl, size = 88.dp)
                            else -> Box(Modifier.size(88.dp).background(c.selected), contentAlignment = Alignment.Center) {
                                val letters = initials(name.ifBlank { emails.firstOrNull().orEmpty() })
                                if (letters.isBlank() || letters == "?") Icon(Icons.Outlined.Person, null, tint = c.text3, modifier = Modifier.size(40.dp))
                                else Text(letters, color = c.text2, fontSize = 32.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    DkMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                        DkMenuItem(t("Choose another picture"), Icons.Outlined.Image, onClick = { photoMenu = false; choosePhoto.launch("image/*") })
                        DkMenuItem(t("Remove the picture"), Icons.Outlined.HideImage, onClick = { photoMenu = false; photo = "" })
                    }
                }
                Text(
                    if (hasPicture) t("Change picture") else t("Add picture"), color = c.text2, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                        .clickable { if (hasPicture) photoMenu = true else choosePhoto.launch("image/*") }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            error?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(start = FORM_INDENT, end = 20.dp, bottom = 10.dp)) }
            // Where a new contact is kept, when there is more than one place it could go.
            if (id == null && places.size > 1) {
                FormLine(Icons.Outlined.Contacts) {
                    Box(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { choosingPlace = true }.padding(vertical = 8.dp)) {
                            Text(t("Save in"), color = c.text3, fontSize = 12.sp)
                            Text(places.firstOrNull { it.first == where }?.second.orEmpty(), color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DkMenu(expanded = choosingPlace, onDismissRequest = { choosingPlace = false }) {
                            for ((key, label) in places) DkMenuItem(label, null, checked = key == where, onClick = { choosingPlace = false; where = key })
                        }
                    }
                }
                FormDivider()
            }
            FormLine(Icons.Outlined.Person) { PlainField(name, { name = it }, t("Name"), fontSize = 20.sp, singleLine = true, caps = KeyboardCapitalization.Words) }
            FormDivider()

            // How to reach them.
            emails.forEachIndexed { i, value ->
                FormLine(if (i == 0) Icons.Outlined.Email else null) {
                    PlainField(value, { emails[i] = it }, if (i == 0) t("Email") else t("Another email"), modifier = Modifier.weight(1f), singleLine = true, keyboard = KeyboardType.Email)
                    LabelChoice(emailLabels.getOrElse(i) { "" }, phone = false) { label -> while (emailLabels.size <= i) emailLabels.add(""); emailLabels[i] = label }
                    if (i > 0) IconButton(onClick = { emails.removeAt(i); if (i < emailLabels.size) emailLabels.removeAt(i) }) { Icon(Icons.Filled.Close, t("Remove this email"), tint = c.text3, modifier = Modifier.size(18.dp)) }
                }
            }
            AddLine(t("Add email")) { emails.add(""); emailLabels.add("") }
            phones.forEachIndexed { i, value ->
                FormLine(if (i == 0) Icons.Outlined.Phone else null) {
                    PlainField(value, { phones[i] = it }, if (i == 0) t("Phone") else t("Another phone"), modifier = Modifier.weight(1f), singleLine = true, keyboard = KeyboardType.Phone)
                    LabelChoice(phoneLabels.getOrElse(i) { "" }, phone = true) { label -> while (phoneLabels.size <= i) phoneLabels.add(""); phoneLabels[i] = label }
                    if (i > 0) IconButton(onClick = { phones.removeAt(i); if (i < phoneLabels.size) phoneLabels.removeAt(i) }) { Icon(Icons.Filled.Close, t("Remove this phone"), tint = c.text3, modifier = Modifier.size(18.dp)) }
                }
            }
            AddLine(t("Add phone")) { phones.add(""); phoneLabels.add("") }
            FormDivider()

            // Where they work.
            FormLine(Icons.Outlined.Business) { PlainField(company, { company = it }, t("Company"), singleLine = true, caps = KeyboardCapitalization.Words) }
            FormLine(null) { PlainField(jobTitle, { jobTitle = it }, t("Job title"), singleLine = true, caps = KeyboardCapitalization.Sentences) }
            FormDivider()

            // Where they are, and more.
            FormLine(Icons.Outlined.Place, top = true) { PlainField(address, { address = it }, t("Address"), minLines = 2, caps = KeyboardCapitalization.Words) }
            FormLine(Icons.Outlined.Language) { PlainField(website, { website = it }, t("Website"), singleLine = true, keyboard = KeyboardType.Uri) }
            FormLine(Icons.Outlined.Cake) {
                val shown = runCatching { java.time.LocalDate.parse(birthday).format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy", java.util.Locale.getDefault())) }.getOrNull()
                Text(shown ?: birthday.ifBlank { t("Birthday") }, color = if (birthday.isBlank()) c.text3 else c.text, fontSize = 15.sp,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = ::pickBirthday).padding(vertical = 12.dp))
                if (birthday.isNotBlank()) IconButton(onClick = { birthday = "" }) { Icon(Icons.Filled.Close, t("Clear the birthday"), tint = c.text3, modifier = Modifier.size(18.dp)) }
            }
            FormDivider()
            FormLine(Icons.Outlined.Notes, top = true) { PlainField(notes, { notes = it }, t("Notes"), minLines = 3, caps = KeyboardCapitalization.Sentences) }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** A quiet "add another" line under a group of fields. */
@Composable
private fun AddLine(label: String, onClick: () -> Unit) {
    FormLine(null) {
        Text(label, color = Dk.colors.text2, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 2.dp))
    }
}

/** A label as said: home, work, mobile and other in the reader's language; a word from elsewhere as it is. */
fun labelText(label: String): String = when (label.lowercase()) {
    "home" -> t("Home")
    "work" -> t("Work")
    "mobile", "cell" -> t("Mobile")
    "other" -> t("Other")
    else -> label.replaceFirstChar { it.uppercase() }
}

/** What an address or number is, chosen beside it: home, work, mobile (numbers only), other, or none. A word from elsewhere is kept. */
@Composable
private fun LabelChoice(value: String, phone: Boolean, onChange: (String) -> Unit) {
    val c = Dk.colors
    var open by remember { mutableStateOf(false) }
    val choices = if (phone) listOf("mobile", "home", "work", "other") else listOf("home", "work", "other")
    Box {
        Text(
            if (value.isEmpty()) t("Label") else labelText(value), color = if (value.isEmpty()) c.text3 else c.text2, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(horizontal = 10.dp, vertical = 10.dp),
        )
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            DkMenuItem(t("No label"), checked = value.isEmpty(), onClick = { onChange(""); open = false })
            for (choice in choices + listOfNotNull(value.takeIf { it.isNotEmpty() && it.lowercase() !in choices })) {
                DkMenuItem(labelText(choice), checked = choice == value, onClick = { onChange(choice); open = false })
            }
        }
    }
}
