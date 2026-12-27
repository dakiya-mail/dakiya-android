package email.dakiya.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.api.Tag
import email.dakiya.android.ui.list.parseColor
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/** A message's tags as the web shows them: small pills, each a dot in the tag's colour and its name. Keywords that are not one of the person's tags are left out. */
@Composable
fun TagChips(keywords: List<String>, tags: List<Tag>, max: Int = 3, modifier: Modifier = Modifier) {
    val c = Dk.colors
    val shown = remember(keywords, tags) { tags.filter { it.keyword in keywords } }
    if (shown.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (tag in shown.take(max)) {
            // In the tag's own colour, as the web shows it: a faint fill and border, the name tinted towards the text colour.
            val tint = parseColor(tag.color) ?: c.text3
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.16f)).border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tag.name, color = androidx.compose.ui.graphics.lerp(tint, c.text, 0.35f), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
            }
        }
        if (shown.size > max) Text("+${shown.size - max}", color = c.text3, fontSize = 11.sp)
    }
}

/**
 * The person's tags as a sheet from the bottom, to put on the messages or take off: each ticked when every one of
 * them has it, a dash when some do. A field at its foot makes a new tag and puts it on.
 *
 * [has] says how many of the messages carry a keyword, out of [count].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagSheet(tags: List<Tag>, count: Int, has: (String) -> Int, onChange: (add: List<String>, remove: List<String>) -> Unit, onCreate: suspend (String) -> Tag, onDismiss: () -> Unit) {
    val c = Dk.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf(false) }
    fun make() {
        val wanted = name.trim().ifEmpty { return }
        tags.firstOrNull { it.name.equals(wanted, ignoreCase = true) }?.let { onChange(listOf(it.keyword), emptyList()); name = ""; return }
        making = true
        scope.launch {
            try {
                onChange(listOf(onCreate(wanted).keyword), emptyList())
                name = ""
                problem = null
            } catch (e: Exception) {
                problem = e.message ?: t("The tag could not be made.")
            } finally {
                making = false
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = email.dakiya.android.ui.sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
            Text(t("Tags"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            Text(if (count == 1) t("For this message") else t("For {count} messages", "count" to count), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (tags.isEmpty()) item { Text(t("No tags yet. Name one below to make it."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(12.dp)) }
            items(tags, key = { it.id }) { tag ->
                val n = has(tag.keyword)
                val all = count > 0 && n == count
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp))
                        .clickable { if (all) onChange(emptyList(), listOf(tag.keyword)) else onChange(listOf(tag.keyword), emptyList()) }
                        .semantics { role = Role.Checkbox; stateDescription = if (all) t("On all") else if (n > 0) t("On some") else t("Off") }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(parseColor(tag.color) ?: c.text3))
                    Spacer(Modifier.width(14.dp))
                    Text(tag.name, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    when {
                        all -> Icon(Icons.Filled.Check, null, tint = c.text2, modifier = Modifier.size(18.dp))
                        n > 0 -> Icon(Icons.Filled.Remove, null, tint = c.text3, modifier = Modifier.size(18.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(60) }, singleLine = true, placeholder = { Text(t("New tag"), color = c.text3) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { make() }),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.text3, unfocusedBorderColor = c.lineStrong, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.text),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(enabled = name.isNotBlank() && !making, onClick = { make() }) { Text(if (making) t("Making") else t("Add"), color = c.text) }
                }
                problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp, top = 6.dp)) }
            }
        }
    }
}
