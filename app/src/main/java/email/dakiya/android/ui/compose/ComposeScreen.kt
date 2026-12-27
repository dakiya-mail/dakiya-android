package email.dakiya.android.ui.compose

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.collectAsState
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import email.dakiya.android.ui.DkMenuDivider
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AttachFile
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import email.dakiya.android.api.DraftAttachment
import email.dakiya.android.api.DraftInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.Identity
import email.dakiya.android.api.SendRequest
import email.dakiya.android.data.MailStore
import email.dakiya.android.ui.longTime
import email.dakiya.android.ui.message.ReplyMode
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.api.AiReplyRequest
import email.dakiya.android.api.AiStatus
import email.dakiya.android.api.AiWriteRequest
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.CollisionError
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.api.ProtectChoice
import email.dakiya.android.api.SmimeChoice
import email.dakiya.android.api.SmimeOverview
import email.dakiya.android.api.TeamPresence
import email.dakiya.android.api.Template
import email.dakiya.android.api.TemplateInput
import email.dakiya.android.api.UnreachableException
import email.dakiya.android.ui.WhenSheet
import email.dakiya.android.ui.colourName
import email.dakiya.android.ui.dayAndTime
import email.dakiya.android.ui.fileSize as dakiyaFileSize
import email.dakiya.android.ui.message.ReportPresence
import email.dakiya.android.ui.message.describePresence
import email.dakiya.android.ui.message.describeTeamChange
import email.dakiya.android.ui.sendLaterChoices
import email.dakiya.android.ui.shortTime

/** Addresses as typed: separated by commas, semicolons or spaces, with or without a name in front. */
fun parseAddresses(typed: String): List<String> =
    typed.split(',', ';', '\n').flatMap { part ->
        val inBrackets = Regex("<([^>]+)>").find(part)?.groupValues?.get(1)
        if (inBrackets != null) listOf(inBrackets) else part.split(' ')
    }.map { it.trim().trim('"').lowercase() }.filter { it.contains('@') && it.length > 2 }.distinct()

/** The answer's subject: "Re: " or "Fwd: " once, not stacked. */
fun responseSubject(subject: String, mode: ReplyMode): String {
    val prefix = if (mode == ReplyMode.Forward) "Fwd: " else "Re: "
    val bare = subject.trim()
    return if (bare.startsWith(prefix.trim(), ignoreCase = true)) bare else prefix + bare
}

/** The original, quoted below a reply or forward, as plain text. */
fun quoted(email: EmailDetail, mode: ReplyMode): String {
    // Blank lines run together, and spaces at the ends go, so the quote is the message and not its layout. Pictures leave
    // a stand-in character (U+FFFC) when HTML is made text, shown as a box; it goes, as do characters that show nothing.
    val text = cleanQuote(email.text ?: email.html?.let { htmlToText(it) } ?: "")
    return if (mode == ReplyMode.Forward) {
        "\n\n---------- Forwarded message ----------\nFrom: ${email.from.joinToString()}\nDate: ${longTime(email.receivedAt)}\nSubject: ${email.subject}\nTo: ${email.to.joinToString()}" +
            (if (email.cc.isNotEmpty()) "\nCc: ${email.cc.joinToString()}" else "") + "\n\n" + text
    } else {
        "\n\nOn ${longTime(email.receivedAt)}, ${email.from.firstOrNull()?.toString() ?: "someone"} wrote:\n" + text.lines().joinToString("\n") { "> $it" }
    }
}

/** Text to quote, without picture stand-ins, invisible characters, spaces at line ends or runs of blank lines. */
fun cleanQuote(text: String): String =
    text.replace(Regex("[\uFFFC\uFFFD\u200B-\u200F\u2060\uFEFF\u034F\u00AD]"), "").replace('\u00A0', ' ')
        .lines().map { it.trim() }.joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n").trim()

private fun htmlToText(html: String): String =
    android.text.Html.fromHtml(html.replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), ""), android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()

/** The most files one message can carry, all together, as the server allows. */
const val MAX_ATTACHMENT_BYTES = 25L * 1024 * 1024

/** A size as people read it: 840 KB, 3.2 MB. */
fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} KB"
    else -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
}

/**
 * The text a message is sent with: what was written, the signature closing it (a new message only: a reply or forward
 * leaves it out), then the quoted original, if it is kept.
 */
fun messageText(written: String, signature: String?, quote: String, newMessage: Boolean): String =
    written + (signature?.takeIf { newMessage && it.isNotBlank() }?.let { "\n\n-- \n$it" } ?: "") + quote

/**
 * The same message formatted: what was written (the editor's HTML), the signature on a new message, then the quote as
 * the plain text it is, its lines kept.
 */
fun messageHtml(written: String, signature: String?, quote: String, newMessage: Boolean): String =
    htmlForSending(written) +
        (signature?.takeIf { newMessage && it.isNotBlank() }?.let { "<p>-- <br>" + escapeHtml(it).replace("\n", "<br>") + "</p>" } ?: "") +
        (if (quote.isBlank()) "" else "<div style=\"white-space:pre-wrap\">" + escapeHtml(quote.trim('\n')) + "</div>")

/** Pictures placed in the text, by the draft attachments they show: those whose address the HTML holds. */
fun placedPictures(html: String, draftId: String, attachmentIds: List<String>): Set<String> =
    attachmentIds.filter { html.contains("/api/drafts/$draftId/attachments/$it") }.toSet()

/**
 * Whether a draft must be saved now: it changed since it was last saved, and it is worth keeping, having been saved
 * before, written in beyond how it started, or given files. A message opened and left as it was is not saved.
 */
fun needsSave(start: DraftInput?, now: DraftInput, lastSaved: DraftInput?, savedOnce: Boolean, hasFiles: Boolean): Boolean =
    now != lastSaved && (savedOnce || hasFiles || changedSince(start, now))

/** Whether a file of [size] bytes (negative when not known) still fits beside [used] bytes, within the 25 MB a message carries. */
fun attachmentFits(used: Long, size: Long): Boolean = size < 0 || used + size <= MAX_ATTACHMENT_BYTES

/** Whether what is written differs from how it started, leaving aside who it is from, which settles itself as accounts load. */
fun changedSince(start: DraftInput?, now: DraftInput): Boolean =
    start == null || start.copy(identityId = null) != now.copy(identityId = null)

