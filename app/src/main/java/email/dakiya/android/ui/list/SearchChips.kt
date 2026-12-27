package email.dakiya.android.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.RecipientSuggestion
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.Avatar
import email.dakiya.android.ui.theme.Dk
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** How many searches are remembered on this phone, newest first. */
const val RECENT_SEARCHES = 8

/** The searches remembered with this one put first, once each. */
fun withRecent(recent: List<String>, text: String): List<String> {
    val search = text.trim()
    if (search.isEmpty()) return recent
    return (listOf(search) + recent.filter { !it.equals(search, ignoreCase = true) }).take(RECENT_SEARCHES)
}

/** What the box shows of a search, and what it holds as chips: the words typed, and every field set apart. */
fun searchWithWords(fields: SearchFields, typed: String): SearchFields {
    // Operators typed by hand (from:ana) become chips too; the words stay in the box.
    return readSearch(buildSearch(fields.copy(words = "")) + " " + typed)
}

/** The days a "Date" chip offers: how far back, in days; 0 for no limit. */
private val PAST = listOf(0, 7, 30, 90, 365)

private fun pastLabel(days: Int) = when (days) {
    0 -> t("Any time")
    7 -> t("Past week")
    30 -> t("Past month")
    90 -> t("Past 3 months")
    else -> t("Past year")
}

/** A day as the phone writes it, for a chip. */
private fun shownDay(day: String) = runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(day)

/** What a set Date chip says. */
private fun dateLabel(f: SearchFields, today: LocalDate = LocalDate.now()): String? {
    if (f.since.isEmpty() && f.until.isEmpty()) return null
    if (f.until.isEmpty()) PAST.drop(1).firstOrNull { today.minusDays(it.toLong()).toString() == f.since }?.let { return pastLabel(it) }
    return when {
        f.until.isEmpty() -> t("Since {day}", "day" to shownDay(f.since))
        f.since.isEmpty() -> t("Until {day}", "day" to shownDay(f.until))
        else -> shownDay(f.since) + " – " + shownDay(f.until)
    }
}

/**
 * A search as people read it, for the searches made lately: its words, then what each chip says, joined by dots
 * ("amazon · From: Ana · Past month · Unread") rather than the operators it is kept as.
 */
fun describeSearch(text: String): String {
    val f = readSearch(text)
    val parts = listOfNotNull(
        f.words.trim().ifEmpty { null },
        f.from.ifBlank { null }?.let { t("From: {who}", "who" to it) },
        f.to.ifBlank { null }?.let { t("To: {who}", "who" to it) },
        dateLabel(f),
        if (f.attachment) t("Attachments") else null,
        if (f.unread) t("Unread") else null,
        if (f.mentioned) t("Mentions me") else null,
        if (f.flagged) t("Flagged") else null,
        f.tag.ifBlank { null },
        f.folder.ifBlank { null }?.let { folderLabel(it) },
        f.account.ifBlank { null },
        f.subject.ifBlank { null }?.let { t("Subject: {words}", "words" to it) },
        sizeLabel(f),
    )
    return parts.joinToString(" · ").ifEmpty { text }
}

/** Which chip's sheet is open. */
private enum class Picking { From, To, Subject, Date, Tag, Folder, Account, Size }

/**
 * The ways to narrow a search, as a row of chips under the box: who it is from or to, when, whether it
 * has files, is unread, flagged or mentions the reader, its tag, folder, account, subject and size. A chip that is
 * set says what it is set to and takes it off again with its ×; each change searches again.
 */
