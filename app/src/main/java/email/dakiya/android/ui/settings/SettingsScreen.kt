package email.dakiya.android.ui.settings

import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Edit
import email.dakiya.android.data.AppPrefs
import email.dakiya.android.data.OFFLINE_ATTACHMENT_MB
import email.dakiya.android.data.OFFLINE_DAY_CHOICES
import email.dakiya.android.data.OFFLINE_MB_CHOICES
import email.dakiya.android.data.OfflineSync
import email.dakiya.android.ui.storageSize
import email.dakiya.android.ui.longTime
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.fragment.app.FragmentActivity
import email.dakiya.android.data.BiometricSignIn
import email.dakiya.android.data.SavedSignIn
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import email.dakiya.android.push.Push
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Done
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import email.dakiya.android.BuildConfig
import email.dakiya.android.api.Account
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MicrosoftStart
import email.dakiya.android.api.User
import email.dakiya.android.api.allows
import email.dakiya.android.data.MailStore
import email.dakiya.android.data.Prefs
import email.dakiya.android.data.SwipeAction
import email.dakiya.android.data.ThemeChoice
import email.dakiya.android.ui.list.parseColor
import email.dakiya.android.ui.storageText
import email.dakiya.android.api.AccountStorage
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.serverText
import email.dakiya.android.i18n.tn
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.SignIn
import email.dakiya.android.data.AppLock
import email.dakiya.android.data.Crash
import email.dakiya.android.data.Crashes
import email.dakiya.android.ui.Avatar
import email.dakiya.android.ui.shortTime
import email.dakiya.android.ui.squarePicture
import email.dakiya.android.ui.theme.dkSwitchColors

