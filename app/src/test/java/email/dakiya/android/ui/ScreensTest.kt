package email.dakiya.android.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.launch
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.api.User
import email.dakiya.android.data.BiometricSignIn
import email.dakiya.android.data.GoogleSignIn
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.data.ContactsStore
import email.dakiya.android.data.MailStore
import email.dakiya.android.data.Prefs
import email.dakiya.android.ui.calendar.CalendarScreen
import email.dakiya.android.ui.calendar.EventEditScreen
import email.dakiya.android.ui.calendar.EventScreen
import email.dakiya.android.ui.compose.ComposeScreen
import email.dakiya.android.ui.contacts.ContactScreen
import email.dakiya.android.ui.contacts.ContactsScreen
import email.dakiya.android.ui.list.ListScreen
import email.dakiya.android.ui.list.ListViewModel
import email.dakiya.android.ui.message.MessageScreen
import email.dakiya.android.ui.settings.SettingsScreen
import email.dakiya.android.ui.theme.DakiyaTheme
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import email.dakiya.android.api.Calendar
import email.dakiya.android.api.CalendarSubscription
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.PictureSource
import email.dakiya.android.api.SenderPictures
import email.dakiya.android.ui.calendar.CalendarEditDialog
import email.dakiya.android.ui.calendar.NewCalendarDialog
import email.dakiya.android.ui.compose.FormatBar
import email.dakiya.android.ui.compose.Formats
import email.dakiya.android.ui.compose.RichEditorState
import email.dakiya.android.ui.contacts.ContactEditScreen
import email.dakiya.android.ui.contacts.DefaultPlaceDialog
import email.dakiya.android.ui.list.AskInboxSheet
import email.dakiya.android.ui.list.Drawer
import email.dakiya.android.ui.list.Place
import email.dakiya.android.ui.list.SearchChips
import email.dakiya.android.ui.list.SearchStart
import email.dakiya.android.ui.list.readSearch
import email.dakiya.android.ui.message.MakeRuleSheet
import email.dakiya.android.ui.message.PersonActions
import email.dakiya.android.ui.message.PersonSheet
import email.dakiya.android.ui.message.SearchRuleSheet
import email.dakiya.android.ui.settings.Agents
import email.dakiya.android.ui.settings.AutoReplies
import email.dakiya.android.ui.settings.Groups
import email.dakiya.android.ui.settings.Import
import email.dakiya.android.ui.settings.Quarantine
import email.dakiya.android.ui.settings.RuleEditorSheet
import email.dakiya.android.ui.settings.Rules
import email.dakiya.android.ui.settings.Security
import email.dakiya.android.ui.settings.SenderPictures as dakiyaSenderPictures
import email.dakiya.android.ui.settings.Senders
import email.dakiya.android.ui.settings.SendingAddresses
import email.dakiya.android.ui.settings.SharedLinks
import email.dakiya.android.ui.settings.SyncSources
import email.dakiya.android.ui.settings.Templates
import email.dakiya.android.ui.settings.TemporaryAddresses
import email.dakiya.android.ui.settings.Vips

