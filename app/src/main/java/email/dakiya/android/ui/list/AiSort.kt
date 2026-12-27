package email.dakiya.android.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.api.AiSortSuggestion
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.api.Mailbox
import email.dakiya.android.api.Tag
import email.dakiya.android.data.MailStore
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/**
 * What [suggestions] ask to be done, as the reader left them: for each message ticked, its tags (less those left off)
 * and its folder. Tags are grouped by the same set, so one request tags many; moves are grouped by folder.
 */
fun sortPlan(suggestions: List<AiSortSuggestion>, chosen: Set<String>, leftOff: Map<String, Set<String>>, idsOf: (String) -> List<String>): Pair<Map<List<String>, List<String>>, Map<String, List<String>>> {
    val picked = suggestions.filter { it.emailId in chosen }
    val tags = picked.mapNotNull { s -> (s.tags - leftOff[s.emailId].orEmpty()).takeIf { it.isNotEmpty() }?.let { it to s.emailId } }
        .groupBy({ it.first }, { it.second }).mapValues { (_, ids) -> ids.flatMap(idsOf) }
    val moves = picked.filter { it.mailboxId != null }.groupBy({ it.mailboxId!! }, { it.emailId }).mapValues { (_, ids) -> ids.flatMap(idsOf) }
    return tags to moves
}

/**
 * Sort with AI, as the web has it: a folder and the tags that fit, suggested for each chosen message from its sender,
 * subject and first lines. Nothing moves, and nothing is tagged, until the reader files those they agree with; any
 * tag can be left off. Tags go on first: on the mail server they travel with a message that moves.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiSortSheet(rows: List<EmailSummary>, api: DakiyaApi, mail: MailStore, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var suggestions by remember { mutableStateOf<List<AiSortSuggestion>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var leftOff by remember { mutableStateOf(mapOf<String, Set<String>>()) }
    var filing by remember { mutableStateOf(false) }
    val tags = mail.tags.value
    val boxes = mail.mailboxes.value
    LaunchedEffect(Unit) {
        try {
            val found = api.aiSort(rows.map { it.id })
            suggestions = found
            chosen = found.filter { it.mailboxId != null || it.tags.isNotEmpty() }.map { it.emailId }.toSet()
        } catch (e: Exception) {
            problem = e.message ?: t("AI help is not working right now.")
        }
    }
    val idsOf = { id: String -> rows.firstOrNull { it.id == id }?.ids ?: listOf(id) }

    fun file() {
        val (tagging, moving) = sortPlan(suggestions.orEmpty(), chosen, leftOff, idsOf)
        filing = true
        scope.launch {
            try {
                var tagged = 0
                for ((add, ids) in tagging) { mail.actions.tag(ids, add = add); tagged += ids.size }
                var moved = 0
                for ((box, ids) in moving) moved += api.moveToFolder(ids, box).done
                mail.changed()
                onDone(listOfNotNull(moved.takeIf { it > 0 }?.let { t("Filed {it}", "it" to it) }, tagged.takeIf { it > 0 }?.let { "tagged $it" }).joinToString(t(" and ")).ifEmpty { t("Nothing was filed or tagged") } + ".")
            } catch (e: Exception) {
                problem = e.message ?: t("It could not be done.")
                filing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = email.dakiya.android.ui.sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 8.dp)) {
            Text(t("Sort with AI"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            Text(t("A folder and tags for each, from its sender, subject and first lines. Nothing changes until you file."), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        val list = suggestions
        when {
            problem != null && list == null -> Text(problem!!, color = c.important, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
            list == null -> Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.text3)
                Spacer(Modifier.width(12.dp))
                Text(t("Asking where each one belongs."), color = c.text3, fontSize = 14.sp)
            }
            else -> LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                items(list, key = { it.emailId }) { s ->
                    val row = rows.firstOrNull { it.id == s.emailId }
                    val something = s.mailboxId != null || s.tags.isNotEmpty()
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = something) { chosen = if (s.emailId in chosen) chosen - s.emailId else chosen + s.emailId }.padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Checkbox(checked = s.emailId in chosen, onCheckedChange = null, enabled = something, colors = CheckboxDefaults.colors(checkedColor = c.text2, checkmarkColor = c.panel))
                            Column(Modifier.weight(1f).padding(top = 12.dp, end = 8.dp)) {
                                Text(row?.subject?.ifBlank { t("(no subject)") } ?: t("(no subject)"), color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val folder = s.mailboxId?.let { id -> boxes.firstOrNull { it.id == id }?.name ?: t("a folder") }
                                Text((folder?.let { t("To {it}", "it" to it) } ?: t("Stays where it is")) + (s.reason.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), color = c.text3, fontSize = 13.sp)
                                if (s.tags.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (keyword in s.tags) {
                                        val tag: Tag = tags.firstOrNull { it.keyword == keyword } ?: continue
                                        val on = keyword !in leftOff[s.emailId].orEmpty()
                                        val tint = parseColor(tag.color) ?: c.text3
                                        Text(
                                            tag.name, fontSize = 12.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                                            color = if (on) androidx.compose.ui.graphics.lerp(tint, c.text, 0.35f) else c.text3,
                                            textDecoration = if (on) null else TextDecoration.LineThrough,
                                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) tint.copy(alpha = 0.16f) else Color.Transparent)
                                                .border(1.dp, if (on) tint.copy(alpha = 0.45f) else c.line, RoundedCornerShape(50))
                                                .clickable { leftOff = leftOff + (s.emailId to (leftOff[s.emailId].orEmpty().let { if (on) it + keyword else it - keyword })) }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(problem?.takeIf { list != null } ?: t("Sent to this server's AI service, with your folders' and tags' names."), color = if (problem != null && list != null) c.important else c.text3, fontSize = 11.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(t("Cancel"), color = c.text2) }
            TextButton(enabled = !filing && chosen.isNotEmpty() && list != null, onClick = ::file) { Text(if (filing) t("Filing") else t("File {size}", "size" to chosen.size), color = if (chosen.isNotEmpty()) c.text else c.text3, fontWeight = FontWeight.Medium) }
        }
    }
}
