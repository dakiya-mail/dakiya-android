package email.dakiya.android.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.AiAnswer
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.api.Account
import email.dakiya.android.api.RuleCondition
import email.dakiya.android.ui.sheetBelowStatusBar
import email.dakiya.android.ui.shortTime

/** A precise search, field by field, as the web's search panel has it. Dates are YYYY-MM-DD, or empty. */
data class SearchFields(
    val words: String = "", val from: String = "", val to: String = "", val subject: String = "",
    val since: String = "", val until: String = "",
    val attachment: Boolean = false, val unread: Boolean = false, val flagged: Boolean = false, val mentioned: Boolean = false,
    val folder: String = "", val account: String = "", val tag: String = "",
    /** "larger" or "smaller" than [sizeMb] megabytes, or empty. */
    val sizeOp: String = "", val sizeMb: String = "",
)

private val DAY = Regex("""^\d{4}-\d{2}-\d{2}$""")
private fun shiftDay(day: String, by: Long) = java.time.LocalDate.parse(day).plusDays(by).toString()
private fun quoted(value: String) = if (value.any { it.isWhitespace() }) "\"" + value.replace("\"", "") + "\"" else value.replace("\"", "")

/** The search text for the fields, in the words the search box understands; "until" a day includes it, so says the day after. */
fun buildSearch(f: SearchFields): String {
    fun each(op: String, value: String) = value.trim().takeIf { it.isNotEmpty() }?.let { listOf("$op:" + quoted(it)) }.orEmpty()
    val size = f.sizeMb.toDoubleOrNull()?.takeIf { f.sizeOp.isNotEmpty() && it > 0 }
    return (listOfNotNull(f.words.trim().takeIf { it.isNotEmpty() }) + each("from", f.from) + each("to", f.to) + each("subject", f.subject) +
        listOfNotNull(
            f.since.takeIf { DAY.matches(it) }?.let { "after:$it" },
            f.until.takeIf { DAY.matches(it) }?.let { "before:" + shiftDay(it, 1) },
            "has:attachment".takeIf { f.attachment }, "is:unread".takeIf { f.unread }, "is:flagged".takeIf { f.flagged }, "is:mentioned".takeIf { f.mentioned },
        ) + each("in", f.folder) + each("account", f.account) + each("tag", f.tag) +
        listOfNotNull(size?.let { "${f.sizeOp}:" + (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()) + "M" })).joinToString(" ")
}

/** Search text set back out into fields, so the panel opens showing what is already searched for. */
fun readSearch(text: String): SearchFields {
    var f = SearchFields()
    val words = mutableListOf<String>()
    for (m in Regex("""(?:[a-zA-Z]+:)?"[^"]*"|\S+""").findAll(text)) {
        val token = m.value
        val match = Regex("""^(from|to|subject|is|has|after|before|in|account|tag|label|larger|smaller):(.*)$""", RegexOption.IGNORE_CASE).find(token)
        val key = match?.groupValues?.get(1)?.lowercase()
        val value = (match?.groupValues?.get(2) ?: token).removePrefix("\"").removeSuffix("\"").trim()
        val day = value.replace('/', '-').replace(Regex("-(\\d)(?=-|$)"), "-0$1")
        f = when {
            key == "from" && value.isNotEmpty() && f.from.isEmpty() -> f.copy(from = value)
            key == "to" && value.isNotEmpty() && f.to.isEmpty() -> f.copy(to = value)
            key == "subject" && value.isNotEmpty() && f.subject.isEmpty() -> f.copy(subject = value)
            key == "after" && DAY.matches(day) -> f.copy(since = day)
            key == "before" && DAY.matches(day) -> f.copy(until = shiftDay(day, -1))
            key == "has" && Regex("^attachments?$", RegexOption.IGNORE_CASE).matches(value) -> f.copy(attachment = true)
            key == "is" && value.equals("unread", true) -> f.copy(unread = true)
            key == "is" && (value.equals("starred", true) || value.equals("flagged", true)) -> f.copy(flagged = true)
            key == "is" && (value.equals("mentioned", true) || value.equals("mentions", true) || value.equals("mention", true)) -> f.copy(mentioned = true)
            key == "in" && value.isNotEmpty() && f.folder.isEmpty() -> f.copy(folder = value)
            key == "account" && value.isNotEmpty() && f.account.isEmpty() -> f.copy(account = value)
            (key == "tag" || key == "label") && value.isNotEmpty() && f.tag.isEmpty() -> f.copy(tag = value)
            (key == "larger" || key == "smaller") && Regex("""^\d+(\.\d+)?\s*(m|mb)?$""", RegexOption.IGNORE_CASE).matches(value) ->
                f.copy(sizeOp = key, sizeMb = Regex("""^\d+(\.\d+)?""").find(value)!!.value.toDouble().let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() })
            else -> { words += token; f }
        }
    }
    return f.copy(words = words.joinToString(" "))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(content: @Composable () -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) { content() }
}

