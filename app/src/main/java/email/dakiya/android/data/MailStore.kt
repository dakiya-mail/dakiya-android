package email.dakiya.android.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import email.dakiya.android.api.Account
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.Identity
import email.dakiya.android.api.Mailbox
import email.dakiya.android.api.ServerEvent
import email.dakiya.android.api.Draft
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.EmailDetailResponse
import email.dakiya.android.api.SavedSearch
import email.dakiya.android.api.Tag
import email.dakiya.android.api.UnreachableException

/**
 * What every screen shares: the accounts, their folders and sending addresses, and the server's live updates.
 * Lists of mail belong to their own screens; they listen to [changes] to know when to reload.
 */
class MailStore(
    val api: DakiyaApi,
    /** Messages kept on the phone for reading offline; none in tests. */
    val kept: MessageCache? = null,
    /** Whether to fetch ahead for offline now: reading offline is on, and the connection is one it may use. */
    private val fetchAhead: () -> Boolean = { false },
    /** Whether reading offline is on at all; off, nothing is kept. */
    private val keeping: () -> Boolean = { true },
    /** Archiving, deleting, marking and sending: at once, or waiting on the phone while Dakiya is out of reach. */
    val actions: ActionQueue = ActionQueue(api, null, owner = { null }),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()
    private val _mailboxes = MutableStateFlow<List<Mailbox>>(emptyList())
    val mailboxes: StateFlow<List<Mailbox>> = _mailboxes.asStateFlow()
    private val _identities = MutableStateFlow<List<Identity>>(emptyList())
    val identities: StateFlow<List<Identity>> = _identities.asStateFlow()
    private val _tags = MutableStateFlow<List<Tag>>(emptyList())
    /** The person's tags, by name. */
    val tags: StateFlow<List<Tag>> = _tags.asStateFlow()
    private val _searches = MutableStateFlow<List<SavedSearch>>(emptyList())
    /** The searches the person kept, as the server orders them (by name). */
    val searches: StateFlow<List<SavedSearch>> = _searches.asStateFlow()

    /** Something changed on the server: a sync finished, mail arrived, a message was acted on here. */
    private val _changes = MutableSharedFlow<ServerEvent>(extraBufferCapacity = 16)
    val changes: SharedFlow<ServerEvent> = _changes.asSharedFlow()

    /** The session ended on the server (signed out elsewhere, or expired). */
    private val _signedOut = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val signedOut: SharedFlow<Unit> = _signedOut.asSharedFlow()

    /** Whether the live updates are connected, for a quiet "offline" mark. */
    private val _live = MutableStateFlow(false)
    val live: StateFlow<Boolean> = _live.asStateFlow()

    private var listening: Job? = null

    private var refreshing: kotlinx.coroutines.Deferred<Unit>? = null

    private val _drafts = MutableStateFlow<List<Draft>>(emptyList())
    /**
     * The person's drafts, newest first, as the web has them: those on the server, with any saved here while Dakiya was
     * out of reach in their newest form.
     */
    val drafts: StateFlow<List<Draft>> = _drafts.asStateFlow()
    private var serverDrafts: List<Draft> = emptyList()

    /** Fetches the drafts again; out of reach, the last list stays, with what waits on the phone. */
    suspend fun refreshDrafts() {
        runCatching { api.drafts() }.onSuccess { serverDrafts = it }
        showDrafts()
    }

    /** The drafts list with what waits on the phone laid over it: a draft saved or discarded here shows so at once. */
    fun showDrafts() {
        val waiting = actions.waiting.value
        val discarded = waiting.filterIsInstance<WaitingAction.DeleteDraft>().map { it.id }.toSet()
        val local = actions.waitingDrafts().map { w ->
            val known = serverDrafts.firstOrNull { it.id == w.id }
            Draft(
                id = w.id, identityId = w.input.identityId, to = w.input.to, cc = w.input.cc, bcc = w.input.bcc, subject = w.input.subject,
                text = w.input.text, inReplyTo = w.input.inReplyTo, attachments = known?.attachments.orEmpty(),
                updatedAt = java.time.Instant.now().toString(),
            )
        }
        val ids = local.map { it.id }.toSet()
        _drafts.value = (local + serverDrafts.filter { it.id !in ids }).filter { it.id !in discarded }.sortedByDescending { it.updatedAt }
    }

    /** Makes a tag, kept with the others at once. */
    suspend fun createTag(name: String, color: String? = null): Tag =
        api.createTag(name, color).also { made -> _tags.value = (_tags.value + made).sortedBy { it.name.lowercase() } }

    suspend fun updateTag(id: String, name: String? = null, color: String? = null): Tag =
        api.updateTag(id, name, color).also { changed -> _tags.value = _tags.value.map { if (it.id == id) changed else it }.sortedBy { it.name.lowercase() } }

    /** Keeps a search under a name; the menu shows it at once. */
    suspend fun saveSearch(name: String, query: String) {
        _searches.value = api.saveSearch(name, query)
    }

    /** Forgets a kept search. */
    suspend fun removeSearch(id: String) {
        _searches.value = api.deleteSavedSearch(id)
    }

    /** Deletes a tag; lists reload, as it is taken off the mail it was on. */
    suspend fun deleteTag(id: String) {
        api.deleteTag(id)
        _tags.value = _tags.value.filter { it.id != id }
        changed()
    }

    /** Reloads the accounts, folders, sending addresses and tags; callers that ask while it runs share the one trip. */
    suspend fun refresh() {
        val running = refreshing?.takeIf { it.isActive } ?: scope.async<Unit> {
            try {
                // The three at once rather than one after another.
                val accounts = async { api.accounts() }
                val mailboxes = async { api.mailboxes() }
                val identities = async { runCatching { api.identities() }.getOrNull() }
                val tags = async { runCatching { api.tags() }.getOrNull() }
                val searches = async { runCatching { api.savedSearches() }.getOrNull() }
                _accounts.value = accounts.await()
                _mailboxes.value = mailboxes.await()
                identities.await()?.let { _identities.value = it }
                tags.await()?.let { _tags.value = it.sortedBy { t -> t.name.lowercase() } }
                searches.await()?.let { _searches.value = it }
            } catch (e: ApiException) {
                if (e.status == 401) { _signedOut.tryEmit(Unit); Unit } else throw e
            }
        }.also { refreshing = it }
        running.await()
    }

    // ---- Messages, kept for a while so opening one is instant ----

    private val messages = android.util.LruCache<String, EmailDetailResponse>(60)
    /** Counts the people whose mail this has held, one after another. */
    @Volatile private var keepingFor = 0
    private val fetching = HashMap<String, kotlinx.coroutines.Deferred<EmailDetailResponse>>()

    /** A message as last fetched, or null. */
    fun cachedMessage(id: String): EmailDetailResponse? = messages.get(id)

    /** Messages shown from the phone's copy because Dakiya could not be reached. */
    private val offlineIds = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Whether this message, as last opened, came from the phone's copy, the server being out of reach. */
    fun offline(id: String) = id in offlineIds

    /**
     * A message, from what was fetched ahead when there is one (a message's content never changes); else from the
     * server, kept on the phone as well; and with the server out of reach, from the phone's copy.
     */
    suspend fun message(id: String): EmailDetailResponse {
        messages.get(id)?.let { return it }
        val whose = keepingFor
        val job = fetching[id]?.takeIf { it.isActive } ?: scope.async { api.email(id) }.also { fetching[id] = it }
        return try {
            job.await().also { loaded ->
                // Signed out while it was coming: not kept for whoever is next.
                if (whose != keepingFor) return@also
                messages.put(id, loaded)
                offlineIds.remove(id)
                if (keeping()) kept?.write(id, loaded)
            }
        } catch (e: UnreachableException) {
            kept?.read(id)?.also { offlineIds.add(id) } ?: throw e
        } catch (e: ApiException) {
            // Gone from the mail server: so is the copy.
            if (e.status == 410 || e.status == 404) kept?.remove(id)
            throw e
        } finally {
            fetching.remove(id)
        }
    }

    /** Keeps a changed copy (read, starred) so a reopened message shows it as it now is, here and on the phone. */
    fun updateMessage(id: String, change: (EmailDetail) -> EmailDetail) {
        messages.get(id)?.let { messages.put(id, it.copy(email = change(it.email))) }
        val store = kept ?: return
        if (store.has(id)) scope.launch { store.read(id)?.let { store.write(id, it.copy(email = change(it.email))) } }
    }

    /**
     * Fetches the newest messages of a list ahead and keeps them on the phone, for reading offline: on Wi-Fi only,
     * two at a time, the ones not kept already. Fetching marks nothing read.
     */
    fun keepForOffline(ids: List<String>) {
        val store = kept ?: return
        if (!fetchAhead()) return
        val wanted = ids.filter { !store.has(it) && messages.get(it) == null && fetching[it] == null }
        if (wanted.isEmpty()) return
        scope.launch {
            for (batch in wanted.chunked(2)) {
                val done = batch.map { id -> async { runCatching { message(id) } } }.map { it.await() }
                // Out of reach after all: try again with the next list load.
                if (done.any { it.exceptionOrNull() is UnreachableException }) return@launch
            }
        }
    }

    /** Fetches a few messages ahead, two at a time, quietly: they open at once when tapped. Fetching marks nothing read. */
    fun prefetch(ids: List<String>) {
        val wanted = ids.filter { messages.get(it) == null && fetching[it] == null }
        if (wanted.isEmpty()) return
        scope.launch {
            for (batch in wanted.chunked(2)) {
                batch.map { id -> async { runCatching { message(id) } } }.forEach { it.await() }
            }
        }
    }

    /** Runs work that must outlast the screen that asked for it, such as saving a draft as Compose closes. */
    fun inBackground(block: suspend () -> Unit) {
        scope.launch { runCatching { block() } }
    }

    /** Tells every list that something changed here, as the server would. */
    fun changed(accountId: String? = null) {
        _changes.tryEmit(ServerEvent(type = "local", accountId = accountId))
    }

    /** Listens to the server while the app is in front; reconnects after a drop, waiting longer each time. */
    fun startListening() {
        if (listening?.isActive == true) return
        listening = scope.launch {
            var wait = 1_000L
            while (true) {
                try {
                    api.events().collect { event ->
                        _live.value = true
                        wait = 1_000L
                        if (event.type == "open") {
                            // Reached again: what was done meanwhile is made now, and the lists show it.
                            if (actions.waiting.value.isNotEmpty()) launch { if (actions.flush()) changed() }
                            return@collect
                        }
                        _changes.tryEmit(event)
                        if (event.type == "synced" || event.type == "new_mail") launch { runCatching { refresh() } }
                        // A draft saved, sent or discarded, here or on another device.
                        if (event.type == "drafts") launch { refreshDrafts() }
                    }
                } catch (e: ApiException) {
                    if (e.status == 401) {
                        _live.value = false
                        _signedOut.tryEmit(Unit)
                        return@launch
                    }
                } catch (_: Exception) {
                    // Dropped: try again shortly.
                }
                _live.value = false
                delay(wait)
                wait = (wait * 2).coerceAtMost(30_000L)
                // Anything missed while away is caught up by reloading.
                runCatching { refresh() }
                refreshDrafts()
                _changes.tryEmit(ServerEvent(type = "reconnected"))
            }
        }
    }

    fun stopListening() {
        listening?.cancel()
        listening = null
        _live.value = false
    }

    /** Ends everything this store has running. The app's store lasts as long as the app; tests end theirs. */
    fun close() = scope.cancel()

    fun clear() {
        stopListening()
        keepingFor++
        fetching.values.forEach { it.cancel() }
        fetching.clear()
        messages.evictAll()
        offlineIds.clear()
        kept?.clear()
        _accounts.value = emptyList()
        _mailboxes.value = emptyList()
        _identities.value = emptyList()
        serverDrafts = emptyList()
        _drafts.value = emptyList()
    }
}
