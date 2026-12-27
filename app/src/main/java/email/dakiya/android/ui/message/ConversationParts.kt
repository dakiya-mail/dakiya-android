package email.dakiya.android.ui.message

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.theme.Dk

/** Asks for a few words (a conversation's own name, a note), with what they are for beneath. Empty is allowed: it takes them away. */
@Composable
internal fun AskText(title: String, initial: String, hint: String?, yes: String, multiline: Boolean = false, onDismiss: () -> Unit, onYes: (String) -> Unit) {
    val c = Dk.colors
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(if (multiline) 10_000 else 300) }, singleLine = !multiline,
                    minLines = if (multiline) 3 else 1, modifier = Modifier.fillMaxWidth(),
                )
                hint?.let { Text(it, color = c.text3, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { onYes(text.trim()) }) { Text(yes, color = c.text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel"), color = c.text2) } },
        containerColor = c.panel,
    )
}

/** The sender asked to be told the message was opened: a receipt is sent, or not, as the reader chooses. */
@Composable
internal fun ReceiptCard(to: String, busy: Boolean, onSend: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val c = Dk.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(t("The sender asked to be told that you opened this. A receipt would go to {to}.", "to" to to), color = c.text2, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onSend, enabled = !busy) { Text(t("Send a receipt"), color = c.text, fontWeight = FontWeight.Medium) }
            TextButton(onClick = onDecline, enabled = !busy) { Text(t("Don't send"), color = c.text2) }
        }
    }
}

/** The reader's own note on the message; tapping it changes it. */
@Composable
internal fun NoteCard(note: String, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val c = Dk.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.panel).clickable(onClickLabel = t("Edit your note"), onClick = onEdit)
            .heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(t("Your note. Only you see it."), color = c.text3, fontSize = 12.sp)
        Text(note, color = c.text, fontSize = 14.sp, maxLines = 8)
    }
}

/** Over a first-time sender's message, from the Screener: let them reach the inbox from now on, or block them. */
@Composable
internal fun ScreenerBar(address: String, busy: Boolean, onLetIn: () -> Unit, onBlock: () -> Unit, modifier: Modifier = Modifier) {
    val c = Dk.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(t("First mail from {address}. Let them reach your inbox?", "address" to address), color = c.text2, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onLetIn, enabled = !busy) { Text(t("Let them in"), color = c.text, fontWeight = FontWeight.Medium) }
            TextButton(onClick = onBlock, enabled = !busy) { Text(t("Block"), color = c.text2) }
        }
    }
}
