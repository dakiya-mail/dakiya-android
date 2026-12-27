package email.dakiya.android.ui.message

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.Mailbox
import email.dakiya.android.api.RuleCondition
import email.dakiya.android.api.RuleDestination
import email.dakiya.android.api.RuleInput
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import email.dakiya.android.ui.list.SearchFields
import email.dakiya.android.ui.list.buildSearch
import email.dakiya.android.ui.list.describeSearch
import email.dakiya.android.ui.list.readSearch
import email.dakiya.android.ui.list.ruleFromSearch
import email.dakiya.android.ui.list.searchBeyondRules
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.api.RuleTestResult
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.settings.RuleTestBox
import email.dakiya.android.ui.sheetBelowStatusBar
import email.dakiya.android.ui.theme.dkSwitchColors

/** Where a rule made from a message may send it: the inbox kept, a role, or a folder of the message's account by name. */
internal fun ruleDestinations(mailboxes: List<Mailbox>, accountId: String?): List<Pair<String, RuleDestination?>> =
    listOf(t("Leave it in the inbox") to null, t("Archive") to RuleDestination(role = "archive"), t("Spam") to RuleDestination(role = "junk"), t("Trash") to RuleDestination(role = "trash")) +
        mailboxes.filter { (accountId == null || it.accountId == accountId) && it.role == null }.map { it.name }.distinct().sorted().map { it to RuleDestination(folder = it) }

/** The rule a message or a search starts, as the web's does: mail from its sender, the subject's words when given, and what else the search asked. */
internal fun ruleFrom(name: String, from: String, subject: String, moveTo: RuleDestination?, markRead: Boolean, star: Boolean, tags: List<String>, others: List<RuleCondition> = emptyList()) = RuleInput(
    name = name.trim(),
    conditions = listOfNotNull(
        from.trim().lowercase().takeIf { it.isNotEmpty() }?.let { RuleCondition("from", "contains", it) },
        subject.trim().takeIf { it.isNotEmpty() }?.let { RuleCondition("subject", "contains", it) },
    ) + others,
    moveTo = moveTo, markRead = markRead, star = star, tags = tags,
)

/**
 * A rule made from the open message, as the web starts one: for mail from its sender (and, if wished, with words in the
 * subject), saying where it goes and what is done to it. The rest of what rules can do is on the web.
 */
@Composable
fun MakeRuleSheet(email: EmailDetail, mail: MailStore, onDismiss: () -> Unit, onMade: (String) -> Unit) {
    val sender = email.from.firstOrNull()
    RuleSheet(
        mail, title = t("Make a rule from this"),
        startName = t("Mail from {name}", "name" to (sender?.name?.takeIf { it.isNotBlank() } ?: sender?.address ?: t("this sender"))),
        startFrom = sender?.address?.lowercase().orEmpty(), startSubject = "", accountId = email.accountId, emailId = email.id,
        onDismiss = onDismiss, onMade = onMade,
    )
}

/**
 * A rule for mail like a search's, as the web makes one: who it is from and its subject to change here, and the rest
 * the search asked (who it is to, its words, a file, its size, its account) kept as it is.
 */