/**
 * Writing a message: new, a reply or forward of [sourceId], or a saved draft ([draftId]) taken up again. Everything
 * written is a draft, as on the web: saved a moment after each change and on leaving, so nothing is lost if the app is
 * closed, and found under Drafts here and on the web. Out of reach, it is kept on the phone and saved once Dakiya can
 * be reached. X saves and closes; Discard, in the menu, throws it away. Files are attached to the draft on the server.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(api: DakiyaApi, mail: MailStore, mode: ReplyMode?, sourceId: String?, mainAccountId: String?, onClose: () -> Unit, onSent: () -> Unit, initialTo: String? = null, draftId: String? = null,
    /** What another app asked to write: a tapped address, or something shared to Dakiya. */
    started: ComposeStart? = null,
) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val identities by mail.identities.collectAsStateWithLifecycle()
    // The draft's id, chosen here, so saving again replaces it rather than making another.
    val draftKey = rememberSaveable { draftId ?: java.util.UUID.randomUUID().toString() }
    var identityId by rememberSaveable { mutableStateOf<String?>(null) }
    var to by rememberSaveable { mutableStateOf(started?.to?.takeIf { it.isNotBlank() } ?: initialTo.orEmpty()) }
    var cc by rememberSaveable { mutableStateOf(started?.cc.orEmpty()) }
    var showCc by rememberSaveable { mutableStateOf(started != null && (started.cc.isNotBlank() || started.bcc.isNotBlank())) }
    var bcc by rememberSaveable { mutableStateOf(started?.bcc.orEmpty()) }
    // The address line being typed on, and the contacts and groups offered there.
    var typingOn by remember { mutableStateOf<String?>(null) }
    // People's pictures by address, found by the server for what was typed.
    var pictures by remember { mutableStateOf(emptyMap<String, List<String>>()) }
    val pictureOf = { s: Suggestion -> pictures[s.addresses.first().lowercase()] ?: listOfNotNull(s.picture) }
    var people by remember { mutableStateOf(emptyList<Contact>()) }
    var peopleGroups by remember { mutableStateOf(emptyList<ContactGroup>()) }
    LaunchedEffect(Unit) {
        people = runCatching { api.contacts() }.getOrDefault(emptyList())
        peopleGroups = runCatching { api.contactGroups() }.getOrDefault(emptyList())
    }
    // How it goes besides what it says, and templates to start from: each in its own dialog while open.
    var options by remember { mutableStateOf(SendOptions()) }
    var choosingOptions by remember { mutableStateOf(false) }
    var choosingTemplate by remember { mutableStateOf(false) }
    var templates by remember { mutableStateOf<List<Template>?>(null) }
    var canProtect by remember { mutableStateOf(false) }
    var canLinkFiles by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { api.linkSettings() }.getOrNull()?.let { canProtect = it.protect; canLinkFiles = it.files } }
    var subject by rememberSaveable { mutableStateOf(started?.subject.orEmpty()) }
    // What is written: as the editor's HTML (kept, so it survives the app being closed), and as plain text.
    var bodyHtml by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    val editor = rememberRichEditorState()
    // The editor follows the HTML kept; what is typed comes back from it.
    LaunchedEffect(Unit) { if (bodyHtml.isNotEmpty()) editor.show(bodyHtml) }
    LaunchedEffect(editor.html, editor.text) {
        if (editor.html != bodyHtml || editor.text != body) { bodyHtml = editor.html; if (editor.text.isNotEmpty() || editor.html.isEmpty()) body = editor.text }
    }
    /** Puts text in the box, as AI writes it or Undo brings it back: plain text made paragraphs, or HTML as it was. */
    fun setBody(text: String, html: String = textToHtml(text)) {
        body = text
        bodyHtml = html
        editor.show(html)
    }
    // The original, quoted beneath a reply or forward: sent and saved with it, kept out of the box written in, shown on asking.
    var quote by rememberSaveable { mutableStateOf("") }
    var showQuote by rememberSaveable { mutableStateOf(false) }
    // The message answered, for a reply: from the reply asked for, or from the draft taken up.
    var replyingTo by rememberSaveable { mutableStateOf(if (mode == ReplyMode.Reply || mode == ReplyMode.ReplyAll) sourceId else null) }
    var source by remember { mutableStateOf<EmailDetail?>(null) }
    var prepared by rememberSaveable { mutableStateOf(mode == null && draftId == null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // A teammate took this reply over: theirs now, and nothing here is saved or sent any more.
    var taken by remember { mutableStateOf<String?>(null) }
    // A reply in a team conversation: when its writer last looked at it, and what came in since, if the server stopped it.
    var seen by rememberSaveable { mutableStateOf<String?>(null) }
    var collision by remember { mutableStateOf<Pair<CollisionError, () -> Unit>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // S/MIME, for people whose role allows it and who have a certificate: what this message does, once changed from its address's own.
    var smime by remember { mutableStateOf<SmimeOverview?>(null) }
    var smimeChosen by remember { mutableStateOf<SmimeChoice?>(null) }
    LaunchedEffect(Unit) { smime = runCatching { api.smime() }.getOrNull()?.takeIf { it.certificates.isNotEmpty() } }
    var askDiscard by remember { mutableStateOf(false) }
    // The message says a file is attached and none is: asked once, in case it was forgotten. Holds whether to archive after.
    var noFile by remember { mutableStateOf<Boolean?>(null) }
    var choosingLater by remember { mutableStateOf(false) }
    // Files on the draft, and those still on their way up, by name.
    var attachments by remember { mutableStateOf<List<DraftAttachment>>(emptyList()) }
    var uploading by remember { mutableStateOf<List<String>>(emptyList()) }
    // Pictures placed in the text from here, by their attachment: they show there, not among the files.
    var inlineIds by remember { mutableStateOf(setOf<String>()) }
    var askingLink by remember { mutableStateOf(false) }
    var forwarded by rememberSaveable { mutableStateOf(false) }
    // How it was when it opened, what was saved last, and whether it was ever saved: nothing written, nothing saved.
    var start by remember { mutableStateOf<DraftInput?>(null) }
    var lastSaved by remember { mutableStateOf<DraftInput?>(null) }
    var savedOnce by rememberSaveable { mutableStateOf(draftId != null) }
    // Sent or discarded: never saved again, whatever is still on its way.
    var finished by remember { mutableStateOf(false) }
    val saving = remember { kotlinx.coroutines.sync.Mutex() }
    // AI help, when the server offers it to this person: the bar, and what was written before AI changed it, for Undo.
    var ai by remember { mutableStateOf<AiStatus?>(null) }
    var helping by remember { mutableStateOf(false) }
    var beforeAi by remember { mutableStateOf<String?>(null) }
    // An empty subject AI filled, for the body's Undo to empty again.
    var subjectBeforeAi by remember { mutableStateOf<String?>(null) }
    // The subject's own AI: writing it, and what it was before, for its Undo.
    var writingSubject by remember { mutableStateOf(false) }
    var subjectUndo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { ai = runCatching { api.aiStatus() }.getOrNull() }

    // Sending addresses come with the account list; load them if this is the first screen to need them.
    LaunchedEffect(Unit) { if (mail.identities.value.isEmpty()) runCatching { mail.refresh() } }

    // A draft taken up again: as last saved, here or on the web.
    LaunchedEffect(draftId) {
        if (draftId == null || prepared) return@LaunchedEffect
        mail.refreshDrafts()
        val draft = mail.drafts.value.firstOrNull { it.id == draftId }
        if (draft == null) { error = t("This draft is no longer there: it was sent or discarded."); return@LaunchedEffect }
        if (draft.sendAt != null) { error = t("This message is scheduled to be sent. Cancel the send from Drafts to change it."); return@LaunchedEffect }
        identityId = draft.identityId
        to = draft.to; cc = draft.cc; bcc = draft.bcc; subject = draft.subject
        setBody(draft.text, draft.html ?: textToHtml(draft.text))
        showCc = draft.cc.isNotBlank() || draft.bcc.isNotBlank()
        replyingTo = draft.inReplyTo
        attachments = draft.attachments
        options = options.copy(important = draft.important, followUpDays = draft.followUpDays, readReceipt = draft.readReceipt, deliveryReceipt = draft.deliveryReceipt)
        smimeChosen = draft.smime
        lastSaved = DraftInput(
            draft.identityId, draft.to, draft.cc, draft.bcc, draft.subject, draft.text, draft.html, draft.inReplyTo,
            draft.important, draft.followUpDays, draft.readReceipt, draft.deliveryReceipt, draft.smime,
        )
        prepared = true
    }

    // A reply starts from the message: who it goes to, its subject, the quote, and the address it came to.
    LaunchedEffect(sourceId, mode) {
        if (mode == null || sourceId == null) return@LaunchedEffect
        try {
            val email = api.email(sourceId).email
            source = email
            if (!prepared) {
                val own = mail.identities.value.map { it.address.lowercase() }.toSet()
                // Answering one's own message goes to whom it was sent, as on the web; only one written to oneself comes back.
                val fromSelf = email.from.any { it.address.lowercase() in own }
                val resent = if (fromSelf) email.to.map { it.address }.filter { it.lowercase() !in own }.distinctBy { it.lowercase() } else emptyList()
                val replyTo = email.replyTo.ifEmpty { email.from }
                when (mode) {
                    ReplyMode.Reply -> to = resent.ifEmpty { replyTo.map { it.address } }.joinToString()
                    ReplyMode.ReplyAll -> {
                        val recipients = resent.ifEmpty { (replyTo + email.to).map { it.address }.filter { it.lowercase() !in own }.distinctBy { it.lowercase() } }
                        to = recipients.joinToString()
                        val copies = email.cc.map { it.address }.filter { it.lowercase() !in own && recipients.none { r -> r.equals(it, ignoreCase = true) } }
                        if (copies.isNotEmpty()) { cc = copies.joinToString(); showCc = true }
                    }
                    ReplyMode.Forward -> {}
                }
                subject = responseSubject(email.subject, mode)
                quote = quoted(email, mode)
                prepared = true
            }
        } catch (e: Exception) {
            error = e.message
        }
    }

    // From: the draft's address, else the one the original was sent from (one's own) or came to, else the account's default, else the main account's.
    val identity: Identity? = identities.firstOrNull { it.id == identityId }
        ?: source?.let { s ->
            val fromAddresses = s.from.map { it.address.lowercase() }
            val toAddresses = (s.to + s.cc).map { it.address.lowercase() }
            identities.firstOrNull { it.accountId == s.accountId && it.address.lowercase() in fromAddresses }
                ?: identities.firstOrNull { it.accountId == s.accountId && it.address.lowercase() in toAddresses }
                ?: identities.firstOrNull { it.accountId == s.accountId && it.isDefault }
                ?: identities.firstOrNull { it.accountId == s.accountId }
        }
        ?: identities.firstOrNull { it.accountId == mainAccountId && it.isDefault }
        ?: identities.firstOrNull { it.isDefault }
        ?: identities.firstOrNull()

    fun input() = DraftInput(
        identityId = identity?.id, to = to, cc = cc, bcc = bcc, subject = subject, text = body + quote,
        html = if (bodyHtml.isBlank()) null else messageHtml(bodyHtml, null, quote, newMessage = false), inReplyTo = replyingTo,
        important = options.important, followUpDays = options.followUpDays, readReceipt = options.readReceipt,
        deliveryReceipt = options.deliveryReceipt, smime = smimeChosen,
    )
    // How it started, once ready: saving begins when anything is written beyond that.
    LaunchedEffect(prepared) { if (prepared && start == null) start = lastSaved ?: input() }

    /**
     * Saves the draft if anything changed since it was last saved; out of reach, it waits on the phone. A message
     * nothing was written in is not saved at all. True when there is a draft to find under Drafts.
     */
    suspend fun save(): Boolean = saving.withLock {
        if (finished || !prepared) return@withLock savedOnce
        val now = input()
        if (!needsSave(start, now, lastSaved, savedOnce, attachments.isNotEmpty())) return@withLock savedOnce
        try {
            mail.actions.saveDraft(draftKey, now)
        } catch (e: ApiException) {
            if (e.code != "taken_over") throw e
            taken = e.message
            finished = true
            return@withLock savedOnce
        }
        lastSaved = now
        savedOnce = true
        mail.showDrafts()
        true
    }

    /** Saves the draft on the server now, as a file needs it there to be attached to. Throws when Dakiya cannot be reached. */
    suspend fun saveOnServer() = saving.withLock {
        val now = input()
        api.saveDraft(draftKey, now)
        lastSaved = now
        savedOnce = true
    }

    // Saved a moment after each change.
    LaunchedEffect(to, cc, subject, body, bodyHtml, identity?.id, options, smimeChosen, prepared) {
        if (!prepared) return@LaunchedEffect
        kotlinx.coroutines.delay(2_000)
        runCatching { save() }
    }
    // And on leaving: switching apps, locking the phone, or the screen going, whichever way.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) mail.inBackground { save() }
        }
        lifecycle.addObserver(watcher)
        onDispose {
            lifecycle.removeObserver(watcher)
            mail.inBackground { save() }
        }
    }

    /** X and Back: kept as a draft, and closed. */
    fun close() {
        // Going out: leaving now would stop it half way, with nobody told whether it went.
        if (sending) return
        scope.launch {
            try {
                if (save() && taken == null) android.widget.Toast.makeText(context, t("Saved to Drafts"), android.widget.Toast.LENGTH_SHORT).show()
                finished = true
                onClose()
            } catch (e: Exception) {
                error = t("Not saved: {reason}", "reason" to (e.message ?: t("the server refused it")))
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = !helping) { close() }

    fun discard() {
        finished = true
        if (savedOnce) mail.inBackground { mail.actions.deleteDraft(draftKey); mail.refreshDrafts() }
        onClose()
    }

    // A forward carries the original's files: copied onto the draft once, on the server.
    LaunchedEffect(prepared, source) {
        val original = source ?: return@LaunchedEffect
        if (!prepared || mode != ReplyMode.Forward || forwarded || original.attachments.none { !it.inline }) return@LaunchedEffect
        try {
            saveOnServer()
            attachments = api.forwardAttachments(draftKey, original.id)
            forwarded = true
        } catch (e: UnreachableException) {
            error = t("The original's attachments could not be added: Dakiya cannot be reached.")
        } catch (e: Exception) {
            error = t("The original's attachments could not be added: {message}", "message" to e.message)
        }
    }

    /** Attaches files chosen on the phone, one after another, within the 25 MB a message can carry. */
    fun attach(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            for (uri in uris) {
                val resolver = context.contentResolver
                val (name, size) = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { row ->
                        if (row.moveToFirst()) (row.getString(0) ?: "attachment") to (if (row.isNull(1)) -1L else row.getLong(1)) else null
                    } ?: ("attachment" to -1L)
                }
                val used = attachments.sumOf { it.size }
                if (!attachmentFits(used, size)) {
                    error = t("{name} is too large: files on one message can total 25 MB.", "name" to name)
                    continue
                }
                uploading = uploading + name
                try {
                    val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) { resolver.openInputStream(uri)?.use { it.readAtMost((MAX_ATTACHMENT_BYTES + 1).toInt()) } } ?: throw IllegalStateException(t("{name} could not be read.", "name" to name))
                    if (!attachmentFits(used, bytes.size.toLong())) throw IllegalStateException(t("{name} is too large: files on one message can total 25 MB.", "name" to name))
                    saveOnServer()
                    attachments = attachments + api.attachToDraft(draftKey, name, resolver.getType(uri) ?: "application/octet-stream", bytes)
                    error = null
                } catch (e: UnreachableException) {
                    error = t("Attaching a file needs Dakiya to be reachable. Try again once you are connected.")
                } catch (e: Exception) {
                    error = e.message ?: t("{name} could not be attached.", "name" to name)
                } finally {
                    uploading = uploading - name
                }
            }
        }
    }
    val chooseFiles = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { attach(it) }
    // A file kept on Dakiya and put in the message as a link, for files too large to attach: it works for 30 days, as on the web.
    val chooseLinkFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        var name = "file"
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cursor.getString(it) ?: name }
                cursor.getColumnIndex(android.provider.OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = cursor.getLong(it) }
            }
        }
        val type = resolver.getType(uri) ?: "application/octet-stream"
        uploading = uploading + name
        scope.launch {
            try {
                val shared = api.shareFileAsLink(name, type, 30, size) { resolver.openInputStream(uri) ?: error(t("A file could not be read.")) }
                val until = longTime(shared.expiresAt)
                val esc = { v: String -> v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;") }
                editor.insert("<p><a href=\"${esc(shared.url)}\">${esc(shared.filename)}</a> (" + esc(t("{size}, to download until {when}", "size" to dakiyaFileSize(shared.size), "when" to until)) + ")</p>")
            } catch (e: Exception) {
                error = t("The file could not be sent as a link: {message}", "message" to (e.message ?: ""))
            } finally {
                uploading = uploading - name
            }
        }
    }
    // Shared from another app: its words in the message, its files attached, once Compose is ready.
    var startedTaken by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(prepared) {
        if (!prepared || started == null || startedTaken) return@LaunchedEffect
        startedTaken = true
        if (started.body.isNotBlank()) setBody(started.body)
        if (started.files.isNotEmpty()) attach(started.files)
    }

    fun removeAttachment(file: DraftAttachment) {
        attachments = attachments - file
        scope.launch {
            try {
                api.removeDraftAttachment(draftKey, file.id)
            } catch (e: Exception) {
                attachments = attachments + file
                error = t("{filename} could not be taken off: {message}", "filename" to file.filename, "message" to e.message)
            }
        }
    }

    /**
     * Places pictures chosen on the phone in the text where the cursor is: each made at most 1600 pixels across (PNG when
     * it has see-through parts, JPEG otherwise), attached to the draft on the server, and shown from there.
     */
    fun placePictures(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            for (uri in uris) {
                val name = "picture-${attachments.size + 1}"
                uploading = uploading + name
                try {
                    val (bytes, type) = withContext(kotlinx.coroutines.Dispatchers.IO) { picturForMail(context, uri) } ?: throw IllegalStateException(t("That picture could not be read."))
                    if (!attachmentFits(attachments.sumOf { it.size }, bytes.size.toLong())) throw IllegalStateException(t("The picture is too large: files on one message can total 25 MB."))
                    saveOnServer()
                    val added = api.attachToDraft(draftKey, name + if (type == "image/png") ".png" else ".jpg", type, bytes)
                    attachments = attachments + added
                    inlineIds = inlineIds + added.id
                    editor.picture("/api/drafts/$draftKey/attachments/${added.id}", added.filename)
                    error = null
                } catch (e: UnreachableException) {
                    error = t("Placing a picture needs Dakiya to be reachable. Try again once you are connected.")
                } catch (e: Exception) {
                    error = e.message ?: t("The picture could not be placed.")
                } finally {
                    uploading = uploading - name
                }
            }
        }
    }
    val choosePictures = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { placePictures(it) }

    // Not a team mailbox's mail: there is nothing to check, and the server says so.
    LaunchedEffect(replyingTo) {
        val id = replyingTo ?: return@LaunchedEffect
        if (seen == null) seen = runCatching { api.emailTeam(id).asOf }.getOrNull()
    }

    // A reply in a team conversation (its team info came): the team sees it being written; the writer sees who else is.
    var othersReplying by remember { mutableStateOf(emptyList<TeamPresence>()) }
    ReportPresence(api, replyingTo.takeIf { seen != null }, "replying") { now ->
        othersReplying = now.people.filter { it.state == "replying" }
        // This reply among those others are writing: a teammate took it over.
        now.drafts.firstOrNull { it.id == draftKey }?.let { draft ->
            if (taken == null) taken = t("{name} took over this reply.", "name" to draft.by.email)
            finished = true
        }
    }

    /** The server stopped a reply because its conversation changed: shown, to send anyway or look first. */
    fun collided(e: Exception, retry: () -> Unit): Boolean {
        val clash = (e as? ApiException)?.collision() ?: return false
        collision = clash to retry
        return true
    }

    /** Sends; with [archive], a reply's conversation then leaves the inbox ("Send and archive"). */
    fun send(archive: Boolean = false, anyway: Boolean = false) {
        val from = identity ?: return
        val recipients = parseAddresses(to)
        val copies = parseAddresses(cc)
        val blind = parseAddresses(bcc)
        if (recipients.isEmpty() && copies.isEmpty() && blind.isEmpty()) { error = t("Add someone to send it to."); return }
        if (uploading.isNotEmpty()) { error = t("Wait for the files to finish attaching."); return }
        if (!anyway && attachments.none { it.id !in inlineIds } && mentionsAttachment(body)) { noFile = archive; return }
        if (options.protectDays != null && attachments.any { it.id !in inlineIds }) { error = t("A protected message cannot carry attachments. Send the files as links, or turn protection off."); return }
        if (options.protectDays != null && options.protectPassword.isNotEmpty() && options.protectPassword.length < 4) { error = t("A password for the message needs at least 4 characters."); return }
        sending = true
        error = null
        // Nothing more is saved: the draft goes with the message, and is removed once it is sent.
        finished = true
        scope.launch {
            try {
                // Pictures placed in the text and then deleted from it would otherwise go as attachments.
                val dropped = inlineIds - placedPictures(bodyHtml, draftKey, inlineIds.toList())
                for (id in dropped) runCatching { api.removeDraftAttachment(draftKey, id) }
                val newMessage = replyingTo == null && mode != ReplyMode.Forward
                // Seen through even if the screen goes meanwhile: sent or kept to send, never dropped between the two.
                val now = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { mail.actions.send(SendRequest(
                    identityId = from.id, to = recipients, cc = copies, subject = subject.replace('\n', ' ').trim(),
                    text = messageText(body, from.replySignature ?: from.signature, quote, newMessage),
                    html = bodyHtml.takeIf { it.isNotBlank() }?.let { messageHtml(it, from.replySignature ?: from.signature, quote, newMessage) },
                    inReplyTo = replyingTo,
                    draftId = draftKey.takeIf { savedOnce },
                    seen = seen.takeIf { replyingTo != null },
                    smime = smimeChosen.takeIf { options.protectDays == null },
                    bcc = blind,
                    important = options.important.takeIf { it },
                    followUpDays = options.followUpDays,
                    readReceipt = options.readReceipt.takeIf { it },
                    deliveryReceipt = options.deliveryReceipt.takeIf { it },
                    protect = options.protectDays?.let { ProtectChoice(it, options.protectPassword.ifEmpty { null }) },
                )) }
                val answered = replyingTo
                if (archive && answered != null) {
                    // The conversation leaves the inbox: its messages in the folder of the one answered. Not being able to
                    // is no reason to say the reply failed.
                    runCatching {
                        if (!now) mail.actions.move(answered, MoveTarget.Archive)
                        else {
                            val got = api.email(answered)
                            val ids = got.thread.filter { it.mailboxId == got.email.mailboxId }.map { it.id }.ifEmpty { listOf(answered) }
                            api.moveMany(ids, MoveTarget.Archive)
                        }
                    }
                }
                if (now) mail.changed(from.accountId)
                // Out of reach: it waits on the phone and goes as soon as Dakiya can be reached.
                else android.widget.Toast.makeText(context, t("Offline: it will be sent as soon as Dakiya can be reached."), android.widget.Toast.LENGTH_LONG).show()
                mail.inBackground { mail.refreshDrafts() }
                onSent()
            } catch (e: Exception) {
                if (e is ApiException && e.code == "taken_over") {
                    taken = e.message
                    return@launch
                }
                finished = false
                // The screen has gone: what was written goes to Drafts, as when leaving it.
                if (coroutineContext[kotlinx.coroutines.Job]?.isActive == false) { mail.inBackground { save() }; return@launch }
                if (!collided(e) { send(archive, anyway = true) }) error = e.message ?: t("Could not send.")
            } finally {
                sending = false
            }
        }
    }

    /**
     * Saves the message as it will go, signature and quote included, and sets it to send itself at [at]. It lives on
     * the server as a draft meanwhile, so this needs a connection; the server checks it is complete.
     */
    fun sendLater(at: java.time.LocalDateTime) {
        choosingLater = false
        val from = identity ?: return
        if (parseAddresses(to).isEmpty() && parseAddresses(cc).isEmpty() && parseAddresses(bcc).isEmpty()) { error = t("Add someone to send it to."); return }
        if (uploading.isNotEmpty()) { error = t("Wait for the files to finish attaching."); return }
        // Kept on Dakiya and read there, it goes at once.
        if (options.protectDays != null) { error = t("A protected message is sent at once"); return }
        sending = true
        error = null
        finished = true
        scope.launch {
            try {
                val dropped = inlineIds - placedPictures(bodyHtml, draftKey, inlineIds.toList())
                for (id in dropped) runCatching { api.removeDraftAttachment(draftKey, id) }
                val newMessage = replyingTo == null && mode != ReplyMode.Forward
                val final = DraftInput(
                    identityId = from.id, to = to, cc = cc, bcc = bcc, subject = subject.replace('\n', ' ').trim(),
                    text = messageText(body, from.replySignature ?: from.signature, quote, newMessage),
                    html = bodyHtml.takeIf { it.isNotBlank() }?.let { messageHtml(it, from.replySignature ?: from.signature, quote, newMessage) },
                    inReplyTo = replyingTo,
                    important = options.important, followUpDays = options.followUpDays, readReceipt = options.readReceipt,
                    deliveryReceipt = options.deliveryReceipt, smime = smimeChosen,
                )
                saving.withLock { api.saveDraft(draftKey, final); lastSaved = final; savedOnce = true }
                api.scheduleDraft(draftKey, at.atZone(java.time.ZoneId.systemDefault()).toInstant().toString(), seen.takeIf { replyingTo != null })
                android.widget.Toast.makeText(context, t("Scheduled for {when}. It waits under Drafts.", "when" to dayAndTime(at)), android.widget.Toast.LENGTH_LONG).show()
                mail.inBackground { mail.refreshDrafts() }
                onSent()
            } catch (e: UnreachableException) {
                finished = false
                error = t("Sending later needs Dakiya to be reachable. Send it now, and it goes once you are connected.")
            } catch (e: Exception) {
                finished = false
                if (!collided(e) { sendLater(at) }) error = e.message ?: t("The message could not be scheduled.")
            } finally {
                sending = false
            }
        }
    }

    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        focusedTextColor = c.text, unfocusedTextColor = c.text,
    )
    val isReply = replyingTo != null
    // The page scrolls, not the editor: it follows the cursor as lines are added beneath the screen's edge.
    val page = rememberScrollState()
    var editorTop by remember { mutableStateOf(0f) }
    var viewport by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(editor.caretBottom, editor.focused) {
        if (!editor.focused || viewport == 0) return@LaunchedEffect
        val caret = editorTop + with(density) { editor.caretBottom.dp.toPx() }
        val margin = with(density) { 48.dp.toPx() }
        if (caret > page.value + viewport - margin) page.animateScrollTo((caret - viewport + margin).toInt())
        else if (caret - margin * 1.5f < page.value) page.animateScrollTo((caret - margin * 1.5f).toInt().coerceAtLeast(0))
    }
    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, navigationIconContentColor = c.text2, actionIconContentColor = c.text, titleContentColor = c.text),
                navigationIcon = { IconButton(onClick = ::close) { Icon(Icons.Filled.Close, t("Save to Drafts and close")) } },
                title = { Text(when { isReply -> t("Reply"); mode == ReplyMode.Forward || subject.startsWith("Fwd:", ignoreCase = true) -> t("Forward"); draftId != null -> t("Draft"); else -> t("New message") }) },
                actions = {
                    if (ai?.available == true && prepared && !sending) IconButton(
                        onClick = { helping = !helping },
                        // Open, it sits on a quiet disc, as a chosen row does; colour is kept for unread mail and accounts.
                        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(containerColor = if (helping) c.selected else Color.Transparent, contentColor = c.text),
                    ) { Icon(Icons.Outlined.AutoAwesome, if (helping) t("Close AI help") else t("Help me write")) }
                    IconButton(onClick = { chooseFiles.launch("*/*") }, enabled = prepared && !sending) { Icon(Icons.Outlined.AttachFile, t("Attach files")) }
                    if (sending) CircularProgressIndicator(Modifier.padding(12.dp).heightIn(max = 22.dp), strokeWidth = 2.dp, color = c.text3)
                    else IconButton(onClick = { send() }, enabled = identity != null && prepared && taken == null) { Icon(Icons.AutoMirrored.Filled.Send, t("Send")) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                        DkMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            // A reply goes, and the conversation it answers leaves the inbox.
                            if (replyingTo != null) DkMenuItem(
                                t("Send and archive"), Icons.Outlined.Archive, detail = t("Send, then archive the conversation you are answering"),
                                enabled = identity != null && prepared && !sending && taken == null, onClick = { menu = false; send(archive = true) },
                            )
                            DkMenuItem(t("Send later"), Icons.Outlined.Schedule, enabled = identity != null && prepared && !sending && options.protectDays == null && taken == null, onClick = { menu = false; choosingLater = true })
                            if (canLinkFiles) DkMenuItem(t("Send a file as a link"), Icons.Outlined.Link, enabled = prepared && !sending, onClick = { menu = false; chooseLinkFile.launch(arrayOf("*/*")) })
                            DkMenuItem(t("Templates"), Icons.Outlined.Description, enabled = prepared, onClick = {
                                menu = false
                                choosingTemplate = true
                                scope.launch { templates = runCatching { api.templates() }.getOrDefault(emptyList()) }
                            })
                            DkMenuItem(t("More sending options"), Icons.Outlined.Tune, checked = options.any, detail = if (options.protectDays != null) t("Protected") else null, onClick = { menu = false; choosingOptions = true })
                            smime?.let { info ->
                                val own = info.identities.firstOrNull { it.id == identity?.id }
                                // An administrator's rule signs everything from an address with a certificate; it cannot be turned off.
                                val ruled = info.ruled(identity?.address.orEmpty())
                                val chosen = smimeChosen ?: SmimeChoice(own?.sign ?: false, own?.encrypt ?: false)
                                val now = if (ruled) chosen.copy(sign = true) else chosen
                                DkMenuDivider()
                                DkMenuItem(
                                    t("Sign with S/MIME"), Icons.Outlined.Verified, checked = now.sign, enabled = !ruled,
                                    detail = if (ruled) t("Always signed: your administrator asks for it.") else null,
                                    onClick = { smimeChosen = now.copy(sign = !now.sign) },
                                )
                                DkMenuItem(t("Encrypt with S/MIME"), Icons.Outlined.Lock, checked = now.encrypt, onClick = { smimeChosen = now.copy(encrypt = !now.encrypt) })
                            }
                            DkMenuDivider()
                            DkMenuItem(t("Discard draft"), Icons.Outlined.Delete, onClick = { menu = false; askDiscard = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (choosingLater) WhenSheet(
            title = t("Send later"),
            note = t("It waits on the server under Drafts, and goes at that time even with this phone off."),
            choices = { sendLaterChoices(it) },
            onChoose = ::sendLater,
            onDismiss = { choosingLater = false },
            action = t("Schedule"),
        )
        if (askingLink) LinkDialog(onDone = { address -> askingLink = false; address?.let { editor.link(it) } })
        collision?.let { (clash, retry) ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { seen = clash.asOf; collision = null },
                containerColor = c.panel,
                title = { Text(t("Since you started this reply"), fontSize = 18.sp) },
                text = {
                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                        clash.changes.forEach { change ->
                            Text("${describeTeamChange(change)} · ${shortTime(change.at)}", color = c.text2)
                        }
                    }
                },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { seen = clash.asOf; collision = null; retry() }) { Text(t("Send anyway"), color = c.text) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { seen = clash.asOf; collision = null }) { Text(t("Look first"), color = c.text2) } },
            )
        }
        if (choosingOptions) SendOptionsDialog(options, canProtect, onDismiss = { choosingOptions = false }) { chosen -> options = chosen; choosingOptions = false }
        if (choosingTemplate) TemplatesDialog(
            templates, canSave = body.isNotBlank(), onDismiss = { choosingTemplate = false },
            onUse = { template ->
                choosingTemplate = false
                scope.launch {
                    // Its fields, such as {first name}, are filled from the To line, the contacts, the sending address and today's date.
                    val people = runCatching { api.contacts() }.getOrDefault(emptyList()).map { Triple(it.email, it.name, it.company) }
                    val values = templateValues(to, identity?.displayName, people)
                    editor.insert(fillTemplate(template.html.ifBlank { textToHtml(template.text) }, values, html = true))
                    // Its subject fills an empty subject line, never one already written.
                    if (template.subject.isNotBlank() && subject.isBlank()) subject = fillTemplate(template.subject, values, html = false)
                }
            },
            onSave = { name ->
                scope.launch {
                    val problem = runCatching { api.saveTemplate(TemplateInput(name, subject.trim(), body, bodyHtml)) }.exceptionOrNull()
                    if (problem == null) { choosingTemplate = false; android.widget.Toast.makeText(context, t("Saved as a template."), android.widget.Toast.LENGTH_SHORT).show() }
                    else error = problem.message
                }
            },
        )
        noFile?.let { archive ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { noFile = null },
                containerColor = c.panel,
                title = { Text(t("Your message mentions an attachment, but nothing is attached."), fontSize = 18.sp, lineHeight = 24.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { noFile = null; chooseFiles.launch("*/*") }) { Text(t("Attach a file"), color = c.text) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { noFile = null; send(archive, anyway = true) }) { Text(t("Send anyway"), color = c.text2) } },
            )
        }
        if (askDiscard) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askDiscard = false },
                containerColor = c.panel,
                title = { Text(t("Discard this draft?"), fontSize = 18.sp) },
                text = { Text(if (savedOnce) t("It is deleted here and on the web, with its attachments.") else t("What you wrote is thrown away."), color = c.text2) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { askDiscard = false; discard() }) { Text(t("Discard"), color = c.text) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askDiscard = false }) { Text(t("Keep"), color = c.text2) } },
            )
        }
        // The message scrolls; the AI bar, when open, stays beneath it, just above the keyboard.
        // The screen's own padding already holds the navigation bar: only the rest of the keyboard's height is added.
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).onGloballyPositioned { viewport = it.size.height }.verticalScroll(page)) {
            error?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            taken?.let { Text(it + " " + t("What you write here is no longer saved. Copy anything you want to keep, then close."), color = c.text, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            if (taken == null && othersReplying.isNotEmpty()) Text(t("{who} too.", "who" to describePresence(othersReplying)), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Box {
                Row(Modifier.fillMaxWidth().clickable(enabled = identities.size > 1) { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("From  "), color = c.text3, fontSize = 14.sp)
                    Text(identity?.let { if (it.displayName.isBlank()) it.address else "${it.displayName} <${it.address}>" } ?: t("No address to send from"), color = c.text, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    // There is a choice of addresses to send from: the arrow says the line opens it.
                    if (identities.size > 1) Icon(Icons.Filled.ArrowDropDown, t("Choose the address to send from"), tint = c.text3, modifier = Modifier.size(20.dp))
                }
                DkMenu(expanded = picking, onDismissRequest = { picking = false }) {
                    for (choice in identities) DkMenuItem(choice.address, checked = choice.id == identity?.id, onClick = { identityId = choice.id; picking = false })
                }
            }
            HorizontalDivider(color = c.line)
            // Contacts and groups offered under the line being typed on, as the web's recipient field does.
            fun offered(line: String, typed: String) = if (typingOn == line) recipientSuggestions(typed, people, peopleGroups) else emptyList()
            // Each person's picture as the message list shows it (contact photo, domain picture, logos, in the reader's
            // order), asked of the server for what is being typed; the contact photo alone while it cannot be reached.
            val lookingUp = when (typingOn) {
                "to" -> to
                "cc" -> cc
                "bcc" -> bcc
                else -> null
            }?.substringAfterLast(',')?.substringAfterLast(';')?.trim() ?: editor.mentioning?.takeIf { editor.focused }
            LaunchedEffect(lookingUp) {
                val word = lookingUp?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
                kotlinx.coroutines.delay(250)
                runCatching { api.recipients(word) }.onSuccess { found ->
                    pictures = pictures + found.filter { it.group == null && it.pictures.isNotEmpty() }.associate { it.address.lowercase() to it.pictures }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AddressLine(to, { to = it }, t("To"), fieldColors, { on -> if (on) typingOn = "to" else if (typingOn == "to") typingOn = null }, Modifier.weight(1f))
                if (!showCc) Text(t("Cc Bcc"), color = c.text3, modifier = Modifier.clickable { showCc = true }.padding(16.dp))
            }
            RecipientSuggestions(offered("to", to), api, pictureOf) { to = withSuggestion(to, it) }
            HorizontalDivider(color = c.line)
            if (showCc) {
                AddressLine(cc, { cc = it }, t("Cc"), fieldColors, { on -> if (on) typingOn = "cc" else if (typingOn == "cc") typingOn = null }, Modifier.fillMaxWidth())
                RecipientSuggestions(offered("cc", cc), api, pictureOf) { cc = withSuggestion(cc, it) }
                HorizontalDivider(color = c.line)
                AddressLine(bcc, { bcc = it }, t("Bcc"), fieldColors, { on -> if (on) typingOn = "bcc" else if (typingOn == "bcc") typingOn = null }, Modifier.fillMaxWidth())
                RecipientSuggestions(offered("bcc", bcc), api, pictureOf) { bcc = withSuggestion(bcc, it) }
                HorizontalDivider(color = c.line)
            }
            // A long subject wraps, so all of it can be read and edited beside the sparkle; it stays one line when sent.
            TextField(
                subject, { typed -> subject = typed.replace(Regex("[\r\n]+"), " "); subjectUndo = null }, placeholder = { Text(t("Subject"), color = c.text3) },
                singleLine = false, maxLines = 3, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                // The subject's own sparkle: written from the message, or the one typed made better. A reply keeps its own.
                trailingIcon = if (ai?.available != true || isReply || !prepared) null else ({
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        subjectUndo?.let { earlier ->
                            if (!writingSubject) Text(t("Undo"), color = c.text2, fontSize = 13.sp, modifier = Modifier.clickable { subject = earlier; subjectUndo = null }.padding(8.dp))
                        }
                        if (writingSubject) CircularProgressIndicator(Modifier.padding(12.dp).size(18.dp), strokeWidth = 2.dp, color = c.text3)
                        else IconButton(
                            enabled = body.isNotBlank(),
                            onClick = {
                                val written = body
                                if (written.isBlank()) { error = t("Write the message first: the subject is made from it."); return@IconButton }
                                writingSubject = true
                                scope.launch {
                                    try {
                                        val made = api.aiSubject(written.trim(), subject.trim().ifBlank { null })
                                        subjectUndo = subject
                                        subject = made
                                        ai = ai?.let { it.copy(remaining = it.remaining?.minus(1)?.coerceAtLeast(0)) }
                                        error = null
                                    } catch (e: Exception) {
                                        error = e.message ?: t("AI help is not working right now.")
                                    } finally {
                                        writingSubject = false
                                    }
                                }
                            },
                        ) { Icon(Icons.Outlined.AutoAwesome, if (subject.isBlank()) t("Write a subject with AI, from the message") else t("Improve the subject with AI, from the message"), tint = c.text3, modifier = Modifier.size(20.dp)) }
                    }
                }),
            )
            HorizontalDivider(color = c.line)
            beforeAi?.let { earlier ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Written with AI. Check it before sending."), color = c.text3, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(t("Undo"), color = c.text, fontSize = 13.sp, modifier = Modifier.clickable { setBody(htmlText(earlier), earlier); beforeAi = null; subjectBeforeAi?.let { subject = it }; subjectBeforeAi = null }.padding(8.dp))
                }
            }
            // Pictures placed in the text show there, not as attachments.
            val listed = attachments.filter { it.id !in placedPictures(bodyHtml, draftKey, attachments.map { a -> a.id }) && it.id !in inlineIds }
            if (listed.isNotEmpty() || uploading.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    for (file in listed) AttachmentChip(file.filename, fileSize(file.size)) { removeAttachment(file) }
                    for (name in uploading) AttachmentChip(name, t("Attaching…"), null)
                }
                HorizontalDivider(color = c.line)
            }
            // Formatted, as on the web; it grows with what is written, and the page keeps the cursor in view.
            RichEditor(
                editor, api, c, if (quote.isEmpty()) t("Write your message") else t("Write your reply"),
                Modifier.fillMaxWidth().height(maxOf(editor.contentHeight, if (quote.isEmpty()) 280 else 160).dp)
                    .onGloballyPositioned { editorTop = it.positionInParent().y },
            )
            // The original goes with it: folded away beneath what is written, opened to read, or taken out.
            if (quote.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (showQuote) t("Hide quoted text") else if (mode == ReplyMode.Forward) t("Show the forwarded message") else t("Show quoted text"),
                        color = c.text2, fontSize = 13.sp,
                        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { showQuote = !showQuote }.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        t("Leave it out"), color = c.text3, fontSize = 13.sp,
                        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { quote = ""; showQuote = false }.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                if (showQuote) Text(quote.trim(), color = c.text3, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp))
            }
        }
            // Formatting, while writing in the message: above the keyboard, where the AI bar goes when it is open.
            // People to mention, for an @ being typed: the one tapped is written as a link and added to To.
            val mentionable = editor.mentioning?.takeIf { !helping && editor.focused && it.isNotEmpty() }?.let { recipientSuggestions(it, people, emptyList(), limit = 4) }.orEmpty()
            if (mentionable.isNotEmpty()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().background(c.panel2).semantics { contentDescription = t("People to mention") }) {
                    RecipientSuggestions(mentionable, api, pictureOf) { person ->
                        val address = person.addresses.first()
                        editor.mention(address, person.label)
                        to = withMentioned(to, address, cc, bcc)
                    }
                }
            }
            if (!helping && editor.focused) FormatBar(editor, onLink = { askingLink = true }, onPicture = { choosePictures.launch("image/*") })
            if (helping) {
                // Only what the person wrote is written or rewritten: the quoted original below it stays as it is.
                // Only what the person wrote: the quote is kept apart.
                val written = body
                val name = identity?.displayName?.takeIf { it.isNotBlank() }
                // Writing a new message fills an empty subject; rewrites leave it alone: it has a sparkle of its own.
                // A reply keeps its own, so the conversation stays one.
                val needsSubject = !isReply && subject.isBlank()
                AiBar(
                    reply = isReply,
                    written = written,
                    remaining = ai?.remaining,
                    write = { what ->
                        val answering = replyingTo
                        if (answering != null) api.aiReply(AiReplyRequest(answering, what.ifBlank { null }, name))
                        else api.aiWrite(AiWriteRequest(what, subject.trim().ifBlank { null }, parseAddresses(to).take(20).ifEmpty { null }, name, needsSubject.takeIf { it }))
                    },
                    rewrite = { how, said -> api.aiRewrite(written.trim(), how, said) },
                    onText = { answer ->
                        beforeAi = bodyHtml
                        setBody(answer.text)
                        val offered = answer.subject?.trim()?.takeIf { !isReply && it.isNotEmpty() && subject.isBlank() }
                        subjectBeforeAi = if (offered != null) subject else null
                        if (offered != null) subject = offered
                        // Each answer used one of the day's requests.
                        ai = ai?.let { it.copy(remaining = it.remaining?.minus(1)?.coerceAtLeast(0)) }
                    },
                    onClose = { helping = false },
                    onUndo = beforeAi?.let { earlier -> { setBody(htmlText(earlier), earlier); beforeAi = null; subjectBeforeAi?.let { subject = it }; subjectBeforeAi = null } },
                )
            }
        }
    }
}