/** Where the app's source is; a changed app given to others should name its own. */
private const val SOURCE_URL = "https://github.com/dakiya-mail/dakiya-android"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: User, api: DakiyaApi, mail: MailStore, prefs: Prefs, biometric: BiometricSignIn, onBack: () -> Unit,
    /** Signs out of the person shown, or with true, of everyone signed in on the phone. */
    onSignOut: (all: Boolean) -> Unit,
    /** Shows another person signed in on the phone. */
    onSwitch: (String) -> Unit = {},
    /** Signs another person in beside this one. */
    onAdd: () -> Unit = {},
) {
    val c = Dk.colors
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    val p by prefs.value.collectAsStateWithLifecycle()
    var reconnecting by remember { mutableStateOf<Account?>(null) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var addingAccount by remember { mutableStateOf(false) }
    // The account a picture is being chosen for, and what went wrong saving one.
    var picturing by remember { mutableStateOf<Account?>(null) }
    var pictureProblem by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        val account = picturing ?: return@rememberLauncherForActivityResult
        picturing = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            pictureProblem = runCatching {
                val photo = squarePicture(context, uri) ?: error(t("That picture could not be read."))
                api.setAccountPhoto(account.id, photo)
                mail.refresh()
            }.exceptionOrNull()?.let { it.message ?: t("The picture could not be saved.") }
        }
    }
    // The person's own picture, as last saved here (the user passed in is as the screen opened).
    var myPhoto by remember(user.photoUrl) { mutableStateOf(user.photoUrl) }
    var myPictureMenu by remember { mutableStateOf(false) }
    var myPictureProblem by remember { mutableStateOf<String?>(null) }
    // Everyone signed in on the phone, to switch between.
    var signIns by remember { mutableStateOf(emptyList<SignIn>()) }
    fun saveMyPhoto(photo: suspend () -> String?) {
        scope.launch {
            myPictureProblem = runCatching {
                myPhoto = api.setMyPhoto(photo()).photoUrl
                signIns = api.signIns()
            }.exceptionOrNull()?.let { it.message ?: t("The picture could not be saved.") }
        }
    }
    val pickMine = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) saveMyPhoto { squarePicture(context, uri) ?: error(t("That picture could not be read.")) }
    }
    // A page of its own, opened from the list below; null for this one.
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    page?.let { open ->
        SettingsPage(open, user, api, mail, accounts, onBack = { page = null })
        return
    }
    // Whether signing out is of this person (false) or everyone (true), while asked.
    var confirmSignOut by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { runCatching { mail.refresh() } }
    LaunchedEffect(Unit) { runCatching { signIns = api.signIns() } }
    val others = signIns.filter { it.id != user.id }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.text, navigationIconContentColor = c.text2),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) } },
                title = { Text(t("Settings")) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Heading(t("Mail accounts"))
            Card {
                if (accounts.isEmpty()) Text(t("No mail accounts yet. Add them on the web."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                accounts.forEachIndexed { i, account ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    AccountRow(
                        account, api, onReconnect = { reconnecting = account },
                        onChoosePicture = {
                            picturing = account
                            pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onRemovePicture = { scope.launch { pictureProblem = runCatching { api.setAccountPhoto(account.id, null); mail.refresh() }.exceptionOrNull()?.message } },
                        onEdit = { editingAccount = account },
                        onCheck = { api.checkAccount(account.id); mail.refresh() },
                    )
                }
                if (allows(user.permissions, "accounts")) {
                    if (accounts.isNotEmpty()) HorizontalDivider(color = c.line)
                    SettingRow(t("Add a mail account"), null, onClick = { addingAccount = true })
                }
            }
            pictureProblem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            Text(t("Tap an account's picture to change it, rename or remove it, or to sign in to it again."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

            Spacer(Modifier.height(8.dp))
            PageRows(listOf("sending", "temporary", "quarantine", "import")) { page = it }

            val teamAccounts = accounts.filter { it.shared }
            if (teamAccounts.isNotEmpty()) {
                SubHeading(t("Team mailboxes"))
                TeamMailboxSettings(user, api)
            }

            Heading(t("Mail"))
            PageRows(listOf("rules", "auto-replies", "vips", "senders")) { page = it }

            SubHeading(t("Tags"))
            TagSettings(mail)

            SubHeading(t("Swipe on a message"))
            Card {
                SwipeChoice(t("Swipe right"), p.swipeRight) { a -> prefs.update { it.copy(swipeRight = a) } }
                HorizontalDivider(color = c.line)
                SwipeChoice(t("Swipe left"), p.swipeLeft) { a -> prefs.update { it.copy(swipeLeft = a) } }
            }

            Heading(t("Writing"))
            PageRows(listOf("templates", "links")) { page = it }

            Heading(t("Appearance"))
            Card {
                ThemeChoice.entries.forEachIndexed { i, choice ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    Row(Modifier.fillMaxWidth().clickable { prefs.update { it.copy(theme = choice) } }.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = p.theme == choice, onClick = { prefs.update { it.copy(theme = choice) } })
                        Text(choice.label, color = c.text, fontSize = 15.sp)
                    }
                }
            }

            Heading(t("Reading"))
            Card {
                Row(Modifier.fillMaxWidth().clickable { prefs.update { it.copy(alwaysShowPictures = !it.alwaysShowPictures) } }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Always show pictures"), color = c.text, fontSize = 15.sp)
                        Text(t("Pictures from senders' servers load without asking. They still come through Dakiya, so senders do not see where you are."), color = c.text3, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = p.alwaysShowPictures, onCheckedChange = { on -> prefs.update { it.copy(alwaysShowPictures = on) } },
                        colors = dkSwitchColors(),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Card {
                SettingRow(t("Inbox sections"), t("Primary mail apart from newsletters, receipts and notifications, as Gmail's tabs."), onClick = { prefs.update { it.copy(inboxSections = !it.inboxSections) } }) {
                    Switch(checked = p.inboxSections, onCheckedChange = { on -> prefs.update { it.copy(inboxSections = on) } }, colors = dkSwitchColors())
                }
                SettingRow(t("Screener"), t("Mail from someone you have never written to, and who is not in your contacts or safe senders, waits under Screener until you let them in or block them."), onClick = { prefs.update { it.copy(screener = !it.screener) } }) {
                    Switch(checked = p.screener, onCheckedChange = { on -> prefs.update { it.copy(screener = on) } }, colors = dkSwitchColors())
                }
                SettingRow(t("Date headings"), t("Break the list up under Today, Yesterday and earlier dates."), onClick = { prefs.update { it.copy(dateHeadings = !it.dateHeadings) } }) {
                    Switch(checked = p.dateHeadings, onCheckedChange = { on -> prefs.update { it.copy(dateHeadings = on) } }, colors = dkSwitchColors())
                }
            }

            Spacer(Modifier.height(8.dp))
            PageRows(listOf("pictures")) { page = it }

            Heading(t("Notifications"))
            Announcing(api, user)
            Spacer(Modifier.height(12.dp))
            NotificationSettings(user, api, accounts)


            Heading(t("Reading offline"))
            OfflineSettings(p, prefs, mail)

            Heading(t("Contacts and calendars"))
            PageRows(listOf("contact-sources", "calendar-sources", "groups")) { page = it }

            Heading(t("Security"))
            PageRows(listOf("security", "agents")) { page = it }

            // Read again on coming back, as a fingerprint may have just been added in Android's settings.
            var fingerprints by remember { mutableStateOf(biometric.available()) }
            var noFingerprintYet by remember { mutableStateOf(biometric.notSetUp()) }
            val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle) {
                val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { fingerprints = biometric.available(); noFingerprintYet = biometric.notSetUp() }
                }
                lifecycle.addObserver(watcher)
                onDispose { lifecycle.removeObserver(watcher) }
            }
            if (fingerprints) {
                SubHeading(t("Signing in"))
                FingerprintSignIn(user, api, biometric)
            } else if (noFingerprintYet) {
                SubHeading(t("Signing in"))
                Card {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val enroll = if (android.os.Build.VERSION.SDK_INT >= 30) {
                                Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)
                            } else {
                                Intent(Settings.ACTION_SECURITY_SETTINGS)
                            }
                            runCatching { context.startActivity(enroll) }.onFailure { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                        }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Sign in with my fingerprint"), color = c.text, fontSize = 15.sp)
                            Text(t("Add a fingerprint to this phone first. Tap to open Android's settings."), color = c.text3, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Asked for on opening, and after a minute away; only where the phone has a fingerprint or a screen lock.
            if (AppLock.available(context)) {
                SubHeading(t("Lock"))
                Card {
                    SettingRow(t("Lock Dakiya"), t("Ask for your fingerprint, or the phone's screen lock, to open Dakiya and after a minute away."), onClick = { prefs.update { it.copy(appLock = !it.appLock) } }) {
                        Switch(checked = p.appLock, onCheckedChange = { on -> prefs.update { it.copy(appLock = on) } }, colors = dkSwitchColors())
                    }
                }
            }

            // Only where the person's role allows it, as on the web.
            if (user.permissions["smime"] == "edit") {
                SubHeading(t("S/MIME"))
                SmimeSettings(api)
            }

            Heading(t("Signed in"))
            Card {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Their own picture, shown beside their sign-in here and on the web: tap to choose or remove it.
                    Box {
                        Box(Modifier.size(40.dp).clip(CircleShape).then(if (user.photoLocked) Modifier else Modifier.clickable(onClickLabel = if (myPhoto != null) t("Change picture") else t("Choose picture")) { myPictureMenu = true })) {
                            SignInPicture(api, user.email, myPhoto)
                        }
                        DkMenu(expanded = myPictureMenu, onDismissRequest = { myPictureMenu = false }) {
                            DkMenuItem(if (myPhoto != null) t("Change picture") else t("Choose picture"), Icons.Outlined.Image, onClick = {
                                myPictureMenu = false
                                pickMine.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                            if (myPhoto != null) DkMenuItem(t("Remove picture"), Icons.Outlined.HideImage, onClick = { myPictureMenu = false; saveMyPhoto { null } })
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user.email, color = c.text, fontSize = 15.sp)
                        Text(api.serverUrl.orEmpty().removePrefix("https://") + if (api.checksCertificate(api.serverUrl.orEmpty())) "" else " · " + t("certificate not verified"), color = c.text3, fontSize = 12.sp)
                    }
                    if (others.isNotEmpty()) Icon(Icons.Filled.Done, t("Shown now"), tint = c.text2, modifier = Modifier.size(18.dp))
                }
                // The others signed in on the phone: one tap shows them instead.
                others.forEach { other ->
                    HorizontalDivider(color = c.line)
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel = t("Switch to {email}", "email" to other.email)) { onSwitch(other.id) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape)) { SignInPicture(api, other.email, other.photoUrl) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(other.email, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (other.administrative) t("Administration") else t("Mail"), color = c.text3, fontSize = 12.sp)
                        }
                        Text(t("Switch"), color = c.text2, fontSize = 14.sp)
                    }
                }
                HorizontalDivider(color = c.line)
                // A browser and a phone hold up to four.
                if (signIns.size < 4) {
                    Text(t("Add another account"), color = c.text, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable { onAdd() }.padding(16.dp))
                    HorizontalDivider(color = c.line)
                }
                Text(
                    if (others.isNotEmpty()) t("Sign out of {email}", "email" to user.email) else t("Sign out"), color = c.important, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clickable { confirmSignOut = false }.padding(16.dp),
                )
                if (others.isNotEmpty()) {
                    HorizontalDivider(color = c.line)
                    Text(t("Sign out of all accounts"), color = c.important, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable { confirmSignOut = true }.padding(16.dp))
                }
            }
            when {
                user.photoLocked -> Text(t("Your organisation sets your picture, in its directory."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                user.photoFromDirectory -> Text(t("Until you choose one, your picture is the one in your organisation's directory, if it has one."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            myPictureProblem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            if (others.isNotEmpty()) Text(t("Mail kept on the phone for reading offline is for the account shown; switching fetches the other's again."), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            Text(t("Dakiya for Android {VERSION_NAME}", "VERSION_NAME" to BuildConfig.VERSION_NAME), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 20.dp))
            val around = LocalContext.current
            var crash by remember { mutableStateOf<Crash?>(null) }
            LaunchedEffect(Unit) { crash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Crashes.last(around) } }
            crash?.let { last ->
                Text(t("Dakiya stopped by itself on {when}. The details stay on this phone unless you copy them to someone.", "when" to longTime(last.at.toString())), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                Text(t("Copy the details"), color = c.text2, fontSize = 13.sp, textDecoration = TextDecoration.Underline, modifier = Modifier.clickable {
                    around.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Dakiya", last.details))
                }.padding(vertical = 12.dp))
            }
            val browser = LocalUriHandler.current
            // The licence (AGPL) asks that those who use the app can get its source.
            Text(t("Source code"), color = c.text2, fontSize = 13.sp, textDecoration = TextDecoration.Underline, modifier = Modifier.clickable { runCatching { browser.openUri(SOURCE_URL) } }.padding(vertical = 12.dp))
        }
    }

    reconnecting?.let { account -> ReconnectDialog(account, api, mail, onDone = { reconnecting = null }) }
    editingAccount?.let { account -> EditAccountDialog(api, mail, account, onDone = { editingAccount = null }) }
    if (addingAccount) AddAccountDialog(api, mail, accounts.size, onDone = { addingAccount = false })
    confirmSignOut?.let { all ->
        AlertDialog(
            onDismissRequest = { confirmSignOut = null },
            title = { Text(if (all || others.isEmpty()) t("Sign out of Dakiya on this phone?") else t("Sign out of {email} on this phone?", "email" to user.email)) },
            text = { Text(t("Your mail stays on the server. You can sign in again any time.")) },
            confirmButton = { TextButton(onClick = { confirmSignOut = null; onSignOut(all) }) { Text(t("Sign out"), color = c.important) } },
            dismissButton = { TextButton(onClick = { confirmSignOut = null }) { Text(t("Cancel"), color = c.text2) } },
            containerColor = c.panel,
        )
    }
}

@Composable
internal fun Heading(text: String) {
    Text(text, color = Dk.colors.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

/** A heading within a group, for a part of it that has its own settings. */
@Composable
private fun SubHeading(text: String) {
    Text(text, color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

/** The group's pages, each a row that opens it. */
@Composable
private fun PageRows(ids: List<String>, open: (String) -> Unit) {
    val c = Dk.colors
    Card {
        ids.mapNotNull { id -> SETTINGS_PAGES.firstOrNull { it.id == id } }.forEachIndexed { i, entry ->
            if (i > 0) HorizontalDivider(color = c.line)
            SettingRow(entry.title, entry.detail, onClick = { open(entry.id) })
        }
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    val c = Dk.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.panel)) { content() }
}

/** Whether the signed-in user reconnects it: one they connected, not one an administrator gave them. */
private fun ownsIt(account: Account) = !account.shared && account.access == "full"

@Composable
private fun AccountRow(account: Account, api: DakiyaApi, onReconnect: () -> Unit, onChoosePicture: () -> Unit, onRemovePicture: () -> Unit, onEdit: () -> Unit, onCheck: suspend () -> Unit = {}) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkProblem by remember { mutableStateOf<String?>(null) }
    val status = when {
        account.signInRefused -> t("Signed out")
        account.lastError != null -> t("Sync problem")
        account.lastSyncAt != null -> t("Connected · synced {when}", "when" to shortTime(account.lastSyncAt))
        else -> t("First sync running")
    }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // The account's face, as the menu's rail shows it. Whoever has it in full may change the picture.
        val tint = parseColor(account.color) ?: c.text3
        Box {
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .then(if (account.access == "full") Modifier.clickable(onClickLabel = t("Change picture")) { menu = true } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (account.photoUrl != null) Avatar(api, account.displayName, account.photoUrl, size = 40.dp, shape = CircleShape)
                else Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text(account.address.take(1).uppercase(), color = tint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            DkMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DkMenuItem(if (account.photoUrl != null) t("Change picture") else t("Choose picture"), Icons.Outlined.Image, onClick = { menu = false; onChoosePicture() })
                if (account.photoUrl != null) DkMenuItem(t("Remove picture"), Icons.Outlined.HideImage, onClick = { menu = false; onRemovePicture() })
                // Working accounts can still be signed in again, from here, as a problem one is from the row.
                if (ownsIt(account)) DkMenuItem(t("Reconnect"), Icons.Outlined.Sync, onClick = { menu = false; onReconnect() })
                if (ownsIt(account)) DkMenuItem(t("Name, colour or remove"), Icons.Outlined.Edit, onClick = { menu = false; onEdit() })
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(account.address, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, color = if (account.signInRefused || account.lastError != null) c.important else c.text3, fontSize = 12.sp, maxLines = 2)
            if (account.lastError != null && !account.signInRefused) Text(serverText(account.lastError), color = c.text3, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (account.shared) Text(t("Given to you by an administrator"), color = c.text3, fontSize = 12.sp)
            StorageUsed(account.id, api)
            checkProblem?.let { Text(it, color = c.important, fontSize = 12.sp, maxLines = 2) }
        }
        // Asking the mail server now, as the web's Check now; not once its password was refused, as asking again risks a lockout.
        if (!account.signInRefused) {
            if (checking) CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp, color = c.text3)
            else IconButton(onClick = {
                checking = true
                checkProblem = null
                scope.launch {
                    checkProblem = runCatching { onCheck() }.exceptionOrNull()?.let { it.message ?: t("Could not load mail.") }
                    checking = false
                }
            }) { Icon(Icons.Outlined.Refresh, t("Check now"), tint = c.text2) }
        }
        if (ownsIt(account) && (account.signInRefused || account.lastError != null)) TextButton(onClick = onReconnect) { Text(t("Reconnect"), color = c.text) }
    }
}

/**
 * Signing in again with a fingerprint: on for whoever's sign-in is kept, turned on here with the password (which
 * the app does not otherwise keep), or off. Kept when signing out, which is when it is used.
 */
@Composable
private fun FingerprintSignIn(user: User, api: DakiyaApi, biometric: BiometricSignIn) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as FragmentActivity
    var kept by remember { mutableStateOf(biometric.email) }
    var asking by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    val on = kept != null && kept.equals(user.email, ignoreCase = true)
    Card {
        Row(
            Modifier.fillMaxWidth().clickable {
                problem = null
                if (on) { biometric.forget(); kept = null } else { password = ""; asking = true }
            }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(t("Sign in with my fingerprint"), color = c.text, fontSize = 15.sp)
                Text(
                    if (on) t("On. After signing out, or if the sign-in runs out, your fingerprint signs you back in.") else t("Off. Signing in again asks for your password."),
                    color = c.text3, fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = on,
                onCheckedChange = { want -> problem = null; if (want) { password = ""; asking = true } else { biometric.forget(); kept = null } },
                colors = dkSwitchColors(),
            )
        }
    }
    problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            containerColor = c.panel,
            title = { Text(t("Your Dakiya password"), color = c.text) },
            text = {
                Column {
                    Text(t("Kept on this phone, locked behind your fingerprint, to sign you in again."), color = c.text3, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true, label = { Text(t("Password")) }, visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.semantics { contentType = ContentType.Password },
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = password.isNotEmpty(), onClick = {
                    asking = false
                    scope.launch {
                        problem = runCatching {
                            if (biometric.save(activity, SavedSignIn(api.serverUrl ?: error(t("No server.")), user.email, password))) kept = user.email
                        }.exceptionOrNull()?.let { it.message ?: t("That did not work.") }
                    }
                }) { Text(t("Continue"), color = c.text) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
}

/** This person's name on replies from mailboxes shared with a team, kept with the sign-in, as on the web. */
@Composable
private fun TeamMailboxSettings(user: User, api: DakiyaApi) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var replyName by remember { mutableStateOf(user.replyName) }
    var naming by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { api.me() }.getOrNull()?.let { replyName = it.replyName } }
    val local = user.email.substringBefore('@')
    val standIn = local.replaceFirstChar { it.uppercase() }
    Card {
        Row(Modifier.fillMaxWidth().clickable { naming = replyName ?: "" }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("Your name on team replies"), color = c.text, fontSize = 15.sp)
                Text(t("Where a mailbox says who sent a reply. Now: {name}", "name" to (replyName ?: t("{standIn} (the start of your address)", "standIn" to standIn))), color = c.text3, fontSize = 12.sp)
            }
        }
    }
    problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    naming?.let { draft ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { naming = null },
            containerColor = c.panel,
            title = { Text(t("Your name on team replies"), fontSize = 18.sp) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = draft, onValueChange = { naming = it.take(60) }, singleLine = true,
                    placeholder = { Text(standIn, color = c.text3) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = draft.trim().ifEmpty { null }
                    naming = null
                    scope.launch {
                        runCatching { api.setReplyName(name) }
                            .onSuccess { replyName = it.replyName; problem = null }
                            .onFailure { problem = it.message ?: t("That could not be saved.") }
                    }
                }) { Text(t("Save"), color = c.text) }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text(t("Cancel"), color = c.text2) } },
        )
    }
}

/**
 * Notifications on this phone: whether the server sends them and Android lets them show, which accounts announce
 * new mail (kept with the sign-in, as on the web), and Android's own settings for sound and vibration.
 */
@Composable
private fun NotificationSettings(user: User, api: DakiyaApi, accounts: List<Account>) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var muted by remember { mutableStateOf(user.notify.mutedAccounts.toSet()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var tested by remember { mutableStateOf<String?>(null) }
    // Read again when coming back from Android's settings.
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    LaunchedEffect(Unit) { runCatching { api.me() }.getOrNull()?.let { muted = it.notify.mutedAccounts.toSet() } }
    val openAndroidSettings = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    val pushReady by Push.ready.collectAsStateWithLifecycle()
    if (!pushReady && !Push.available(context)) {
        Card {
            Text(
                t("This Dakiya server does not send notifications to phones yet. An administrator sets it up on the web, under Administration, Phone notifications."),
                color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    Card {
        if (!allowed) {
            Row(Modifier.fillMaxWidth().clickable(onClick = openAndroidSettings).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Notifications are off"), color = c.important, fontSize = 15.sp)
                    Text(t("Android is set not to show Dakiya's notifications. Tap to turn them on."), color = c.text3, fontSize = 12.sp)
                }
            }
            HorizontalDivider(color = c.line)
        }
        accounts.forEachIndexed { i, account ->
            if (i > 0) HorizontalDivider(color = c.line)
            val on = account.id !in muted
            val toggle = { want: Boolean ->
                val next = if (want) muted - account.id else muted + account.id
                val before = muted
                muted = next
                scope.launch {
                    problem = runCatching { api.setMutedAccounts(next.toList()) }.exceptionOrNull()?.let { muted = before; it.message ?: t("That could not be saved.") }
                }
                Unit
            }
            Row(Modifier.fillMaxWidth().clickable { toggle(!on) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(account.address, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (on) t("New mail is announced") else t("Silent: nothing is announced from it"), color = c.text3, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = on, onCheckedChange = toggle, colors = dkSwitchColors())
            }
        }
        HorizontalDivider(color = c.line)
        Row(
            Modifier.fillMaxWidth().clickable(enabled = !testing) {
                testing = true
                tested = null
                scope.launch {
                    tested = runCatching { api.sendTestNotification() }.fold(
                        { n -> if (n == 0) t("Sent, but no phone was reached: open Dakiya again and allow notifications.") else t("Sent. It should show in a moment.") },
                        { it.message ?: t("That did not work.") },
                    )
                    testing = false
                }
            }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (testing) t("Sending") else t("Send a test notification"), color = c.text, fontSize = 15.sp)
                Text(tested ?: t("To this phone and any browser you turned notifications on in."), color = c.text3, fontSize = 12.sp)
            }
        }
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().clickable(onClick = openAndroidSettings).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("Sound and vibration"), color = c.text, fontSize = 15.sp)
                Text(t("In Android's settings, for each account's mail, reminders and problems."), color = c.text3, fontSize = 12.sp)
            }
        }
    }
    problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    Text(
        t("Accounts switched off here are silent on the web as well."),
        color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

/** How full the account is on its mail server, with a bar where there is a limit. Nothing where the server does not say. */
@Composable
private fun StorageUsed(accountId: String, api: DakiyaApi) {
    val c = Dk.colors
    var storage by remember(accountId) { mutableStateOf<AccountStorage?>(null) }
    LaunchedEffect(accountId) { storage = runCatching { api.accountStorage(accountId) }.getOrNull() }
    val s = storage ?: return
    val share = s.limit?.takeIf { it > 0 }?.let { (s.used.toFloat() / it).coerceIn(0f, 1f) }
    val full = share != null && share >= 0.9f
    // The words on one line, the bar under them across the column, so neither is squeezed beside the other.
    Column(Modifier.padding(top = 4.dp)) {
        Text(storageText(s.used, s.limit) + if (full) t(" · almost full") else "", color = if (full) c.important else c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (share != null) {
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceAtLeast(0.02f)).background(if (full) c.important else c.text2))
            }
        }
    }
}

@Composable
private fun SwipeChoice(label: String, value: SwipeAction, onChange: (SwipeAction) -> Unit) {
    val c = Dk.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(value.label, color = c.text2, fontSize = 15.sp)
        }
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            for (action in SwipeAction.entries) DkMenuItem(action.label, checked = action == value, onClick = { onChange(action); open = false })
        }
    }
}

/**
 * How much mail is kept on the phone for reading without a connection: how many days of every inbox, how much
 * space it may take, whether mobile data may be used and whether attachments come too. Changing any of it brings
 * the kept mail up to date at once.
 */
@Composable
private fun OfflineSettings(p: AppPrefs, prefs: Prefs, mail: MailStore) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var used by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var filled by remember { mutableStateOf(OfflineSync.lastFilled(context)) }
    LaunchedEffect(p.offlineDays, p.offlineMb, p.offlineAttachments) {
        // Read again every few seconds while open: the background fill may be under way.
        while (true) {
            used = mail.kept?.usage()
            filled = OfflineSync.lastFilled(context)
            kotlinx.coroutines.delay(3_000)
        }
    }
    fun change(next: (AppPrefs) -> AppPrefs) {
        prefs.update(next)
        OfflineSync.schedule(context, prefs.value.value)
    }
    Card {
        OfflineChoice(t("How far back"), OFFLINE_DAY_CHOICES, p.offlineDays, { if (it == 0) t("Off") else t("Last {it} days", "it" to it) }) { days ->
            change { it.copy(offlineDays = days) }
            if (days == 0) { mail.kept?.clear(); used = 0 to 0L }
        }
        if (p.offlineDays > 0) {
            HorizontalDivider(color = c.line)
            OfflineChoice(t("Space to use"), OFFLINE_MB_CHOICES, p.offlineMb, { if (it >= 1000) "${it / 1000} GB" else "$it MB" }) { mb -> change { it.copy(offlineMb = mb) } }
            HorizontalDivider(color = c.line)
            OfflineSwitch(t("Use mobile data too"), t("Off, mail is only fetched ahead on Wi-Fi."), p.offlineOnMobile) { on -> change { it.copy(offlineOnMobile = on) } }
            HorizontalDivider(color = c.line)
            OfflineSwitch(t("Include attachments"), t("Files up to {OFFLINE_ATTACHMENT_MB} MB each, so they open offline too.", "OFFLINE_ATTACHMENT_MB" to OFFLINE_ATTACHMENT_MB), p.offlineAttachments) { on -> change { it.copy(offlineAttachments = on) } }
            HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val (count, bytes) = used ?: (0 to 0L)
                    Text(tn(count, "{n} message kept · {size} of {limit}", "{n} messages kept · {size} of {limit}", "size" to storageSize(bytes), "limit" to (if (p.offlineMb >= 1000) "${p.offlineMb / 1000} GB" else "${p.offlineMb} MB")), color = c.text, fontSize = 15.sp)
                    Text(
                        filled?.let { (at, n) -> t("Brought up to date {when}, covering {count} in the inboxes.", "when" to shortTime(java.time.Instant.ofEpochMilli(at).toString()), "count" to "%,d".format(n)) }
                            ?: t("Filling in the background; the first time takes a while."),
                        color = c.text3, fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                TextButton(onClick = {
                    mail.kept?.clear()
                    scope.launch { used = mail.kept?.usage() }
                }) { Text(t("Clear"), color = c.text2) }
            }
        }
    }
    Text(
        t("Every inbox's mail from the days chosen is kept on this phone, and opens without a connection. It is filled about once an hour, ") +
            t("and not while the battery is low. Messages you open are kept as well. Signing out forgets it all."),
        color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun OfflineChoice(label: String, choices: List<Int>, value: Int, name: (Int) -> String, onChange: (Int) -> Unit) {
    val c = Dk.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(name(value), color = c.text2, fontSize = 15.sp)
        }
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            for (choice in choices) DkMenuItem(name(choice), checked = choice == value, onClick = { onChange(choice); open = false })
        }
    }
}

