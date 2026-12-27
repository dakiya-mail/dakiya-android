package email.dakiya.android.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.data.ListCache
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.api.EmailListResponse
import email.dakiya.android.api.ServerSearchProblem
import email.dakiya.android.api.UnreachableException
import email.dakiya.android.data.parseOfflineQuery

/** Where the list is: one of the views across every account, or one folder. */
sealed interface Place {
    data class View(val view: String, val accountId: String? = null) : Place
    data class Folder(val mailboxId: String, val accountId: String) : Place
    /** The mail with one tag, in every account and folder but Trash and Spam. */
    data class Tagged(val keyword: String, val accountId: String? = null) : Place

    companion object {
        val Inbox = View("inbox")
    }
}

data class ListState(
    val emails: List<EmailSummary> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val nextBefore: String? = null,
    val error: String? = null,
    /** Why the newest could not be loaded, while mail as last loaded is shown: a bar above the list, not the whole screen. */
    val stale: String? = null,
    /** A short note, such as an error after an action. */
    val notice: String? = null,
    /** A move waiting for its Undo bar to go. */
    val pending: PendingMove? = null,
    /** Rows chosen together, by id, for one action on them all. Empty when not choosing. */
    val selected: Set<String> = emptySet(),
    /** At the end of a folder's loaded mail: the mail server holds older messages of it. */
    val olderOnServer: Boolean = false,
    val loadingOlder: Boolean = false,
    /** Why the older messages could not be loaded. */
    val olderError: String? = null,
    /** What the mail servers found for the search shown, once asked; null until then. */
    val serverFound: ServerFound? = null,
    val searchingServers: Boolean = false,
    val serverError: String? = null,
    /** The search shown looked through the phone's kept mail only, Dakiya being out of reach. */
    val searchedOffline: Boolean = false,
)

/** What the mail servers found for a search beyond the mail loaded: how many more, and the accounts they could not search. */
data class ServerFound(val more: Int, val problems: List<ServerSearchProblem>)

data class PendingMove(val row: EmailSummary, val to: MoveTarget, val index: Int) {
    val label: String get() = when (to) { MoveTarget.Archive -> t("Archived"); MoveTarget.Trash -> t("Deleted"); MoveTarget.Junk -> t("Marked as spam"); MoveTarget.Inbox -> t("Moved to Inbox") }
}

/** Said above a search made with no connection: what it looked through. */
const val OFFLINE_SEARCH = "No connection: only mail kept on this phone was searched (Settings, Reading offline)."

/** Said when something is done while Dakiya cannot be reached. */
const val WAITING = "Offline: done here, and on the server once Dakiya can be reached."

class ListViewModel(val api: DakiyaApi, private val mail: MailStore, private val cache: ListCache? = null) : ViewModel() {
    private val _state = MutableStateFlow(ListState())
    val state: StateFlow<ListState> = _state.asStateFlow()

    var place: Place = Place.Inbox
        private set
    private val _placeFlow = MutableStateFlow<Place>(Place.Inbox)
    /** Where the list is, for the title and the menu. */
    val placeFlow: StateFlow<Place> = _placeFlow.asStateFlow()
    var query: String? = null
        private set(value) {
            field = value
            _queryFlow.value = value
        }
    private val _queryFlow = MutableStateFlow<String?>(null)
    /** The search the list shows, if any: the menu marks a kept search that is running. */
    val queryFlow: StateFlow<String?> = _queryFlow.asStateFlow()
    private var loadJob: Job? = null

    /** The inbox split into sections (Primary, Newsletters, Receipts, Notifications); off unless chosen. */
    private var sectionsOn = false
    private val _section = MutableStateFlow("primary")
    /** The inbox's section shown, while sections are on. */
    val section: StateFlow<String> = _section.asStateFlow()

    /** The section the list asks for: only in the inbox, and not while searching. */
    private fun sectionAsked(): String? = if ((sectionsOn || screenerOn) && query == null && (place as? Place.View)?.view == "inbox") _section.value else null

    /** First-time senders kept under Screener, apart from the rest of the inbox, until let in. */
    private var screenerOn = false