/** A file on the message: its name and size, and a way to take it off; while it is still going up, only "Attaching…". */
@Composable
private fun AttachmentChip(name: String, note: String, onRemove: (() -> Unit)?) {
    val c = Dk.colors
    Row(
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).border(1.dp, c.lineStrong, androidx.compose.foundation.shape.RoundedCornerShape(50))
            .padding(start = 10.dp, end = if (onRemove != null) 2.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.AttachFile, null, tint = c.text3, modifier = Modifier.size(15.dp))
        Text(name, color = c.text2, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp).widthIn(max = 180.dp))
        Text("  $note", color = c.text3, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(vertical = 8.dp))
        if (onRemove != null) IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.Close, t("Remove {name}", "name" to name), tint = c.text3, modifier = Modifier.size(14.dp)) }
    }
}

/** HTML made plain text, as a message's text part carries it. */
fun htmlText(html: String): String =
    android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace('\u00A0', ' ').trim()

/**
 * A picture chosen to place in a message, ready to send: at most 1600 pixels across, PNG when it has see-through parts
 * (which JPEG would fill with black), JPEG otherwise. Its bytes and type; null when it cannot be read.
 */
private fun picturForMail(context: android.content.Context, uri: android.net.Uri): Pair<ByteArray, String>? = runCatching {
    val resolver = context.contentResolver
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 1600) sample *= 2
    val decoded = resolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }!!
    val picture = if (decoded.width > 1600) android.graphics.Bitmap.createScaledBitmap(decoded, 1600, (decoded.height * 1600f / decoded.width).toInt().coerceAtLeast(1), true) else decoded
    val clear = picture.hasAlpha() && IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }.any { (it ushr 24) < 255 }
    val out = java.io.ByteArrayOutputStream()
    picture.compress(if (clear) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
    out.toByteArray() to (if (clear) "image/png" else "image/jpeg")
}.getOrNull()

