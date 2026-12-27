package email.dakiya.android.ui.list

import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import email.dakiya.android.ui.nameHue
import email.dakiya.android.ui.cleanPreview
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import email.dakiya.android.api.Account
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.api.Mailbox
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.data.MailStore
import email.dakiya.android.data.SwipeAction
import email.dakiya.android.ui.initials
import email.dakiya.android.ui.shortTime
import email.dakiya.android.ui.dayLabel
import androidx.compose.ui.semantics.heading
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.serverText
import email.dakiya.android.i18n.tn

private data class ViewItem(val view: String, val label: String, val icon: ImageVector)

private val VIEWS = listOf(
    ViewItem("inbox", t("All inboxes"), Icons.Filled.Inbox),
    ViewItem("starred", t("Flagged"), Icons.Filled.Flag),
    ViewItem("vip", "VIPs", Icons.Filled.Star),
    ViewItem("later", t("Reply later"), Icons.AutoMirrored.Filled.Reply),
    ViewItem("mentions", t("Mentions"), Icons.Filled.AlternateEmail),
    ViewItem("snoozed", t("Snoozed"), Icons.Filled.Schedule),
    ViewItem("attachments", t("Attachments"), Icons.Filled.Attachment),
    ViewItem("sent", t("Sent"), Icons.AutoMirrored.Filled.Send),
    ViewItem("drafts", t("Drafts"), Icons.Outlined.Drafts),
    ViewItem("archive", t("Archive"), Icons.Filled.Archive),
    ViewItem("junk", t("Spam"), Icons.Filled.Report),
    ViewItem("trash", t("Trash"), Icons.Filled.Delete),
)