/**
 * Each screen of the app drawn as a phone would draw it, in the light theme and then the dark one, against a stand-in
 * Dakiya with a little of everything: two accounts, a conversation of three, a contact, a calendar and a repeating
 * event. A screen that cannot even open (as Compose once could not, over a text style) fails here and not on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    // In an activity of the kind the app's own is: fingerprint sign-in in Settings needs one.
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.fragment.app.FragmentActivity>()
    private lateinit var server: MockWebServer
    private lateinit var api: DakiyaApi
    private lateinit var mail: MailStore

    /** What was sent to save rules: method, path and body. */
    private val sentRules = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun json(body: String) = MockResponse().setHeader("content-type", "application/json").setBody(body)

    private fun row(id: String, from: String, subject: String, at: String, unread: Boolean = false) =
        """{"id":"$id","accountId":"a1","mailboxId":"m1","from":[{"name":"$from","address":"${from.lowercase().replace(' ', '.')}@example.com"}],"to":[{"address":"me@example.com"}],
            "subject":"$subject","preview":"About the order, and when it comes.","receivedAt":"$at","isUnread":$unread}"""

    /** Whether the stand-in server lets people make a login. */
    @Volatile private var signupOpen = false

    /** What was sent to sign in. */
    private val signedInWith = java.util.concurrent.CopyOnWriteArrayList<String>()

    /** Whether the stand-in server is connected to mailcow. */
    @Volatile private var mailcowOn = false

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                return when {
                    path == "/api/accounts" -> json("""{"accounts":[{"id":"a1","kind":"imap","address":"me@example.com","displayName":"Me","color":"#8f8df5","unread":3,"lastSyncAt":"2026-10-27T03:00:00Z"},
                        {"id":"a2","kind":"gmail","address":"other@gmail.com","unread":1250,"lastSyncAt":"2026-10-27T03:00:00Z"}]}""")
                    path == "/api/mailboxes" -> json("""{"mailboxes":[{"id":"m1","accountId":"a1","path":"INBOX","name":"Inbox","role":"inbox","unreadEmails":3},
                        {"id":"m2","accountId":"a1","path":"Archive","name":"Archive","role":"archive"},{"id":"m3","accountId":"a1","path":"Receipts","name":"Receipts","unreadEmails":12}]}""")
                    path == "/api/identities" -> json("""{"identities":[{"id":"i1","accountId":"a1","address":"me@example.com","displayName":"Me","isDefault":true},
                        {"id":"i2","accountId":"a2","address":"other@gmail.com","isDefault":true}]}""")
                    path == "/api/tags" -> json("""{"tags":[{"id":"t1","name":"Receipts","keyword":"receipts","color":"#4caf50"}]}""")
                    // The inbox's mail server holds older mail than is loaded; a search says nothing of it.
                    path.startsWith("/api/emails?") -> json("""{"emails":[${row("e3", "Ana Ruiz", "Re: Your order", "2026-10-27T02:00:00Z", unread = true)},${row("e9", "Shop", "Shipped", "2026-10-20T10:00:00Z")}]${if ("q=" in path) "" else ""","olderOnServer":true"""}}""")
                    path == "/api/emails/e3" -> json("""{"email":${row("e3", "Ana Ruiz", "Re: Your order", "2026-10-27T02:00:00Z").dropLast(1)},"text":"Hello,\n\nIt comes on Monday.\n\nAna","receiptRequest":{"to":"ana.ruiz@example.com","answered":false},"unsubscribe":{"url":"https://shop.example/unsub","oneClick":true}},
                        "thread":[${row("e1", "Ana Ruiz", "Your order", "2026-10-20T09:00:00Z")},${row("e2", "Me", "Re: Your order", "2026-10-21T09:00:00Z")},${row("e3", "Ana Ruiz", "Re: Your order", "2026-10-27T02:00:00Z")}],
                        "note":"Ask about the delivery time","muted":false,"merged":true,"followed":false}""")
                    path == "/api/smime" -> json("""{"certificates":[{"id":"k1","emails":["me@example.com"],"subject":"CN=Me","notAfter":"2027-10-01T00:00:00Z"}],
                        "contacts":[{"email":"ana.ruiz@example.com","notAfter":"2027-01-01T00:00:00Z"}],"identities":[{"id":"i1","address":"me@example.com","sign":true,"encrypt":false}],"policy":"off"}""")
                    path == "/api/auth/sign-ins" -> json("""{"signIns":[{"id":"u1","email":"me@example.com"},{"id":"u2","email":"work@example.com"}]}""")
                    path == "/api/auto-replies" -> json("""{"all":{"enabled":false,"message":"","match":"all","conditions":[],"exceptions":[],"intervalDays":4,"applyToAll":false},
                        "autoReplies":[{"accountId":"a1","enabled":true,"message":"Away until Monday","endsAt":"2026-11-09T00:00:00Z","match":"all","conditions":[{"field":"to","op":"contains","value":"team@example.com"}],"exceptions":[],"intervalDays":4}]}""")
                    path == "/api/senders" -> json("""{"senders":[{"kind":"blocked","value":"spam@example.net"},{"kind":"safe","value":"example.org"}]}""")
                    path == "/api/vips" -> json("""{"vips":["ana.ruiz@example.com"]}""")
                    path == "/api/templates" -> json("""{"templates":[{"id":"t1","name":"Thanks","subject":"Thank you","text":"Thanks, {first name}!"}]}""")
                    path == "/api/auth/app-passwords" -> json("""{"appPasswords":[{"id":"p1","name":"iPhone calendar","createdAt":"2026-10-01T00:00:00Z"}]}""")
                    path == "/api/auth/activity" -> json("""{"sessions":[{"id":"s1","current":true,"createdAt":"2026-10-01T00:00:00Z","lastSeenAt":"2026-11-04T00:00:00Z","ip":"192.168.20.5","userAgent":"Dakiya-Android"}],"events":[{"id":"1","at":"2026-11-04T00:00:00Z","kind":"sign_in","ip":"192.168.20.5"}]}""")
                    path == "/api/rules/test" -> json("""{"checked":40,"matched":7,"matches":true,"more":true,"examples":[{"id":"e1","subject":"Your receipt","from":"Ana Ruiz","receivedAt":"2026-10-27T02:00:00Z"},{"id":"e2","subject":"Order shipped","from":"Ana Ruiz","receivedAt":"2026-10-26T02:00:00Z"}]}""")
                    request.method != "GET" && (path == "/api/rules" || path.matches(Regex("/api/rules/r\\d+"))) -> {
                        sentRules += request.method + " " + path + " " + request.body.readUtf8()
                        json("""{"rule":{"id":"r1","name":"Saved"}}""")
                    }
                    path == "/api/rules" -> json("""{"rules":[{"id":"r1","name":"Receipts to their folder","enabled":true,"match":"all",
                        "conditions":[{"field":"subject","op":"contains","value":"receipt"}],"exceptions":[{"field":"from","op":"contains","value":"boss@example.com"}],
                        "stopProcessing":true,"moveTo":{"folder":"Receipts"},"markRead":true,"star":false,"forwardTo":["files@example.com"],"snooze":{"next":"evening"},"tags":[]}]}""")
                    path == "/api/imports" -> json("""{"imports":[{"id":"i1","file":{"name":"old.mbox","kind":"mbox"},"toAccountId":"a1","status":"done","total":12,"copied":12}]}""")
                    path == "/api/links" -> json("""{"settings":{"files":true,"protect":true},"files":[{"id":"f1","filename":"plans.pdf","size":1000,"expiresAt":"2026-12-01T00:00:00Z","downloads":2}],"messages":[]}""")
                    path == "/api/auth/agents" -> json("""{"agents":[{"id":"g1","name":"Claude on my laptop","scopes":["read","draft"],"createdAt":"2026-10-01T00:00:00Z"}],"mayManage":true}""")
                    path == "/api/contact-sources" -> json("""{"sources":[{"id":"c1","kind":"carddav","name":"iCloud","account":"me@icloud.com","contacts":42}]}""")
                    path == "/api/sender-pictures/domains" -> json("""{"domains":[{"domain":"netflix.com","url":"/api/sender-pictures/domains/netflix.com/picture?v=1"}]}""")
                    path == "/api/calendar-sources" -> json("""{"sources":[{"id":"k9","kind":"caldav","name":"Fastmail","account":"me@fastmail.com","calendars":2,"events":5,"lastError":"The server refused the password."}]}""")
                    path == "/api/follow-ups" -> json("""{"followUps":[{"id":"f1","subject":"The quote for the deck","to":"ben@example.com","accountId":"a1","sentAt":"2026-10-20T09:00:00Z","emailId":"e2"}]}""")
                    path == "/api/contact-groups" -> json("""{"groups":[{"id":"g1","name":"Family","contactIds":["c1"]}]}""")
                    path == "/api/mailcow" -> json("""{"available":$mailcowOn}""")
                    path == "/api/mailcow/quarantine" -> json("""{"items":[{"id":"q1","accountId":"a1","subject":"You won a prize","sender":"win@spam.example","recipient":"you@example.com","score":14.2,"virus":false,"at":"2026-11-29T10:00:00Z"},
                        {"id":"q2","accountId":"a1","subject":"Invoice","sender":"bad@example.net","recipient":"you@example.com","virus":true,"at":"2026-11-29T09:00:00Z"}]}""")
                    path == "/api/auth/options" -> json("""{"allowSignup":$signupOpen,"google":true}""")
                    path == "/api/auth/forgot" -> json("""{"available":true}""")
                    path == "/api/auth/login" -> request.body.readUtf8().let { body ->
                        signedInWith += body
                        if ("\"code\"" in body) json("""{"user":{"id":"u1","email":"me@example.com"}}""") else json("""{"error":"code_required","message":"Enter the code from your authenticator app."}""").setResponseCode(401)
                    }
                    path == "/api/contacts" -> json("""{"contacts":[{"id":"c1","name":"Ana Ruiz","email":"ana.ruiz@example.com","phone":"+1 555 0100","company":"Shop"},{"id":"c2","name":"Ben Okafor","email":"ben@example.com","bookId":"b1"}],"books":[{"id":"b1","name":"Directory","access":"view"}]}""")
                    path == "/api/calendar/calendars" -> json("""{"calendars":[{"id":"k1","name":"Personal","color":"#e5604c","isDefault":true},{"id":"k2","name":"Bills","color":"#a9c04a"}]}""")
                    path.startsWith("/api/calendar/busy") -> json("""{"busy":{"sam@example.com":[{"start":"2026-10-26T15:00:00Z","end":"2026-10-26T16:00:00Z"}]},"unknown":[]}""")
                    path == "/api/ai" -> json("""{"available":true}""")
                    path.startsWith("/api/calendar/events") -> json("""{"events":[{"id":"v1","calendarId":"k2","title":"Card payment","start":"2026-10-25T03:30:00Z","end":"2026-10-27T04:30:00Z","repeat":{"freq":"monthly","interval":1}},
                        {"id":"v2","calendarId":"k1","title":"Dentist","start":"${LocalDate.now()}T15:00:00Z","end":"${LocalDate.now()}T16:00:00Z","location":"Main St","notes":"Join at https://meet.google.com/abc-defg-hij"},
                        {"id":"v3","calendarId":"k1","title":"Planning","start":"2026-10-26T15:30:00Z","end":"2026-10-26T16:30:00Z","attendees":[{"email":"sam@example.com","status":"needs-action"}]}]}""")
                    else -> MockResponse().setResponseCode(404).setHeader("content-type", "application/json").setBody("""{"error":"not_found","message":"Not here."}""")
                }
            }
        }
        server.start()
        api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        mail = MailStore(api)
        // Accounts first, then their folders: a screen given the folders as they stand would otherwise race them.
        settle({ mail.refresh() }) { mail.accounts.value.isNotEmpty() && mail.mailboxes.value.isNotEmpty() }
    }

    /**
     * Starts [work] on the main thread, as the app would, and lets the main thread run until [done]: waiting for it
     * from the test's own thread, which is the main thread here, would never let it finish.
     */
    private fun settle(work: suspend () -> Unit, done: () -> Boolean) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { runCatching { work() } }
        val until = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < until) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        check(done()) { "The stand-in Dakiya's data never arrived." }
    }

    @After
    fun stop() {
        mail.close()
        runCatching { server.shutdown() }
    }

    /** Draws a screen light, checks it, then dark, and checks it again. */
    private fun bothThemes(expect: List<String>, screen: @androidx.compose.runtime.Composable () -> Unit) {
        var dark by mutableStateOf(false)
        compose.setContent { DakiyaTheme(dark = dark) { screen() } }
        for (theme in listOf(false, true)) {
            dark = theme
            compose.waitForIdle()
            for (text in expect) try {
                compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
                // Says what the screen shows instead, so a failure can be read.
                throw AssertionError("\"$text\" not shown (${if (theme) "dark" else "light"}). The screen shows:\n" + compose.onAllNodes(androidx.compose.ui.test.isRoot()).printToString(), e)
            }
        }
    }

    @Test
    fun `the list of mail`() {
        val vm = ListViewModel(api, mail)
        bothThemes(listOf("Re: Your order", "Write", "Load older messages from the mail server")) { ListScreen(vm = vm, mail = mail, onOpen = {}, onCompose = {}, onMenu = {}) }
    }

    @Test
    fun `a search, offering to have the mail servers look through whole messages and older mail`() {
        val vm = ListViewModel(api, mail)
        vm.show(Place.Inbox, "order")
        bothThemes(listOf("Re: Your order", "This search covered the subject", "Search whole messages and older mail")) { ListScreen(vm = vm, mail = mail, onOpen = {}, onCompose = {}, onMenu = {}) }
    }

    @Test
    @Config(qualifiers = "pa")
    fun `the list of mail, in Punjabi`() {
        // Its words come from the Punjabi catalogue: Write is ਲਿਖੋ.
        val vm = ListViewModel(api, mail)
        bothThemes(listOf("Re: Your order", "ਲਿਖੋ")) { ListScreen(vm = vm, mail = mail, onOpen = {}, onCompose = {}, onMenu = {}) }
    }

    @Test
    fun `the password asked for again`() = bothThemes(listOf("Enter your password to go on", "Your password", "Cancel", "Continue")) { ConfirmPasswordDialog({}) {} }

    @Test
    fun `an open conversation`() = bothThemes(listOf("Reply", "Forward", "Ask about the delivery time", "A receipt would go to ana.ruiz@example.com", "Send a receipt")) {
        MessageScreen(id = "e3", api = api, mail = mail, onBack = {}, onRespond = { _, _ -> }, onMarkedRead = {})
    }

    @Test
    fun `a person's card, from an open message`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        val actions = PersonActions(
            contacts = store.contacts.value, vips = setOf("ana.ruiz@example.com"), onWrite = {}, onSearch = {}, onOpenContact = {}, onAdd = {}, onVip = { _, _ -> },
        )
        // Someone in the contacts: what is known of them, and a way to them there.
        bothThemes(listOf("Ana Ruiz", "Ana.Ruiz@example.com", "Shop", "Send mail", "Open in contacts")) {
            PersonSheet(EmailAddress("Ana", "Ana.Ruiz@example.com"), api, null, actions, onDismiss = {})
        }
        compose.onNodeWithContentDescription("In your contacts").assertExists()
        compose.onNodeWithContentDescription("Remove from your VIPs").assertExists()
        compose.onNodeWithContentDescription("Copy address").assertExists()
        compose.onNodeWithContentDescription("Show mail with this person").assertExists()
    }

    @Test
    fun `a stranger's card, for a role that may not send or keep contacts`() {
        val actions = PersonActions(
            contacts = emptyList(), vips = emptySet(), onWrite = null, onSearch = {}, onOpenContact = null, onAdd = null, onVip = { _, _ -> },
        )
        bothThemes(listOf("Sam", "sam@example.net", "Send mail")) {
            PersonSheet(EmailAddress("Sam", "sam@example.net"), api, null, actions, onDismiss = {})
        }
        compose.onNodeWithContentDescription("Add to contacts").assertDoesNotExist()
        compose.onNodeWithContentDescription("Make a VIP").assertExists()
        compose.onNodeWithText("Open in contacts").assertDoesNotExist()
    }

    @Test
    fun `writing a new message, and a reply`() {
        bothThemes(listOf("New message", "Subject")) { ComposeScreen(api, mail, mode = null, sourceId = null, mainAccountId = "a1", onClose = {}, onSent = {}) }
    }

    @Test
    fun `settings`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // With a second person signed in on the phone: switching to them, adding another, signing out of one or all.
        bothThemes(listOf("Mail accounts", "me@example.com", "work@example.com", "Switch", "Add another account", "Sign out of all accounts")) {
            SettingsScreen(User(id = "u1", email = "me@example.com"), api, mail, Prefs(context), BiometricSignIn(context), onBack = {}, onSignOut = {})
        }
    }

    @Test
    fun `settings, with S-MIME`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val user = User(id = "u1", email = "me@example.com", permissions = mapOf("smime" to "edit"))
        bothThemes(listOf("Your certificates", "CN=Me", "How each address sends", "ana.ruiz@example.com", "Add a certificate")) {
            SettingsScreen(user, api, mail, Prefs(context), BiometricSignIn(context), onBack = {}, onSignOut = {})
        }
    }

    @Test
    fun `every page of Settings`() {
        val user = User(id = "u1", email = "me@example.com", senderPictures = SenderPictures(sources = listOf(PictureSource("contact", true), PictureSource("bimi", true))))
        val accounts = mail.accounts.value
        val pages: List<Pair<List<String>, @androidx.compose.runtime.Composable () -> Unit>> = listOf(
            listOf("me@example.com", "Add an address") to { SendingAddresses(api, accounts) },
            listOf("All accounts", "On until") to { AutoReplies(api, accounts) },
            listOf("spam@example.net", "example.org") to { Senders(api) },
            listOf("ana.ruiz@example.com", "Add a VIP") to { Vips(api) },
            listOf("Thanks", "New template") to { Templates(api) },
            listOf("Change password", "iPhone calendar", "This phone") to { Security(api, user) },
            listOf("Receipts to their folder", "Add a rule") to { Rules(api, mail) },
            listOf("Contact photo", "Brand logo (BIMI)", "Pictures for whole domains", "netflix.com", "Choose picture") to { dakiyaSenderPictures(api, user) },
            listOf("not connected to a mailcow") to { TemporaryAddresses(api, accounts) },
            listOf("not connected to a mailcow") to { Quarantine(api) },
            listOf("old.mbox", "Choose a mail file") to { Import(api, accounts) },
            listOf("plans.pdf") to { SharedLinks(api) },
            listOf("Claude on my laptop", "Make a key") to { Agents(api) },
            listOf("me@icloud.com", "42 contacts") to { SyncSources(api, "contact") },
            listOf("Add a calendar from a link") to { SyncSources(api, "calendar") },
            listOf("Family", "1 person") to { Groups(api) },
        )
        var shown by mutableStateOf(0)
        compose.setContent { DakiyaTheme(dark = shown % 2 == 1) { androidx.compose.foundation.layout.Column { pages[shown / 2].second() } } }
        for (i in 0 until pages.size * 2) {
            shown = i
            compose.waitForIdle()
            for (text in pages[i / 2].first) try {
                compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
                throw AssertionError("\"$text\" not shown on page ${i / 2}. The screen shows:\n" + compose.onRoot().printToString(), e)
            }
        }
    }

    @Test
    fun `signing in, with Google offered`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        bothThemes(listOf("Sign in", "Sign in with Google")) { SignInScreen(api, BiometricSignIn(context), GoogleSignIn(context)) {} }
    }

    @Test
    fun `a login is made where the server allows it, and a forgotten password asked for`() {
        signupOpen = true
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        bothThemes(listOf("Sign in", "Forgot your password?", "First time here?", "Create a login")) { SignInScreen(api, BiometricSignIn(context), GoogleSignIn(context)) {} }
        compose.onNodeWithText("Create a login").performScrollTo().performClick()
        for (text in listOf("Create your Dakiya login", "Password (at least 10 characters)", "Create login", "Already have a login?")) compose.onNodeWithText(text).assertExists()
        compose.onNodeWithText("Sign in with Google").assertDoesNotExist()
        compose.onNodeWithText("Sign in").performScrollTo().performClick()
        compose.onNodeWithText("Forgot your password?").performScrollTo().performClick()
        compose.onNodeWithText("Send the link").assertExists()
    }

    @Test
    fun `two-step sign-in asks for the code, or takes a recovery code`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var who: String? = null
        compose.setContent { DakiyaTheme(dark = true) { SignInScreen(api, BiometricSignIn(context), GoogleSignIn(context)) { who = it.email } } }
        compose.onNodeWithText("Email").performTextInput("me@example.com")
        compose.onNodeWithText("Password").performTextInput("the password")
        compose.onNodeWithText("Sign in").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Two-step sign-in is on. Enter the code from your authenticator app.").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Use a recovery code").performScrollTo().performClick()
        compose.onNodeWithText("Recovery code").performTextInput("abcde-fghij")
        compose.onNodeWithText("Sign in").performScrollTo().performClick()
        compose.waitUntil(5_000) { who != null }
        assertEquals("me@example.com", who)
        assertEquals(listOf(false, true), signedInWith.map { "\"code\":\"abcde-fghij\"" in it })
    }

    @Test
    fun `http and an unverified certificate are chosen on the sign-in screen, each with its warning`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val fresh = DakiyaApi(MemoryStore())
        bothThemes(listOf("https://", "Server", "Verify the server's certificate")) { SignInScreen(fresh, BiometricSignIn(context), GoogleSignIn(context)) {} }
        compose.onNodeWithText("Anyone on the network", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Verify the server's certificate").performClick()
        compose.onNodeWithText("someone pretending to be it", substring = true).assertExists()
        // An address pasted with http:// is taken as it says.
        compose.onNodeWithText("Server").performTextInput("http://192.168.10.5:8025")
        compose.onNodeWithText("192.168.10.5:8025").assertExists()
        compose.onNodeWithText("http://").assertExists()
        compose.onNodeWithText("Anyone on the network", substring = true).assertExists()
        compose.onNodeWithText("Verify the server's certificate").assertDoesNotExist()
    }

    @Test
    fun `a server that lets nobody make a login offers none`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        bothThemes(listOf("Sign in", "Forgot your password?")) { SignInScreen(api, BiometricSignIn(context), GoogleSignIn(context)) {} }
        compose.onNodeWithText("Create a login").assertDoesNotExist()
    }

    @Test
    fun `adding another account`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        bothThemes(listOf("Add another account", "You stay signed in as me@example.com", "Cancel")) {
            SignInScreen(api, BiometricSignIn(context), GoogleSignIn(context), adding = "me@example.com") {}
        }
        // Adding someone beside: no new login made here, and no forgotten password asked for.
        compose.onNodeWithText("Forgot your password?").assertDoesNotExist()
    }

    @Test
    fun `the calendar, an event, and writing one`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = CalendarStore(api, mail)
        bothThemes(listOf("New event")) { CalendarScreen(store, Prefs(context), onMenu = {}, onOpen = {}, onNew = { _, _ -> }) }
    }

    @Test
    fun `an event`() {
        val store = CalendarStore(api, mail)
        settle({ store.load(java.time.Instant.parse("2026-10-01T00:00:00Z"), java.time.Instant.parse("2026-11-01T00:00:00Z")) }) { store.events.value.isNotEmpty() }
        bothThemes(listOf("Card payment", "Every month")) { EventScreen("v1", java.time.Instant.parse("2026-10-25T03:30:00Z").toEpochMilli(), store, onBack = {}, onEdit = {}) }
    }

    @Test
    fun `writing an event`() {
        val store = CalendarStore(api, mail)
        settle({ store.load(java.time.Instant.now(), java.time.Instant.now().plusSeconds(86_400)) }) { store.calendars.value.isNotEmpty() }
        bothThemes(listOf("Save")) { EventEditScreen(null, LocalDate.now(), store, onClose = {}, onSaved = {}) }
    }

    @Test
    fun `contacts, and a contact`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ana Ruiz", "New contact")) { ContactsScreen(api, store, onMenu = {}, onOpen = {}, onNew = {}) }
    }

    @Test
    fun `contacts go in and out as vCard files, and new ones go where chosen`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ana Ruiz")) { ContactsScreen(api, store, onMenu = {}, onOpen = {}, onNew = {}) }
        compose.onNodeWithContentDescription("More").performClick()
        for (text in listOf("Import a vCard file", "Export my contacts", "Where new contacts go")) compose.onNodeWithText(text).assertExists()
    }

    @Test
    fun `where new contacts go is chosen among the places they can be kept`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Where new contacts go", "Dakiya", "Kept in Dakiya only")) { DefaultPlaceDialog(store) {} }
    }

    @Test
    fun `a role that may neither change nor export contacts has no file menu`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ana Ruiz")) { ContactsScreen(api, store, onMenu = {}, onOpen = {}, onNew = {}, mayChange = false, mayExport = false) }
        compose.onNodeWithContentDescription("More").assertDoesNotExist()
    }

    @Test
    fun `an account kept in step whose password stopped working takes a new one`() {
        bothThemes(listOf("Fastmail · me@fastmail.com", "The server refused the password.")) { SyncSources(api, "calendar") }
        compose.onNodeWithContentDescription("New password").performClick()
        compose.onNodeWithText("New app password").assertExists()
    }

    @Test
    fun `an account kept in step that syncs is offered no new password`() {
        bothThemes(listOf("me@icloud.com", "42 contacts")) { SyncSources(api, "contact") }
        compose.onNodeWithContentDescription("New password").assertDoesNotExist()
    }

    @Test
    fun `mail mailcow held back is let through or deleted, but one with a virus is not let through`() {
        mailcowOn = true
        bothThemes(listOf("You won a prize", "From win@spam.example to you@example.com", "spam score 14.2", "Invoice", "Virus", "It carries a virus, so it is not let through from here.")) {
            Quarantine(api)
        }
        compose.onAllNodesWithText("Let it through")[0].assertIsEnabled()
        compose.onAllNodesWithText("Let it through")[1].assertIsNotEnabled()
    }

    @Test
    fun `a contact`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ana Ruiz", "Email")) { ContactScreen("c1", api, store, onBack = {}, onEdit = {}, onWrite = {}) }
        compose.onNodeWithText("Shop", substring = true).assertExists()
        compose.onNodeWithContentDescription("Edit").assertExists()
    }

    @Test
    fun `a group of contacts, to write to all at once`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.groups.value.isNotEmpty() }
        store.shown.value = "g:g1"
        bothThemes(listOf("Family", "Ana Ruiz")) { ContactsScreen(api, store, onMenu = {}, onOpen = {}, onNew = {}, onWrite = {}) }
        compose.onNodeWithContentDescription("Write to group").assertExists()
        compose.onNodeWithText("Ben Okafor").assertDoesNotExist()
    }

    @Test
    fun `a shared address book given to be read takes no new contacts`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        store.shown.value = "b:b1"
        bothThemes(listOf("Directory", "Shared, view only", "Ben Okafor")) { ContactsScreen(api, store, onMenu = {}, onOpen = {}, onNew = {}) }
        compose.onNodeWithText("New contact").assertDoesNotExist()
        compose.onNodeWithText("Ana Ruiz").assertDoesNotExist()
    }

    @Test
    fun `a contact's groups and their recent mail`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.groups.value.isNotEmpty() }
        bothThemes(listOf("Groups", "Family", "Recent mail", "Re: Your order")) { ContactScreen("c1", api, store, onBack = {}, onEdit = {}, onWrite = {}, onOpenMail = {}) }
    }

    @Test
    fun `a new contact chooses where it is kept`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.sources.value.isNotEmpty() }
        bothThemes(listOf("Save in", "My contacts, in Dakiya only")) { ContactEditScreen(null, store, onClose = {}, onSaved = {}) }
    }

    @Test
    fun `the inbox shows sent mail with no reply yet`() {
        val vm = ListViewModel(api, mail)
        bothThemes(listOf("The quote for the deck", "Done")) { ListScreen(vm = vm, mail = mail, onOpen = {}, onCompose = {}, onMenu = {}, onOpenMessage = {}) }
    }

    @Test
    fun `an event with a video call's link offers to join it`() {
        val store = CalendarStore(api, mail)
        settle({ store.load(java.time.Instant.now().minusSeconds(86_400), java.time.Instant.now().plusSeconds(2 * 86_400)) }) { store.events.value.any { it.id == "v2" } }
        bothThemes(listOf("Dentist", "Join the call")) { EventScreen("v2", java.time.Instant.parse("${LocalDate.now()}T15:00:00Z").toEpochMilli(), store, onBack = {}, onEdit = {}) }
    }

    @Test
    fun `a contact in a book shared to be read offers no edit or delete`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ben Okafor")) { ContactScreen("c2", api, store, onBack = {}, onEdit = {}, onWrite = {}) }
        compose.onNodeWithContentDescription("Edit").assertDoesNotExist()
        compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
    }

    @Test
    fun `a rule is made from a message`() {
        val email = EmailDetail(id = "e3", accountId = "a1", mailboxId = "m1", receivedAt = "2026-10-27T02:00:00Z", from = listOf(EmailAddress("Ana Ruiz", "ana.ruiz@example.com")))
        bothThemes(listOf("Make a rule from this", "Mail from Ana Ruiz", "ana.ruiz@example.com", "Leave it in the inbox", "Receipts", "Add rule")) {
            MakeRuleSheet(email, mail, onDismiss = {}, onMade = {})
        }
        // Tried first on recent inbox mail, as on the web: nothing is changed.
        compose.onNodeWithText("Test it").performScrollTo().performClick()
        for (text in listOf("It matches the message you made it from.", "7 of the newest 40 inbox messages match; the newest 2:", "Your receipt", "Order shipped", "Look further back")) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun `a rule is changed whole on the phone, and every field is sent`() {
        bothThemes(listOf("Receipts to their folder", "Add a rule")) { Rules(api, mail) }
        compose.onNodeWithText("Receipts to their folder").performClick()
        for (text in listOf("Edit rule", "When mail arrives and", "receipt", "Except when any of these are true", "boss@example.com", "Receipts", "Until this evening (18:00)", "files@example.com", "Save rule", "Delete")) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithText("Save rule").performScrollTo().performClick()
        compose.waitUntil(5_000) { sentRules.isNotEmpty() }
        val sent = sentRules.first()
        assertTrue(sent, sent.startsWith("PATCH /api/rules/r1 "))
        val body = kotlinx.serialization.json.Json.parseToJsonElement(sent.substringAfter("/api/rules/r1 ")).let { it as kotlinx.serialization.json.JsonObject }
        // Every field, so one turned off is turned off; the folder and snooze in their own shape; no id or mailbox.
        assertEquals(setOf("name", "enabled", "match", "conditions", "exceptions", "stopProcessing", "moveTo", "markRead", "star", "forwardTo", "snooze", "tags"), body.keys)
        assertEquals("""{"folder":"Receipts"}""", body["moveTo"].toString())
        assertEquals("""{"next":"evening"}""", body["snooze"].toString())
        assertEquals("""["files@example.com"]""", body["forwardTo"].toString())
    }

    @Test
    fun `a new rule says what is missing, and sends no empty folder or snooze`() {
        bothThemes(listOf("Add a rule")) { RuleEditorSheet(null, mail, onDismiss = {}, onSaved = {}) }
        compose.onNodeWithText("Add rule").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Give the rule a name.", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(sentRules.isEmpty())
    }

    @Test
    fun `an automatic reply says who it answers`() {
        bothThemes(listOf("All accounts", "me@example.com")) { AutoReplies(api, mail.accounts.value) }
        compose.onNodeWithText("me@example.com").performClick()
        for (text in listOf("Hide advanced options", "Reply only when", "team@example.com", "Never reply when any of these are true", "Add an exception", "Days before the same sender is answered again")) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun `a rule is made for mail like a search`() {
        bothThemes(listOf("Make a rule for mail like this", "Mail like “invoice · From: ana · Attachments · Unread”", "And, as the search asked", "invoice · Attachments", "When it came, whether it is read or flagged, its folder, tag and mentions are not part of a rule.")) {
            SearchRuleSheet("invoice from:ana has:attachment is:unread", mail, onDismiss = {}, onMade = {})
        }
    }

    @Test
    fun `a date of a repeating event is changed alone, or with the rest`() {
        val store = CalendarStore(api, mail)
        settle({ store.load(java.time.Instant.parse("2026-10-01T00:00:00Z"), java.time.Instant.parse("2026-11-01T00:00:00Z")) }) { store.events.value.isNotEmpty() }
        val start = java.time.Instant.parse("2026-10-25T03:30:00Z").toEpochMilli()
        bothThemes(listOf("Card payment", "This date only", "Only this date changes")) { EventEditScreen("v1", LocalDate.now(), store, onClose = {}, onSaved = {}, startMillis = start) }
    }

    @Test
    fun `favourite folders sit at the top of the menu`() {
        bothThemes(listOf("Favourites", "Receipts")) {
            Drawer(
                place = null, accounts = mail.accounts.value, mailboxes = mail.mailboxes.value, api = api, accountId = "a1", photos = emptyMap(),
                onAccount = {}, go = {}, section = "mail", onSection = {}, onSettings = {}, favourites = listOf("m3"),
            )
        }
    }

    @Test
    fun `an address line offers contacts and groups as it is typed`() {
        bothThemes(listOf("New message")) { ComposeScreen(api, mail, mode = null, sourceId = null, mainAccountId = "a1", onClose = {}, onSent = {}) }
        val to = compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0]
        to.performClick()
        to.performTextInput("fam")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Group · 1 person", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Family", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("ana.ruiz@example.com, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `the Screener is a section of the inbox, and its sender is let in or blocked`() {
        val vm = ListViewModel(api, mail)
        bothThemes(listOf("Primary", "Screener")) { ListScreen(vm = vm, mail = mail, onOpen = {}, onCompose = {}, onMenu = {}, screener = true) }
    }

    @Test
    fun `a first-time sender's message from the Screener offers to let them in`() = bothThemes(listOf("First mail from ana.ruiz@example.com", "Let them in", "Block")) {
        MessageScreen(id = "e3", api = api, mail = mail, onBack = {}, onRespond = { _, _ -> }, onMarkedRead = {}, screened = true)
    }

    @Test
    fun `a time can be typed in words`() {
        bothThemes(listOf("Snooze until", "Or type when", "Pick a date and time")) {
            WhenSheet(title = "Snooze until", choices = { snoozeChoices(it) }, onChoose = {}, onDismiss = {}, action = "Snooze")
        }
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("tomorrow 9am")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("9:00", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `searching precisely, with chips`() {
        bothThemes(listOf("From: ana", "Unread", "Mentions me", "Date")) {
            SearchChips(readSearch("from:ana is:unread"), mail, api) {}
        }
    }

    @Test
    fun `searching starts from the searches made lately`() {
        bothThemes(listOf("Recent", "invoice", "From: ana · Unread")) {
            SearchStart("", listOf("invoice", "from:ana is:unread"), api, onSearch = {}, onForget = {}, onFill = {})
        }
    }

    @Test
    fun `searching offers what fits what is typed`() {
        bothThemes(listOf("Search for “inv”", "invoice")) {
            SearchStart("inv", listOf("invoice", "from:ana is:unread"), api, onSearch = {}, onForget = {}, onFill = {})
        }
    }

    @Test
    fun `asking one's inbox`() {
        bothThemes(listOf("Ask your inbox", "When does my flight to Lisbon leave?")) {
            AskInboxSheet("", mail, onOpen = {}, onDismiss = {})
        }
    }

    @Test
    fun `a contact's addresses and numbers are labelled`() {
        val store = ContactsStore(api, mail)
        settle({ store.refresh() }) { store.contacts.value.isNotEmpty() }
        bothThemes(listOf("Ana Ruiz", "Label")) { ContactEditScreen("c1", store, onClose = {}, onSaved = {}) }
    }

    @Test
    fun `guests' busy times show under them, and a clash is said`() {
        val store = CalendarStore(api, mail)
        settle({ store.load(java.time.Instant.parse("2026-10-01T00:00:00Z"), java.time.Instant.parse("2026-11-01T00:00:00Z")) }) { store.events.value.any { it.id == "v3" } }
        bothThemes(listOf("Planning", "When guests are busy", "sam@example.com: busy", "busy at the time you chose")) { EventEditScreen("v3", LocalDate.now(), store, onClose = {}, onSaved = {}) }
    }

    @Test
    fun `a new calendar is named and coloured, or read from a link`() {
        val store = CalendarStore(api, mail)
        bothThemes(listOf("New calendar", "Calendar name", "Add")) { NewCalendarDialog(fromLink = false, store = store, onDone = {}) }
    }

    @Test
    fun `a calendar read from a link`() {
        val store = CalendarStore(api, mail)
        bothThemes(listOf("Add a calendar from a link", "Link", "read-only")) { NewCalendarDialog(fromLink = true, store = store, onDone = {}) }
    }

    @Test
    fun `a calendar of one's own is changed as on the web`() {
        val store = CalendarStore(api, mail)
        val bills = Calendar("k2", "Bills", "#a9c04a")
        bothThemes(listOf("Change Bills", "Calendar name", "Make this the calendar new events go in", "Import a calendar file (.ics) into it", "Download it as a calendar file (.ics)", "Delete this calendar", "Save")) {
            CalendarEditDialog(bills, onlyOne = false, store = store, onDone = {})
        }
    }

    @Test
    fun `a calendar from a link says how often it is fetched, and why the last fetch failed`() {
        val store = CalendarStore(api, mail)
        val holidays = Calendar("k3", "Holidays", "#6fb1ff", access = "view",
            subscription = CalendarSubscription("https://example.com/holidays.ics", 360, "2026-11-29T10:00:00Z", "The link could not be read."))
        bothThemes(listOf("Change Holidays", "How often to fetch it again", "Every 6 hours", "From https://example.com/holidays.ics", "The link could not be read.", "Fetch it now", "Delete this calendar")) {
            CalendarEditDialog(holidays, onlyOne = false, store = store, onDone = {})
        }
    }

    @Test
    fun `a calendar the organisation shares is only made the default or saved as a file`() {
        val store = CalendarStore(api, mail)
        val team = Calendar("k4", "Team", "#58b368", shared = true)
        bothThemes(listOf("Team", "Make this the calendar new events go in", "Download it as a calendar file (.ics)", "Close")) {
            CalendarEditDialog(team, onlyOne = false, store = store, onDone = {})
        }
    }

    @Test
    fun `the formatting bar has the web's tools, and a table's own in a table`() {
        val editor = RichEditorState()
        editor.moved(Formats(inTable = true, block = "h2", align = "center"), 0, 0, true)
        bothThemes(listOf("Row above", "Delete table")) { FormatBar(editor, onLink = {}, onPicture = {}) }
        for (label in listOf("Paragraph style", "Strikethrough", "Text colour", "Highlight", "Alignment", "Quotation", "Insert a table", "Clear formatting")) {
            compose.onNodeWithContentDescription(label).assertExists()
        }
        compose.onNodeWithContentDescription("Text colour").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("No colour", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