/**
 * The web's formatting, for the text where the cursor is, in a bar that scrolls sideways: the paragraph's kind, font
 * and size; bold, italic, underline, strikethrough; colour and highlight; alignment; lists and quotation; a link, a
 * picture and a table; and clearing it all. Those on are shown so. In a table, a second row changes its rows and columns.
 */
@Composable
internal fun FormatBar(editor: RichEditorState, onLink: () -> Unit, onPicture: () -> Unit) {
    val c = Dk.colors
    val f = editor.formats
    var menu by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().background(c.panel)) {
        HorizontalDivider(color = c.line)
        if (f.inTable) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((label, action) in listOf(t("Row above") to "rowAbove", t("Row below") to "rowBelow", t("Column left") to "colLeft", t("Column right") to "colRight",
                t("Delete row") to "delRow", t("Delete column") to "delCol", t("Delete table") to "delTable")) {
                Text(label, color = c.text2, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { editor.tableDo(action) }.padding(horizontal = 10.dp, vertical = 10.dp))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                FormatButton(Icons.Filled.TextFields, t("Paragraph style"), f.block in setOf("h1", "h2", "h3")) { menu = "style" }
                DkMenu(expanded = menu == "style", onDismissRequest = { menu = null }) {
                    for ((label, tag) in listOf(t("Normal text") to "p", t("Title") to "h1", t("Heading") to "h2", t("Subheading") to "h3")) {
                        DkMenuItem(label, checked = f.block == tag || tag == "p" && f.block !in setOf("h1", "h2", "h3", "blockquote"), onClick = { menu = null; editor.block(tag) })
                    }
                    DkMenuDivider()
                    for ((label, font) in EDITOR_FONTS) DkMenuItem(label, onClick = { menu = null; editor.font(font) })
                    DkMenuDivider()
                    for ((label, size) in EDITOR_SIZES) DkMenuItem(label, onClick = { menu = null; editor.size(size) })
                }
            }
            FormatButton(Icons.Filled.FormatBold, t("Bold"), f.bold) { editor.command("bold") }
            FormatButton(Icons.Filled.FormatItalic, t("Italic"), f.italic) { editor.command("italic") }
            FormatButton(Icons.Filled.FormatUnderlined, t("Underline"), f.underline) { editor.command("underline") }
            FormatButton(Icons.Filled.FormatStrikethrough, t("Strikethrough"), f.strike) { editor.command("strikeThrough") }
            for ((which, icon, label) in listOf(Triple("colour", Icons.Filled.FormatColorText, t("Text colour")), Triple("highlight", Icons.Filled.BorderColor, t("Highlight")))) Box {
                FormatButton(icon, label, false) { menu = which }
                androidx.compose.material3.DropdownMenu(expanded = menu == which, onDismissRequest = { menu = null }, containerColor = c.panel2) {
                    val swatches = if (which == "colour") TEXT_COLOURS else HIGHLIGHTS
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (hex in swatches.take(5)) Swatch(hex) { menu = null; editor.colour(hex, which == "highlight") }
                    }
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (hex in swatches.drop(5)) Swatch(hex) { menu = null; editor.colour(hex, which == "highlight") }
                    }
                    DkMenuItem(if (which == "colour") t("No colour") else t("No highlight"), onClick = { menu = null; editor.colour("", which == "highlight") })
                }
            }
            Box {
                FormatButton(when (f.align) { "center" -> Icons.Filled.FormatAlignCenter; "right" -> Icons.AutoMirrored.Filled.FormatAlignRight; else -> Icons.AutoMirrored.Filled.FormatAlignLeft }, t("Alignment"), f.align != "left") { menu = "align" }
                DkMenu(expanded = menu == "align", onDismissRequest = { menu = null }) {
                    for ((label, command, value) in listOf(Triple(t("Align left"), "justifyLeft", "left"), Triple(t("Centre"), "justifyCenter", "center"), Triple(t("Align right"), "justifyRight", "right"))) {
                        DkMenuItem(label, checked = f.align == value, onClick = { menu = null; editor.command(command) })
                    }
                }
            }
            FormatButton(Icons.AutoMirrored.Filled.FormatListBulleted, t("Bulleted list"), f.bullets) { editor.command("insertUnorderedList") }
            FormatButton(Icons.Filled.FormatListNumbered, t("Numbered list"), f.numbers) { editor.command("insertOrderedList") }
            FormatButton(Icons.Filled.FormatQuote, t("Quotation"), f.block == "blockquote") { editor.block("blockquote") }
            FormatButton(Icons.Filled.Link, t("Link"), false, onLink)
            FormatButton(Icons.Outlined.Image, t("Place a picture"), false, onPicture)
            FormatButton(Icons.Outlined.TableChart, t("Insert a table"), f.inTable) { if (!f.inTable) editor.table() }
            FormatButton(Icons.Filled.FormatClear, t("Clear formatting"), false) { editor.clear() }
        }
    }
}