fun placeTitle(place: Place, mailboxes: List<Mailbox>, tags: List<email.dakiya.android.api.Tag> = emptyList()): String = when (place) {
    is Place.View -> if (place.view == "inbox" && place.accountId != null) t("Inbox") else VIEWS.firstOrNull { it.view == place.view }?.label ?: t("Mail")
    is Place.Folder -> mailboxes.firstOrNull { it.id == place.mailboxId }?.name ?: t("Folder")
    is Place.Tagged -> tags.firstOrNull { it.keyword == place.keyword }?.name ?: t("Tag")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    vm: ListViewModel,
    mail: MailStore,
    onOpen: (EmailSummary) -> Unit,
    /** Null for a role that may not send: there is then no Write button. */
    onCompose: (() -> Unit)?,
    /** Takes up a saved draft again; null for a role that may not send. */
    onOpenDraft: ((String) -> Unit)? = null,
    /** Opens a message by its id: a sent one from a no-reply reminder. */
    onOpenMessage: ((String) -> Unit)? = null,
    onMenu: () -> Unit,
    swipeRight: SwipeAction = SwipeAction.Archive,
    swipeLeft: SwipeAction = SwipeAction.Delete,
    /** The picture for a row's sender (contact photo or brand logo, as the settings say), or null for initials. */
    pictureOf: (EmailSummary) -> List<String> = { listOfNotNull(it.senderLogo) },
    /** Whether the role may delete mail: without it, choosing several offers no Delete. */
    mayDelete: Boolean = true,
    /** The inbox in sections, as chosen in Settings. */
    sections: Boolean = false,
    /** First-time senders kept under Screener, as chosen in Settings. */
    screener: Boolean = false,
    /** The list under Today, Yesterday and earlier days, as chosen in Settings. */
    dateHeadings: Boolean = true,
    /** Folders pinned at the top of the menu, and the way to pin or unpin one. */
    favourites: List<String> = emptyList(),
    onFavourite: ((String) -> Unit)? = null,
    /** The searches made lately on this phone, newest first, and how they are kept. */
    recentSearches: List<String> = emptyList(),
    onRecentSearches: (List<String>) -> Unit = {},
    /** Whether the role may make rules: a search then offers one for mail like it. */
    mayMakeRules: Boolean = false,
) {
    val c = Dk.colors
    LaunchedEffect(sections, screener) { vm.useSections(sections, screener) }
    val state by vm.state.collectAsStateWithLifecycle()
    val waiting = mail.actions.waiting.collectAsStateWithLifecycle().value.size
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    val mailboxes by mail.mailboxes.collectAsStateWithLifecycle()
    val tags by mail.tags.collectAsStateWithLifecycle()
    val identities by mail.identities.collectAsStateWithLifecycle()
    val allDrafts by mail.drafts.collectAsStateWithLifecycle()
    val live by mail.live.collectAsStateWithLifecycle()
    // The tags sheet, for the rows chosen.
    var tagging by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    // The snooze choices, for the rows chosen.
    var snoozing by remember { mutableStateOf(false) }
    // A scheduled draft tapped: to cancel its send before changing it.
    var scheduled by remember { mutableStateOf<email.dakiya.android.api.Draft?>(null) }
    // Sorting the chosen rows with AI, when the server offers it to this person.
    var sorting by remember { mutableStateOf(false) }
    var aiOn by remember { mutableStateOf(false) }
    var askingInbox by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOn = runCatching { vm.api.aiStatus().available }.getOrDefault(false) }

    val snackbar = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val place by vm.placeFlow.collectAsStateWithLifecycle()
    val shownQuery by vm.queryFlow.collectAsStateWithLifecycle()
    val shownSection by vm.section.collectAsStateWithLifecycle()
    val running by vm.queryFlow.collectAsStateWithLifecycle()
    // Naming the search shown, to keep it.
    var keeping by remember { mutableStateOf(false) }
    // Making a rule for mail like the search shown.
    var makingRule by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(vm.query != null) }
    // Whether the list is at its top, where Write shows its word; scrolled, it is the pencil alone.
    val atTopState = remember { mutableStateOf(true) }
    val atTop by atTopState
    // A search is its words, in the box, and the rest as chips under it (who from, when, unread…).
    var chipText by rememberSaveable { mutableStateOf(vm.query?.let { buildSearch(readSearch(it).copy(words = "")) } ?: "") }
    val fields = readSearch(chipText)
    var query by rememberSaveable { mutableStateOf(vm.query?.let { readSearch(it).words } ?: "") }
    // Typing since the last search ran: what was searched lately and the people who fit are offered in place of the results.
    var typing by rememberSaveable { mutableStateOf(false) }
    fun runSearch(next: SearchFields) {
        val text = buildSearch(next)
        chipText = buildSearch(next.copy(words = ""))
        query = next.words
        typing = false
        keyboard?.hide()
        if (text.isBlank()) vm.show(vm.place) else { vm.show(vm.place, text); onRecentSearches(withRecent(recentSearches, text)) }
    }
    fun stopSearching() { searching = false; query = ""; chipText = ""; typing = false; vm.show(place) }
    // A search asked for from a person's card runs as if typed there.
    val asked by vm.askedSearch.collectAsStateWithLifecycle()
    LaunchedEffect(asked) {
        asked?.let { searching = true; runSearch(readSearch(it)); vm.searchShown() }
    }

    LaunchedEffect(Unit) { vm.show(vm.place, vm.query) }
    // Drafts list Dakiya's own drafts above what the mail server keeps, as the web does: of the account shown, or all.
    val inDrafts = vm.query == null && when (val p = place) {
        is Place.View -> p.view == "drafts"
        // One account's own Drafts folder, from the menu with that account chosen.
        is Place.Folder -> mailboxes.firstOrNull { it.id == p.mailboxId }?.role == "drafts"
        is Place.Tagged -> false
    }
    val drafts = if (!inDrafts) emptyList() else draftsOf(allDrafts, place.accountId, identities)
    LaunchedEffect(inDrafts) { if (inDrafts) mail.refreshDrafts() }
    // Moved to another folder from the menu: any search ends.
    LaunchedEffect(place) { if (vm.query == null) { searching = false; query = ""; chipText = ""; typing = false } }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            vm.noticeShown()
        }
    }
    // Archive and delete wait here: Undo puts the row back, otherwise the move is sent when the bar goes.
    LaunchedEffect(state.pending) {
        val pending = state.pending ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(pending.label, actionLabel = t("Undo"), duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) vm.undo(pending) else vm.commit(pending)
    }

    // Back stops choosing, then a search, before it leaves the app (the menu closes itself first).
    val selecting = state.selected.isNotEmpty()
    BackHandler(enabled = selecting) { vm.clearSelection() }
    // Back from typing a change goes back to the results; from the results, out of searching.
    BackHandler(enabled = searching && !selecting) { if (typing && running != null) { typing = false; query = fields.words.ifEmpty { readSearch(running ?: "").words } } else stopSearching() }

    run {
        Scaffold(
            containerColor = c.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column {
                if (selecting) SelectionBar(state, vm, mayDelete, onTags = { tagging = true }, onMove = { moving = true }, onAiSort = if (aiOn) ({ sorting = true }) else null, onSnooze = { snoozing = true }, inSnoozed = (place as? Place.View)?.view == "snoozed") else TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.text, navigationIconContentColor = c.text2, actionIconContentColor = c.text2),
                    navigationIcon = {
                        if (searching) {
                            IconButton(onClick = { stopSearching() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Stop searching")) }
                        } else {
                            IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, t("Folders")) }
                        }
                    },
                    title = {
                        if (searching) {
                            // The cursor goes straight into the search box, with the keyboard up.
                            val focus = remember { FocusRequester() }
                            LaunchedEffect(Unit) { focus.requestFocus() }
                            TextField(
                                value = query, onValueChange = { query = it; typing = true }, singleLine = true,
                                placeholder = { Text(t("Search mail"), color = c.text3, fontSize = 16.sp) },
                                // What is typed reads as a field, not as the bar's title.
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, color = c.text),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { runSearch(searchWithWords(fields, query)) }),
                                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = ""; typing = true }) { Icon(Icons.Filled.Close, t("Clear"), tint = c.text3) } }),
                            )
                        } else {
                            Column {
                                Text(placeTitle(place, mailboxes, tags), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                place.accountId?.let { id -> accounts.firstOrNull { it.id == id }?.let { account ->
                                    Text(account.address, fontSize = 12.sp, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } }
                                if (!live) Text(t("Not connected, showing what was loaded"), fontSize = 11.sp, color = c.text3)
                            }
                        }
                    },
                    actions = {
                        if (!searching) IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, t("Search")) }
                        // A search that has run can be kept, to run again from the menu, as on the web.
                        if (searching && running != null) IconButton(onClick = { keeping = true }) { Icon(Icons.Outlined.BookmarkAdd, t("Keep this search")) }
                        if (searching && mayMakeRules && running?.let { ruleFromSearch(it, accounts).isNotEmpty() } == true) {
                            IconButton(onClick = { makingRule = true }) { Icon(Icons.Outlined.FilterAlt, t("Make a rule for mail like this")) }
                        }
                        // Asking AI about one's mail, as the web's search box offers.
                        if (searching && aiOn && onOpenMessage != null) IconButton(onClick = { askingInbox = true }) { Icon(Icons.Outlined.AutoAwesome, t("Ask your inbox")) }
                        // The folder's own: renamed or deleted, or a Trash or Spam emptied.
                        if (!searching) FolderActions(
                            place, mail, hasMail = state.emails.isNotEmpty(),
                            onNotice = { said -> scope.launch { snackbar.showSnackbar(said) } },
                            onGone = { accountId -> vm.show(Place.View("inbox", accountId)) },
                            onEmptied = { vm.reload(quiet = true) },
                            favourites = favourites, onFavourite = onFavourite,
                        )
                    },
                )
                    // The inbox's sections, when chosen in Settings.
                    val inInbox = (place as? Place.View)?.view == "inbox"
                    if ((sections || screener) && inInbox && !searching && !selecting) SectionChips(vm, sections, screener)
                    // A search that ran is narrowed with chips, each change searching again.
                    if (searching && running != null && !typing && !selecting) SearchChips(fields, mail, vm.api) { next -> runSearch(next.copy(words = query.trim())) }
                }
            },
            floatingActionButton = {
                // Quiet, in the graphite of the panels; down to the pencil alone once the list is scrolled.
                if (onCompose != null && !selecting) ExtendedFloatingActionButton(
                    onClick = onCompose, expanded = atTop, containerColor = c.selected, contentColor = c.text,
                    shape = RoundedCornerShape(16.dp),
                    elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
                    icon = { Icon(Icons.Outlined.Edit, null) }, text = { Text(t("Write"), fontWeight = FontWeight.Medium) },
                )
            },
        ) { padding ->
            PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.reload(pulled = true) }, modifier = Modifier.padding(padding).fillMaxSize()) {
              Column(Modifier.fillMaxSize()) {
                // Sent mail with no answer yet, above the inbox, as on the web.
                if ((place as? Place.View)?.view == "inbox" && vm.query == null && !searching && onOpenMessage != null) FollowUpStrip(mail, place.accountId, onOpenMessage)
                Box(Modifier.weight(1f)) {
                when {
                    // Before a search runs, or while it is changed: searches made lately, and people.
                    searching && (running == null || typing) -> SearchStart(
                        typed = query, recent = recentSearches, api = vm.api,
                        onSearch = { text -> runSearch(readSearch(text)) },
                        onForget = { text -> onRecentSearches(recentSearches.filter { it != text }) },
                        onFill = { text -> query = text; chipText = ""; typing = true },
                    )
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.text3) }
                    state.error != null && state.emails.isEmpty() -> Box(Modifier.fillMaxSize().clickable { vm.reload() }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.error ?: "", color = c.text2)
                            Spacer(Modifier.height(6.dp))
                            Text(t("Tap to try again"), color = c.text3, fontSize = 13.sp)
                        }
                    }
                    state.emails.isEmpty() && drafts.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val askServers = vm.query != null && !state.searchedOffline
                            Text(
                                when {
                                    state.stale == OFFLINE_SEARCH -> t("No connection, and nothing kept on this phone matches.")
                                    askServers && state.serverFound != null -> t("The mail servers found nothing more.")
                                    askServers -> state.serverError ?: t("Nothing in your loaded mail matches. The mail servers can look through whole messages and older mail.")
                                    vm.query != null -> t("Nothing matches.")
                                    else -> t("No mail here.")
                                },
                                color = c.text3, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            state.serverFound?.problems?.forEach { problem ->
                                Text(t("{address} could not be searched: {reason}", "address" to problem.address, "reason" to email.dakiya.android.i18n.serverText(problem.reason)), color = c.text2, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                            }
                            if (askServers && state.serverFound == null) {
                                Spacer(Modifier.height(12.dp))
                                androidx.compose.material3.Button(onClick = { vm.searchServers() }, enabled = !state.searchingServers) {
                                    Text(if (state.searchingServers) t("Searching the mail servers") else t("Search whole messages and older mail"))
                                }
                            }
                        }
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        state.stale?.let { why -> StaleBar(why) { vm.reload(pulled = true) } }
                        // Done while out of reach, waiting on the phone: said, and tried again on a tap.
                        if (waiting > 0) {
                            StaleBar(tn(waiting, "{n} change waits on this phone for Dakiya.", "{n} changes wait on this phone for Dakiya.")) {
                                scope.launch { if (mail.actions.flush()) { mail.changed(); vm.reload(quiet = true) } }
                            }
                        }
                        Box(Modifier.weight(1f)) { MailList(state, accounts, tags, vm, shown = listOf(place, shownQuery, shownSection), swipeRight, swipeLeft, onOpen, pictureOf, onTop = { atTopState.value = it }, headings = dateHeadings, drafts = drafts, onOpenDraft = onOpenDraft?.let { open -> { id: String -> allDrafts.firstOrNull { it.id == id }?.takeIf { it.sendAt != null }?.let { scheduled = it } ?: open(id) } }) }
                    }
                }
                }
              }
            }
        }
        if (makingRule) running?.let { text ->
            email.dakiya.android.ui.message.SearchRuleSheet(text, mail, onDismiss = { makingRule = false }, onMade = { said ->
                makingRule = false
                scope.launch { snackbar.showSnackbar(said) }
            })
        }
        if (keeping) running?.let { text -> KeepSearchDialog(text, onKeep = { name -> mail.saveSearch(name, text) }, onDone = { keeping = false; scope.launch { snackbar.showSnackbar(t("Kept in the menu, under Saved searches.")) } }, onDismiss = { keeping = false }) }
        if (sorting && selecting) {
            AiSortSheet(
                rows = state.emails.filter { it.id in state.selected }, api = vm.api, mail = mail,
                onDone = { said -> sorting = false; vm.clearSelection(); vm.reload(quiet = true); scope.launch { snackbar.showSnackbar(said) } },
                onDismiss = { sorting = false },
            )
        }
        if (askingInbox && onOpenMessage != null) AskInboxSheet(running ?: query, mail, onOpen = { id -> askingInbox = false; onOpenMessage(id) }, onDismiss = { askingInbox = false })
        if (snoozing && selecting) {
            email.dakiya.android.ui.WhenSheet(
                title = t("Snooze until"),
                note = t("They leave your lists until then, and come back to the top."),
                choices = { email.dakiya.android.ui.snoozeChoices(it) },
                onChoose = { at -> snoozing = false; vm.snoozeSelected(at.atZone(java.time.ZoneId.systemDefault()).toInstant().toString(), email.dakiya.android.ui.dayAndTime(at)) },
                onDismiss = { snoozing = false },
                action = t("Snooze"),
            )
        }
        scheduled?.let { draft ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { scheduled = null },
                containerColor = c.panel,
                title = { Text(t("Scheduled for {when}", "when" to email.dakiya.android.ui.dayAndTime(draft.sendAt.orEmpty())), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold) },
                text = { Text(t("To change it, cancel the send first. It stays a draft until you send or schedule it again."), color = c.text2) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        scheduled = null
                        scope.launch {
                            try {
                                vm.api.cancelSchedule(draft.id)
                                mail.refreshDrafts()
                                onOpenDraft?.invoke(draft.id)
                            } catch (e: Exception) {
                                snackbar.showSnackbar(e.message ?: t("The send could not be cancelled."))
                            }
                        }
                    }) { Text(t("Cancel send and edit"), color = c.text) }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { scheduled = null }) { Text(t("Keep it"), color = c.text2) } },
            )
        }
        if (moving && selecting) {
            val chosen = state.emails.filter { it.id in state.selected }
            val account = chosen.map { it.accountId }.distinct().singleOrNull()
            if (account != null) MoveSheet(
                folders = email.dakiya.android.data.menuFolders(mailboxes, account), count = chosen.size, current = chosen.map { it.mailboxId }.toSet(),
                onChoose = { folder -> moving = false; vm.moveSelectedToFolder(folder.mailbox.id, mapOf("inbox" to t("Inbox"), "archive" to t("Archive"), "junk" to t("Spam"), "trash" to t("Trash"))[folder.mailbox.role] ?: folder.label) },
                onDismiss = { moving = false },
            ) else moving = false
        }
        if (tagging && selecting) {
            val chosen = state.emails.filter { it.id in state.selected }
            email.dakiya.android.ui.TagSheet(
                tags = tags, count = chosen.size, has = { k -> chosen.count { k in it.tags } },
                onChange = { add, remove -> vm.tagSelected(add, remove) },
                onCreate = { name -> mail.createTag(name) },
                onDismiss = { tagging = false },
            )
        }
    }
}

