package email.dakiya.android.ui.list

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.ui.Avatar
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.outlined.Add
import email.dakiya.android.api.Account
import email.dakiya.android.api.Mailbox
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.api.SavedSearch
import email.dakiya.android.api.Tag

@Composable
fun Drawer(
    place: Place?, accounts: List<Account>, mailboxes: List<Mailbox>, api: DakiyaApi,
    /** The person's tags, each a way to the mail that has it. */
    tags: List<Tag> = emptyList(),
    /** The searches the person kept, the one running if any, and the ways to run one again or forget it. */
    searches: List<SavedSearch> = emptyList(), activeSearch: String? = null,
    onSearch: (String) -> Unit = {}, onRemoveSearch: (SavedSearch) -> Unit = {},
    /** With all accounts shown, the accounts whose folders are open, and the way to open or fold one. */
    openAccounts: Set<String> = emptySet(), onToggleAccount: (String) -> Unit = {},
    accountId: String?, photos: Map<String, String>, onAccount: (String?) -> Unit,
    go: (Place) -> Unit, section: String, onSection: (String) -> Unit, onSettings: () -> Unit,
    /** Outside Mail, what that section puts beside the rail in place of the mail folders. */
    other: SectionMenu? = null,
    /** Makes a folder in an account and shows it; null where folders may not be made. */
    newFolder: (suspend (accountId: String, name: String) -> Unit)? = null,
    /** Folders pinned at the top, by id, in the order they were pinned. */
    favourites: List<String> = emptyList(),
) {
    val c = Dk.colors
    val account = accounts.firstOrNull { it.id == accountId }
    var expandedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(place, mailboxes) {
        (place as? Place.Folder)?.let { expandedIds = (expandedIds + folderAncestors(mailboxes, it.mailboxId)).distinct() }
    }
    val folders = remember(mailboxes, accountId, expandedIds) { accountId?.let { drawerFolders(mailboxes, it, expandedIds.toSet()) }.orEmpty() }
    val folderScroll = rememberLazyListState()
    var naming by remember { mutableStateOf(false) }
    if (naming && newFolder != null && accountId != null) NameDialog(
        title = t("New folder"), start = "", yes = t("Create"), onDismiss = { naming = false },
        onSave = { name -> newFolder(accountId, name); naming = false },
    )
    LaunchedEffect(accountId) { folderScroll.scrollToItem(0) }

    // Accounts down a rail of their own: one tap changes account, and the folders beside it follow.
    Row(Modifier.fillMaxSize()) {
        AccountRail(accounts, accountId, photos, api, onAccount, section, onSection, onSettings)
        // The rail runs under the status and navigation bars; what is on it, and the folders, keep clear of them.
        Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
            if (other != null) {
                Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 16.dp)) {
                    Text(other.title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
                    Text(other.subtitle, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                HorizontalDivider(Modifier.padding(start = 20.dp, end = 16.dp), color = c.line)
                LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), modifier = Modifier.weight(1f)) { other.content(this) }
                return@Column
            }
            val unread = account?.unread ?: accounts.sumOf { it.unread }
            Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 16.dp)) {
                Text(account?.address ?: t("All accounts"), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val problem = account != null && (account.signInRefused || account.lastError != null)
                Text(
                    when {
                        problem -> t("Needs attention, see Settings")
                        account == null -> tn(accounts.size, "{n} account", "{n} accounts") + if (unread > 0) t(" · {count} unread", "count" to "%,d".format(unread)) else ""
                        unread > 0 -> t("{count} unread", "count" to "%,d".format(unread))
                        else -> t("All read")
                    },
                    color = if (problem) c.important else c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
            HorizontalDivider(Modifier.padding(start = 20.dp, end = 16.dp), color = c.line)
            LazyColumn(state = folderScroll, contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), modifier = Modifier.weight(1f)) {
                // Favourite folders first, as on the web: of the account shown, or of every account.
                val pinned = pinnedFolders(favourites, mailboxes, accountId)
                if (pinned.isNotEmpty()) {
                    item("favourites-heading") { Text(t("Favourites"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 6.dp)) }
                    items(pinned, key = { "fav-" + it.id }) { box ->
                        val owner = accounts.firstOrNull { it.id == box.accountId }
                        FolderRow(box.name, place == Place.Folder(box.id, box.accountId), box.unreadEmails, { go(Place.Folder(box.id, box.accountId)) }, icon = {
                            val tint = parseColor(box.color)
                            if (tint != null) Box {
                                Icon(Icons.Filled.Folder, null, tint = tint.copy(alpha = 0.22f), modifier = Modifier.size(18.dp))
                                Icon(Icons.Outlined.Folder, null, tint = tint, modifier = Modifier.size(18.dp))
                            } else Icon(Icons.Outlined.Folder, null, modifier = Modifier.size(18.dp))
                        }, note = if (accountId == null && accounts.size > 1) owner?.address?.substringBefore('@') else null)
                    }
                    item("favourites-end") { Spacer(Modifier.height(10.dp)) }
                }
                if (accountId == null) {
                    // As the web's sidebar has them, in its order.
                    val views = listOf("inbox" to t("Inbox"), "starred" to t("Flagged"), "vip" to "VIPs", "later" to t("Reply later"), "mentions" to t("Mentions"), "snoozed" to t("Snoozed"), "attachments" to t("Attachments"), "drafts" to t("Drafts"), "sent" to t("Sent"), "archive" to t("Archive"), "junk" to t("Spam"), "trash" to t("Trash"))
                    items(views, key = { it.first }) { (view, label) ->
                        FolderRow(label, place == Place.View(view), if (view == "inbox") unread else 0, { go(Place.View(view)) }, icon = { Icon(roleIcon(view), null, modifier = Modifier.size(18.dp)) })
                    }
                    // Each account's own folders under its heading, folded shut until opened, as the web has them.
                    if (accounts.isNotEmpty()) item("folders-heading") {
                        Text(t("Folders"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp))
                    }
                    for (a in accounts) {
                        val open = a.id in openAccounts
                        item("account-${a.id}") { AccountHeading(a, photos[a.id], api, open) { onToggleAccount(a.id) } }
                        if (open) {
                            val own = drawerFolders(mailboxes, a.id, expandedIds.toSet()).filter { it.entry.mailbox.role == null }
                            items(own, key = { "all-" + it.entry.mailbox.id }) { folder -> FolderItem(folder, place, expandedIds, { expandedIds = it }, go, indent = 1) }
                        }
                    }
                } else {
                    val inbox = folders.firstOrNull { it.entry.mailbox.role == "inbox" }
                    item("inbox") {
                        FolderRow(t("Inbox"), place == Place.View("inbox", accountId) || (inbox != null && place == Place.Folder(inbox.entry.mailbox.id, accountId)), unread, { go(Place.View("inbox", accountId)) }, icon = { Icon(Icons.Outlined.Inbox, null, modifier = Modifier.size(18.dp)) })
                    }
                    item("starred") {
                        FolderRow(t("Flagged"), place == Place.View("starred", accountId), 0, { go(Place.View("starred", accountId)) }, icon = { Icon(roleIcon("starred"), null, modifier = Modifier.size(18.dp)) })
                    }
                    // The reader's own piles, of this account's mail.
                    items(listOf("later" to t("Reply later"), "mentions" to t("Mentions"), "snoozed" to t("Snoozed")), key = { it.first }) { (view, label) ->
                        FolderRow(label, place == Place.View(view, accountId), 0, { go(Place.View(view, accountId)) }, icon = { Icon(roleIcon(view), null, modifier = Modifier.size(18.dp)) })
                    }
                    items(folders.filter { it.entry.mailbox.role != "inbox" }, key = { it.entry.mailbox.id }) { folder ->
                        FolderItem(folder, place, expandedIds, { expandedIds = it }, go)
                    }
                    // A folder of one's own, in an account one fully manages, as the web's sidebar offers.
                    if (newFolder != null && account?.access == "full") item("new-folder") {
                        FolderRow(t("New folder"), false, 0, { naming = true }, icon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp)) })
                    }
                }
                // Tags after the folders, as on the web; with an account chosen, its mail with the tag.
                if (tags.isNotEmpty()) item("tags-heading") {
                    Text(t("Tags"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp))
                }
                items(tags, key = { "tag-" + it.id }) { tag ->
                    val here = Place.Tagged(tag.keyword, accountId)
                    FolderRow(tag.name, place == here, 0, { go(here) }, icon = {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(parseColor(tag.color) ?: c.text3))
                    })
                }
                // Kept searches after the tags, as on the web: a tap runs one again, in the account shown.
                if (searches.isNotEmpty()) item("searches-heading") {
                    Text(t("Saved searches"), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp))
                }
                items(searches, key = { "search-" + it.id }) { search ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FolderRow(search.name, search.query == activeSearch?.trim(), 0, { onSearch(search.query) }, modifier = Modifier.weight(1f), icon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) })
                        IconButton(onClick = { onRemoveSearch(search) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.Close, t("Remove the saved search {name}", "name" to search.name), tint = c.text3, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/** What Calendar or Contacts shows in the menu beside the rail: its own heading, and its own rows. */
class SectionMenu(val title: String, val subtitle: String, val content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit)

/** One folder in the menu, with its colour and the arrow that opens the folders inside it. `indent` places it under an account's heading. */
@Composable
private fun FolderItem(folder: DrawerFolder, place: Place?, expandedIds: List<String>, setExpanded: (List<String>) -> Unit, go: (Place) -> Unit, indent: Int = 0) {
    val (box, label, depth) = folder.entry
    // Under an account's heading, a folder's icon lines up with the account's dot, past the heading's arrow.
    FolderRow(label, place == Place.Folder(box.id, box.accountId), if (box.role in setOf("trash", "junk")) 0 else box.unreadEmails,
        { go(Place.Folder(box.id, box.accountId)) }, depth = depth, inset = if (indent > 0) 27.dp else 0.dp,
        expanded = if (folder.hasChildren) box.id in expandedIds else null,
        toggle = { setExpanded(if (box.id in expandedIds) expandedIds - box.id else expandedIds + box.id) },
        icon = {
            val tint = parseColor(box.color)
            if (box.role == null && tint != null) Box {
                Icon(Icons.Filled.Folder, null, tint = tint.copy(alpha = 0.22f), modifier = Modifier.size(18.dp))
                Icon(Icons.Outlined.Folder, null, tint = tint, modifier = Modifier.size(18.dp))
            } else Icon(roleIcon(box.role), null, modifier = Modifier.size(18.dp))
        },
    )
}

/** An account's heading among all accounts' folders: a small ringed circle, its address and what is unread; a tap opens or folds its folders. */
@Composable
private fun AccountHeading(account: Account, photo: String?, api: DakiyaApi, open: Boolean, onToggle: () -> Unit) {
    val c = Dk.colors
    val ring = parseColor(account.color) ?: c.text3
    val problem = account.signInRefused || account.lastError != null
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle)
            .semantics { contentDescription = (if (open) t("Hide the folders of ") else t("Show the folders of ")) + account.address }
            .padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (open) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight, null, tint = c.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(20.dp).border(1.dp, ring, CircleShape).padding(2.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            if (photo != null) Avatar(api, account.displayName, photo, size = 16.dp, shape = CircleShape)
            else Box(Modifier.fillMaxSize().background(ring.copy(alpha = 0.25f)))
        }
        Spacer(Modifier.width(10.dp))
        Text(account.address, color = c.text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(if (problem) t("Problem") else if (account.unread > 0) "%,d".format(account.unread) else "", color = if (problem) c.important else c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The strip of accounts at the drawer's edge: everything together first, then each account, and Settings at the foot. */
@Composable
private fun AccountRail(accounts: List<Account>, accountId: String?, photos: Map<String, String>, api: DakiyaApi, onAccount: (String?) -> Unit, section: String, onSection: (String) -> Unit, onSettings: () -> Unit) {
    val c = Dk.colors
    Column(Modifier.width(72.dp).fillMaxHeight().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(top = 14.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val total = accounts.sumOf { it.unread }
            RailTile(accountId == null, c.text3, false, t("All accounts") + if (total > 0) t(", {total} unread", "total" to total) else "", { onAccount(null) }) { AllMark() }
            Box(Modifier.padding(vertical = 4.dp).width(24.dp).height(1.dp).background(c.lineStrong))
            for (a in accounts) {
                val problem = a.signInRefused || a.lastError != null
                RailTile(a.id == accountId, parseColor(a.color) ?: c.text3, problem, a.address + (if (a.unread > 0) t(", {unread} unread", "unread" to a.unread) else "") + if (problem) t(", needs attention") else "", { onAccount(a.id) }) {
                    AccountFace(a, photos[a.id], api)
                }
            }
        }
        // The app's parts, above Settings: the one open sits on a quiet tile.
        Box(Modifier.padding(vertical = 6.dp).width(24.dp).height(1.dp).background(c.lineStrong))
        PartButton(t("Mail"), Icons.Outlined.Email, section == "mail") { onSection("list") }
        PartButton(t("Calendar"), Icons.Outlined.CalendarMonth, section == "calendar") { onSection("calendar") }
        PartButton(t("Contacts"), Icons.Outlined.Contacts, section == "contacts") { onSection("contacts") }
        PartButton(t("Settings"), Icons.Outlined.Settings, section == "settings", onSettings)
    }
}

@Composable
private fun PartButton(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val c = Dk.colors
    Box(
        Modifier.padding(vertical = 2.dp).size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (active) c.selected else Color.Transparent)
            .clickable(onClick = onClick).semantics { contentDescription = label; selected = active; role = Role.Tab },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (active) c.text else c.text3, modifier = Modifier.size(20.dp)) }
}

/**
 * One account on the rail, as the web has it: its face in a circle ringed in its colour, a little apart, and a round
 * highlight behind the one shown. Unread counts are said, not drawn; a red dot marks an account that needs attention.
 */
@Composable
private fun RailTile(active: Boolean, ring: Color, problem: Boolean, label: String, onClick: () -> Unit, face: @Composable () -> Unit) {
    val c = Dk.colors
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        Box(
            Modifier.align(Alignment.Center).size(52.dp).clip(CircleShape).background(if (active) c.selected else Color.Transparent).clickable(onClick = onClick)
                .semantics { contentDescription = label; selected = active; role = Role.Tab },
            contentAlignment = Alignment.Center,
        ) {
            // The ring, then a gap the colour of the rail, then the face.
            Box(Modifier.size(42.dp).border(1.5.dp, ring, CircleShape).padding(3.dp).clip(CircleShape), contentAlignment = Alignment.Center) { face() }
        }
        if (problem) Box(Modifier.align(Alignment.Center).offset(15.dp, (-15).dp).size(12.dp).clip(CircleShape).background(c.bg).padding(2.dp).clip(CircleShape).background(c.important))
    }
}

/** An account's face: its own picture, or its owner's photo when their contact has one, else its first letter on a tint of its colour. */
@Composable
private fun AccountFace(account: Account, photo: String?, api: DakiyaApi) {
    if (photo != null) return Avatar(api, account.displayName, photo, size = 36.dp, shape = CircleShape)
    val tint = parseColor(account.color) ?: Dk.colors.text3
    Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(account.address.take(1).uppercase(), color = tint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Every account at once: the inbox, ringed in grey, as it belongs to none in particular. */
@Composable
private fun AllMark() {
    val c = Dk.colors
    Box(Modifier.fillMaxSize().background(c.selected), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Inbox, null, tint = c.text2, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun FolderRow(label: String, active: Boolean, unread: Int, onClick: () -> Unit, depth: Int = 0, expanded: Boolean? = null, toggle: () -> Unit = {}, modifier: Modifier = Modifier, inset: Dp = 0.dp, note: String? = null, icon: @Composable () -> Unit) {
    val c = Dk.colors
    Row(modifier.fillMaxWidth().padding(start = inset + (depth.coerceAtMost(4) * 12).dp).heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
        .background(if (active) c.selected else Color.Transparent).clickable(onClick = onClick).semantics { selected = active }.padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides if (active) c.text else c.text3) { Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { icon() } }
        Text(label, color = if (active) c.text else c.text2, fontSize = 14.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 11.dp))
        if (note != null) Text(note, color = c.text3, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
        if (unread > 0) Text(if (unread > 999) "999+" else "%,d".format(unread), color = if (active) c.text else c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
        if (expanded != null) IconButton(onClick = toggle, modifier = Modifier.size(40.dp)) { Icon(if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, if (expanded) t("Collapse {label}", "label" to label) else t("Expand {label}", "label" to label), tint = c.text3, modifier = Modifier.size(16.dp)) }
    }
}

private fun roleIcon(role: String?): ImageVector = when (role) {
    "inbox" -> Icons.Outlined.Inbox
    "starred" -> Icons.Outlined.Flag
    "vip" -> Icons.Outlined.StarBorder
    "attachments" -> Icons.Outlined.AttachFile
    "snoozed" -> Icons.Outlined.Schedule
    "later" -> Icons.AutoMirrored.Outlined.Reply
    "mentions" -> Icons.Outlined.AlternateEmail
    "sent" -> Icons.AutoMirrored.Outlined.Send
    "drafts" -> Icons.Outlined.Drafts
    "archive" -> Icons.Outlined.Archive
    "junk" -> Icons.Outlined.Report
    "trash" -> Icons.Outlined.Delete
    "all" -> Icons.Outlined.Email
    else -> Icons.Outlined.Folder
}

/** The favourite folders still there, in the order pinned: of one account, or of all. */
fun pinnedFolders(favourites: List<String>, mailboxes: List<Mailbox>, accountId: String?): List<Mailbox> =
    favourites.mapNotNull { id -> mailboxes.firstOrNull { it.id == id && it.role == null } }.filter { accountId == null || it.accountId == accountId }