@Composable
private fun Swatch(hex: String, onClick: () -> Unit) {
    val color = Color(android.graphics.Color.parseColor(hex))
    Box(Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color).border(1.dp, Dk.colors.line, androidx.compose.foundation.shape.CircleShape).clickable(onClick = onClick).then(Modifier.semantics(mergeDescendants = true) { contentDescription = colourName(hex); role = Role.Button }))
}

@Composable
private fun FormatButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val c = Dk.colors
    IconButton(
        onClick = onClick,
        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(containerColor = if (on) c.selected else Color.Transparent, contentColor = if (on) c.text else c.text2),
    ) { Icon(icon, label, modifier = Modifier.size(22.dp)) }
}

/** Asks for a link's address; null when cancelled. An address without a scheme is taken as https. */
@Composable
private fun LinkDialog(onDone: (String?) -> Unit) {
    val c = Dk.colors
    var address by remember { mutableStateOf("") }
    val usable = address.trim().let { a -> if (a.isEmpty()) null else if (Regex("^(https?|mailto):", RegexOption.IGNORE_CASE).containsMatchIn(a)) a else "https://$a" }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = c.panel,
        title = { Text(t("Link"), fontSize = 18.sp) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = address, onValueChange = { address = it }, singleLine = true, placeholder = { Text("example.com", color = c.text3) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedBorderColor = c.text3, unfocusedBorderColor = c.lineStrong, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.text),
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(enabled = usable != null, onClick = { onDone(usable) }) { Text(t("Add link"), color = c.text) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onDone(null) }) { Text(t("Cancel"), color = c.text2) } },
    )
}

/**
 * Whether what someone wrote says a file is attached: "attached", "attachment", "enclosed" and the like, in English and
 * a few other languages, as the web checks. Only their own words count: quoted lines, and anything after the line that
 * introduces a quoted message, are left out.
 */
fun mentionsAttachment(text: String): Boolean {
    val own = mutableListOf<String>()
    for (line in text.split(Regex("\\r?\\n"))) {
        if (Regex("^\\s*(-{5,}\\s*Forwarded message|On .{4,200} wrote:\\s*$)", RegexOption.IGNORE_CASE).containsMatchIn(line)) break
        if (Regex("^\\s*>").containsMatchIn(line)) continue
        own += line
    }
    return Regex(
        "\\b(attach(ed|ment|ments|ing)?|enclosed|PFA|see the (file|document)s?|I('| ha)ve included the (file|document))\\b|" +
            "\\b(anbei|im anhang|adjunto|adjunta|ci-joint|pi[eè]ce jointe|in allegato|allegato|bijlage|em anexo|anexo)\\b",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(own.joinToString("\n"))
}