/** Above a list shown as last loaded: why it may not be the newest, and a tap to try again. */
@Composable
private fun StaleBar(why: String, onRetry: () -> Unit) {
    val c = Dk.colors
    // The usual reason is a lost connection: said plainly, with the server's own words only for anything else.
    val text = when {
        why.startsWith("Cannot reach") -> t("Can't reach Dakiya. Showing mail as last loaded.")
        why.endsWith("for Dakiya.") || why == OFFLINE_SEARCH -> why
        else -> t("Could not load the newest mail: {why}", "why" to why)
    }
    Row(
        Modifier.fillMaxWidth().background(c.panel).clickable(onClick = onRetry).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = c.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = c.text2, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2)
        Text(t("Retry"), color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The bar above the list while several are chosen: how many, and what to do with them all. Archive, Delete (when the
 * role allows), read or unread, and a star, then Spam and choosing every row in a menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(state: ListState, vm: ListViewModel, mayDelete: Boolean, onTags: () -> Unit, onMove: () -> Unit, onAiSort: (() -> Unit)?, onSnooze: () -> Unit, inSnoozed: Boolean) {
    val c = Dk.colors
    val chosen = state.emails.filter { it.id in state.selected }
    val anyUnread = chosen.any { it.isUnread }
    val allStarred = chosen.isNotEmpty() && chosen.all { it.isFlagged }
    var more by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = c.selected, titleContentColor = c.text, navigationIconContentColor = c.text2, actionIconContentColor = c.text2),
        navigationIcon = { IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, t("Stop choosing")) } },
        title = { Text("${state.selected.size}") },
        actions = {
            IconButton(onClick = { vm.moveSelected(MoveTarget.Archive) }) { Icon(Icons.Outlined.Archive, t("Archive")) }
            if (mayDelete) IconButton(onClick = { vm.moveSelected(MoveTarget.Trash) }) { Icon(Icons.Outlined.Delete, t("Delete")) }
            IconButton(onClick = { vm.markSelected(unread = !anyUnread) }) {
                Icon(if (anyUnread) Icons.Outlined.Drafts else Icons.Outlined.MarkEmailUnread, if (anyUnread) t("Mark read") else t("Mark unread"))
            }
            IconButton(onClick = { vm.starSelected(!allStarred) }) {
                Icon(if (allStarred) Icons.Filled.Flag else Icons.Outlined.Flag, if (allStarred) t("Unflag") else t("Flag"))
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                email.dakiya.android.ui.DkMenu(expanded = more, onDismissRequest = { more = false }) {
                    val item = @Composable { text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit -> email.dakiya.android.ui.DkMenuItem(text, icon, onClick = { more = false; onClick() }) }
                    // Into a folder of their account: one account's mail at a time, as folders are each account's own.
                    if (chosen.map { it.accountId }.distinct().size == 1) item(t("Move to folder"), Icons.AutoMirrored.Outlined.DriveFileMove) { onMove() }
                    item(t("Tags"), Icons.AutoMirrored.Outlined.Label) { onTags() }
                    if (inSnoozed) item(t("Unsnooze"), Icons.Outlined.AlarmOff) { vm.snoozeSelected(null) }
                    else item(t("Snooze"), Icons.Outlined.Schedule) { onSnooze() }
                    val allLater = chosen.isNotEmpty() && chosen.all { it.replyLater }
                    item(if (allLater) t("Done replying later") else t("Reply later"), Icons.AutoMirrored.Outlined.Reply) { vm.laterSelected(!allLater) }
                    // Conversations of one account, seen as one by this reader.
                    if (chosen.size >= 2 && chosen.map { it.accountId }.distinct().size == 1) item(t("Merge into one conversation"), Icons.AutoMirrored.Outlined.MergeType) { vm.mergeSelected() }
                    // Up to 50 at once, as the web asks.
                    if (onAiSort != null && state.selected.size <= 50) item(t("Sort with AI"), Icons.Outlined.AutoAwesome) { onAiSort() }
                    email.dakiya.android.ui.DkMenuDivider()
                    item(t("Mark as spam"), Icons.Outlined.Report) { vm.moveSelected(MoveTarget.Junk) }
                    if (state.selected.size < state.emails.size) item(t("Choose all {size}", "size" to state.emails.size), Icons.Outlined.DoneAll) { vm.selectAll() }
                }
            }
        },
    )
}