    /** Whether the list shows the Screener: first-time senders' mail, to let in or block. */
    val inScreener: Boolean get() = sectionAsked() == "screener"

    fun useSections(on: Boolean, screener: Boolean = false) {
        if (on == sectionsOn && screener == screenerOn) return
        commitPending()
        sectionsOn = on
        screenerOn = screener
        // A section no longer offered goes back to Primary.
        if (!on && _section.value != "screener" || !screener && _section.value == "screener") _section.value = "primary"
        _state.value = ListState()
        reload(quiet = false)
    }

    fun showSection(section: String) {
        if (section == _section.value) return
        commitPending()
        _section.value = section
        _state.value = ListState()
        reload(quiet = false)
    }

    init {
        viewModelScope.launch {
            mail.changes.collect { event ->
                // Anything that can change what the list holds: reload the first page quietly.
                if (event.type in setOf("synced", "new_mail", "snooze_over", "reconnected", "local", "team")) reload(quiet = true)
            }
        }
    }

    private val _askedSearch = MutableStateFlow<String?>(null)
    /** A search asked for from elsewhere in the app (a person's card), for the list to show in its search box. */
    val askedSearch: StateFlow<String?> = _askedSearch.asStateFlow()

    /** Searches the place shown for some words, as if they had been typed in the search box. */
    fun searchFor(text: String) {
        _askedSearch.value = text
        show(place, text)
    }

    /** Once the search box shows it. */
    fun searchShown() {
        _askedSearch.value = null
    }

    fun show(place: Place, query: String? = null) {
        if (place == this.place && query == this.query && _state.value.emails.isNotEmpty()) return
        commitPending()
        this.place = place
        _placeFlow.value = place
        this.query = query?.takeIf { it.isNotBlank() }
        // What the mail servers found belongs to the search it was asked for; it stays only while the list reloads.
        found = null
        _state.value = ListState()
        // The list as last seen shows at once, while the newest is fetched (searches are not kept).
        val key = cacheKey()
        if (key != null && cache != null) {
            viewModelScope.launch {
                val kept = cache.read(key) ?: return@launch
                // Shown whenever the list is still empty, even if the load failed first (Wi-Fi not back yet after unlocking):
                // the failure then becomes the bar above the list.
                _state.update { st ->
                    if (st.emails.isEmpty() && cacheKey() == key) st.copy(emails = visible(kept.emails), nextBefore = kept.nextBefore, loading = false, stale = st.stale ?: st.error, error = null) else st
                }
            }
        }
        reload(quiet = false)
    }

    /** Where this list's first page is kept on the phone; none for a search. */
    private fun cacheKey(): String? = if (query != null) null else when (val p = place) {
        is Place.View -> "view:${p.view}" + (p.accountId?.let { ":$it" } ?: "") + (sectionAsked()?.let { "#$it" } ?: "")
        is Place.Folder -> "folder:${p.mailboxId}"
        is Place.Tagged -> "tag:${p.keyword}" + (p.accountId?.let { ":$it" } ?: "")
    }

    /**
     * A page of the list. A search Dakiya cannot be reached for looks through the mail kept on the phone instead: one
     * page, newest first, said so above it.
     */
    private suspend fun page(before: String?): EmailListResponse = try {
        serverPage(before)
    } catch (e: UnreachableException) {
        val q = query
        val kept = mail.kept
        if (q == null || kept == null) throw e
        if (before != null) EmailListResponse(emptyList())
        else {
            val tags = mail.tags.value
            val found = kept.search(parseOfflineQuery(q), place.accountId) { name -> tags.firstOrNull { it.name.equals(name, ignoreCase = true) }?.keyword ?: name.replace(' ', '_') }
            searchedOffline = true
            EmailListResponse(found)
        }
    }

    /** Whether the search on screen looked through the phone's kept mail only, Dakiya being out of reach. */
    private var searchedOffline = false

    private suspend fun serverPage(before: String?) = when (val p = place) {
        is Place.View -> api.emails(p.view, accountId = p.accountId, before = before, query = query, section = sectionAsked(), screener = screenerOn && sectionAsked() != null)
        is Place.Folder -> if (query != null) api.emails("inbox", accountId = p.accountId, before = before, query = query) else api.emails("mailbox", mailboxId = p.mailboxId, before = before)
        is Place.Tagged -> api.emails("tag", accountId = p.accountId, before = before, query = query, tag = p.keyword)
    }