/**
 * A question about one's own mail, answered by AI from the messages a search for its words finds, as the web's Ask
 * your inbox: the answer cites the messages it drew on, and each opens.
 */
@Composable
fun AskInboxSheet(start: String, mail: MailStore, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf(start) }
    var asking by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<AiAnswer?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun ask() {
        if (question.trim().length < 3 || asking) return
        asking = true
        problem = null
        scope.launch {
            runCatching { mail.api.aiAsk(question.trim()) }.onSuccess { answer = it }.onFailure { problem = it.message ?: t("AI help is not working right now.") }
            asking = false
        }
    }
    Sheet(onDismiss = onDismiss, content = {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t("Ask your inbox"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                question, { question = it.take(500) }, label = { Text(t("Your question")) }, placeholder = { Text(t("When does my flight to Lisbon leave?"), color = c.text3) },
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { ask() }), modifier = Modifier.fillMaxWidth(),
            )
            Box(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(c.primaryBg).clickable(enabled = !asking && question.trim().length >= 3, onClick = ::ask),
                contentAlignment = Alignment.Center,
            ) {
                if (asking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.primaryFg)
                else Text(t("Ask"), color = c.primaryFg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Text(t("Its words are searched for in your mail, and the best few messages are sent to the AI service to answer from. Check the answer against the messages it cites."), color = c.text3, fontSize = 12.sp)
            problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            answer?.let { a ->
                Text(
                    buildAnnotatedString {
                        for (part in Regex("""(\[\d+])""").split(a.answer).zip(Regex("""\[\d+]""").findAll(a.answer).map { it.value }.toList() + "")) {
                            append(part.first)
                            if (part.second.isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = c.text)) { append(part.second) }
                        }
                    },
                    color = c.text2, fontSize = 14.sp, lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp)).padding(14.dp),
                )
                a.sources.forEachIndexed { i, source ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(source.id) }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("[${i + 1}]", color = c.text3, fontSize = 13.sp, modifier = Modifier.width(34.dp))
                        Column(Modifier.weight(1f)) {
                            Text(source.subject.ifBlank { t("(no subject)") }, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(source.from, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(shortTime(source.receivedAt), color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    })
}

/**
 * The rule conditions a search makes, as the web's: who it is from or to, its subject, its words, a file, its size and
 * its account. When it came, read or flagged, its folder, tag and mentions are not things a rule looks at.
 */
fun ruleFromSearch(text: String, accounts: List<Account>): List<RuleCondition> {
    val f = readSearch(text)
    fun c(field: String, op: String, value: String) = RuleCondition(field, op, value)
    val size = f.sizeMb.toDoubleOrNull()?.takeIf { f.sizeOp.isNotEmpty() && it > 0 }
    val wanted = f.account.trim().lowercase()
    val account = wanted.takeIf { it.isNotEmpty() }?.let { w -> accounts.firstOrNull { it.address.lowercase().contains(w) || it.displayName.lowercase().contains(w) } }
    return listOfNotNull(
        f.from.trim().takeIf { it.isNotEmpty() }?.let { c("from", "contains", it) },
        f.to.trim().takeIf { it.isNotEmpty() }?.let { c("to", "contains", it) },
        f.subject.trim().takeIf { it.isNotEmpty() }?.let { c("subject", "contains", it) },
        f.words.replace("\"", "").trim().takeIf { it.isNotEmpty() }?.let { c("text", "contains", it) },
        if (f.attachment) c("attachment", "equals", "yes") else null,
        size?.let { c("size", if (f.sizeOp == "larger") "greater" else "less", f.sizeMb) },
        account?.let { c("account", "equals", it.id) },
    ).take(10)
}

/** Whether a search asks for more than a rule can: a date, read or flagged, a folder, a tag or mentions. */
fun searchBeyondRules(text: String): Boolean {
    val f = readSearch(text)
    return f.since.isNotEmpty() || f.until.isNotEmpty() || f.unread || f.flagged || f.mentioned || f.folder.isNotBlank() || f.tag.isNotBlank()
}