@Composable
private fun MailList(state: ListState, accounts: List<Account>, tags: List<email.dakiya.android.api.Tag>, vm: ListViewModel, shown: Any?, swipeRight: SwipeAction, swipeLeft: SwipeAction, onOpen: (EmailSummary) -> Unit, pictureOf: (EmailSummary) -> List<String>, onTop: (Boolean) -> Unit, headings: Boolean = true, drafts: List<email.dakiya.android.api.Draft> = emptyList(), onOpenDraft: ((String) -> Unit)? = null) {
    val selecting = state.selected.isNotEmpty()
    // Another folder, search or section starts at its top. Kept by itself, the scroll would follow a row found in both
    // (a search's results, then the inbox they were in), and the list came back part way down.
    val list = rememberSaveable(shown, saver = androidx.compose.foundation.lazy.LazyListState.Saver) { androidx.compose.foundation.lazy.LazyListState() }
    val atTop by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 40 } }
    LaunchedEffect(atTop) { onTop(atTop) }
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 8 } }
    LaunchedEffect(nearEnd, state.nextBefore) { if (nearEnd) vm.loadMore() }
    val colors = remember(accounts) { accounts.associate { it.id to it.color } }
    val several = accounts.size > 1
    // A heading over the first message of each day, as the web has them; worked out once per page, not per row drawn.
    val days = remember(state.emails, headings) { if (headings) state.emails.map { dayLabel(it.receivedAt) } else emptyList() }

    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        items(drafts, key = { "draft-" + it.id }) { draft -> DraftRow(draft) { onOpenDraft?.invoke(draft.id) } }
        if (drafts.isNotEmpty() && state.emails.isNotEmpty()) item("drafts-end") {
            Text(t("On the mail server"), color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp))
        }
        state.emails.forEachIndexed { i, row ->
            if (headings && (i == 0 || days[i] != days[i - 1])) item("day-" + row.id, contentType = "day") { DayHeading(days[i]) }
            item(row.id, contentType = "row") {
                // While choosing, a swipe would act on one row behind the others' backs: swipes wait until choosing ends.
                SwipeRow(right = if (selecting) SwipeAction.Nothing else swipeRight, left = if (selecting) SwipeAction.Nothing else swipeLeft, onAct = { action -> if (action == SwipeAction.ReplyLater) vm.toggleLater(row) else vm.move(row, if (action == SwipeAction.Archive) MoveTarget.Archive else MoveTarget.Trash) }) {
                    MailRow(
                        vm.api, row, tags, pictureOf(row), if (several) parseColor(colors[row.accountId]) else null,
                        selected = row.id in state.selected,
                        onClick = { if (selecting) vm.toggleSelected(row) else onOpen(row) },
                        onSelect = { vm.toggleSelected(row) },
                    )
                }
            }
        }
        if (state.loadingMore) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Dk.colors.text3) } }
        if (!state.loadingMore && state.nextBefore == null) item("list-end") { ListEnd(state, vm) }
        item { Spacer(Modifier.height(88.dp)) }
    }
}


