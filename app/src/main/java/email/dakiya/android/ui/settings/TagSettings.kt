package email.dakiya.android.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.TAG_COLORS
import email.dakiya.android.api.Tag
import email.dakiya.android.data.MailStore
import email.dakiya.android.ui.list.parseColor
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/**
 * Settings › Tags: the person's tags, as the web has them. Tapped, one is renamed, given another colour, or deleted
 * (taken off the mail it is on); New tag makes one. Changes need Dakiya to be reachable.
 */
@Composable
fun TagSettings(mail: MailStore) {
    val c = Dk.colors
    val tags by mail.tags.collectAsStateWithLifecycle()
    // The tag being changed, or a new one (null id) being made.
    var editing by remember { mutableStateOf<Tag?>(null) }
    var making by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.panel)) {
        if (tags.isEmpty()) Text(t("No tags yet. Tags mark messages in several ways at once, each with a colour."), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        tags.forEachIndexed { i, tag ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().clickable { editing = tag }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(parseColor(tag.color) ?: c.text3))
                Spacer(Modifier.width(14.dp))
                Text(tag.name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().clickable { making = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Add, null, tint = c.text2, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(12.dp))
            Text(t("New tag"), color = c.text2, fontSize = 15.sp)
        }
    }
    if (making) TagDialog(null, mail, onDone = { making = false })
    editing?.let { tag -> TagDialog(tag, mail, onDone = { editing = null }) }
}

/** Making a tag ([tag] null), or changing one: its name and colour, and for one already made, a way to delete it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagDialog(tag: Tag?, mail: MailStore, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var color by remember { mutableStateOf(tag?.color ?: TAG_COLORS[(mail.tags.value.size * 9) % TAG_COLORS.size]) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun run(job: suspend () -> Unit) {
        busy = true
        problem = null
        scope.launch {
            try {
                job()
                onDone()
            } catch (e: Exception) {
                problem = e.message ?: t("It could not be done.")
            } finally {
                busy = false
            }
        }
    }

    if (deleting && tag != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = c.panel,
            title = { Text(t("Delete {name}?", "name" to tag.name), fontSize = 18.sp) },
            text = { Text(t("It is taken off all your mail, and out of your rules."), color = c.text2) },
            confirmButton = { TextButton(enabled = !busy, onClick = { run { mail.deleteTag(tag.id) } }) { Text(t("Delete"), color = c.important) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(t("Keep"), color = c.text2) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = c.panel,
        title = { Text(if (tag == null) t("New tag") else t("Tag"), fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) }, singleLine = true, placeholder = { Text(t("Name"), color = c.text3) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.text3, unfocusedBorderColor = c.lineStrong, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.text),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (choice in TAG_COLORS) {
                        val on = choice.equals(color, ignoreCase = true)
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).border(2.dp, if (on) c.text2 else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
                                .clickable { color = choice }.then(Modifier.semantics(mergeDescendants = true) { contentDescription = email.dakiya.android.ui.colourName(choice); role = Role.Button; selected = on }).padding(7.dp).clip(CircleShape).background(parseColor(choice) ?: c.text3),
                        )
                    }
                }
                if (tag != null) Text(
                    t("Delete this tag"), color = c.important, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { deleting = true }.padding(vertical = 8.dp),
                )
                problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                onClick = {
                    // Nothing changed: nothing to send.
                    if (tag != null && name.trim() == tag.name && color.equals(tag.color, ignoreCase = true)) return@TextButton onDone()
                    run {
                        if (tag == null) mail.createTag(name.trim(), color)
                        else mail.updateTag(tag.id, name.trim().takeIf { it != tag.name }, color.takeIf { !it.equals(tag.color, ignoreCase = true) })
                    }
                },
            ) { Text(if (busy) t("Saving") else if (tag == null) t("Make tag") else t("Save"), color = c.text) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(t("Cancel"), color = c.text2) } },
    )
}
