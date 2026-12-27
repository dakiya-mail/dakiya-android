package email.dakiya.android.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.data.FolderEntry
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/**
 * The folders of one account, to move the chosen messages into, as the web's Move to folder. Folders the server keeps
 * for itself (Drafts, Sent, and Gmail's All Mail) are left out; where they are now is shown but cannot be chosen.
 */

/** The main folders by the names and icons the menu gives them, whatever the server calls them. */
private val ROLE_NAMES get() = mapOf("inbox" to t("Inbox"), "archive" to t("Archive"), "junk" to t("Spam"), "trash" to t("Trash"))
private val ROLE_ICONS = mapOf("inbox" to Icons.Outlined.Inbox, "archive" to Icons.Outlined.Archive, "junk" to Icons.Outlined.Report, "trash" to Icons.Outlined.Delete)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveSheet(folders: List<FolderEntry>, count: Int, current: Set<String>, onChoose: (FolderEntry) -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = email.dakiya.android.ui.sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
            Text(t("Move to folder"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            Text(if (count == 1) t("This message") else t("These {count} messages", "count" to count), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        // Kept short of the top of the screen; a long list of folders scrolls inside it.
        LazyColumn(Modifier.navigationBarsPadding().heightIn(max = 480.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            items(folders.filter { it.mailbox.role !in setOf("drafts", "sent", "all") }, key = { it.mailbox.id }) { folder ->
                val here = folder.mailbox.id in current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !here) { onChoose(folder) }
                        .padding(start = (12 + folder.depth * 16).dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ROLE_ICONS[folder.mailbox.role] ?: Icons.Outlined.Folder, null, tint = c.text3, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(ROLE_NAMES[folder.mailbox.role] ?: folder.label, color = if (here) c.text3 else c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (here) Text(t("Here now"), color = c.text3, fontSize = 12.sp)
                }
            }
        }
    }
}
