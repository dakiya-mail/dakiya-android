package email.dakiya.android.ui.message

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactInput
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.Avatar
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.ui.sheetBelowStatusBar

/** What a person's card can do, handed down from the app. */
class PersonActions(
    /** The reader's own and shared contacts, to recognise people in. */
    val contacts: List<Contact>,
    /** The addresses the reader has made VIPs, lower-case. */
    val vips: Set<String>,
    /** Starts a new message to an address. Null when the reader's role does not send mail. */
    val onWrite: ((String) -> Unit)?,
    /** Lists the mail exchanged with an address. */
    val onSearch: (String) -> Unit,
    /** Opens a contact. Null when the reader's role has no contacts. */
    val onOpenContact: ((Contact) -> Unit)?,
    /** Adds someone to the reader's contacts. Null when their role may not. */
    val onAdd: (suspend (ContactInput) -> Unit)?,
    /** Makes an address a VIP, or no longer one. */
    val onVip: suspend (address: String, vip: Boolean) -> Unit,
)

/** Their entry in the reader's own contacts first, else in a shared book. */
fun contactOf(contacts: List<Contact>, address: String): Contact? {
    val wanted = address.lowercase()
    val theirs = contacts.filter { c -> c.emails.any { it.lowercase() == wanted } }
    return theirs.firstOrNull { it.bookId == null } ?: theirs.firstOrNull()
}

/**
 * Someone a message is from or to, as a card from the bottom of the screen, as the web shows on clicking their name:
 * who they are, what the address book knows of them, and what can be done.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonSheet(person: EmailAddress, api: DakiyaApi, photoPath: String?, actions: PersonActions, onDismiss: () -> Unit) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val address = person.address.lowercase()
    val contact = contactOf(actions.contacts, address)
    val name = contact?.name?.takeIf { it.isNotBlank() } ?: person.name?.takeIf { it.isNotBlank() }.orEmpty()
    val details = contact?.let { listOf(listOf(it.jobTitle, it.company).filter(String::isNotBlank).joinToString(", "), it.phone).filter(String::isNotBlank) }.orEmpty()
    var vip by remember(address, actions.vips) { mutableStateOf(address in actions.vips) }
    var added by remember(address) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun said(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
    val shownName = person.name?.takeIf { it.isNotBlank() } ?: person.address

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(api, name.ifBlank { person.address }, contact?.photoUrl ?: photoPath, size = 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { person.address }, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (name.isNotBlank()) Text(person.address, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    details.forEach { Text(it, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                // Top right, as in other mail apps: add them, or see that they are already there.
                when {
                    contact != null || added -> {
                        val label = if (contact?.bookId != null) t("In a shared address book") else t("In your contacts")
                        Icon(Icons.Outlined.HowToReg, label, tint = c.text3, modifier = Modifier.size(40.dp).padding(9.dp))
                    }
                    actions.onAdd != null -> Box(
                        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !busy, role = Role.Button) {
                            busy = true
                            problem = null
                            scope.launch {
                                runCatching { actions.onAdd.invoke(ContactInput(name = person.name.orEmpty(), email = address)) }
                                    .onSuccess { added = true; said(t("{name} is now in your contacts.", "name" to shownName)) }
                                    .onFailure { problem = it.message }
                                busy = false
                            }
                        }.semantics { contentDescription = t("Add to contacts") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.PersonAddAlt, null, tint = c.text2, modifier = Modifier.size(20.dp)) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val write = actions.onWrite
                Row(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(if (write != null) c.primaryBg else c.panel2)
                        .clickable(enabled = write != null, role = Role.Button) { onDismiss(); write?.invoke(person.address) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (write != null) c.primaryFg else c.text3
                    Icon(Icons.Outlined.Email, null, tint = tint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Send mail"), color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Round(if (vip) Icons.Filled.Star else Icons.Outlined.StarOutline, if (vip) t("Remove from your VIPs") else t("Make a VIP"), active = vip) {
                    val next = !vip
                    scope.launch {
                        runCatching { actions.onVip(address, next) }
                            .onSuccess { vip = next; said(if (next) t("{name} is a VIP now.", "name" to shownName) else t("{name} is no longer a VIP.", "name" to shownName)) }
                            .onFailure { problem = it.message }
                    }
                }
                Round(Icons.Outlined.ContentCopy, t("Copy address")) {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(person.address, person.address))
                    // Android 13 and later show their own note of what was copied.
                    if (android.os.Build.VERSION.SDK_INT < 33) said(t("Copied {address}.", "address" to person.address))
                    onDismiss()
                }
                Round(Icons.Outlined.Search, t("Show mail with this person")) { onDismiss(); actions.onSearch(person.address) }
            }

            val open = actions.onOpenContact
            if (contact != null && open != null) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(c.panel2)
                        .clickable(role = Role.Button) { onDismiss(); open(contact) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Open in contacts"), color = c.text2, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = c.text3, modifier = Modifier.size(18.dp))
                }
            }
            problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    val c = Dk.colors
    Box(
        Modifier.size(44.dp).clip(CircleShape).border(1.dp, c.lineStrong, CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (active) c.flag else c.text2, modifier = Modifier.size(19.dp)) }
}
