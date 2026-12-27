package email.dakiya.android.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import email.dakiya.android.api.Calendar
import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactInput
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EventInput
import java.time.Instant
import email.dakiya.android.i18n.t
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.CalendarChange
import email.dakiya.android.api.CalendarImportResult
import email.dakiya.android.api.ContactBook
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.api.ContactImportResult
import email.dakiya.android.api.ContactPlace
import email.dakiya.android.api.GroupInput
import email.dakiya.android.api.NewCalendar
import email.dakiya.android.api.NewSubscription
import email.dakiya.android.api.SyncSource

/** The contacts, shared by the contacts screens and the composer; reloaded when the server says they changed. */
class ContactsStore(val api: DakiyaApi, mail: MailStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch { mail.changes.collect { if (it.type == "contacts" || it.type == "reconnected") runCatching { refresh() } } }
    }

    private val _readOnlyBooks = MutableStateFlow<Set<String>>(emptySet())
    /** Shared books that may only be read here: their contacts offer no Edit or Delete. */
    val readOnlyBooks: StateFlow<Set<String>> = _readOnlyBooks.asStateFlow()

    private val _books = MutableStateFlow<List<ContactBook>>(emptyList())
    /** The shared address books the person has, each to be read or also changed. */
    val books: StateFlow<List<ContactBook>> = _books.asStateFlow()
    private val _sources = MutableStateFlow<List<SyncSource>>(emptyList())
    /** The person's address books kept in step with another account (Google, iCloud and the like). */
    val sources: StateFlow<List<SyncSource>> = _sources.asStateFlow()
    private val _groups = MutableStateFlow<List<ContactGroup>>(emptyList())
    val groups: StateFlow<List<ContactGroup>> = _groups.asStateFlow()
    private val _defaultPlace = MutableStateFlow(ContactPlace())
    /** Where new contacts go unless another place is chosen. */
    val defaultPlace: StateFlow<ContactPlace> = _defaultPlace.asStateFlow()

    suspend fun refresh() {
        val got = api.contactsAndBooks()
        _readOnlyBooks.value = got.books.filter { it.access != "edit" }.map { it.id }.toSet()
        _books.value = got.books
        _defaultPlace.value = got.defaultPlace
        _contacts.value = got.contacts
        _loaded.value = true
        // Groups and accounts kept in step come after: a role without them still has its contacts.
        runCatching { _groups.value = api.contactGroups() }
        runCatching { _sources.value = api.syncSources("contact") }
    }

    /** Which contacts are on show (see ContactScope): everyone, one's own, a shared book or a group. Chosen in the menu. */
    val shown = MutableStateFlow("*")
    /** Set from the menu's New group, for the contacts screen to ask the name. */
    val newGroupAsked = MutableStateFlow(false)

    suspend fun refreshGroups() { _groups.value = api.contactGroups() }

    /** A vCard file brought into one's own contacts, or a shared book ([bookId]); the contacts are fetched again after. */
    suspend fun importFile(vcard: String, bookId: String? = null): ContactImportResult = api.importContacts(vcard, bookId).also { refresh() }
    /** Where new contacts go from now on. */
    suspend fun chooseDefault(place: ContactPlace) { _defaultPlace.value = api.setContactDefault(place) }

    suspend fun addGroup(name: String, contactIds: List<String> = emptyList()) { api.addContactGroup(name, contactIds); refreshGroups() }
    suspend fun renameGroup(id: String, name: String) { api.updateContactGroup(id, GroupInput(name = name)); refreshGroups() }
    suspend fun deleteGroup(id: String) { api.deleteContactGroup(id); refreshGroups() }

    /** Puts a contact in a group, or takes them out of it. */
    suspend fun setInGroup(groupId: String, contactId: String, member: Boolean) {
        val group = _groups.value.firstOrNull { it.id == groupId } ?: return
        val ids = if (member) (group.contactIds + contactId).distinct() else group.contactIds - contactId
        // Shown at once; put right by what the server keeps.
        _groups.value = _groups.value.map { if (it.id == groupId) it.copy(contactIds = ids) else it }
        try {
            api.updateContactGroup(groupId, GroupInput(contactIds = ids))
        } finally {
            runCatching { refreshGroups() }
        }
    }

    suspend fun create(input: ContactInput): Contact = api.createContact(input).also { refresh() }
    suspend fun update(id: String, input: ContactInput): Contact = api.updateContact(id, input).also { refresh() }
    suspend fun delete(id: String) {
        api.deleteContact(id)
        _contacts.value = _contacts.value.filter { it.id != id }
    }

    fun clear() {
        _contacts.value = emptyList()
        _books.value = emptyList()
        _sources.value = emptyList()
        _groups.value = emptyList()
        _defaultPlace.value = ContactPlace()
        shown.value = "*"
        _loaded.value = false
    }
}