@Composable
private fun OfflineSwitch(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Dk.colors
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.text, fontSize = 15.sp)
            Text(hint, color = c.text3, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = dkSwitchColors())
    }
}

/**
 * Signs an account in again, the way it signs in: a new password (tried on its mail server before it is kept),
 * Microsoft's code to type at Microsoft's page, or, for Yahoo, the web, where Yahoo's page sends you back to.
 */
@Composable
private fun ReconnectDialog(account: Account, api: DakiyaApi, mail: MailStore, onDone: () -> Unit) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var flow by remember { mutableStateOf<MicrosoftStart?>(null) }
    var done by remember { mutableStateOf(false) }

    // Microsoft: start at once, then wait for the approval at Microsoft's page.
    if (account.signIn == "microsoft") {
        LaunchedEffect(Unit) {
            try {
                val started = api.microsoftStart(account.address, account.displayName, account.color.ifBlank { "#8f8df5" })
                flow = started
                while (true) {
                    delay(started.interval.coerceAtLeast(2) * 1000L)
                    val result = api.microsoftPoll(started.flowId)
                    if (result.status == "done") { mail.refresh(); done = true; break }
                    if (result.status == "failed") { error = result.message ?: t("Microsoft did not let Dakiya in."); break }
                }
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDone,
        containerColor = c.panel,
        title = { Text(t("Reconnect {address}", "address" to account.address)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    done -> Text(t("Connected again. Mail will sync in a moment."), color = c.text2)
                    account.signIn == "microsoft" -> {
                        val f = flow
                        if (f == null) Text(if (error == null) t("Asking Microsoft for a code…") else "", color = c.text2)
                        else {
                            Text(t("Open Microsoft's page, enter this code, and approve Dakiya. This window carries on by itself."), color = c.text2, fontSize = 14.sp)
                            Text(f.userCode, color = c.text, fontSize = 26.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        copy(context, f.userCode)
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.verificationUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primaryBg, contentColor = c.primaryFg),
                                ) { Text(t("Copy code and open Microsoft")) }
                            }
                        }
                    }
                    account.signIn == "yahoo" || account.signIn == "google" -> Text(
                        if (account.signIn == "yahoo") t("Yahoo's page opens to approve Dakiya again; you come back here once it is done.") else t("Google's page opens to approve Dakiya again; you come back here once it is done."),
                        color = c.text2, fontSize = 14.sp,
                    )
                    else -> {
                        Text(t("The mail server no longer accepts the saved password, or it was changed. Enter the account's password, or an app password."), color = c.text2, fontSize = 14.sp)
                        OutlinedTextField(
                            value = password, onValueChange = { password = it }, singleLine = true, label = { Text(t("Password")) },
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                error?.let { Text(it, color = c.important, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            when {
                done -> TextButton(onClick = onDone) { Text(t("Done"), color = c.text) }
                account.signIn == "yahoo" || account.signIn == "google" -> TextButton(enabled = !busy, onClick = {
                    val app = context.applicationContext as DakiyaApp
                    busy = true
                    scope.launch {
                        runCatching {
                            val url = api.mailboxSignInStart(account.signIn, account.address, account.displayName, account.color.ifBlank { "#8f8df5" }, app.google.begin())
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            onDone()
                        }.onFailure { error = it.message; busy = false }
                    }
                }) { Text(if (account.signIn == "yahoo") t("Continue to Yahoo") else t("Continue to Google"), color = c.text) }
                account.signIn == "microsoft" -> {}
                else -> TextButton(enabled = !busy && password.isNotEmpty(), onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            api.reconnect(account.id, password)
                            mail.refresh()
                            done = true
                        } catch (e: Exception) {
                            error = e.message
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(if (busy) t("Checking") else t("Save"), color = c.text) }
            }
        },
        dismissButton = { if (!done) TextButton(onClick = onDone) { Text(t("Cancel"), color = c.text2) } },
    )
}

private fun copy(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(t("Microsoft code"), text))
}

/** A page of Settings opened from the list on the first. */
private class SettingsEntry(val id: String, val title: String, val detail: String)

private val SETTINGS_PAGES
    get() = listOf(
        SettingsEntry("sending", t("Sending addresses and signatures"), t("Names, signatures, reply-to and automatic copies")),
        SettingsEntry("auto-replies", t("Automatic replies"), t("Away messages, for all accounts or each")),
        SettingsEntry("senders", t("Blocked and safe senders"), t("Whose mail goes to Spam, and whose never does")),
        SettingsEntry("vips", t("VIPs"), t("People whose mail is marked and always announced")),
        SettingsEntry("templates", t("Templates"), t("Messages to start others from")),
        SettingsEntry("security", t("Security"), t("Password, two-step sign-in, Google, app passwords and where you are signed in")),
        SettingsEntry("rules", t("Rules"), t("Sort, mark, tag or forward mail as it arrives")),
        SettingsEntry("pictures", t("Sender pictures"), t("Where pictures come from, and in what order")),
        SettingsEntry("temporary", t("Temporary addresses"), t("Addresses that forward to you until they run out")),
        SettingsEntry("quarantine", t("Quarantine"), t("Mail your mailcow server held back as spam or dangerous")),
        SettingsEntry("import", t("Import mail"), t("From an mbox, .eml or .pst file")),
        SettingsEntry("links", t("Files and protected messages"), t("Files sent as links, and protected messages, still reachable")),
        SettingsEntry("agents", t("AI agents"), t("Keys for Claude and other agents to work with your mail")),
        SettingsEntry("contact-sources", t("Address books elsewhere"), t("Kept in step with iCloud, Yahoo or a mail server")),
        SettingsEntry("calendar-sources", t("Calendars elsewhere"), t("Kept in step, or read from a link")),
        SettingsEntry("groups", t("Contact groups"), t("To write to several people at once")),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(id: String, user: User, api: DakiyaApi, mail: MailStore, accounts: List<Account>, onBack: () -> Unit) {
    val c = Dk.colors
    androidx.activity.compose.BackHandler(onBack = onBack)
    val entry = SETTINGS_PAGES.firstOrNull { it.id == id }
    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.text, navigationIconContentColor = c.text2),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) } },
                title = { Text(entry?.title ?: t("Settings"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            when (id) {
                "sending" -> SendingAddresses(api, accounts)
                "auto-replies" -> AutoReplies(api, accounts)
                "senders" -> Senders(api)
                "vips" -> Vips(api)
                "templates" -> Templates(api)
                "security" -> Security(api, user)
                "rules" -> Rules(api, mail)
                "pictures" -> SenderPictures(api, user)
                "temporary" -> TemporaryAddresses(api, accounts)
                "quarantine" -> Quarantine(api)
                "import" -> Import(api, accounts)
                "links" -> SharedLinks(api)
                "agents" -> Agents(api)
                "contact-sources" -> SyncSources(api, "contact")
                "calendar-sources" -> SyncSources(api, "calendar")
                "groups" -> Groups(api)
            }
        }
    }
}

/** A sign-in's own picture, or the first letter of its address. */
@Composable
private fun SignInPicture(api: DakiyaApi, email: String, photoUrl: String?) {
    val c = Dk.colors
    if (photoUrl != null) Avatar(api, email, photoUrl, size = 40.dp, shape = CircleShape)
    else Box(Modifier.fillMaxSize().background(c.text3.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(email.take(1).uppercase(), color = c.text2, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