@Composable
fun SearchChips(fields: SearchFields, mail: MailStore, api: DakiyaApi, onChange: (SearchFields) -> Unit) {
    val c = Dk.colors
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    val mailboxes by mail.mailboxes.collectAsStateWithLifecycle()
    val tags by mail.tags.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Picking?>(null) }
    val colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = c.selected, selectedLabelColor = c.text, selectedLeadingIconColor = c.text, selectedTrailingIconColor = c.text2,
        labelColor = c.text2, iconColor = c.text3,
    )

    /** A chip that opens a sheet: its name while unset, what it is set to once set, with a × to take that off. */
    @Composable
    fun Choice(name: String, set: String?, icon: ImageVector? = null, clear: () -> SearchFields, open: Picking) {
        FilterChip(
            selected = set != null, onClick = { picking = open }, colors = colors,
            label = { Text(set ?: name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) },
            leadingIcon = icon?.let { { Icon(it, null, Modifier.size(16.dp)) } },
            trailingIcon = {
                if (set != null) Icon(Icons.Filled.Close, t("Take off {name}", "name" to name), Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).clickable { onChange(clear()) })
                else Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
            },
        )
    }

    /** A chip that is on or off. */
    @Composable
    fun Toggle(name: String, on: Boolean, icon: ImageVector?, flip: (Boolean) -> SearchFields) {
        FilterChip(
            selected = on, onClick = { onChange(flip(!on)) }, colors = colors, label = { Text(name) },
            leadingIcon = if (on) ({ Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) }) else icon?.let { { Icon(it, null, Modifier.size(16.dp)) } },
        )
    }

    val f = fields
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(t("From"), f.from.ifBlank { null }?.let { t("From: {who}", "who" to it) }, clear = { f.copy(from = "") }, open = Picking.From)
        Choice(t("Date"), dateLabel(f), clear = { f.copy(since = "", until = "") }, open = Picking.Date)
        Toggle(t("Attachments"), f.attachment, Icons.Filled.Attachment) { f.copy(attachment = it) }
        Toggle(t("Unread"), f.unread, null) { f.copy(unread = it) }
        Toggle(t("Mentions me"), f.mentioned, Icons.Filled.AlternateEmail) { f.copy(mentioned = it) }
        Toggle(t("Flagged"), f.flagged, null) { f.copy(flagged = it) }
        Choice(t("To"), f.to.ifBlank { null }?.let { t("To: {who}", "who" to it) }, clear = { f.copy(to = "") }, open = Picking.To)
        if (tags.isNotEmpty() || f.tag.isNotEmpty()) Choice(t("Tag"), f.tag.ifBlank { null }, clear = { f.copy(tag = "") }, open = Picking.Tag)
        Choice(t("Folder"), f.folder.ifBlank { null }?.let { folderLabel(it) }, clear = { f.copy(folder = "") }, open = Picking.Folder)
        if (accounts.size > 1 || f.account.isNotEmpty()) Choice(t("Account"), f.account.ifBlank { null }, clear = { f.copy(account = "") }, open = Picking.Account)
        Choice(t("Subject"), f.subject.ifBlank { null }?.let { t("Subject: {words}", "words" to it) }, clear = { f.copy(subject = "") }, open = Picking.Subject)
        Choice(t("Size"), sizeLabel(f), clear = { f.copy(sizeOp = "", sizeMb = "") }, open = Picking.Size)
    }

    fun done(next: SearchFields) { picking = null; onChange(next) }
    when (picking) {
        Picking.From -> PersonPicker(t("From"), f.from, api, { picking = null }) { done(f.copy(from = it)) }
        Picking.To -> PersonPicker(t("To"), f.to, api, { picking = null }) { done(f.copy(to = it)) }
        Picking.Subject -> WordsPicker(t("Subject"), f.subject, { picking = null }) { done(f.copy(subject = it)) }
        Picking.Date -> DatePicker(f, { picking = null }) { since, until -> done(f.copy(since = since, until = until)) }
        Picking.Tag -> OptionsPicker(t("Tag"), f.tag, tags.map { it.name to it.name }, { picking = null }) { done(f.copy(tag = it)) }
        Picking.Folder -> {
            val own = mailboxes.filter { it.role == null }.map { it.name }.distinct().sorted()
            val kinds = listOf("inbox", "sent", "drafts", "archive", "trash", "spam").map { it to folderLabel(it) }
            OptionsPicker(t("Folder"), f.folder, kinds + own.map { it to it }, { picking = null }) { done(f.copy(folder = it)) }
        }
        Picking.Account -> OptionsPicker(t("Account"), f.account, accounts.map { it.address to it.address }, { picking = null }) { done(f.copy(account = it)) }
        Picking.Size -> {
            val sizes = listOf("larger:1", "larger:5", "larger:10", "larger:25", "smaller:1").map { it to sizeLabel(SearchFields(sizeOp = it.substringBefore(':'), sizeMb = it.substringAfter(':')))!! }
            OptionsPicker(t("Size"), if (f.sizeOp.isEmpty()) "" else f.sizeOp + ":" + f.sizeMb.removeSuffix(".0"), sizes, { picking = null }) {
                done(f.copy(sizeOp = it.substringBefore(':'), sizeMb = it.substringAfter(':')))
            }
        }
        null -> {}
    }
}

