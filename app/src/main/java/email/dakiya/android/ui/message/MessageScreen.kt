package email.dakiya.android.ui.message

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Unsubscribe
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.FilterAlt
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuDivider
import email.dakiya.android.ui.DkMenuItem
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.ReplyAll
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.AttachmentInfo
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.EmailDetailResponse
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.api.SenderEntry
import email.dakiya.android.data.MailStore
import email.dakiya.android.ui.fileSize
import email.dakiya.android.ui.initials
import email.dakiya.android.ui.longTime
import email.dakiya.android.ui.toIso
import email.dakiya.android.ui.theme.Dk
import okhttp3.Request
import java.io.File
import email.dakiya.android.i18n.t
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.Caution
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EventInput
import email.dakiya.android.api.SenderLogo
import email.dakiya.android.api.SmimeStatus
import email.dakiya.android.api.TeamDraft as dakiyaTeamDraft
import email.dakiya.android.api.TeamInfo
import email.dakiya.android.api.TeamPresence
import email.dakiya.android.data.safeFileName
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.Backing
import email.dakiya.android.ui.TagChips
import email.dakiya.android.ui.TagSheet
import email.dakiya.android.ui.WhenSheet
import email.dakiya.android.ui.backingColor
import email.dakiya.android.ui.backingOf
import email.dakiya.android.ui.calendar.whenLabel
import email.dakiya.android.ui.dayAndTime
import email.dakiya.android.ui.decodePicture
import email.dakiya.android.ui.list.WAITING
import email.dakiya.android.ui.shortTime
import email.dakiya.android.ui.snoozeChoices
import email.dakiya.android.ui.theme.Paper

enum class ReplyMode { Reply, ReplyAll, Forward }