/**
 * What follows the last row, as on the web: at the end of a folder whose mail server holds older mail, a way to bring
 * it in; at the end of a search, a way to have the mail servers search whole messages and older mail, then what they found.
 */
@Composable
private fun ListEnd(state: ListState, vm: ListViewModel) {
    val c = Dk.colors
    val searched = vm.query
    if (searched == null && !state.olderOnServer) return
    if (searched != null && state.searchedOffline) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (searched == null) {
            TextButton(onClick = { vm.loadOlder() }, enabled = !state.loadingOlder, contentPadding = PaddingValues(0.dp)) {
                Text(if (state.loadingOlder) t("Loading from the mail server") else t("Load older messages from the mail server"), color = c.text2)
            }
            state.olderError?.let { Text(it, color = c.text2, fontSize = 13.sp) }
        } else {
            val found = state.serverFound
            if (found != null) {
                Text(
                    if (found.more == 0) t("The mail servers found nothing more.") else tn(found.more, "{n} more found by the mail servers, in whole messages and older mail.", "{n} more found by the mail servers, in whole messages and older mail."),
                    color = c.text3, fontSize = 13.sp,
                )
                found.problems.forEach { problem ->
                    Text(t("{address} could not be searched: {reason}", "address" to problem.address, "reason" to email.dakiya.android.i18n.serverText(problem.reason)), color = c.text2, fontSize = 13.sp)
                }
            } else {
                Text(t("This search covered the subject, people and first line of the mail loaded so far."), color = c.text3, fontSize = 13.sp)
                TextButton(onClick = { vm.searchServers() }, enabled = !state.searchingServers, contentPadding = PaddingValues(0.dp)) {
                    Text(if (state.searchingServers) t("Searching the mail servers") else t("Search whole messages and older mail"), color = c.text2)
                }
            }
            state.serverError?.let { Text(it, color = c.text2, fontSize = 13.sp) }
        }
    }
}

