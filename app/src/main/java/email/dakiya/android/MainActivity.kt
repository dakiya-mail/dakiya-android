package email.dakiya.android

import android.os.Bundle
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import email.dakiya.android.data.ThemeChoice
import email.dakiya.android.ui.calendar.CalendarScreen
import email.dakiya.android.ui.calendar.EventEditScreen
import email.dakiya.android.ui.calendar.EventScreen
import email.dakiya.android.ui.contacts.ContactEditScreen
import email.dakiya.android.ui.contacts.ContactScreen
import email.dakiya.android.ui.contacts.ContactsScreen
import email.dakiya.android.ui.list.Drawer
import email.dakiya.android.ui.settings.SettingsScreen
import java.time.LocalDate
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Lock
import email.dakiya.android.ui.list.accountId
import email.dakiya.android.data.senderPicture
import email.dakiya.android.data.senderPictures
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import email.dakiya.android.api.User
import email.dakiya.android.ui.SignInScreen
import email.dakiya.android.ui.compose.ComposeScreen
import email.dakiya.android.ui.list.ListScreen
import email.dakiya.android.ui.list.ListViewModel
import email.dakiya.android.ui.message.MessageScreen
import email.dakiya.android.ui.message.ReplyMode
import email.dakiya.android.ui.theme.DakiyaTheme
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.push.Notifier
import email.dakiya.android.push.Push
import email.dakiya.android.data.SwipeAction
import email.dakiya.android.data.OfflineSync
import android.content.Intent
import email.dakiya.android.i18n.t
import email.dakiya.android.api.SavedSearch
import email.dakiya.android.api.allows
import email.dakiya.android.data.ActionSync
import email.dakiya.android.data.AppLock
import email.dakiya.android.data.GoogleSignIn
import email.dakiya.android.i18n.reportedLanguage
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.ConfirmPassword
import email.dakiya.android.ui.calendar.Menus
import email.dakiya.android.ui.compose.ComposeStart
import email.dakiya.android.ui.contacts.Menus as dakiyaMenus
import email.dakiya.android.ui.list.Place
import email.dakiya.android.ui.list.SectionMenu
import email.dakiya.android.ui.message.PersonActions
import email.dakiya.android.ui.message.WebViews
import email.dakiya.android.widget.InboxWidget

/** A FragmentActivity, as Android's fingerprint sheet needs one. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as DakiyaApp
        // The first WebView of a run starts the web engine, which takes a moment: done once, out of the way.
        window.decorView.postDelayed({ runCatching { WebViews.warm(this) } }, 400)
        setContent {
            // The status and navigation bars follow the theme as it changes, since the screen is not rebuilt for it.
            val prefs by app.prefs.value.collectAsStateWithLifecycle()
            val system = isSystemInDarkTheme()
            val dark = when (prefs.theme) { ThemeChoice.Light -> false; ThemeChoice.Dark -> true; ThemeChoice.System -> system }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            DakiyaTheme(dark) {
                Root(app)
                ConfirmPassword(app.api)
            }
        }
        opened(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** A tapped notification: the message it was about, or the calendar for a reminder. Or back from signing in with Google. */
    private fun opened(intent: Intent?) {
        val app = application as DakiyaApp
        val address = intent?.data?.toString()
        if (intent?.action == Intent.ACTION_VIEW && address != null && GoogleSignIn.isReturn(address)) {
            app.google.returned.value = address
            return
        }
        // An address tapped in another app, or something shared to Dakiya: written once signed in.
        intent?.let { ComposeStart.from(it, packageName) }?.let { app.composing.value = it; return }
        val target = when (intent?.action) {
            // Any app can send this: only an id is taken, never something that would lead elsewhere.
            Notifier.OPEN_EMAIL -> intent.getStringExtra(Notifier.EXTRA_EMAIL)?.takeIf(ID::matches)
            Notifier.OPEN_CALENDAR -> "calendar"
            else -> null
        } ?: return
        // Another person's, of those signed in on the phone: shown as them first.
        val user = intent?.getStringExtra(Notifier.EXTRA_USER)?.takeIf(ID::matches)
        if (user != null && user != app.api.current) app.switching.value = user to target else app.opening.tryEmit(target)
    }
}