/** A folder named in a search, as people say it: a kind of folder by its name in their language. */
private fun folderLabel(value: String) = when (value.lowercase()) {
    "inbox" -> t("Inbox")
    "sent" -> t("Sent")
    "drafts" -> t("Drafts")
    "archive" -> t("Archive")
    "trash", "bin" -> t("Trash")
    "spam", "junk" -> t("Spam")
    else -> value
}

/** What a set Size chip says. */
private fun sizeLabel(f: SearchFields): String? {
    val mb = f.sizeMb.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
    val amount = (if (mb % 1.0 == 0.0) mb.toLong().toString() else mb.toString()) + " MB"
    return when (f.sizeOp) {
        "larger" -> t("Larger than {size}", "size" to amount)
        "smaller" -> t("Smaller than {size}", "size" to amount)
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = Dk.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = email.dakiya.android.ui.sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.imePadding().padding(bottom = 16.dp)) {
            Text(title, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp))
            content()
        }
    }
}

/** One choice in a picker: a tick on the one chosen. */
@Composable
private fun PickRow(text: String, chosen: Boolean, leading: (@Composable () -> Unit)? = null, detail: String? = null, onClick: () -> Unit) {
    val c = Dk.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(text, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (chosen) Icon(Icons.Filled.Check, null, tint = c.text, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun OptionsPicker(title: String, current: String, options: List<Pair<String, String>>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    PickerSheet(title, onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for ((value, text) in options) PickRow(text, value.equals(current, ignoreCase = true)) { onPick(value) }
        }
    }
}

/** Words for one field (the subject), typed in a sheet. */
@Composable
private fun WordsPicker(title: String, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    PickerSheet(title, onDismiss) {
        OutlinedTextField(
            text, { text = it.take(300) }, singleLine = true, placeholder = { Text(t("Words in the subject")) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onPick(text.trim()) }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
        )
    }
}

/**
 * Who the mail is from or to: typed, or one of the people offered for what is typed (as the address lines offer
 * them, with their pictures); before anything is typed, the people written to most.
 */
@Composable
private fun PersonPicker(title: String, current: String, api: DakiyaApi, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = Dk.colors
    var text by remember { mutableStateOf(current) }
    var people by remember { mutableStateOf(emptyList<RecipientSuggestion>()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text) {
        delay(if (text.isBlank()) 0 else 200)
        people = runCatching { if (text.isBlank()) api.frequentRecipients() else api.recipients(text.trim()) }.getOrDefault(people).filter { it.group == null }
    }
    PickerSheet(title, onDismiss) {
        OutlinedTextField(
            text, { text = it.take(300) }, singleLine = true, placeholder = { Text(t("Name or address")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onPick(text.trim()) }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
        )
        Spacer(Modifier.size(6.dp))
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(people, key = { it.address }) { p ->
                PickRow(p.name ?: p.address, p.address.equals(current, ignoreCase = true), leading = { Avatar(api, p.name ?: p.address, p.pictures, size = 34.dp) }, detail = p.address.takeIf { p.name != null && !p.name.equals(p.address, ignoreCase = true) }) { onPick(p.address) }
            }
        }
        if (people.isEmpty() && text.isNotBlank()) Text(t("Search for “{text}”", "text" to text.trim()), color = c.text2, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { onPick(text.trim()) }.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}

/** When it came: a span back from today, or the days chosen. */
@Composable
private fun DatePicker(f: SearchFields, onDismiss: () -> Unit, onPick: (since: String, until: String) -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    fun pickDay(start: String, title: String, then: (String) -> Unit) {
        val day = runCatching { LocalDate.parse(start) }.getOrNull() ?: today
        android.app.DatePickerDialog(context, { _, y, m, d -> then(LocalDate.of(y, m + 1, d).toString()) }, day.year, day.monthValue - 1, day.dayOfMonth).apply { setTitle(title) }.show()
    }
    val preset = if (f.until.isEmpty()) PAST.firstOrNull { (if (it == 0) "" else today.minusDays(it.toLong()).toString()) == f.since } else null
    PickerSheet(t("Date"), onDismiss) {
        for (days in PAST) PickRow(pastLabel(days), preset == days) { onPick(if (days == 0) "" else today.minusDays(days.toLong()).toString(), "") }
        PickRow(t("Between days…"), preset == null && (f.since.isNotEmpty() || f.until.isNotEmpty()), detail = dateLabel(f)?.takeIf { preset == null }) {
            pickDay(f.since, t("From date")) { since -> pickDay(f.until.ifEmpty { today.toString() }, t("To date")) { until -> if (until >= since) onPick(since, until) else onPick(until, since) } }
        }
    }
}

/**
 * What searching offers before a search runs: the searches made lately and the people written to most
 * while nothing is typed; while typing, the people and earlier searches that fit, and the search itself first.
 * A person is searched for as the sender.
 */
@Composable
fun SearchStart(typed: String, recent: List<String>, api: DakiyaApi, onSearch: (String) -> Unit, onForget: (String) -> Unit, onFill: (String) -> Unit) {
    val c = Dk.colors
    val word = typed.trim()
    var people by remember { mutableStateOf(emptyList<RecipientSuggestion>()) }
    LaunchedEffect(word) {
        if (word.isNotEmpty()) delay(200)
        people = runCatching { if (word.isEmpty()) api.frequentRecipients() else api.recipients(word) }.getOrDefault(if (word.isEmpty()) people else emptyList()).filter { it.group == null }.take(if (word.isEmpty()) 8 else 5)
    }
    val earlier = if (word.isEmpty()) recent else recent.filter { it.contains(word, ignoreCase = true) && !it.equals(word, ignoreCase = true) }.take(4)
    LazyColumn(Modifier.fillMaxSize().background(c.bg)) {
        if (word.isNotEmpty()) item("search") {
            StartRow(Icons.Filled.Search, t("Search for “{text}”", "text" to word)) { onSearch(word) }
        }
        if (earlier.isNotEmpty()) {
            if (word.isEmpty()) item("recent-heading") { Heading(t("Recent")) }
            items(earlier, key = { "recent-$it" }) { search ->
                StartRow(Icons.Filled.History, describeSearch(search), trailing = {
                    // Put in the box to change; or forgotten, for a search made lately.
                    if (word.isEmpty()) IconButton(onClick = { onForget(search) }) { Icon(Icons.Filled.Close, t("Forget this search"), tint = c.text3, modifier = Modifier.size(18.dp)) }
                    else IconButton(onClick = { onFill(search) }) { Icon(Icons.Filled.NorthWest, t("Change this search"), tint = c.text3, modifier = Modifier.size(18.dp)) }
                }) { onSearch(search) }
            }
        }
        if (people.isNotEmpty()) {
            item("people-heading") { Heading(if (word.isEmpty()) t("People you write to") else t("People")) }
            items(people, key = { "person-" + it.address }) { p ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onSearch(buildSearch(SearchFields(from = p.address))) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(api, p.name ?: p.address, p.pictures, size = 36.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name ?: p.address, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.name != null && !p.name.equals(p.address, ignoreCase = true)) Text(p.address, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (word.isEmpty() && earlier.isEmpty() && people.isEmpty()) item("nothing") {
            Text(t("Search by words or by sender. Once a search runs, narrow it with the chips."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = Dk.colors.text3, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun StartRow(icon: ImageVector, text: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = Dk.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c.text3, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(16.dp))
        Text(text, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}