/** The calendars and the events of the span on show; reloaded when the server says a calendar changed. */
class CalendarStore(val api: DakiyaApi, mail: MailStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _calendars = MutableStateFlow<List<Calendar>>(emptyList())
    val calendars: StateFlow<List<Calendar>> = _calendars.asStateFlow()
    private val _events = MutableStateFlow<List<CalendarEvent>>(emptyList())
    val events: StateFlow<List<CalendarEvent>> = _events.asStateFlow()
    private var span: Pair<Instant, Instant>? = null

    init {
        scope.launch { mail.changes.collect { if (it.type == "calendar" || it.type == "reconnected") runCatching { reload() } } }
    }

    /** Loads the calendars, and the events that may fall between two moments. */
    suspend fun load(from: Instant, to: Instant) {
        span = from to to
        _calendars.value = api.calendars()
        _events.value = api.events(from, to)
    }

    suspend fun reload() {
        val (from, to) = span ?: run { _calendars.value = api.calendars(); return }
        load(from, to)
    }

    /** A calendar of one's own, or one read from a link [url] (kept read-only); the list is fetched again after. */
    suspend fun addCalendar(name: String, color: String, url: String? = null) {
        if (url == null) api.createCalendar(NewCalendar(name, color))
        else api.subscribe(NewSubscription(name, color, url))
        reload()
    }

    /** Asked for from the menu: a new calendar of one's own ("own") or from a link ("link"), for the calendar screen to ask about. */
    val newCalendarAsked = MutableStateFlow<String?>(null)
    /** Asked for from the menu: a calendar to change (its id), for the calendar screen to open. */
    val changeCalendarAsked = MutableStateFlow<String?>(null)

    /** A calendar's name and colour (and for one from a link, how often it is fetched); the list is fetched again after. */
    suspend fun changeCalendar(id: String, change: CalendarChange) { api.updateCalendar(id, change); reload() }
    /** Deletes a calendar of one's own and every event in it. */
    suspend fun deleteCalendar(id: String) { api.deleteCalendar(id); reload() }
    suspend fun makeDefault(id: String) { api.makeDefaultCalendar(id); reload() }
    /** Fetches a calendar's link now; a link that cannot be read says why. */
    suspend fun refreshCalendar(id: String) { try { api.refreshCalendar(id) } finally { reload() } }
    suspend fun importInto(id: String, ics: String): CalendarImportResult = api.importCalendar(id, ics).also { reload() }

    suspend fun create(input: EventInput): CalendarEvent = api.createEvent(input).also { reload() }
    suspend fun update(id: String, input: EventInput) { api.updateEvent(id, input); reload() }
    /** One date of a repeating event taken out, by when it falls in the series. */
    suspend fun skip(id: String, start: String) { api.skipDate(id, start); reload() }
    suspend fun attach(id: String, name: String, type: String, bytes: ByteArray) { api.attachToEvent(id, name, type, bytes); reload() }
    suspend fun removeFile(id: String, fileId: String) { api.removeEventFile(id, fileId); reload() }
    /** Saves an attached file's bytes into [to], to be opened from there. */
    suspend fun download(eventId: String, fileId: String, to: java.io.File): Unit = kotlinx.coroutines.withContext(Dispatchers.IO) {
        api.http.newCall(okhttp3.Request.Builder().url(api.eventFileUrl(eventId, fileId)).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "error", t("The server answered {code}.", "code" to r.code))
            to.outputStream().use { r.body!!.byteStream().copyTo(it) }
        }
    }
    /** Answers an invitation. A declined one leaves the calendar at once, as the server leaves it out from now on. */
    suspend fun respond(id: String, response: String) {
        api.respondEvent(id, response)
        if (response == "declined") _events.value = _events.value.filter { it.id != id } else reload()
    }
    suspend fun delete(id: String) {
        api.deleteEvent(id)
        _events.value = _events.value.filter { it.id != id }
    }

    fun clear() {
        _calendars.value = emptyList()
        _events.value = emptyList()
        span = null
    }
}