private val ID = Regex("[0-9a-fA-F-]{36}")

private sealed interface Session {
    data object Checking : Session
    data object SignedOut : Session
    data class SignedIn(val user: User) : Session
    /** Signing in another person beside [user], who stays signed in. */
    data class Adding(val user: User) : Session
}

@Composable
private fun Root(app: DakiyaApp) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<Session>(if (app.api.hasSession) Session.Checking else Session.SignedOut) }

    /**
     * What the phone keeps (mail, lists, contacts, calendar) is for the person shown, one at a time, as in a browser;
     * it goes when another is shown. Actions waiting offline stay, each made later as the person who did it.
     */
    fun leaveLocal() {
        app.mail.clear()
        app.contacts.clear()
        app.calendar.clear()
        app.lists.clear()
        app.forgetTraces(signedOut = false)
    }

    /** Shows another of the sign-ins the phone holds. False, staying as it was, when Dakiya cannot say who that is. */
    suspend fun switchTo(id: String): Boolean {
        val before = app.api.current
        app.api.current = id
        val user = try {
            app.api.me()
        } catch (e: Exception) {
            app.api.current = before
            android.widget.Toast.makeText(app, e.message ?: t("Cannot reach the Dakiya server."), android.widget.Toast.LENGTH_LONG).show()
            return false
        }
        if (user == null) {
            app.api.current = before
            return false
        }
        leaveLocal()
        session = Session.SignedIn(user)
        return true
    }

    LaunchedEffect(Unit) {
        if (session == Session.Checking) {
            session = try {
                // The person shown last, else, when their sign-in has gone, the first of those left.
                (app.api.me() ?: app.api.current?.let { app.api.current = null; app.api.me() })?.let { Session.SignedIn(it) }
                    ?: Session.SignedOut.also { app.api.forgetSession() }
            } catch (_: Exception) {
                // No connection: open with what the server last said is a session; the lists will say they cannot load.
                Session.SignedIn(User(id = "", email = ""))
            }
        }
    }
    // Back from Google while adding someone, after Android closed the app meanwhile: the adding page finishes it.
    LaunchedEffect(Unit) {
        app.google.returned.collect { back ->
            val shown = session
            val said = back?.let { GoogleSignIn.parse(it) }.orEmpty()
            val purpose = said["purpose"]
            // A mailbox, address book or calendar connected in the browser: finished here, whichever screen is open.
            if (back != null && purpose != null && purpose != "link" && shown is Session.SignedIn) {
                app.google.returned.value = null
                val ticket = said["ticket"]
                // Any page or app can open this address: without a sign-in begun here, or saying what the server never says, it is nothing.
                val secret = app.google.secret ?: return@collect
                if (said["outcome"] !in RETURNS) return@collect
                val outcome = if (said["outcome"] == "code" && ticket != null) runCatching { app.api.finishAppReturn(ticket, secret) }.getOrElse { it.message ?: "failed" } else said["outcome"] ?: "failed"
                app.google.done()
                if (outcome == "connected") runCatching { app.mail.refresh() }
                android.widget.Toast.makeText(app, appReturnSaid(purpose, outcome), android.widget.Toast.LENGTH_LONG).show()
                return@collect
            }
            if (back != null && purpose == null && shown is Session.SignedIn && shown.user.id.isNotEmpty()) session = Session.Adding(shown.user)
        }
    }
    LaunchedEffect(Unit) {
        app.switching.collect { asked ->
            val (user, target) = asked ?: return@collect
            app.switching.value = null
            if (user == app.api.current || switchTo(user)) app.opening.tryEmit(target)
        }
    }
    LaunchedEffect(Unit) {
        app.mail.signedOut.collect {
            // The person shown was signed out (elsewhere, or it ran out): another signed in on the phone is shown instead.
            val left = runCatching { app.api.signIns() }.getOrNull().orEmpty().filter { it.id != app.api.current }
            if (left.isNotEmpty() && switchTo(left.first().id)) return@collect
            app.api.forgetSession()
            app.mail.clear()
            app.contacts.clear()
            app.calendar.clear()
            app.lists.clear()
            app.forgetTraces(signedOut = true)
            OfflineSync.stop(app)
            session = Session.SignedOut
        }
    }

    // Locked with a fingerprint (or the phone's screen lock) when asked for: on opening, and after a minute away.
    val activity = androidx.compose.ui.platform.LocalContext.current as androidx.fragment.app.FragmentActivity
    var locked by remember { mutableStateOf(app.prefs.value.value.appLock && AppLock.available(app)) }
    // Locked, what was on screen is not kept as the picture in recent apps, and the widget shows no mail.
    val lockOn = app.prefs.value.collectAsStateWithLifecycle().value.appLock
    LaunchedEffect(lockOn) {
        if (android.os.Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!lockOn)
        InboxWidget.refresh(app)
    }
    DisposableEffect(Unit) {
        var away = 0L
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                away = android.os.SystemClock.elapsedRealtime()
                // What was read or moved here shows on the home screen too.
                InboxWidget.refresh(app)
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START && away > 0 && app.prefs.value.value.appLock &&
                android.os.SystemClock.elapsedRealtime() - away > AppLock.AWAY_MS && AppLock.available(app)
            ) locked = true
        }
        val process = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle
        process.addObserver(watcher)
        onDispose { process.removeObserver(watcher) }
    }

    Box(Modifier.fillMaxSize()) {
        when (val s = session) {
            Session.Checking -> Box(Modifier.fillMaxSize().background(Dk.colors.bg), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dk.colors.text3) }
            Session.SignedOut -> SignInScreen(app.api, app.biometric, app.google) { user ->
                session = Session.SignedIn(user)
            }
            is Session.Adding -> SignInScreen(app.api, app.biometric, app.google, adding = s.user.email, onCancel = { session = Session.SignedIn(s.user) }) { user ->
                leaveLocal()
                app.api.current = user.id
                session = Session.SignedIn(user)
            }
            is Session.SignedIn -> {
                LaunchedEffect(s) {
                    // Every request says whose it is, from here on.
                    if (s.user.id.isNotEmpty()) app.api.current = s.user.id
                    app.rememberPermissions(s.user)
                    runCatching { app.mail.refresh() }
                    app.mail.startListening()
                    // Signed up for notifications with this server, every time the app opens so the server knows the phone is in use.
                    Push.register(app)
                    // The mail kept for reading offline is brought up to date, and kept so hourly.
                    OfflineSync.schedule(app, app.prefs.value.value)
                    // Anything done while out of reach is made now, if Dakiya can be reached.
                    if (app.mail.actions.waiting.value.isNotEmpty() && app.mail.actions.flush()) app.mail.changed()
                }
                // Each person's screens afresh: nothing of one is left showing for the next.
                androidx.compose.runtime.key(s.user.id) {
                    Mail(
                        app, s.user,
                        onSwitch = { id -> scope.launch { switchTo(id) } },
                        onAdd = { session = Session.Adding(s.user) },
                        onSignOut = { all ->
                            scope.launch {
                                leaveLocal()
                                app.forgetTraces(signedOut = true)
                                OfflineSync.stop(app)
                                Push.unregister(app, everyone = all)
                                app.api.signOut(all)
                                // Someone else still signed in on the phone is shown; else the sign-in page.
                                val left = if (all) emptyList() else runCatching { app.api.signIns() }.getOrNull().orEmpty()
                                if (left.isNotEmpty() && switchTo(left.first().id)) return@launch
                                // Nothing done offline is made for whoever signs in next.
                                app.mail.actions.clear()
                                ActionSync.stop(app)
                                if (!all) app.api.forgetSession()
                                session = Session.SignedOut
                            }
                        },
                    )
                }
            }
        }
        if (locked && session !is Session.SignedOut) {
            Box(Modifier.fillMaxSize().background(Dk.colors.bg))
            // In a window of its own, over any dialog, sheet or menu that was open: those are windows above this page.
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { activity.finish() },
                properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) {
                LockScreen(onBack = { activity.finish() }) { done ->
                    AppLock.ask(activity) { ok -> if (ok) locked = false; done() }
                }
            }
        }
    }
}