    /** A quiet reload asked for while one is running: done once more when that one ends, not by cutting it off. */
    private var again = false

    fun reload(quiet: Boolean = false, pulled: Boolean = false) {
        // The server says something changed, often for several accounts at once: let the running load finish, then
        // load once more. Only a load the person asked for (or a new folder) replaces the running one.
        if (quiet && !pulled && loadJob?.isActive == true) {
            again = true
            return
        }
        loadJob?.cancel()
        again = false
        if (pulled) _state.update { it.copy(refreshing = true) }
        loadJob = viewModelScope.launch {
            try {
                val key = cacheKey()
                searchedOffline = false
                val first = page(null)
                val note = if (searchedOffline) OFFLINE_SEARCH else null
                _state.update { st -> st.copy(emails = withFound(visible(first.emails)).filter { it.id != st.pending?.row?.id }, nextBefore = first.nextBefore, olderOnServer = first.olderOnServer, loading = false, refreshing = false, error = null, stale = note, searchedOffline = searchedOffline) }
                if (key != null && key == cacheKey()) cache?.write(key, first)
                // The newest few are fetched ahead, so opening one is instant; on Wi-Fi, more are kept for reading offline.
                mail.prefetch(first.emails.take(6).map { it.id })
                mail.keepForOffline(first.emails.take(30).map { it.id })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: t("Could not load mail.")
                // Mail the phone already has is never hidden behind the error: the copy as last loaded, if not shown yet.
                val key = cacheKey()
                val kept = if (_state.value.emails.isEmpty() && key != null) cache?.read(key) else null
                _state.update { st ->
                    when {
                        kept != null && st.emails.isEmpty() && cacheKey() == key -> st.copy(emails = visible(kept.emails), nextBefore = kept.nextBefore, loading = false, refreshing = false, stale = message)
                        // Nothing to show at all: the error takes the screen.
                        st.emails.isEmpty() -> st.copy(loading = false, refreshing = false, error = message)
                        // Mail is shown: it stays, with the bar above it saying why it may not be the newest.
                        else -> st.copy(loading = false, refreshing = false, stale = message)
                    }
                }
            }
            if (again) {
                // This load is finished: it steps aside, so the one more is started rather than queued behind it.
                again = false
                loadJob = null
                reload(quiet = true)
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        val before = s.nextBefore ?: return
        if (s.loadingMore || s.loading) return
        val requestedPlace = place
        val requestedQuery = query
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val next = page(before)
                if (place != requestedPlace || query != requestedQuery) return@launch
                _state.update { st ->
                    val known = st.emails.mapTo(HashSet()) { it.id }
                    st.copy(emails = st.emails + visible(next.emails).filter { it.id !in known }, nextBefore = next.nextBefore, olderOnServer = next.olderOnServer, loadingMore = false)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (place == requestedPlace && query == requestedQuery) _state.update { it.copy(loadingMore = false) }
                throw e
            } catch (e: Exception) {
                if (place == requestedPlace && query == requestedQuery) _state.update { it.copy(loadingMore = false, notice = e.message) }
            }
        }
    }

    /**
     * Brings in the next older messages of the folder shown (or of that kind of folder in every account) from the mail
     * servers, then shows the list again down to them.
     */
    fun loadOlder() {
        val s = _state.value
        if (s.loadingOlder || query != null) return
        val (view, accountId, mailboxId) = when (val p = place) {
            is Place.View -> Triple(p.view, p.accountId, null)
            is Place.Folder -> Triple("mailbox", p.accountId, p.mailboxId)
            is Place.Tagged -> return
        }
        val requested = place
        val had = s.emails.size
        _state.update { it.copy(loadingOlder = true, olderError = null) }
        viewModelScope.launch {
            try {
                val got = api.loadOlder(view, accountId, mailboxId)
                if (place != requested || query != null) return@launch
                // The pages are fetched again from the top down past where the list ended, so the older mail follows on.
                val rows = ArrayList<EmailSummary>()
                var before: String? = null
                var last: EmailListResponse
                var pages = 0
                do {
                    last = serverPage(before)
                    val known = rows.mapTo(HashSet()) { it.id }
                    rows += visible(last.emails).filter { it.id !in known }
                    before = last.nextBefore
                    pages++
                } while (before != null && rows.size < had + got.loaded && pages < 40)
                if (place != requested || query != null) return@launch
                _state.update {
                    it.copy(
                        emails = rows, nextBefore = last.nextBefore, olderOnServer = last.olderOnServer, loadingOlder = false,
                        notice = if (got.loaded == 0) t("There was nothing older to load.") else tn(got.loaded, "Loaded {n} older message.", "Loaded {n} older messages."),
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (place == requested) _state.update { it.copy(loadingOlder = false, olderError = e.message ?: t("Could not load mail.")) }
            }
        }
    }

    /** What the mail servers found for a search, kept by the search and account it was for, to stay in the list as it reloads. */
    private var found: Triple<String, String?, List<EmailSummary>>? = null

    /** The rows of a search, with what the mail servers found for it added in their place by date. */
    private fun withFound(rows: List<EmailSummary>): List<EmailSummary> {
        val (q, account, extra) = found ?: return rows
        if (q != query || account != place.accountId) return rows
        val have = rows.mapTo(HashSet()) { it.id }
        val more = extra.filter { it.id !in have }
        return if (more.isEmpty()) rows else (rows + more).sortedByDescending { it.receivedAt }
    }

    /**
     * Has the mail servers search for what is shown, through whole messages and mail not loaded yet. What they find
     * beyond the list is added to it, newest first.
     */
    fun searchServers() {
        val q = query ?: return
        if (_state.value.searchingServers) return
        val account = place.accountId
        _state.update { it.copy(searchingServers = true, serverError = null) }
        viewModelScope.launch {
            try {
                val result = api.searchServers(q, account)
                if (query != q || place.accountId != account) return@launch
                found = Triple(q, account, visible(result.emails))
                _state.update { st ->
                    val have = st.emails.mapTo(HashSet()) { it.id }
                    val more = found!!.third.count { it.id !in have }
                    st.copy(emails = withFound(st.emails), searchingServers = false, serverFound = ServerFound(more, result.problems))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (query == q) _state.update { it.copy(searchingServers = false, serverError = e.message ?: t("Could not load mail.")) }
            }
        }
    }

    /** Shows the row as read or unread at once, then tells the server; puts it back if the server refuses. */
    fun setUnread(row: EmailSummary, unread: Boolean) {
        replace(row.id) { it.copy(isUnread = unread) }
        viewModelScope.launch {
            try {
                val now = row.ids.map { mail.actions.setFlags(it, unread = unread) }.all { it }
                if (!now) _state.update { it.copy(notice = WAITING) }
            } catch (e: Exception) {
                replace(row.id) { it.copy(isUnread = row.isUnread) }
                _state.update { it.copy(notice = e.message) }
            }
        }
    }

    fun setFlagged(row: EmailSummary, flagged: Boolean) {
        replace(row.id) { it.copy(isFlagged = flagged) }
        viewModelScope.launch {
            try {
                // A conversation's flag goes on its newest message, as the web app does.
                if (!mail.actions.setFlags(row.id, flagged = flagged)) _state.update { it.copy(notice = WAITING) }
            } catch (e: Exception) {
                replace(row.id) { it.copy(isFlagged = row.isFlagged) }
                _state.update { it.copy(notice = e.message) }
            }
        }
    }

    /**
     * Takes the row out of the list at once; the move itself waits for the Undo bar to go ([commit]), so Undo only has
     * to put the row back ([undo]). A move made while another waits sends the waiting one first.
     */
    fun move(row: EmailSummary, to: MoveTarget) {
        _state.value.pending?.let { commit(it) }
        val index = _state.value.emails.indexOfFirst { it.id == row.id }
        if (index < 0) return
        _state.update { st -> st.copy(emails = st.emails.filter { it.id != row.id }, pending = PendingMove(row, to, index)) }
    }

    fun undo(pending: PendingMove) {
        if (_state.value.pending != pending) return
        _state.update { st ->
            val list = st.emails.toMutableList().apply { add(pending.index.coerceAtMost(size), pending.row) }
            st.copy(emails = list, pending = null)
        }
    }

    /** The list is about to show something else, and its Undo bar goes with it: the move waiting on it is made now. */
    private fun commitPending() = _state.value.pending?.let { commit(it) }

    fun commit(pending: PendingMove) {
        if (_state.value.pending != pending) return
        _state.update { it.copy(pending = null) }
        val from = cacheKey()
        viewModelScope.launch {
            try {
                val now = pending.row.ids.map { mail.actions.move(it, pending.to) }.all { it }
                if (now) mail.changed(pending.row.accountId) else _state.update { it.copy(notice = WAITING) }
            } catch (e: Exception) {
                // Not moved after all: it comes back, where it was.
                if (cacheKey() != from) _state.update { it.copy(notice = e.message) }
                else _state.update { st -> st.copy(emails = st.emails.toMutableList().apply { add(pending.index.coerceAtMost(size), pending.row) }, notice = e.message) }
            }
        }
    }

    // ---- Choosing several at once ----

    /** Adds a row to those chosen, or takes it out; the first one chosen starts choosing. */
    fun toggleSelected(row: EmailSummary) =
        _state.update { st -> st.copy(selected = if (row.id in st.selected) st.selected - row.id else st.selected + row.id) }

    fun selectAll() = _state.update { st -> st.copy(selected = st.emails.map { it.id }.toSet()) }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    private fun chosen(): List<EmailSummary> = _state.value.let { st -> st.emails.filter { it.id in st.selected } }

    /**
     * Moves every chosen row (a conversation, all of its messages): out of the list at once, then on the server, or
     * waiting on the phone while Dakiya is out of reach. Put back if the server refuses.
     */
    /** Moves every chosen row into one of its account's folders, at once in the list and then on the server. Not offline. */
    fun moveSelectedToFolder(mailboxId: String, name: String) {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.filter { it.id !in ids }, selected = emptySet()) }
        viewModelScope.launch {
            try {
                api.moveToFolder(rows.flatMap { it.ids }, mailboxId)
                _state.update { it.copy(notice = t("Moved {size} to {name}", "size" to rows.size, "name" to name)) }
                rows.map { it.accountId }.distinct().forEach { mail.changed(it) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message ?: t("They could not be moved.")) }
                reload(quiet = true)
            }
        }
    }

    fun moveSelected(to: MoveTarget) {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.filter { it.id !in ids }, selected = emptySet()) }
        viewModelScope.launch {
            try {
                val now = rows.flatMap { it.ids }.map { mail.actions.move(it, to) }.all { it }
                val done = "${PendingMove(rows.first(), to, 0).label} ${rows.size}"
                _state.update { it.copy(notice = if (now) done else WAITING) }
                if (now) rows.map { it.accountId }.distinct().forEach { mail.changed(it) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /** Marks every chosen row read or unread, shown at once. */
    fun markSelected(unread: Boolean) {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.map { if (it.id in ids) it.copy(isUnread = unread) else it }, selected = emptySet()) }
        viewModelScope.launch {
            try {
                if (!rows.flatMap { it.ids }.map { mail.actions.setFlags(it, unread = unread) }.all { it }) _state.update { it.copy(notice = WAITING) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /** Stars every chosen row, or takes the star off; a conversation's star is on its newest message, as the web has it. */
    fun starSelected(flagged: Boolean) {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.map { if (it.id in ids) it.copy(isFlagged = flagged) else it }, selected = emptySet()) }
        viewModelScope.launch {
            try {
                if (!rows.map { mail.actions.setFlags(it.id, flagged = flagged) }.all { it }) _state.update { it.copy(notice = WAITING) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /**
     * Puts tags on every chosen row (all of a conversation's messages) and takes others off, shown at once. They stay
     * chosen, to tag them again or act on them. Out of reach, it waits on the phone and is made once Dakiya can be reached.
     */
    fun tagSelected(add: List<String>, remove: List<String>) {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.map { if (it.id in ids) it.copy(tags = ((it.tags + add).distinct() - remove.toSet()).sorted()) else it }) }
        viewModelScope.launch {
            try {
                if (!mail.actions.tag(rows.flatMap { it.ids }, add, remove)) _state.update { it.copy(notice = WAITING) }
                // A row tagged away from the tag's own list leaves it.
                else if ((place as? Place.Tagged)?.keyword in remove) reload(quiet = true)
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /**
     * Snoozes every chosen row (all of a conversation's messages) until [until] (an ISO time; [label] says it), out of
     * the list at once; or, with null, brings snoozed ones back, out of the Snoozed list. Offline, it waits on the phone.
     */
    fun snoozeSelected(until: String?, label: String = "") {
        val rows = chosen().ifEmpty { return }
        val ids = rows.map { it.id }.toSet()
        _state.update { st -> st.copy(emails = st.emails.filter { it.id !in ids }, selected = emptySet()) }
        viewModelScope.launch {
            try {
                val now = mail.actions.snooze(rows.flatMap { it.ids }, until)
                val done = if (until == null) t("Brought back {size}", "size" to rows.size) else t("Snoozed {size} until {label}", "size" to rows.size, "label" to label)
                _state.update { it.copy(notice = if (now) done else WAITING) }
                if (now) rows.map { it.accountId }.distinct().forEach { mail.changed(it) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /** Puts every chosen row on the pile to reply to later, or takes them off (and out of the pile's own list). */
    fun laterSelected(later: Boolean) {
        val rows = chosen().ifEmpty { return }
        setLater(rows, later)
        _state.update { it.copy(selected = emptySet()) }
    }

    /** Merges the chosen conversations (of one account) into one, for this reader only. */
    fun mergeSelected() {
        val rows = chosen().takeIf { it.size >= 2 } ?: return
        _state.update { it.copy(selected = emptySet()) }
        viewModelScope.launch {
            try {
                api.merge(rows.map { it.id })
                _state.update { it.copy(notice = t("Merged into one conversation. Only you see them together; open it to separate them again.")) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
            }
            reload(quiet = true)
        }
    }

    /** A swipe set to Reply later: on the pile, or off it if it was on. */
    fun toggleLater(row: EmailSummary) = setLater(listOf(row), !row.replyLater)

    private fun inLaterView() = (place as? Place.View)?.view == "later" && query == null

    private fun setLater(rows: List<EmailSummary>, later: Boolean) {
        val ids = rows.map { it.id }.toSet()
        _state.update { st ->
            st.copy(emails = if (!later && inLaterView()) st.emails.filter { it.id !in ids } else st.emails.map { if (it.id in ids) it.copy(replyLater = later) else it })
        }
        viewModelScope.launch {
            try {
                val now = mail.actions.replyLater(rows.flatMap { it.ids }, later)
                val done = if (later) t("Added {size} to Reply later", "size" to rows.size) else t("Taken {size} off Reply later", "size" to rows.size)
                _state.update { it.copy(notice = if (now) done else WAITING) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = e.message) }
                reload(quiet = true)
            }
        }
    }

    /** The message was opened elsewhere in the app: show it read here too. */
    fun markedRead(id: String) = _state.update { st -> st.copy(emails = st.emails.map { if (id in it.ids) it.copy(isUnread = false) else it }) }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    /** No load running or waiting to run again; for tests. */
    internal fun loadingDone() = loadJob?.isActive != true && !again

    /** Leaving the screen sends a waiting move rather than dropping it. */
    override fun onCleared() {
        _state.value.pending?.let { p -> kotlinx.coroutines.GlobalScope.launch { runCatching { p.row.ids.forEach { mail.actions.move(it, p.to) } } } }
    }

    /** A list without what was moved while Dakiya could not be reached: it is gone from here already, though not yet on the server. */
    private fun visible(emails: List<EmailSummary>): List<EmailSummary> {
        val away = mail.actions.movedAway()
        return if (away.isEmpty()) emails else emails.filter { row -> row.ids.none { it in away } }
    }

    private fun replace(id: String, change: (EmailSummary) -> EmailSummary) =
        _state.update { st -> st.copy(emails = st.emails.map { if (it.id == id) change(it) else it }) }
}