@Composable
fun SearchRuleSheet(search: String, mail: MailStore, onDismiss: () -> Unit, onMade: (String) -> Unit) {
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    val conditions = remember(search, accounts) { ruleFromSearch(search, accounts) }
    val f = readSearch(search)
    val others = conditions.filter { it.field != "from" && it.field != "subject" }
    val accountId = conditions.firstOrNull { it.field == "account" }?.value
    val rest = buildSearch(SearchFields(words = f.words.replace("\"", ""), to = f.to, attachment = f.attachment, sizeOp = f.sizeOp, sizeMb = f.sizeMb, account = if (accountId != null) f.account else ""))
    RuleSheet(
        mail, title = t("Make a rule for mail like this"),
        startName = t("Mail like “{search}”", "search" to describeSearch(search).take(60)),
        startFrom = f.from, startSubject = f.subject, accountId = accountId,
        others = others, othersSaid = describeSearch(rest).takeIf { others.isNotEmpty() },
        note = t("When it came, whether it is read or flagged, its folder, tag and mentions are not part of a rule.").takeIf { searchBeyondRules(search) },
        onDismiss = onDismiss, onMade = onMade,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleSheet(
    mail: MailStore, title: String, startName: String, startFrom: String, startSubject: String, accountId: String?,
    others: List<RuleCondition> = emptyList(), othersSaid: String? = null, note: String? = null, emailId: String? = null,
    onDismiss: () -> Unit, onMade: (String) -> Unit,
) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val mailboxes by mail.mailboxes.collectAsStateWithLifecycle()
    val tags by mail.tags.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(startName) }
    var from by remember { mutableStateOf(startFrom) }
    var subject by remember { mutableStateOf(startSubject) }
    val destinations = remember(mailboxes, accountId) { ruleDestinations(mailboxes, accountId) }
    var moveTo by remember { mutableStateOf<RuleDestination?>(null) }
    var markRead by remember { mutableStateOf(false) }
    var star by remember { mutableStateOf(false) }
    var tagging by remember { mutableStateOf(setOf<String>()) }
    var runNow by remember { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    // What the conditions catch among recent inbox mail, as Test it tries them.
    val conditions = ruleFrom(name, from, subject, null, false, false, emptyList(), others).conditions

    fun save() {
        val input = ruleFrom(name, from, subject, moveTo, markRead, star, tagging.toList(), others)
        when {
            input.name.isEmpty() -> { problem = t("Give the rule a name."); return }
            input.conditions.isEmpty() -> { problem = t("Say which mail it is for: who it is from, or words in its subject."); return }
            input.moveTo == null && !markRead && !star && tagging.isEmpty() -> { problem = t("Choose what the rule should do with matching mail."); return }
        }
        busy = true
        problem = null
        scope.launch {
            try {
                val made = mail.api.createRule(input)
                val said = if (runNow) {
                    val run = runCatching { mail.api.runRule(made.id) }.getOrNull()
                    mail.changed(accountId)
                    if (run == null) t("Rule made. It could not be run on the inbox now; it works on new mail.")
                    else tn(run.matched, "Rule made. It matched {n} message in the inbox.", "Rule made. It matched {n} messages in the inbox.")
                } else t("Rule made. It works on new mail as it arrives.")
                onMade(said)
            } catch (e: Exception) {
                problem = e.message ?: t("Could not save.")
            } finally {
                busy = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = sheetBelowStatusBar(),
        containerColor = c.panel, contentColor = c.text, scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong)) },
    ) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(name, { name = it.take(200) }, label = { Text(t("Rule name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(from, { from = it.take(300) }, label = { Text(t("When it is from")) }, placeholder = { Text(t("name or address"), color = c.text3) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(subject, { subject = it.take(300) }, label = { Text(t("And its subject has")) }, placeholder = { Text(t("words") + " " + t("(optional)"), color = c.text3) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            othersSaid?.let {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t("And, as the search asked"), color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(it, color = c.text, fontSize = 14.sp)
                }
            }
            note?.let { Text(it, color = c.text3, fontSize = 12.sp) }

            Text(t("Do this"), color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
            Box {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                        .clickable { picking = true }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Move it to"), color = c.text3, fontSize = 14.sp)
                    Text(destinations.firstOrNull { it.second == moveTo }?.first.orEmpty(), color = c.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    Icon(Icons.Filled.ArrowDropDown, null, tint = c.text3)
                }
                DkMenu(expanded = picking, onDismissRequest = { picking = false }) {
                    for ((label, place) in destinations) DkMenuItem(label, checked = place == moveTo, onClick = { moveTo = place; picking = false })
                }
            }
            if (moveTo?.folder != null) Text(t("The folder is looked up by name in whichever account the mail arrives in, and made there the first time it is needed."), color = c.text3, fontSize = 12.sp)
            SwitchLine(t("Mark it as read"), markRead) { markRead = it }
            SwitchLine(t("Flag it"), star) { star = it }
            if (tags.isNotEmpty()) {
                Text(t("Tag it with"), color = c.text2, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (tag in tags) {
                        val on = tag.keyword in tagging
                        Text(
                            tag.name, color = if (on) c.primaryFg else c.text2, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primaryBg else Color.Transparent)
                                .border(1.dp, if (on) c.primaryBg else c.lineStrong, RoundedCornerShape(50))
                                .clickable { tagging = if (on) tagging - tag.keyword else tagging + tag.keyword }.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            RuleTestBox(mail.api, "all", conditions, emailId = emailId)
            Row(Modifier.fillMaxWidth().clickable { runNow = !runNow }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(runNow, { runNow = it }, colors = CheckboxDefaults.colors(checkedColor = c.primaryBg, checkmarkColor = c.primaryFg, uncheckedColor = c.text3))
                Text(t("Also run it on the inbox now"), color = c.text, fontSize = 14.sp)
            }
            problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(c.primaryBg).clickable(enabled = !busy, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) { Text(if (busy) t("Saving") else t("Add rule"), color = c.primaryFg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            Text(t("Exceptions, forwarding and more can be added afterwards, in Settings, Rules."), color = c.text3, fontSize = 12.sp)
        }
    }
}

/** How many of the messages a test catches are listed. */
internal const val RULE_TEST_SHOWN = 5

/** What a test found, as the web says it, the examples listed being at most [RULE_TEST_SHOWN]. */
internal fun ruleTestSummary(r: RuleTestResult): String {
    val shown = minOf(r.examples.size, RULE_TEST_SHOWN)
    return when {
        r.matched == 0 -> t("None of the newest {checked} inbox messages match.", "checked" to r.checked.toString())
        r.matched > shown -> t("{matched} of the newest {checked} inbox messages match; the newest {shown}:", "matched" to r.matched.toString(), "checked" to r.checked.toString(), "shown" to shown.toString())
        else -> t("{matched} of the newest {checked} inbox messages match:", "matched" to r.matched.toString(), "checked" to r.checked.toString())
    }
}

@Composable
private fun SwitchLine(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Dk.colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = dkSwitchColors())
    }
}