/** Names the search shown, to keep it in the menu; what the server says if it cannot (50 already kept) shows here. */
@Composable
private fun KeepSearchDialog(query: String, onKeep: suspend (String) -> Unit, onDone: () -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by remember { mutableStateOf(query.take(80)) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel,
        title = { Text(t("Keep this search")) },
        text = {
            Column {
                Text(query, color = c.text3, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(name, { name = it.take(80); problem = null }, singleLine = true, label = { Text(t("Name for this search")) }, modifier = Modifier.fillMaxWidth())
                problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { onKeep(name.trim()) }
                        .onSuccess { onDone() }
                        .onFailure { problem = it.message ?: t("Cannot reach the Dakiya server."); busy = false }
                }
            }) { Text(t("Keep")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel")) } },
    )
}

/** The day the messages under it came, in the quiet small type of the web's list. */
@Composable
private fun DayHeading(label: String) {
    Text(label, color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 6.dp).semantics { heading() })
}

/**
 * One message in the list. Unread mail has a bar of the accent colour at its edge and bold words; the account it came
 * to is a thin ring in its colour around the sender's picture, so a dot always means unread. A star shows only on starred mail.
 * A long press, or a tap on the picture, chooses it among several; chosen, the picture is a tick.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MailRow(api: email.dakiya.android.api.DakiyaApi, row: EmailSummary, tags: List<email.dakiya.android.api.Tag>, pictures: List<String>, accountColor: Color?, selected: Boolean, onClick: () -> Unit, onSelect: () -> Unit) {
    val c = Dk.colors
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val sender = when {
        row.conversation != null && row.conversation.senders.size > 1 -> row.conversation.senders.joinToString(", ")
        else -> row.from.firstOrNull()?.shown ?: t("(no sender)")
    }
    val weight = if (row.isUnread) FontWeight.SemiBold else FontWeight.Normal
    // Snoozed, the row says when it comes back rather than when it came.
    val time = remember(row.receivedAt, row.snoozedUntil) { shortTime(row.snoozedUntil ?: row.receivedAt) }
    val preview = remember(row.preview) { cleanPreview(row.preview) }
    val accent = c.accent
    Row(
        Modifier.fillMaxWidth().background(if (selected) c.selected else c.bg)
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = if (selected) t("Unchoose") else t("Choose"),
                onLongClick = { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onSelect() },
            )
            .semantics { this.selected = selected }
            .drawBehind {
                if (row.isUnread) drawRoundRect(accent, topLeft = Offset(0f, 14.dp.toPx()), size = Size(3.dp.toPx(), size.height - 28.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
            }
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.clip(CircleShape).clickable(onClickLabel = if (selected) t("Unchoose") else t("Choose"), onClick = onSelect)) {
            if (selected) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, tint = c.bg, modifier = Modifier.size(22.dp))
                }
            } else SenderPicture(api, row, pictures, accountColor)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        append(sender)
                        row.conversation?.takeIf { it.count > 1 }?.let { withStyle(SpanStyle(color = c.text3, fontWeight = FontWeight.Normal, fontSize = 13.sp)) { append("  ${it.count}") } }
                    },
                    color = c.text, fontWeight = weight, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                if (row.mentionsMe) Icon(Icons.Filled.AlternateEmail, t("Mentions you"), tint = c.accentText, modifier = Modifier.padding(end = 4.dp).size(14.dp))
                if (row.replyLater) Icon(Icons.AutoMirrored.Filled.Reply, t("On Reply later"), tint = c.text3, modifier = Modifier.padding(end = 4.dp).size(15.dp))
                if (row.snoozedUntil != null || row.backFromSnooze) Icon(Icons.Filled.Schedule, if (row.snoozedUntil != null) t("Snoozed until") else t("Back from snooze"), tint = c.text3, modifier = Modifier.padding(end = 4.dp).size(14.dp))
                if (row.isFlagged) Icon(Icons.Filled.Flag, t("Flagged"), tint = c.flag, modifier = Modifier.padding(end = 4.dp).size(15.dp))
                Text(time, color = if (row.isUnread) c.accentText else c.text3, fontSize = 12.sp, fontWeight = if (row.isUnread) FontWeight.Medium else FontWeight.Normal)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.isImportant) Text("! ", color = c.important, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(row.subject.ifBlank { t("(no subject)") }, color = if (row.isUnread) c.text else c.text2, fontWeight = weight, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (row.tags.isNotEmpty()) email.dakiya.android.ui.TagChips(row.tags, tags, max = 2, modifier = Modifier.padding(start = 6.dp))
                if (row.hasAttachment) Icon(Icons.Filled.Attachment, t("Has attachments"), tint = c.text3, modifier = Modifier.padding(start = 4.dp).size(16.dp))
            }
            if (preview.isNotEmpty()) Text(preview, color = c.text3, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A draft kept by Dakiya: who it is to, its subject and first words, and when it was last saved; a scheduled or failed send says so. */
@Composable
private fun DraftRow(draft: email.dakiya.android.api.Draft, onClick: () -> Unit) {
    val c = Dk.colors
    // A scheduled one says when it goes.
    val time = remember(draft.updatedAt, draft.sendAt) { runCatching { draft.sendAt?.let { email.dakiya.android.ui.dayAndTime(it) } ?: shortTime(draft.updatedAt) }.getOrDefault("") }
    val words = remember(draft.text) { draft.text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(">") }.joinToString(" ").take(200) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.selected), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Edit, null, tint = c.text2, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = c.important)) { append(if (draft.sendAt != null) t("Scheduled  ") else t("Draft  ")) }
                        append(draft.to.ifBlank { t("(no recipients)") })
                    },
                    color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (draft.attachments.isNotEmpty()) Icon(Icons.Filled.Attachment, t("Has attachments"), tint = c.text3, modifier = Modifier.padding(horizontal = 4.dp).size(16.dp))
                Text(time, color = c.text3, fontSize = 12.sp)
            }
            Text(draft.subject.ifBlank { t("(no subject)") }, color = c.text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val note = draft.sendError?.let { t("Not sent: {it}", "it" to serverText(it)) } ?: words
            if (note.isNotEmpty()) Text(note, color = if (draft.sendError != null) c.important else c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The sender's photo or brand logo, else their initials on a faint tint of their own; the account's colour as a badge. */
@Composable
private fun SenderPicture(api: email.dakiya.android.api.DakiyaApi, row: EmailSummary, pictures: List<String>, accountColor: Color?) {
    val c = Dk.colors
    val name = row.from.firstOrNull()?.shown ?: "?"
    // Whose account it is: a thin ring in its colour around the picture, a little apart, as the web has it. A ring,
    // not a badge, so nothing is cut out of the picture, and a see-through logo has nothing floating beside it.
    val inner = if (accountColor != null) 34.dp else 40.dp
    Box(
        Modifier.size(40.dp).then(if (accountColor != null) Modifier.border(1.5.dp, accountColor, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (pictures.isNotEmpty()) email.dakiya.android.ui.Avatar(api, name, pictures, size = inner)
        else {
            val dark = c.bg.luminance() < 0.5f
            val hue = remember(row.from.firstOrNull()?.address, name) { nameHue(row.from.firstOrNull()?.address ?: name) }
            val ink = Color.hsl(hue, 0.35f, if (dark) 0.72f else 0.36f)
            val letters = remember(name) { initials(name) }
            Box(Modifier.size(inner).clip(CircleShape).background(ink.copy(alpha = if (dark) 0.16f else 0.14f)), contentAlignment = Alignment.Center) {
                Text(letters, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** An account's colour as the web keeps it: `#rrggbb`. Anything else is left to the theme. */
fun parseColor(css: String?): Color? {
    val hex = css?.trim()?.removePrefix("#") ?: return null
    if (hex.length != 6) return null
    return hex.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
}

/** The inbox's sections, one shown at a time: ordinary mail first, then what machines send. */
@Composable
private fun SectionChips(vm: ListViewModel, sections: Boolean, screener: Boolean) {
    val c = Dk.colors
    val shown by vm.section.collectAsState()
    val offered = (if (sections) listOf("primary" to t("Primary"), "newsletter" to t("Newsletters"), "receipt" to t("Receipts"), "notification" to t("Notifications")) else listOf("primary" to t("Primary"))) +
        (if (screener) listOf("screener" to t("Screener")) else emptyList())
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in offered) {
            androidx.compose.material3.FilterChip(
                selected = shown == id, onClick = { vm.showSection(id) }, label = { Text(label) },
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = c.selected, selectedLabelColor = c.text, labelColor = c.text2),
            )
        }
    }
}