/** Dakiya locked: nothing of the mail shows until a fingerprint or the phone's lock is given. Asked for at once. */
@Composable
private fun LockScreen(onBack: () -> Unit, ask: (done: () -> Unit) -> Unit) {
    val c = Dk.colors
    var asking by remember { mutableStateOf(false) }
    fun go() {
        if (asking) return
        asking = true
        ask { asking = false }
    }
    androidx.activity.compose.BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { go() }
    Box(
        Modifier.fillMaxSize().background(c.bg).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Lock, null, tint = c.text3, modifier = Modifier.size(40.dp))
            androidx.compose.material3.Text(t("Dakiya is locked"), color = c.text, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
            androidx.compose.material3.TextButton(onClick = ::go) { androidx.compose.material3.Text(t("Unlock"), color = c.text) }
        }
    }
}

@Composable
private fun Mail(app: DakiyaApp, user: User, onSwitch: (String) -> Unit, onAdd: () -> Unit, onSignOut: (all: Boolean) -> Unit) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val list: ListViewModel = viewModel(key = "list-${user.id}", factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ListViewModel(app.api, app.mail, app.lists) as T
    })
    val prefs by app.prefs.value.collectAsStateWithLifecycle()
    val accounts by app.mail.accounts.collectAsStateWithLifecycle()
    val mailboxes by app.mail.mailboxes.collectAsStateWithLifecycle()
    val tags by app.mail.tags.collectAsStateWithLifecycle()
    val searches by app.mail.searches.collectAsStateWithLifecycle()
    val runningSearch by list.queryFlow.collectAsStateWithLifecycle()
    // A kept search to forget, asked about first: the cross is close to the row that runs it.
    var forgetting by remember { mutableStateOf<SavedSearch?>(null) }
    val place by list.placeFlow.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(place) { selectedAccountId = place.accountId }
    // Each account's face on the menu's rail: the owner's photo from contacts, when there is one.
    val contacts by app.contacts.contacts.collectAsStateWithLifecycle()
    val calendarList by app.calendar.calendars.collectAsStateWithLifecycle()
    LaunchedEffect(drawer.isOpen) {
        if (drawer.isOpen && !app.contacts.loaded.value) runCatching { app.contacts.refresh() }
    }
    // Sender pictures are chosen on the web: read again each time the app comes back to the front.
    var pictures by remember { mutableStateOf(user.senderPictures) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) scope.launch {
                runCatching { app.api.me() }.getOrNull()?.let {
                    pictures = it.senderPictures
                    app.rememberPermissions(it)
                    // The server writes reminders and the like in the language the phone shows Dakiya in.
                    val lang = reportedLanguage()
                    if (it.language != lang) runCatching { app.api.setLanguage(lang) }
                }
            }
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    // Contacts' photos by address, for senders' pictures; loaded once the app opens.
    LaunchedEffect(Unit) { if (!app.contacts.loaded.value) runCatching { app.contacts.refresh() } }
    val contactPhotos = remember(contacts) {
        contacts.flatMap { contact -> (listOf(contact.email) + contact.emails).filter { it.isNotBlank() }.mapNotNull { e -> contact.photoUrl?.let { e.lowercase() to it } } }.toMap()
    }
    val accountPhotos = remember(accounts, contacts) {
        accounts.mapNotNull { account ->
            // Its own picture first; else its owner's photo when their contact has one.
            account.photoUrl?.let { return@mapNotNull account.id to it }
            contacts.firstOrNull { contact -> contact.email.equals(account.address, true) || contact.emails.any { it.equals(account.address, true) } }?.photoUrl?.let { account.id to it }
        }.toMap()
    }
    // A role may read and sort mail without sending or deleting it: those ways in are left out, as on the web.
    val permissions by app.permissions.collectAsStateWithLifecycle()
    val maySend = allows(permissions, "mail_send")
    val mayDelete = allows(permissions, "mail_delete")
    val mayContacts = allows(permissions, "contacts", "view")
    val mayAddContacts = allows(permissions, "contacts", "edit")
    val contactScope by app.contacts.shown.collectAsStateWithLifecycle()
    val contactBooks by app.contacts.books.collectAsStateWithLifecycle()
    val contactGroups by app.contacts.groups.collectAsStateWithLifecycle()
    // The reader's VIPs, for a person's card; loaded once the app opens, and kept as the card changes them.
    var vips by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) { runCatching { app.api.vips() }.onSuccess { vips = it.map(String::lowercase).toSet() } }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val section = when {
        route.startsWith("calendar") || route.startsWith("event") -> "calendar"
        route.startsWith("contact") -> "contacts"
        route.startsWith("settings") -> "settings"
        else -> "mail"
    }
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    // The top screens of each part: going to one leaves whatever was open before it.
    fun goTop(top: String) {
        scope.launch { drawer.close() }
        nav.navigate(top) {
            popUpTo("list") { inclusive = false; saveState = top != "settings" }
            launchSingleTop = true
            restoreState = top != "settings"
        }
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    // Where a tapped notification goes, taken once.
    LaunchedEffect(Unit) {
        app.composing.collect { started -> if (started != null) nav.navigate("compose-started") { launchSingleTop = true } }
    }
    LaunchedEffect(Unit) {
        app.opening.collect { target ->
            app.opening.resetReplayCache()
            if (target == "calendar") goTop("calendar") else nav.navigate("message/$target") { launchSingleTop = true }
        }
    }
    // Android 13 and later ask before an app may show notifications; asked once, as soon as the server is known to send them.
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    val pushReady by Push.ready.collectAsStateWithLifecycle()
    LaunchedEffect(pushReady) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && (pushReady || Push.available(app)) && !app.prefs.value.value.askedNotifications &&
            androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            app.prefs.update { it.copy(askedNotifications = true) }
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    forgetting?.let { search ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(t("Remove the saved search {name}", "name" to search.name)) },
            text = { Text(search.query) },
            confirmButton = {
                TextButton(onClick = {
                    forgetting = null
                    scope.launch {
                        runCatching { app.mail.removeSearch(search.id) }.onFailure { e ->
                            android.widget.Toast.makeText(app, e.message ?: t("Cannot reach the Dakiya server."), android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(t("Remove")) }
            },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text(t("Cancel")) } },
            containerColor = Dk.colors.panel,
        )
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        // Opened from the menu button only, so dragging a row right archives it instead; a drag still closes it.
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(0.92f), windowInsets = WindowInsets(0, 0, 0, 0), drawerContainerColor = Dk.colors.panel, drawerContentColor = Dk.colors.text) {
                Drawer(
                    place = if (section == "mail") place else null, accounts = accounts, mailboxes = mailboxes, tags = tags,
                    openAccounts = prefs.openAccounts,
                    searches = searches, activeSearch = runningSearch,
                    onSearch = { text -> list.searchFor(text); goTop("list") },
                    onRemoveSearch = { forgetting = it },
                    onToggleAccount = { id -> app.prefs.update { p -> p.copy(openAccounts = if (id in p.openAccounts) p.openAccounts - id else p.openAccounts + id) } },
                    go = { to -> list.show(to); goTop("list") },
                    api = app.api, accountId = selectedAccountId, photos = accountPhotos,
                    onAccount = { id -> selectedAccountId = id; list.show(Place.View("inbox", id)); nav.popBackStack("list", false) },
                    section = section, onSection = { s -> goTop(s) },
                    favourites = prefs.favouriteFolders,
                    newFolder = { accountId, name ->
                        val made = app.api.createFolder(accountId, name)
                        app.mail.refresh()
                        list.show(Place.Folder(made.id, accountId)); goTop("list")
                    },
                    onSettings = { scope.launch { drawer.close() }; nav.navigate("settings") { launchSingleTop = true } },
                    other = when (section) {
                        // Calendar's own menu: its calendars, each shown or hidden, as the web's calendar sidebar.
                        "calendar" -> {
                            val shown = calendarList.count { it.id !in prefs.hiddenCalendars }
                            SectionMenu(
                                t("Calendars"), if (shown == calendarList.size) t("All {size} shown", "size" to calendarList.size) else t("{shown} of {size} shown", "shown" to shown, "size" to calendarList.size),
                            ) {
                                with(Menus) {
                                    calendars(calendarList, prefs.hiddenCalendars, { hidden -> app.prefs.update { it.copy(hiddenCalendars = hidden) } },
                                        onAdd = if (allows(permissions, "calendar")) ({ kind -> scope.launch { drawer.close() }; app.calendar.newCalendarAsked.value = kind }) else null,
                                        onEdit = if (allows(permissions, "calendar")) ({ cal -> scope.launch { drawer.close() }; app.calendar.changeCalendarAsked.value = cal.id }) else null)
                                }
                            }
                        }
                        "contacts" -> SectionMenu(t("Contacts"), tn(contacts.size, "{n} person", "{n} people")) {
                            with(dakiyaMenus) {
                                contacts(
                                    current = contactScope, contacts = contacts, books = contactBooks, groups = contactGroups,
                                    onPick = { key -> app.contacts.shown.value = key; goTop("contacts") },
                                    onNewGroup = if (mayContacts) ({ app.contacts.newGroupAsked.value = true; goTop("contacts") }) else null,
                                )
                            }
                        }
                        else -> null
                    },
                )
            }
        },
    ) {
        // Screens slide in and out quickly, instead of the default slow cross-fade.
        NavHost(
            nav, startDestination = "list",
            enterTransition = { slideInHorizontally(tween(220)) { it / 6 } + fadeIn(tween(160)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(160)) },
            popExitTransition = { slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(140)) },
        ) {
            composable("list") {
                ListScreen(
                    vm = list, mail = app.mail,
                    onOpen = { row ->
                        list.markedRead(row.id)
                        // From the Screener, the message offers to let its sender in or block them.
                        nav.navigate("message/${row.id}" + if (list.inScreener) "?screened=true" else "")
                    },
                    onCompose = if (maySend) ({ nav.navigate("compose") }) else null,
                    onOpenDraft = if (maySend) ({ id -> nav.navigate("compose?draft=$id") }) else null,
                    onOpenMessage = { id -> nav.navigate("message/$id") },
                    onMenu = openMenu,
                    swipeRight = prefs.swipeRight.takeIf { mayDelete || it != SwipeAction.Delete } ?: SwipeAction.Nothing,
                    swipeLeft = prefs.swipeLeft.takeIf { mayDelete || it != SwipeAction.Delete } ?: SwipeAction.Nothing,
                    mayDelete = mayDelete,
                    sections = prefs.inboxSections,
                    screener = prefs.screener,
                    dateHeadings = prefs.dateHeadings,
                    favourites = prefs.favouriteFolders,
                    onFavourite = { id -> app.prefs.update { p -> p.copy(favouriteFolders = if (id in p.favouriteFolders) p.favouriteFolders - id else p.favouriteFolders + id) } },
                    recentSearches = prefs.recentSearches,
                    onRecentSearches = { kept -> app.prefs.update { it.copy(recentSearches = kept) } },
                    mayMakeRules = allows(permissions, "rules"),
                    pictureOf = { row -> senderPictures(pictures, row.from.firstOrNull()?.address?.lowercase()?.let { contactPhotos[it] }, row.senderLogo, row.senderLogos) },
                )
            }
            composable("message/{id}?screened={screened}", arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("screened") { type = NavType.BoolType; defaultValue = false })) { e ->
                val id = e.arguments?.getString("id") ?: return@composable
                // Read here, so its notification has done its job.
                LaunchedEffect(id) { Notifier.cancelMail(app, id) }
                MessageScreen(
                    id = id, api = app.api, mail = app.mail, alwaysShowPictures = prefs.alwaysShowPictures,
                    pictureOf = { address, logo, logos -> senderPicture(pictures, address?.lowercase()?.let { contactPhotos[it] }, logo, logos) },
                    onBack = { nav.popBackStack() },
                    onRespond = { mode, emailId -> nav.navigate("compose?mode=${mode.name}&source=$emailId") },
                    onMarkedRead = list::markedRead,
                    maySend = maySend, mayDelete = mayDelete, me = user.id,
                    onOpenDraft = if (maySend) ({ draftId -> nav.navigate("compose?draft=$draftId") }) else null,
                    mayMakeRules = allows(permissions, "rules"),
                    screened = e.arguments?.getBoolean("screened") == true,
                    person = PersonActions(
                        contacts = contacts, vips = vips,
                        onWrite = if (maySend) { address -> nav.navigate("compose?to=" + Uri.encode(address)) } else null,
                        onSearch = { address ->
                            list.searchFor(address)
                            if (!nav.popBackStack("list", false)) nav.navigate("list")
                        },
                        onOpenContact = if (mayContacts) { contact -> nav.navigate("contact/${contact.id}") } else null,
                        onAdd = if (mayAddContacts) { input -> app.contacts.create(input) } else null,
                        onVip = { address, vip ->
                            vips = if (vip) app.api.addVip(address).toSet() else app.api.removeVip(address).toSet()
                        },
                    ),
                )
            }
            composable(
                "compose?mode={mode}&source={source}&to={to}&draft={draft}",
                arguments = listOf(
                    navArgument("draft") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("source") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { e ->
                val mode = e.arguments?.getString("mode")?.let { runCatching { ReplyMode.valueOf(it) }.getOrNull() }
                ComposeScreen(
                    api = app.api, mail = app.mail, mode = mode, sourceId = e.arguments?.getString("source"), mainAccountId = user.mainAccountId,
                    initialTo = e.arguments?.getString("to"),
                    draftId = e.arguments?.getString("draft"),
                    onClose = { nav.popBackStack() },
                    onSent = { nav.popBackStack() },
                )
            }
            composable("compose-started") {
                // Taken once: Back leaves it, and it does not come again.
                val started = remember { app.composing.value.also { app.composing.value = null } }
                ComposeScreen(
                    api = app.api, mail = app.mail, mode = null, sourceId = null, mainAccountId = user.mainAccountId,
                    started = started, onClose = { nav.popBackStack() }, onSent = { nav.popBackStack() },
                )
            }
            composable("settings") {
                SettingsScreen(user = user, api = app.api, mail = app.mail, prefs = app.prefs, biometric = app.biometric, onBack = { nav.popBackStack() }, onSignOut = onSignOut, onSwitch = onSwitch, onAdd = onAdd)
            }
            composable("calendar") {
                CalendarScreen(
                    store = app.calendar, prefs = app.prefs, onMenu = openMenu,
                    onOpen = { o -> nav.navigate("event/${o.event.id}?start=${o.start.toEpochMilli()}") },
                    onNew = { day, hour -> nav.navigate("event-edit?day=$day" + (hour?.let { "&hour=$it" } ?: "")) },
                )
            }
            composable(
                "event/{id}?start={start}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("start") { type = NavType.LongType; defaultValue = 0L }),
            ) { e ->
                val id = e.arguments?.getString("id") ?: return@composable
                EventScreen(
                    eventId = id, startMillis = e.arguments?.getLong("start") ?: 0L, store = app.calendar,
                    onBack = { nav.popBackStack() },
                    // A repeating event's date is opened by when it starts, to change it alone or with others.
                    onEdit = { start -> nav.navigate("event-edit?id=$id" + (start?.let { "&start=$it" } ?: "")) },
                )
            }
            composable(
                "event-edit?id={id}&day={day}&hour={hour}&start={start}",
                arguments = listOf(
                    navArgument("start") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("day") { type = NavType.StringType; nullable = true; defaultValue = null },
                    // An hour tapped on the calendar's grid, or -1.
                    navArgument("hour") { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { e ->
                val day = e.arguments?.getString("day")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val start = e.arguments?.getLong("start")?.takeIf { it >= 0 }
                EventEditScreen(eventId = e.arguments?.getString("id"), day = day, store = app.calendar, onClose = { nav.popBackStack() },
                    // A date of a repeating event may have moved: back to the calendar, which shows where it is now.
                    onSaved = { nav.popBackStack(); if (start != null) nav.popBackStack() },
                    hour = e.arguments?.getInt("hour")?.takeIf { it >= 0 }, startMillis = start)
            }
            composable("contacts") {
                ContactsScreen(
                    api = app.api, store = app.contacts, onMenu = openMenu,
                    onOpen = { id -> nav.navigate("contact/$id") },
                    onNew = { place -> nav.navigate("contact-edit" + (place?.let { "?place=" + Uri.encode(it) } ?: "")) },
                    onWrite = if (maySend) { addresses -> nav.navigate("compose?to=" + Uri.encode(addresses)) } else null,
                    mayChange = mayAddContacts, mayExport = allows(permissions, "contacts_export", "view"),
                )
            }
            composable("contact/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments?.getString("id") ?: return@composable
                ContactScreen(
                    id = id, api = app.api, store = app.contacts, onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("contact-edit?id=$id") },
                    onWrite = { address -> nav.navigate("compose?to=" + Uri.encode(address)) },
                    onOpenMail = { emailId -> nav.navigate("message/$emailId") },
                )
            }
            composable(
                "contact-edit?id={id}&place={place}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    // For a new contact: the address book it starts in, as ContactScope keys it.
                    navArgument("place") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { e ->
                val id = e.arguments?.getString("id")
                ContactEditScreen(
                    id = id, store = app.contacts, onClose = { nav.popBackStack() },
                    onSaved = { saved -> nav.popBackStack(); if (id == null) nav.navigate("contact/$saved") },
                    place = e.arguments?.getString("place"),
                )
            }
        }
    }
}

/** What the server's return address may say of a sign-in. */
private val RETURNS = setOf("code", "connected", "declined", "refused", "too_many", "no_contacts", "failed")

/** What a sign-in finished in the app came to, in words. */
private fun appReturnSaid(purpose: String, outcome: String): String {
    val service = if (purpose == "yahoo-mail") t("Yahoo") else t("Google")
    return when (outcome) {
        "connected" -> when (purpose) {
            "google-contacts" -> t("Google's contacts are connected. They sync in a moment.")
            "google-calendar" -> t("Google's calendars are connected. They sync in a moment.")
            else -> t("Connected. Its mail syncs in a moment.")
        }
        "declined" -> t("{service} was not given permission, so nothing was added.", "service" to service)
        "refused" -> t("Signed in with {service}, but its mail server refused the mailbox. Try again, or add it with an app password.", "service" to service)
        "too_many" -> t("You can add 50 mail accounts at most. Remove one first.")
        "no_contacts" -> t("Google did not allow Dakiya your contacts. Try again and allow them.")
        "failed" -> t("Signing in with {service} did not work. Try again.", "service" to service)
        else -> outcome
    }
}
