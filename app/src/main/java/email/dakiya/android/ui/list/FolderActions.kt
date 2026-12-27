package email.dakiya.android.ui.list

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.FollowUp
import email.dakiya.android.api.Mailbox
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import email.dakiya.android.ui.theme.Dk

/** The Trash or Spam folders a list empties, as the web finds them: of the accounts the person fully manages, in the place shown. */
fun emptyTargets(place: Place, mailboxes: List<Mailbox>, accounts: List<email.dakiya.android.api.Account>): Pair<String, List<Mailbox>>? {
    val role = when (place) {
        is Place.View -> place.view.takeIf { it == "trash" || it == "junk" }
        is Place.Folder -> mailboxes.firstOrNull { it.id == place.mailboxId }?.role?.takeIf { it == "trash" || it == "junk" }
        is Place.Tagged -> null
    } ?: return null
    val managed = accounts.filter { it.access == "full" }.map { it.id }.toSet()
    val targets = mailboxes.filter { m ->
        m.role == role && m.accountId in managed &&
            (place !is Place.Folder || m.id == place.mailboxId) && (place.accountId == null || m.accountId == place.accountId)
    }
    if (targets.isEmpty()) return null
    return (if (role == "junk") t("Spam") else t("Trash")) to targets
}

/**
 * The list's ⋮ for what can be done to the folder itself: a folder of one's own renamed or deleted, a Trash or Spam
 * emptied. Nothing shows where there is nothing to do.
 */
@Composable
fun FolderActions(
    place: Place, mail: MailStore, hasMail: Boolean, onNotice: (String) -> Unit, onGone: (String) -> Unit, onEmptied: () -> Unit,
    favourites: List<String> = emptyList(), onFavourite: ((String) -> Unit)? = null,
) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val mailboxes by mail.mailboxes.collectAsStateWithLifecycle()
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    // A folder of one's own, which may be pinned to the menu's top; renamed or deleted only where the account is one's own to manage.
    val custom = (place as? Place.Folder)?.let { p -> mailboxes.firstOrNull { it.id == p.mailboxId } }?.takeIf { it.role == null }
    val folder = custom?.takeIf { f -> accounts.firstOrNull { it.id == f.accountId }?.access == "full" }
    val pinnable = custom?.takeIf { onFavourite != null }
    val emptying = emptyTargets(place, mailboxes, accounts)?.takeIf { hasMail }
    if (folder == null && emptying == null && pinnable == null) return
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var askingEmpty by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            if (pinnable != null && onFavourite != null) {
                val pinned = pinnable.id in favourites
                DkMenuItem(if (pinned) t("Remove from favourites") else t("Add to favourites"), if (pinned) Icons.Filled.Star else Icons.Outlined.StarOutline, onClick = { open = false; onFavourite(pinnable.id) })
            }
            if (folder != null) {
                DkMenuItem(t("Rename"), Icons.Outlined.DriveFileRenameOutline, onClick = { open = false; renaming = true })
                DkMenuItem(t("Delete {label}", "label" to folder.name), Icons.Outlined.Delete, onClick = { open = false; deleting = true })
            }
            if (emptying != null) DkMenuItem(t("Empty {label}", "label" to emptying.first), Icons.Outlined.DeleteForever, onClick = { open = false; askingEmpty = true })
        }
    }

    if (renaming && folder != null) NameDialog(
        title = t("Rename"), start = folder.name, yes = t("Save"),
        onDismiss = { renaming = false },
        onSave = { name -> mail.api.renameFolder(folder.id, name); mail.refresh(); renaming = false },
    )
    if (deleting && folder != null) AlertDialog(
        onDismissRequest = { deleting = false },
        containerColor = c.panel,
        title = { Text(t("Delete {label}", "label" to folder.name), fontSize = 18.sp) },
        text = { Text(t("Delete it and its {totalEmails} messages from the mail server? This cannot be undone.", "totalEmails" to folder.totalEmails), color = c.text2) },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                scope.launch {
                    runCatching { mail.api.deleteFolder(folder.id); mail.refresh() }
                        .onSuccess { onGone(folder.accountId) }
                        .onFailure { onNotice(it.message ?: t("Could not save.")) }
                }
            }) { Text(t("Delete"), color = c.important) }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(t("Cancel"), color = c.text2) } },
    )
    if (askingEmpty && emptying != null) {
        val (label, targets) = emptying
        AlertDialog(
            onDismissRequest = { askingEmpty = false },
            containerColor = c.panel,
            title = { Text(t("Delete everything in {label} for good?", "label" to label), fontSize = 18.sp) },
            confirmButton = {
                TextButton(onClick = {
                    askingEmpty = false
                    scope.launch {
                        try {
                            var removed = 0
                            for (m in targets) removed += mail.api.emptyFolder(m.id)
                            mail.changed()
                            onEmptied()
                            onNotice(t("{label} emptied: {n} deleted for good.", "label" to label, "n" to removed))
                        } catch (e: Exception) {
                            onNotice(e.message ?: t("{label} could not be emptied.", "label" to label))
                        }
                    }
                }) { Text(t("Empty {label}", "label" to label), color = c.important) }
            },
            dismissButton = { TextButton(onClick = { askingEmpty = false }) { Text(t("Keep"), color = c.text2) } },
        )
    }
}

/** A name asked for: a folder's new one, or a new folder's. */
@Composable
fun NameDialog(title: String, start: String, yes: String, onDismiss: () -> Unit, onSave: suspend (String) -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel,
        title = { Text(title, fontSize = 18.sp) },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(200) }, singleLine = true, placeholder = { Text(t("Folder name"), color = c.text3) }, modifier = Modifier.fillMaxWidth())
                problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !busy, onClick = {
                busy = true
                problem = null
                scope.launch {
                    runCatching { onSave(name.trim()) }.onFailure { problem = it.message }
                    busy = false
                }
            }) { Text(yes, color = c.text) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel"), color = c.text2) } },
    )
}

/**
 * Above the inbox, as on the web: sent messages that have had no answer in the time their writer chose, each to open
 * (and write again) or put away. An answer arriving takes the reminder away by itself.
 */
@Composable
fun FollowUpStrip(mail: MailStore, accountId: String?, onOpen: (String) -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<FollowUp>>(emptyList()) }
    suspend fun load() { runCatching { all = mail.api.followUps() } }
    LaunchedEffect(Unit) {
        load()
        mail.changes.collect { if (it.type == "follow_ups" || it.type == "reconnected" || it.type == "local") load() }
    }
    val shown = all.filter { accountId == null || it.accountId == accountId }
    if (shown.isEmpty()) return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))) {
        shown.forEachIndexed { i, followUp ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = c.text3)) { append(t("No reply yet:") + " ") }
                        withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.Medium)) { append(followUp.subject.ifBlank { t("(no subject)") }) }
                        withStyle(SpanStyle(color = c.text3)) { append(" " + t("to {to}, sent {value}", "to" to followUp.to, "value" to email.dakiya.android.ui.shortTime(followUp.sentAt))) }
                    },
                    fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    followUp.emailId?.let { id -> SmallButton(t("Open")) { onOpen(id) } }
                    SmallButton(t("Done")) {
                        all = all.filter { it.id != followUp.id }
                        scope.launch { runCatching { mail.api.dismissFollowUp(followUp.id) }.onFailure { load() } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Dk.colors.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}