/** Senders' logos as data: addresses, kept while the app runs. */
private val logoCache = java.util.concurrent.ConcurrentHashMap<String, String>()
private val logoBackings = java.util.concurrent.ConcurrentHashMap<String, Backing>()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageScreen(
    id: String,
    api: DakiyaApi,
    mail: MailStore,
    onBack: () -> Unit,
    onRespond: (ReplyMode, String) -> Unit,
    onMarkedRead: (String) -> Unit,
    alwaysShowPictures: Boolean = false,
    /** The sender's picture from their address and brand logo, as the settings order them, or null for initials. */
    pictureOf: (address: String?, logo: String?, logos: List<SenderLogo>) -> String? = { _, logo, _ -> logo },
    /** What the role allows: without them, Reply and Forward, or Delete, are left out. */
    maySend: Boolean = true,
    mayDelete: Boolean = true,
    /** The signed-in person, so a team mailbox's conversation can be taken, and they are "you" in its trail. */
    me: String? = null,
    /** What the card of someone it is from or to can do; without it, tapping them does nothing. */
    person: PersonActions? = null,
    /** Opens a draft for writing: a teammate's reply, once taken over. Without it, it cannot be taken over here. */
    onOpenDraft: ((String) -> Unit)? = null,
    /** A rule may be made from the message: the role allows rules. */
    mayMakeRules: Boolean = false,
    /** Opened from the Screener: its first-time sender is let in, or blocked, from a bar above it. */
    screened: Boolean = false,
) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var openId by remember(id) { mutableStateOf(id) }
    var detail by remember(id) { mutableStateOf<EmailDetailResponse?>(mail.cachedMessage(id)) }
    var personShown by remember(id) { mutableStateOf<EmailAddress?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    // Shown from the phone's copy, Dakiya being out of reach.
    var offline by remember(id) { mutableStateOf(false) }
    var showImages by remember(openId) { mutableStateOf(alwaysShowPictures) }
    var zoom by remember(openId) { mutableStateOf(1f) }
    // The sender's picture (contact photo or brand logo), fetched with the session and put into the page as a picture of its own.
    var logo by remember(openId) { mutableStateOf<String?>(null) }
    var logoBacking by remember(openId) { mutableStateOf<Backing?>(null) }
    val logoPath = pictureOf(detail?.email?.from?.firstOrNull()?.address, detail?.email?.senderLogo, detail?.email?.senderLogos.orEmpty())
    LaunchedEffect(logoPath) {
        logo = logoPath?.let { path -> logoCache[path] ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                api.http.newCall(okhttp3.Request.Builder().url(if (path.startsWith("/")) api.url(path) else path).build()).execute().use { r ->
                    val type = r.header("content-type")?.substringBefore(';')?.trim()?.takeIf { it.startsWith("image/") } ?: "image/svg+xml"
                    if (!r.isSuccessful) null else r.body!!.bytes().let { bytes ->
                        // What it needs behind it, found once and kept with it.
                        decodePicture(bytes, type)?.let { backingOf(it) }?.let { logoBackings[path] = it }
                        "data:$type;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    }
                }
            }.getOrNull()
        }?.also { logoCache[path] = it } }
        logoBacking = logoPath?.let { logoBackings[it] }
    }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val tags = mail.tags.collectAsState().value
    var tagging by remember { mutableStateOf(false) }
    var snoozing by remember { mutableStateOf(false) }
    // The blocked and safe senders, to offer Block or Unblock, and to know when Not spam has someone to trust.
    var senders by remember { mutableStateOf<List<SenderEntry>?>(null) }
    LaunchedEffect(Unit) { senders = runCatching { api.senders() }.getOrNull() }
    val inSpam = mail.mailboxes.collectAsState().value.firstOrNull { it.id == detail?.email?.mailboxId }?.role == "junk"
    // A safe sender's pictures always show, as on the web.
    val senderAddress = detail?.email?.from?.firstOrNull()?.address?.lowercase()
    val trusted = senderAddress != null && senders.orEmpty().any { s -> s.kind == "safe" && (if (s.value.startsWith("@")) senderAddress.endsWith(s.value) else s.value == senderAddress) }
    // The event of a calendar file that asks for no answer, once added to one's calendar from here.
    val invitationUid = detail?.email?.invitation?.uid
    var addedEvent by remember(invitationUid) { mutableStateOf<CalendarEvent?>(null) }
    var addedKnown by remember(invitationUid) { mutableStateOf(false) }
    LaunchedEffect(invitationUid) {
        if (invitationUid != null) runCatching { api.eventByUid(invitationUid) }.onSuccess { addedEvent = it; addedKnown = true }
    }
    // A link asked about before it opens: where it shows and where it goes.
    var linkAsked by remember { mutableStateOf<PageAction.Link?>(null) }
    var makingRule by remember { mutableStateOf(false) }
    // A yes-or-no question before a choice that lasts: blocking or trusting a sender.
    var asking by remember { mutableStateOf<Question?>(null) }
    // The open message as a page to print, once it is drawn.
    val printable = remember { mutableStateOf<(() -> String)?>(null) }
    // Naming the conversation for oneself, or writing a note on the message, while asked.
    var renaming by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    // The original, saved where the reader chooses.
    val saveOriginal = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("message/rfc822")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val emailId = openId
        scope.launch {
            val problem = runCatching {
                val bytes = api.original(emailId)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error(t("Could not save.")) }
            }.exceptionOrNull()
            android.widget.Toast.makeText(context, problem?.message ?: t("Saved."), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // AI help, when the server has it for this person: a summary of the conversation, or the message translated.
    var aiOn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOn = runCatching { api.aiStatus().available }.getOrDefault(false) }
    var aiResult by remember(openId) { mutableStateOf<AiResult?>(null) }
    var aiMenu by remember { mutableStateOf(false) }
    // In a team mailbox: the conversation as the team shares it. Absent elsewhere.
    var team by remember(openId) { mutableStateOf<TeamInfo?>(null) }
    // Who else has it open or is replying, refreshed as the server says it changed; and this screen, while in front.
    var presence by remember(openId) { mutableStateOf(emptyList<TeamPresence>()) }
    // And the replies teammates are writing to it.
    var teamDrafts by remember(openId) { mutableStateOf(emptyList<dakiyaTeamDraft>()) }
    LaunchedEffect(openId) { mail.changes.collect { if (it.type == "presence") runCatching { api.presence(openId) }.onSuccess { now -> presence = now.people; teamDrafts = now.drafts } } }
    ReportPresence(api, openId.takeIf { team != null }, "viewing") { presence = it.people; teamDrafts = it.drafts }
    LaunchedEffect(openId) { team = runCatching { api.emailTeam(openId) }.getOrNull() }
    fun askAi(translation: Boolean, language: String) {
        val asked = AiResult(translation, language)
        aiResult = asked
        val emailId = openId
        scope.launch {
            val done = try {
                if (translation) {
                    val tr = api.aiTranslate(emailId, language)
                    if (tr.same) asked.copy(busy = false, note = t("It is already in {language}. Choose another language to translate it into.", "language" to language))
                    else asked.copy(busy = false, note = if (tr.from.isNotBlank()) t("Translated from {language} by AI. Check it against the original.", "language" to tr.from) else t("Translated by AI. Check it against the original."), subject = tr.subject, text = tr.text)
                } else {
                    asked.copy(busy = false, note = t("Summary by AI. Check it against the message."), text = api.aiSummary(emailId, language))
                }
            } catch (e: Exception) {
                asked.copy(busy = false, note = e.message ?: t("AI help is not working right now."))
            }
            // Only if it is still the one asked for: not after another, or once closed.
            if (aiResult === asked) aiResult = done
        }
    }

    LaunchedEffect(openId) {
        error = null
        try {
            val loaded = mail.message(openId)
            detail = loaded
            offline = mail.offline(openId)
            if (loaded.email.isUnread) {
                mail.updateMessage(openId) { it.copy(isUnread = false) }
                runCatching { mail.actions.setFlags(openId, unread = false) }
                onMarkedRead(openId)
                mail.changed(loaded.email.accountId)
            }
        } catch (e: ApiException) {
            error = if (e.status == 410) t("This message was removed on the mail server.") else e.message
        } catch (e: Exception) {
            error = e.message ?: t("Could not open the message.")
        }
    }

    fun act(block: suspend (EmailDetail) -> Unit, thenBack: Boolean) {
        val email = detail?.email ?: return
        busy = true
        scope.launch {
            try {
                // Seen through even if the message is left meanwhile.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    block(email)
                    mail.changed(email.accountId)
                }
                // Out of reach: done here, and waiting on the phone for Dakiya.
                if (mail.actions.waiting.value.isNotEmpty()) android.widget.Toast.makeText(context, WAITING, android.widget.Toast.LENGTH_LONG).show()
                if (thenBack) onBack()
            } catch (e: Exception) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    val email = detail?.email
    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, navigationIconContentColor = c.text2, actionIconContentColor = c.text2, titleContentColor = c.text),
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) } },
                actions = {
                    if (email != null) {
                        // AI help behind the sparkle, as in Compose: the conversation summarised, or the message translated.
                        // Its menu opens from the bar's end, as the ⋮ menu does, rather than squeezed against the screen's edge.
                        if (aiOn) {
                            IconButton(enabled = aiResult?.busy != true, onClick = { aiMenu = true }) { Icon(Icons.Outlined.AutoAwesome, t("AI help")) }
                            DkMenu(expanded = aiMenu, onDismissRequest = { aiMenu = false }) {
                                DkMenuItem(t("Summarise"), Icons.AutoMirrored.Outlined.Notes, onClick = { aiMenu = false; askAi(false, readerLanguage()) })
                                val into = aiResult?.takeIf { it.translation }?.language ?: readerLanguage()
                                DkMenuItem(t("Translate"), Icons.Outlined.Translate, onClick = { aiMenu = false; askAi(true, into) })
                            }
                        }
                        IconButton(enabled = !busy, onClick = { act({ mail.actions.move(it.id, MoveTarget.Archive) }, true) }) { Icon(Icons.Outlined.Archive, t("Archive")) }
                        if (mayDelete) IconButton(enabled = !busy, onClick = { act({ mail.actions.move(it.id, MoveTarget.Trash) }, true) }) { Icon(Icons.Outlined.Delete, t("Delete")) }
                        IconButton(enabled = !busy, onClick = { act({ mail.actions.setFlags(it.id, unread = true); mail.updateMessage(it.id) { e -> e.copy(isUnread = true) } }, true) }) { Icon(Icons.Outlined.MarkEmailUnread, t("Mark unread")) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                        DkMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DkMenuItem(t("Tags"), Icons.AutoMirrored.Outlined.Label, onClick = { menu = false; tagging = true })
                            fun said(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
                            if (email.snoozedUntil != null) DkMenuItem(t("Unsnooze"), Icons.Outlined.AlarmOff, detail = t("Back to its folder now"), onClick = {
                                menu = false
                                act({ mail.actions.snooze(listOf(it.id), null); detail = detail?.copy(email = it.copy(snoozedUntil = null)); said(t("Back in its folder.")) }, false)
                            }) else DkMenuItem(t("Snooze"), Icons.Outlined.Schedule, onClick = { menu = false; snoozing = true })
                            DkMenuItem(if (email.replyLater) t("Done replying later") else t("Reply later"), Icons.AutoMirrored.Outlined.Reply, onClick = {
                                menu = false
                                val later = !email.replyLater
                                act({
                                    mail.actions.replyLater(listOf(it.id), later)
                                    detail = detail?.copy(email = it.copy(replyLater = later))
                                    mail.updateMessage(it.id) { e -> e.copy(replyLater = later) }
                                    said(if (later) t("Added to Reply later.") else t("Taken off Reply later."))
                                }, false)
                            })
                            DkMenuItem(if (email.isFlagged) t("Unflag") else t("Flag"), if (email.isFlagged) Icons.Filled.Flag else Icons.Outlined.Flag, onClick = {
                                menu = false
                                val flagged = !email.isFlagged
                                act({ mail.actions.setFlags(it.id, flagged = flagged); detail = detail?.copy(email = it.copy(isFlagged = flagged)); mail.updateMessage(it.id) { e -> e.copy(isFlagged = flagged) } }, false)
                            })
                            fun toldLong(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
                            val whole = detail
                            val muted = whole?.muted == true
                            val inInbox = mail.mailboxes.value.firstOrNull { it.id == email.mailboxId }?.role == "inbox"
                            // Muted, it leaves the inbox: the screen closes, as after archiving.
                            DkMenuItem(if (muted) t("Unmute") else t("Mute"), Icons.Outlined.DoNotDisturbOn, detail = if (muted) null else t("Out of the inbox, and quiet"), onClick = {
                                menu = false
                                act({
                                    api.mute(it.id, !muted)
                                    detail = detail?.copy(muted = !muted)
                                    toldLong(if (muted) t("Unmuted. New mail in this conversation reaches your inbox again.") else t("Muted. This conversation stays out of your inbox, and new mail in it is not announced. Search finds it."))
                                }, !muted && inInbox)
                            })
                            val followed = whole?.followed == true
                            DkMenuItem(if (followed) t("Stop following") else t("Follow"), Icons.Outlined.NotificationsActive, detail = if (followed) null else t("Announced even when only chosen mail is"), onClick = {
                                menu = false
                                act({
                                    api.follow(it.id, !followed)
                                    detail = detail?.copy(followed = !followed)
                                    said(if (followed) t("No longer following this conversation.") else t("Following: new mail in this conversation is announced."))
                                }, false)
                            })
                            DkMenuItem(t("Rename conversation"), Icons.Outlined.Edit, onClick = { menu = false; renaming = true })
                            DkMenuItem(if (whole?.note != null) t("Edit your note") else t("Add a note only you see"), Icons.Outlined.EditNote, onClick = { menu = false; noting = true })
                            if (whole?.merged == true) DkMenuItem(t("Separate conversations"), Icons.AutoMirrored.Outlined.CallSplit, onClick = {
                                menu = false
                                act({ api.separate(it.id); said(t("Separated into the conversations it was made of.")) }, true)
                            })
                            // A message and the replies to it, as a conversation of their own: for a reply that began something new.
                            if ((whole?.thread?.size ?: 0) > 1) DkMenuItem(t("Split into a conversation of its own"), Icons.AutoMirrored.Outlined.CallSplit, onClick = {
                                menu = false
                                act({ api.split(it.id); said(t("Split off, with the replies to it, into a conversation of its own.")) }, true)
                            })
                            if (whole?.split == true) DkMenuItem(t("Put it back"), Icons.Outlined.CallMerge, detail = t("Split off from another conversation."), onClick = {
                                menu = false
                                act({ api.putBack(it.id); said(t("Put back in the conversation it came from.")) }, true)
                            })
                            val from = email.from.firstOrNull()
                            if (from != null) {
                                val name = from.name?.takeIf { it.isNotBlank() } ?: from.address
                                DkMenuItem(if (email.isVip) t("Remove from your VIPs") else t("Make a VIP"), if (email.isVip) Icons.Filled.Star else Icons.Outlined.StarOutline, detail = from.address, onClick = {
                                    menu = false
                                    act({
                                        if (email.isVip) api.removeVip(from.address.lowercase()) else api.addVip(from.address.lowercase())
                                        detail = detail?.copy(email = it.copy(isVip = !email.isVip))
                                        said(if (email.isVip) t("{name} is no longer a VIP.", "name" to name) else t("{name} is a VIP now.", "name" to name))
                                    }, false)
                                })
                            }
                            email.unsubscribe?.let { way ->
                                val list = email.origin?.mailingList ?: email.from.firstOrNull()?.address ?: t("this sender")
                                // Only a page to visit: the browser opens it.
                                val pageOnly = !way.oneClick && way.mailto == null && way.url != null
                                fun openPage() = runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(way.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                DkMenuItem(t("Unsubscribe"), Icons.Outlined.Unsubscribe, onClick = {
                                    menu = false
                                    asking = Question(
                                        t("Stop getting mail from {list}?", "list" to list),
                                        when {
                                            way.oneClick -> t("Dakiya tells the sender for you.")
                                            way.mailto != null -> t("Dakiya sends the sender the unsubscribe email they ask for, from this account.")
                                            else -> t("The sender's unsubscribe page opens in your browser.")
                                        },
                                        t("Unsubscribe"),
                                    ) {
                                        if (pageOnly) { openPage(); return@Question }
                                        scope.launch {
                                            busy = true
                                            try {
                                                val done = api.unsubscribe(email.id)
                                                toldLong(if (done == "email") t("Unsubscribe email sent to {list}. It can take a few days to stop.", "list" to list) else t("Unsubscribed from {list}.", "list" to list))
                                            } catch (e: Exception) {
                                                // Told directly failed: the page, when there is one, is the way left.
                                                if (way.url != null) openPage()
                                                toldLong(e.message ?: t("Could not unsubscribe."))
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                                })
                            }
                            printable.value?.let { make ->
                                DkMenuItem(t("Print"), Icons.Outlined.Print, onClick = { menu = false; printPage(context, make(), email.subject.ifBlank { t("(no subject)") }) })
                            }
                            DkMenuItem(t("Save the original (.eml)"), Icons.Outlined.Download, onClick = {
                                menu = false
                                saveOriginal.launch(email.subject.ifBlank { t("(no subject)") }.replace(Regex("[\\/:*?\"<>|]"), " ").take(80).trim() + ".eml")
                            })
                            if (mayMakeRules) DkMenuItem(t("Make a rule from this"), Icons.Outlined.FilterAlt, onClick = { menu = false; makingRule = true })
                            DkMenuDivider()
                            if (!inSpam) DkMenuItem(t("Move to Inbox"), Icons.Outlined.MoveToInbox, onClick = { menu = false; act({ mail.actions.move(it.id, MoveTarget.Inbox) }, true) })
                            val sender = email.from.firstOrNull()?.address?.lowercase()
                            val listed = senders?.firstOrNull { it.value == sender }?.kind
                            fun told(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
                            if (inSpam) {
                                // Not spam: back to the inbox, and the sender trusted so the mail server's filter cannot put them back.
                                DkMenuItem(t("Not spam"), Icons.Outlined.MarkEmailRead, onClick = {
                                    menu = false
                                    if (sender == null || listed == "safe") {
                                        act({ mail.actions.move(it.id, MoveTarget.Inbox); told(t("Moved to the inbox.")) }, true)
                                    } else {
                                        asking = Question(
                                            t("Not spam: trust {sender}?", "sender" to sender),
                                            t("This message goes to your inbox, and they become a safe sender: their mail is never left in Spam again."),
                                            t("Trust and move"),
                                        ) {
                                            act({
                                                senders = api.putSender(SenderEntry("safe", sender))
                                                mail.actions.move(it.id, MoveTarget.Inbox)
                                                told(t("Moved to the inbox. {sender} is now a safe sender.", "sender" to sender))
                                            }, true)
                                        }
                                    }
                                })
                            } else {
                                DkMenuItem(t("Spam"), Icons.Outlined.Report, onClick = { menu = false; act({ mail.actions.move(it.id, MoveTarget.Junk); told(t("Marked as spam.")) }, true) })
                            }
                            if (sender != null) {
                                DkMenuDivider()
                                if (listed == "blocked") {
                                    DkMenuItem(t("Unblock sender"), Icons.Outlined.HowToReg, detail = sender, onClick = {
                                        menu = false
                                        act({ senders = api.removeSender(sender); told(t("{sender} is no longer blocked.", "sender" to sender)) }, false)
                                    })
                                } else {
                                    // Blocked from Spam, where their mail already lands, they are someone never to hear from again: Trash.
                                    DkMenuItem(t("Block sender"), Icons.Outlined.Block, detail = if (inSpam) t("{sender}, to Trash", "sender" to sender) else sender, onClick = {
                                        menu = false
                                        val place = if (inSpam) t("Trash") else t("Spam")
                                        asking = Question(
                                            t("Block {sender}?", "sender" to sender),
                                            t("This message and all their new mail go to {place}. You can unblock them here, or in Settings on the web.", "place" to place),
                                            t("Block"),
                                        ) {
                                            act({
                                                senders = api.putSender(SenderEntry("blocked", sender, trash = if (inSpam) true else null))
                                                mail.actions.move(it.id, if (inSpam) MoveTarget.Trash else MoveTarget.Junk)
                                                told(t("Blocked {sender}. Their mail goes to {place}.", "sender" to sender, "place" to place))
                                            }, true)
                                        }
                                    })
                                }
                            }
                        }
                        if (renaming) AskText(
                            t("Rename conversation"), email.subject,
                            hint = email.originalSubject?.let { t("Only you see this name. Sent as \"") + it + "\"." } ?: t("Only you see this name. Leave it empty to go back to its subject."),
                            yes = t("Save"), onDismiss = { renaming = false },
                        ) { name ->
                            renaming = false
                            act({ api.nameThread(it.id, name); detail = api.email(it.id).let { fresh -> detail?.copy(email = fresh.email) ?: fresh } }, false)
                        }
                        if (noting) AskText(
                            t("Your note"), detail?.note.orEmpty(),
                            hint = t("A note on this message, for you alone. It stays with the message when it is moved, and is not sent to anyone."),
                            yes = t("Save note"), multiline = true, onDismiss = { noting = false },
                        ) { note ->
                            noting = false
                            act({ api.setNote(it.id, note); detail = detail?.copy(note = note.ifBlank { null }) }, false)
                        }
                        linkAsked?.let { link ->
                            val host = runCatching { java.net.URI(link.to).host }.getOrNull() ?: link.to
                            AlertDialog(
                                onDismissRequest = { linkAsked = null },
                                containerColor = c.panel,
                                title = { Text(t("Open this link?"), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold) },
                                text = { Text(t("It shows {shown}, but it leads to {host}:", "shown" to link.shown, "host" to host) + "\n\n" + link.to, color = c.text2) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        linkAsked = null
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link.to)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    }) { Text(t("Open"), color = c.important) }
                                },
                                dismissButton = { TextButton(onClick = { linkAsked = null }) { Text(t("Cancel"), color = c.text2) } },
                            )
                        }
                        asking?.let { q ->
                            AlertDialog(
                                onDismissRequest = { asking = null },
                                containerColor = c.panel,
                                title = { Text(q.title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold) },
                                text = { Text(q.text, color = c.text2) },
                                confirmButton = { TextButton(onClick = { asking = null; q.onYes() }) { Text(q.yes, color = c.text) } },
                                dismissButton = { TextButton(onClick = { asking = null }) { Text(t("No"), color = c.text2) } },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            // A quiet bar under a thin line, as the web's: each answer an outlined pill, sharing the width.
            if (email != null && maySend) {
                Column(Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding()) {
                    HorizontalDivider(color = c.line)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReplyButton(t("Reply"), Icons.AutoMirrored.Outlined.Reply, Modifier.weight(1f)) { onRespond(ReplyMode.Reply, email.id) }
                        if (email.to.size + email.cc.size > 1) ReplyButton(t("Reply all"), Icons.AutoMirrored.Outlined.ReplyAll, Modifier.weight(1f)) { onRespond(ReplyMode.ReplyAll, email.id) }
                        ReplyButton(t("Forward"), Icons.AutoMirrored.Outlined.Forward, Modifier.weight(1f)) { onRespond(ReplyMode.Forward, email.id) }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                error != null && email == null -> Text(error ?: "", color = c.text2, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                email == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = c.text3)
                else -> {
                    // The whole message is one page that scrolls itself: header, email and attachments together.
                    val others = detail?.thread.orEmpty().filter { it.id != email.id }
                    // The invitation's own calendar file is the card above the message; it is not listed again as a file.
                    val calendarFile = { f: AttachmentInfo -> f.mimeType.startsWith("text/calendar") || f.mimeType == "application/ics" || f.filename.endsWith(".ics", ignoreCase = true) }
                    val files = email.attachments.filter { !(it.inline && it.contentId != null && email.html?.contains("cid:${it.contentId}") == true) && !(email.invitation != null && calendarFile(it)) }
                    val card = email.invitation?.let { inv ->
                        val start = java.time.Instant.parse(inv.start)
                        val end = java.time.Instant.parse(inv.end)
                        InvitationCard(
                            title = inv.title, whenText = whenLabel(start, end, inv.allDay) + if (inv.recurring) t(" · repeats") else "",
                            location = inv.location, organizer = inv.organizer,
                            // An invitation proper names an organiser to answer; a plain calendar file is only offered to keep.
                            answerable = inv.method == "REQUEST" && inv.organizer != null && !inv.cancelled,
                            note = when {
                                inv.cancelled || inv.method == "CANCEL" -> t("This event has been cancelled.")
                                inv.method == "REPLY" -> t("An answer to an invitation.")
                                inv.myResponse != null && inv.myResponse != "needs-action" -> when (inv.myResponse) { "accepted" -> t("You accepted. The organiser has been told."); "declined" -> t("You declined. The organiser has been told."); else -> t("You answered maybe. The organiser has been told.") }
                                else -> null
                            },
                            answer = inv.myResponse,
                            // A calendar file that asks for nothing is offered to keep, as the web does; known once looked up.
                            inCalendar = if (inv.method == "REQUEST" && inv.organizer != null || inv.method == "REPLY" || inv.cancelled || inv.method == "CANCEL" || !addedKnown) null else addedEvent != null,
                        )
                    }
                    val allowImages = showImages || trusted
                    val page = remember(email, allowImages, zoom, c, others, logo, logoBacking, card, senders) {
                        val (body, remote, deceptive) = mailBody(email.html, email.text, email.attachments, allowImages, email.mentionsOf)
                        val misleading = if (deceptive == 0) emptyList() else listOf(Caution("warning",
                            tn(deceptive, "A link in this message shows one web address but leads to another. Dakiya asks before opening it.",
                                "{n} links in this message show one web address but lead to another. Dakiya asks before opening them.")))
                        val sender = email.from.firstOrNull()
                        val header =
                            PageHeader(
                                subject = email.subject, fromName = sender?.name.orEmpty(), fromAddress = sender?.address.orEmpty(),
                                toLine = email.to.joinToString { it.toString() }, ccLine = email.cc.joinToString { it.toString() },
                                date = longTime(email.receivedAt), shortDate = shortTime(email.receivedAt), starred = email.isFlagged, cautions = email.cautions + smimeNotes(email.smime) + misleading,
                                // In time order, each above or below the open one by when it came.
                                thread = others.sortedBy { it.receivedAt }.map {
                                    ThreadLine(it.id, it.from.firstOrNull()?.shown.orEmpty(), it.preview, it.isUnread, shortTime(it.receivedAt), it.receivedAt <= email.receivedAt)
                                },
                                attachments = files,
                                logo = logo,
                                logoBacking = logoBacking?.let { b -> backingColor(b, c).takeIf { it.alpha > 0f }?.let { "#%06X".format(it.toArgb() and 0xFFFFFF) } },
                                invitation = card,
                                to = email.to, cc = email.cc,
                                details = messageDetails(email),
                                mayTrust = senderAddress != null && senders != null,
                            )
                        // Printed on paper's colours whatever the theme, without the reader's zoom.
                        printable.value = { messagePage(header, body, remote, Paper, 1f, allowImages) }
                        messagePage(header, body, remote, c, zoom, allowImages)
                    }
                    Column(Modifier.fillMaxSize()) {
                        error?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                        // Where it stands for this reader: snoozed, or waiting on their pile to answer.
                        val standing = listOfNotNull(
                            // Sent from a team mailbox in Dakiya: by whom, whatever the mail itself shows.
                            detail?.thread?.firstOrNull { it.id == email.id }?.sentBy?.let { t("Sent by {name}", "name" to teammate(it, me)) },
                            email.snoozedUntil?.let { t("Snoozed until {when}", "when" to dayAndTime(it)) },
                            if (email.replyLater) t("On your Reply later pile") else null,
                            if (email.mentionsMe) t("Mentions you") else null,
                        )
                        if (standing.isNotEmpty()) Text(standing.joinToString(" · "), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        if (email.tags.isNotEmpty()) TagChips(email.tags, tags, max = 8, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        email.originalSubject?.let { sent -> Text(t("Your name for it. Sent as \"") + sent.ifBlank { t("(no subject)") } + "\".", color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
                        detail?.note?.let { note -> NoteCard(note, onEdit = { noting = true }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                        email.receiptRequest?.takeIf { !it.answered }?.let { asked ->
                            fun answer(send: Boolean) = act({
                                api.answerReceipt(it.id, send)
                                detail = detail?.copy(email = it.copy(receiptRequest = asked.copy(answered = true)))
                                if (send) android.widget.Toast.makeText(context, t("Receipt sent."), android.widget.Toast.LENGTH_SHORT).show()
                            }, false)
                            ReceiptCard(asked.to, busy, onSend = { answer(true) }, onDecline = { answer(false) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        }
                        aiResult?.let { result ->
                            AiPanel(
                                result,
                                onLanguage = { askAi(true, it) },
                                onClose = { aiResult = null },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        if (screened && senderAddress != null) ScreenerBar(senderAddress, busy,
                            onLetIn = {
                                asking = Question(
                                    t("Let {address} in?", "address" to senderAddress),
                                    t("They become a safe sender: their mail comes straight to your inbox and is never left in Spam."),
                                    t("Let in"),
                                ) {
                                    act({
                                        senders = api.putSender(SenderEntry("safe", senderAddress))
                                        android.widget.Toast.makeText(context, t("{address} can now reach your inbox.", "address" to senderAddress), android.widget.Toast.LENGTH_LONG).show()
                                    }, true)
                                }
                            },
                            onBlock = {
                                asking = Question(
                                    t("Block {address}?", "address" to senderAddress),
                                    t("This message and all their new mail go to Spam. You can unblock them in Settings, under Mail."),
                                    t("Block"),
                                ) {
                                    act({
                                        senders = api.putSender(SenderEntry("blocked", senderAddress))
                                        mail.actions.move(it.id, MoveTarget.Junk)
                                        android.widget.Toast.makeText(context, t("{address} is blocked. Their mail goes to Spam.", "address" to senderAddress), android.widget.Toast.LENGTH_LONG).show()
                                    }, true)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        if (team != null) TeamPresenceLine(presence, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        if (team != null) TeamDrafts(
                            teamDrafts,
                            onTakeOver = onOpenDraft?.let { open ->
                                { draft: dakiyaTeamDraft ->
                                    val name = draft.by.shortName
                                    asking = Question(
                                        t("Take over {name}'s reply?", "name" to name),
                                        t("It becomes yours to finish and send, and {name} can no longer change or send it. They are told.", "name" to name),
                                        t("Take over"),
                                    ) {
                                        scope.launch {
                                            try {
                                                val taken = api.takeOver(draft.id)
                                                mail.inBackground { mail.refreshDrafts() }
                                                open(taken.id)
                                            } catch (e: Exception) {
                                                error = e.message ?: t("The reply could not be taken over.")
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        if (offline) {
                            Text(
                                t("Offline: the copy kept on this phone. Attachments and pictures from the web need Dakiya."),
                                color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        key(email.id) {
                            MessagePage(
                                page = page, api = api, background = c.bg, modifier = Modifier.fillMaxSize(),
                                onAction = { action ->
                                    when (action) {
                                        PageAction.ShowImages -> showImages = true
                                        PageAction.TrustSender -> senderAddress?.let { who ->
                                            asking = Question(
                                                t("Always show images from {sender}?", "sender" to who),
                                                t("They become a safe sender: their pictures load without asking, and their mail is never left in Spam."),
                                                t("Trust sender"),
                                            ) { act({ senders = api.putSender(SenderEntry("safe", who)) }, false) }
                                        }
                                        is PageAction.Link -> linkAsked = action
                                        PageAction.AddToCalendar -> email.invitation?.let { inv ->
                                            act({
                                                addedEvent = api.createEvent(EventInput(
                                                    title = inv.title, start = inv.start, end = inv.end, allDay = inv.allDay, location = inv.location.orEmpty(),
                                                    notes = inv.organizer?.let { o -> t("From {organizer}", "organizer" to o) }.orEmpty(), uid = inv.uid,
                                                ))
                                            }, false)
                                        }
                                        PageAction.RemoveFromCalendar -> addedEvent?.let { added -> act({ api.deleteEvent(added.id); addedEvent = null }, false) }
                                        is PageAction.Open -> { detail = mail.cachedMessage(action.id); openId = action.id }
                                        is PageAction.Attachment -> files.firstOrNull { it.index == action.index }?.let { file ->
                                            scope.launch { error = openAttachment(context, api, email.id, file) }
                                        }
                                        is PageAction.Person -> if (person != null) {
                                            val wanted = action.address.lowercase()
                                            personShown = (email.from + email.to + email.cc).firstOrNull { it.address.lowercase() == wanted } ?: EmailAddress(address = action.address)
                                        }
                                        is PageAction.Answer -> act({
                                            api.answerInvitation(it.id, action.response)
                                            detail = detail?.copy(email = it.copy(invitation = it.invitation?.copy(myResponse = action.response)))
                                        }, false)
                                    }
                                },
                                // Shrunk once, from its natural size: later reports are of the page already shrunk.
                                onWide = { ratio -> if (zoom == 1f && ratio < 0.99f) zoom = ratio },
                            )
                        }
                    }
                }
            }
        }
    }
    val shownPerson = personShown
    if (shownPerson != null && person != null) {
        PersonSheet(
            person = shownPerson, api = api,
            photoPath = pictureOf(shownPerson.address, null, emptyList()),
            // A VIP made here shows on the open message too, as the ⋮ menu's does.
            actions = PersonActions(
                contacts = person.contacts,
                // The open message knows best whether its sender is one, the ⋮ menu having perhaps just changed it.
                vips = detail?.email?.let { open ->
                    val sender = open.from.firstOrNull()?.address?.lowercase()
                    if (sender == null) person.vips else if (open.isVip) person.vips + sender else person.vips - sender
                } ?: person.vips,
                onWrite = person.onWrite, onSearch = person.onSearch,
                onOpenContact = person.onOpenContact, onAdd = person.onAdd,
                onVip = { address, vip ->
                    person.onVip(address, vip)
                    val open = detail?.email
                    if (open != null && open.from.firstOrNull()?.address?.lowercase() == address) {
                        detail = detail?.copy(email = open.copy(isVip = vip))
                        mail.updateMessage(open.id) { e -> e.copy(isVip = vip) }
                    }
                },
            ),
            onDismiss = { personShown = null },
        )
    }
    if (makingRule && email != null) {
        MakeRuleSheet(email, mail, onDismiss = { makingRule = false }, onMade = { said ->
            makingRule = false
            android.widget.Toast.makeText(context, said, android.widget.Toast.LENGTH_LONG).show()
        })
    }
    if (snoozing && email != null) {
        WhenSheet(
            title = t("Snooze until"),
            note = t("It leaves your lists until then, and comes back to the top."),
            choices = { snoozeChoices(it) },
            onChoose = { at ->
                snoozing = false
                act({
                    mail.actions.snooze(listOf(it.id), at.toIso())
                    android.widget.Toast.makeText(context, t("Snoozed until {when}.", "when" to dayAndTime(at)), android.widget.Toast.LENGTH_SHORT).show()
                }, true)
            },
            onDismiss = { snoozing = false },
            action = t("Snooze"),
        )
    }
    if (tagging && email != null) {
        TagSheet(
            tags = tags, count = 1, has = { k -> if (k in email.tags) 1 else 0 },
            onChange = { add, remove ->
                val next = ((email.tags + add).distinct() - remove.toSet()).sorted()
                act({
                    mail.actions.tag(listOf(it.id), add, remove)
                    detail = detail?.copy(email = it.copy(tags = next))
                    mail.updateMessage(it.id) { e -> e.copy(tags = next) }
                }, false)
            },
            onCreate = { name -> mail.createTag(name) },
            onDismiss = { tagging = false },
        )
    }
}



@Composable
private fun ReplyButton(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Dk.colors
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(50)).border(1.dp, c.lineStrong, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.text2, modifier = Modifier.size(17.dp))
        Text(label, color = c.text2, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Downloads the file into the app's cache and hands it to whatever app opens its kind. Returns an error to show, or null. */
private suspend fun openAttachment(context: Context, api: DakiyaApi, emailId: String, file: AttachmentInfo): String? = try {
    // Kept for reading offline: opened from the phone, with or without a connection.
    val keptCopy = (context.applicationContext as DakiyaApp).mail.kept?.attachment(emailId, file.filename)?.takeIf { it.exists() && it.length() == file.size }
    val target = keptCopy ?: withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "attachments/$emailId").apply { mkdirs() }
        val name = safeFileName(file.filename)
        val out = File(dir, name)
        if (!out.exists() || out.length() != file.size) {
            api.http.newCall(Request.Builder().url(api.attachmentUrl(emailId, file.index)).build()).execute().use { r ->
                if (!r.isSuccessful) throw ApiException(r.code, "error", t("The server answered {code}.", "code" to r.code))
                out.outputStream().use { r.body!!.byteStream().copyTo(it) }
            }
        }
        out
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", target)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.mimeType.ifBlank { "application/octet-stream" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(Intent.createChooser(intent, file.filename).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    null
} catch (e: Exception) {
    e.message ?: t("Could not open the file.")
}

/** A yes-or-no question: what is asked, what yes does, the yes button's words, and the work it starts. */
private class Question(val title: String, val text: String, val yes: String, val onYes: () -> Unit)

/** What S/MIME a message carried, said as the notes above it are: encrypted, and who signed it and whether that holds. */
private fun smimeNotes(status: SmimeStatus?): List<Caution> {
    if (status == null) return emptyList()
    val notes = mutableListOf<Caution>()
    if (status.problem == "not_for_you") notes += Caution("warning", t("Encrypted, but not to any certificate of yours, so it cannot be opened here."))
    // Encrypted to a key its reader keeps in a browser only: the server, and so the phone, cannot open it.
    else if (status.problem == "in_browser") notes += Caution("warning", t("Encrypted to your key that is kept in a browser, so it opens only there, not on the phone."))
    else if (status.encrypted) notes += Caution("info", t("Encrypted: only its recipients could read it on the way."))
    val signed = status.signed
    when (signed?.status) {
        "valid" -> notes += if (signed.matchesSender) Caution("info", t("Signed by {signer}, and unchanged since.", "signer" to signed.signer.orEmpty()))
            else Caution("warning", t("Signed by {signer}, who is not the sender it shows.", "signer" to signed.signer.orEmpty()))
        "untrusted" -> notes += Caution("info", t("Signed by {signer} and unchanged, but their certificate is not from an authority this server trusts.", "signer" to (signed.signer ?: t("someone"))))
        "revoked" -> notes += Caution("warning", t("Signed by {signer}, but the authority that issued their certificate has since revoked it: the signature can no longer be trusted.", "signer" to (signed.signer ?: t("someone"))))
        "invalid" -> notes += Caution("warning", t("Its signature does not hold: the message was changed after it was signed, or the signature is broken."))
    }
    return notes
}

/**
 * Prints a message through Android's print service (a printer, or Save as PDF): its page drawn in a WebView of its own,
 * with no scripts and nothing fetched, so only what Dakiya already has is printed.
 */
private var printingView: android.webkit.WebView? = null

private fun printPage(context: android.content.Context, html: String, title: String) {
    val view = android.webkit.WebView(context)
    // Held until the next print: the print service draws from it after print() returns.
    printingView = view
    view.settings.javaScriptEnabled = false
    view.settings.blockNetworkLoads = true
    // Nor the phone's own files, which a message could otherwise name to have them drawn into the page.
    view.settings.allowFileAccess = false
    view.settings.allowContentAccess = false
    view.webViewClient = object : android.webkit.WebViewClient() {
        override fun onPageFinished(page: android.webkit.WebView, url: String?) {
            val printing = context.getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
            printing.print(title, page.createPrintDocumentAdapter(title), android.print.PrintAttributes.Builder().build())
        }
    }
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}

/** A message's particulars beyond who it is from and to, each as its label and its value, for the sender's fold. */
internal fun messageDetails(email: EmailDetail): List<Pair<String, String>> {
    val origin = email.origin
    fun people(list: List<EmailAddress>) = list.joinToString(", ") { it.toString() }
    return listOfNotNull(
        email.replyTo.takeIf { r -> r.isNotEmpty() && r.map { it.address.lowercase() } != email.from.map { it.address.lowercase() } }?.let { t("Reply to: ") to people(it) },
        email.bcc.takeIf { it.isNotEmpty() }?.let { t("Bcc: ") to people(it) },
        origin?.mailingList?.let { t("Mailing list: ") to it },
        origin?.mailedBy?.let { t("Mailed by: ") to it },
        origin?.signedBy?.let { t("Signed by: ") to it },
        // Said only when the provider recorded it; its silence is not taken to mean unencrypted.
        origin?.tls?.let { v -> t("Security: ") to (if (v.isNotEmpty()) t("Encrypted in transit (TLS {version})", "version" to v) else t("Encrypted in transit (TLS)")) },
        origin?.spam?.let { sp ->
            val score = "%.1f".format(java.util.Locale.ROOT, sp.score)
            t("Spam score: ") to (sp.threshold?.let { th -> t("{score} (spam from {threshold}), by your mail server's filter", "score" to score, "threshold" to "%.1f".format(java.util.Locale.ROOT, th)) }
                ?: t("{score}, by your mail server's filter", "score" to score))
        },
    )
}
