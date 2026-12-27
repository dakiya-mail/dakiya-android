package email.dakiya.android.ui.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import email.dakiya.android.api.Account
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.Rule
import email.dakiya.android.api.RuleCondition
import email.dakiya.android.api.RuleDestination
import email.dakiya.android.api.RuleSnooze
import email.dakiya.android.api.RuleTestInput
import email.dakiya.android.api.RuleTestResult
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import email.dakiya.android.ui.message.ruleDestinations
import email.dakiya.android.ui.message.ruleTestSummary
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.ui.theme.dkSwitchColors
import email.dakiya.android.ui.message.RULE_TEST_SHOWN
import email.dakiya.android.ui.sheetBelowStatusBar

// ---- What a condition looks at, as the web's rule form offers it ----

/** The parts of a message a condition can look at, as the web names them. Read each time, so they are in the reader's language. */
internal val CONDITION_FIELDS
    get() = listOf(
        "from" to t("From"), "to" to t("To"), "subject" to t("Subject"), "text" to t("Subject or preview"),
        "account" to t("Account"), "attachment" to t("Attachments"), "importance" to t("Importance"), "size" to t("Size"),
    )

private val TEXT_OPS
    get() = listOf("contains" to t("contains"), "not_contains" to t("does not contain"), "equals" to t("is exactly"), "not_equals" to t("is not"), "starts_with" to t("starts with"), "ends_with" to t("ends with"))

/** The comparisons that make sense for a field; attachments and importance have none, the value says it all. */
internal fun opsFor(field: String): List<Pair<String, String>> = when (field) {
    "account" -> listOf("equals" to t("is"), "not_equals" to t("is not"))
    "size" -> listOf("greater" to t("is larger than"), "less" to t("is smaller than"))
    "attachment", "importance" -> emptyList()
    else -> TEXT_OPS
}

private fun isText(field: String) = field == "from" || field == "to" || field == "subject" || field == "text"

/** A sensible start when the field changes, as the web's: typed text kept where it still applies. */
internal fun resetFor(field: String, previous: RuleCondition, accounts: List<Account>): RuleCondition = when (field) {
    "account" -> RuleCondition(field, "equals", accounts.firstOrNull()?.id.orEmpty())
    "attachment", "importance" -> RuleCondition(field, "equals", "yes")
    "size" -> RuleCondition(field, "greater", "5")
    else -> if (isText(previous.field)) previous.copy(field = field) else RuleCondition(field, "contains", "")
}

/** A new condition, as the web adds them. */
internal fun blankCondition(field: String = "from") = RuleCondition(field, "contains", "")

/** The snoozes a rule can give, as the web's menu offers them; null for none. */
internal val RULE_SNOOZES
    get() = listOf(
        null to t("Don't snooze it"),
        RuleSnooze(hours = 1) to t("For an hour"),
        RuleSnooze(hours = 3) to t("For three hours"),
        RuleSnooze(next = "evening") to t("Until this evening (18:00)"),
        RuleSnooze(next = "tomorrow") to t("Until tomorrow morning (8:00)"),
        RuleSnooze(next = "weekend") to t("Until the weekend (Saturday 8:00)"),
        RuleSnooze(next = "monday") to t("Until Monday morning (8:00)"),
    )

/** What the person typed to forward to, as addresses; the first that is not one, if any. */
internal fun forwardAddresses(typed: String): Pair<List<String>, String?> {
    val addresses = typed.split(Regex("[,;\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }
    return addresses to addresses.firstOrNull { !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(it) }
}

/**
 * What is wrong with a rule as written, as the web says it, or null when it may be saved: every condition filled in,
 * a name for a new folder, addresses to forward to, and something for it to do.
 */
internal fun ruleProblem(rule: Rule, forwardOn: Boolean, forwardTyped: String, newFolder: Boolean): String? {
    val (addresses, bad) = forwardAddresses(forwardTyped)
    return when {
        rule.name.isBlank() -> t("Give the rule a name.")
        rule.conditions.isEmpty() -> t("Add at least one condition.")
        (rule.conditions + rule.exceptions).any { it.value.isBlank() } -> t("Fill in every condition and exception, or remove the empty ones.")
        newFolder && rule.moveTo?.folder.isNullOrBlank() -> t("Type a name for the new folder.")
        forwardOn && addresses.isEmpty() -> t("Type the address to forward to, or untick forwarding.")
        forwardOn && bad != null -> t("\"{badAddress}\" is not an email address.", "badAddress" to bad)
        forwardOn && addresses.size > 5 -> t("A rule can forward to five addresses at most.")
        rule.moveTo == null && !rule.markRead && !rule.star && !forwardOn && rule.snooze == null && rule.tags.isEmpty() -> t("Choose what the rule should do with matching mail.")
        else -> null
    }
}

// ---- Pieces ----

/** A box that shows a choice and opens the menu of the others. */
@Composable
internal fun <T> Choose(shown: String, options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, label: String? = null, onPick: (T) -> Unit) {
    val c = Dk.colors
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                .clickable { open = true }.padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            label?.let { Text(it, color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp)) }
            Text(shown, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, null, tint = c.text3)
        }
        DkMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((value, text) in options) DkMenuItem(text, checked = value == chosen, onClick = { open = false; onPick(value) })
        }
    }
}

/** One condition to change: what it looks at, how it compares, and the value, each shaped by the field. */
@Composable
internal fun ConditionRow(condition: RuleCondition, accounts: List<Account>, onChange: (RuleCondition) -> Unit, onRemove: (() -> Unit)?) {
    val c = Dk.colors
    val ops = opsFor(condition.field)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.bg).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val fields = CONDITION_FIELDS
            Choose(fields.firstOrNull { it.first == condition.field }?.second ?: condition.field, fields, condition.field, Modifier.weight(1f)) { onChange(resetFor(it, condition, accounts)) }
            if (ops.isNotEmpty()) Choose(ops.firstOrNull { it.first == condition.op }?.second ?: condition.op, ops, condition.op, Modifier.weight(1f)) { onChange(condition.copy(op = it)) }
        }
        // The value, with the way to take the condition out beside it, leaving the two choices above the whole width.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Box(Modifier.weight(1f)) {
            ConditionValue(condition, accounts, onChange)
          }
          IconButton(enabled = onRemove != null, onClick = { onRemove?.invoke() }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Close, t("Remove this condition"), tint = if (onRemove != null) c.text2 else c.text3.copy(alpha = 0.4f))
          }
        }
    }
}

/** A condition's value, shaped by its field: an account, yes or no, a size, or words. */
@Composable
private fun ConditionValue(condition: RuleCondition, accounts: List<Account>, onChange: (RuleCondition) -> Unit) {
    val c = Dk.colors
    run {
        when (condition.field) {
            "account" -> {
                val choices = accounts.map { it.id to it.address }
                Choose(choices.firstOrNull { it.first == condition.value }?.second ?: t("Choose an account"), choices, condition.value) { onChange(condition.copy(value = it)) }
            }
            "attachment" -> {
                val choices = listOf("yes" to t("The message has an attachment"), "no" to t("The message has no attachment"))
                Choose(choices.first { it.first == condition.value.ifEmpty { "yes" } }.second, choices, condition.value) { onChange(condition.copy(value = it)) }
            }
            "importance" -> {
                val choices = listOf("yes" to t("The sender marked it important"), "no" to t("The sender did not mark it important"))
                Choose(choices.first { it.first == condition.value.ifEmpty { "yes" } }.second, choices, condition.value) { onChange(condition.copy(value = it)) }
            }
            "size" -> OutlinedTextField(
                condition.value, { v -> onChange(condition.copy(value = v.filter { it.isDigit() || it == '.' }.take(6))) },
                label = { Text(t("Size in megabytes")) }, suffix = { Text(t("MB")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            else -> OutlinedTextField(
                condition.value, { onChange(condition.copy(value = it.take(200))) }, singleLine = true,
                placeholder = { Text(if (condition.field == "from" || condition.field == "to") t("name or address") else t("words"), color = c.text3) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** "When mail arrives and [all / any] of these are true", the choice in the middle; wrapped where it is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MatchLine(lead: String, match: String, onChange: (String) -> Unit) {
    val c = Dk.colors
    val choices = listOf("all" to t("all"), "any" to t("any"))
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(lead, color = c.text2, fontSize = 14.sp)
        Choose(choices.first { it.first == match }.second, choices, match, Modifier.width(96.dp)) { onChange(it) }
        Text(t("of these are true"), color = c.text2, fontSize = 14.sp)
    }
}

/**
 * A list of conditions, up to 10, each changed or taken out, and a way to add one. [keepOne] keeps the last one from
 * being taken out (a rule needs one); [empty] says what no conditions means, where none is allowed.
 */
@Composable
internal fun ConditionList(
    list: List<RuleCondition>, accounts: List<Account>, onChange: (List<RuleCondition>) -> Unit,
    addFirst: String, addMore: String, keepOne: Boolean = false, empty: String? = null, newField: String = "from",
) {
    val c = Dk.colors
    if (list.isEmpty() && empty != null) Text(empty, color = c.text3, fontSize = 13.sp)
    list.forEachIndexed { i, condition ->
        ConditionRow(
            condition, accounts,
            onChange = { next -> onChange(list.mapIndexed { j, old -> if (j == i) next else old }) },
            onRemove = if (keepOne && list.size == 1) null else ({ onChange(list.filterIndexed { j, _ -> j != i }) }),
        )
    }
    if (list.size < 10) Text(
        if (list.isEmpty()) addFirst else addMore, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(list + blankCondition(newField)) }.padding(vertical = 8.dp),
    )
}

/**
 * Tries conditions on the newest inbox mail, as the web's Test it: nothing is changed. Says how many match, lists the
 * newest few, whether [emailId] matches, and offers to look further back. A change to the conditions hides the answer.
 */
@Composable
internal fun RuleTestBox(api: DakiyaApi, match: String, conditions: List<RuleCondition>, exceptions: List<RuleCondition> = emptyList(), accountId: String? = null, emailId: String? = null) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val asking = RuleTestInput(match = match, conditions = conditions, exceptions = exceptions, accountId = accountId, emailId = emailId)
    var tested by remember { mutableStateOf<Pair<RuleTestInput, RuleTestResult>?>(null) }
    var testing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun test(further: Boolean) {
        when {
            conditions.isEmpty() -> { problem = t("Say which mail it is for: who it is from, or words in its subject."); return }
            (conditions + exceptions).any { it.value.isBlank() } -> { problem = t("Fill in every condition and exception, or remove the empty ones."); return }
        }
        testing = true
        problem = null
        scope.launch {
            try {
                tested = asking to api.testRule(asking.copy(further = further))
            } catch (e: Exception) {
                problem = e.message ?: t("Could not connect.")
            } finally {
                testing = false
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.line, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Try the conditions on your recent inbox mail first. Nothing is changed."), color = c.text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(
                if (testing) t("Testing") else t("Test it"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = !testing) { test(false) }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
        tested?.takeIf { it.first == asking }?.let { (asked, r) ->
            r.matches?.let { Text(if (it) t("It matches the message you made it from.") else t("It does not match the message you made it from."), color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            Text(ruleTestSummary(r), color = c.text2, fontSize = 13.sp)
            if (r.more && !asked.further) Text(
                t("Look further back"), color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !testing) { test(true) }.padding(vertical = 6.dp),
            )
            for (e in r.examples.take(RULE_TEST_SHOWN)) {
                Row {
                    Text(e.from, color = c.text3, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.4f))
                    Text(e.subject.ifBlank { t("(no subject)") }, color = c.text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.6f).padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun RuleSwitch(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Dk.colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = dkSwitchColors())
    }
}

@Composable
private fun RuleHeading(text: String) {
    Text(text, color = Dk.colors.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
}

// ---- The editor ----

/** A new rule, as the web starts one. */
internal fun newRule() = Rule(id = "", name = "", conditions = listOf(blankCondition()))

/**
 * The whole of a rule, as the web's form has it: its name, the mailbox it is for (a new one, when one manages a shared
 * mailbox), its conditions and exceptions, where it moves mail, read, flag, tags, forwarding, snoozing, Test it and
 * whether later rules are tried too. [rule] is null for a new one. [onSaved] is told what to say once it is saved.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RuleEditorSheet(rule: Rule?, mail: MailStore, onDismiss: () -> Unit, onSaved: (String) -> Unit, onDelete: (() -> Unit)? = null) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val accounts by mail.accounts.collectAsStateWithLifecycle()
    val mailboxes by mail.mailboxes.collectAsStateWithLifecycle()
    val tags by mail.tags.collectAsStateWithLifecycle()
    var r by remember { mutableStateOf(rule ?: newRule()) }
    val shared = accounts.filter { it.shared && it.access == "full" }
    val own = accounts.filter { !it.shared }
    // A rule is for the accounts one connected, or for one shared mailbox one manages; settled when it is made.
    if (rule == null && own.isEmpty() && r.accountId == null && shared.isNotEmpty()) r = r.copy(accountId = shared.first().id)
    var newFolder by remember { mutableStateOf(false) }
    var forwardOn by remember { mutableStateOf(r.forwardTo.isNotEmpty()) }
    var forwardTyped by remember { mutableStateOf(r.forwardTo.joinToString(", ")) }
    var runNow by remember { mutableStateOf(rule == null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun save() {
        problem = ruleProblem(r, forwardOn, forwardTyped, newFolder)
        if (problem != null) return
        val toSave = r.copy(name = r.name.trim(), forwardTo = if (forwardOn) forwardAddresses(forwardTyped).first.map { it.lowercase() } else emptyList())
        busy = true
        scope.launch {
            try {
                val saved = mail.api.saveRule(rule?.id?.takeIf { it.isNotEmpty() }, toSave)
                val said = when {
                    !runNow -> if (rule == null) t("Rule made. It works on new mail as it arrives.") else t("Saved")
                    else -> runCatching { mail.api.runRule(saved.id) }.getOrNull().let { run ->
                        mail.changed()
                        if (run == null) t("Rule made. It could not be run on the inbox now; it works on new mail.")
                        else tn(run.matched, "Rule made. It matched {n} message in the inbox.", "Rule made. It matched {n} messages in the inbox.")
                    }
                }
                onSaved(said)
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
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (rule == null) t("Add a rule") else t("Edit rule"), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(r.name, { r = r.copy(name = it.take(100)) }, label = { Text(t("Rule name")) }, placeholder = { Text(t("Shopping receipts"), color = c.text3) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (shared.isNotEmpty()) {
                val scopes = (if (own.isNotEmpty()) listOf<String?>(null) else emptyList()) + shared.map { it.id }
                val scopeName = { id: String? -> if (id == null) t("The mail accounts I connected myself") else t("{address}, for everyone who uses it", "address" to (accounts.firstOrNull { it.id == id }?.address ?: t("A shared mailbox"))) }
                if (rule == null) Choose(scopeName(r.accountId), scopes.map { it to scopeName(it) }, r.accountId, label = t("Applies to")) { r = r.copy(accountId = it) }
                else Text(t("Applies to") + ": " + scopeName(r.accountId), color = c.text3, fontSize = 13.sp)
            }

            MatchLine(t("When mail arrives and"), r.match) { r = r.copy(match = it) }
            ConditionList(r.conditions, accounts, { r = r.copy(conditions = it) }, t("Add another condition"), t("Add another condition"), keepOne = true, newField = "subject")
            RuleHeading(t("Except when any of these are true"))
            ConditionList(r.exceptions, accounts, { r = r.copy(exceptions = it) }, t("Add an exception"), t("Add another exception"))

            RuleHeading(t("Do this"))
            val places = remember(mailboxes, r.accountId) { ruleDestinations(mailboxes, r.accountId) }.let { list ->
                val folder = r.moveTo?.folder
                if (folder != null && !newFolder && list.none { it.second == r.moveTo }) list + (folder to r.moveTo) else list
            }
            val newChoice = RuleDestination(folder = "\u0000new")
            Choose(
                if (newFolder) t("A new folder…") else places.firstOrNull { it.second == r.moveTo }?.first ?: t("Leave it in the inbox"),
                places.map { it.second to it.first } + (newChoice to t("A new folder…")), if (newFolder) newChoice else r.moveTo, label = t("Move it to"),
            ) { picked ->
                newFolder = picked == newChoice
                r = r.copy(moveTo = if (newFolder) RuleDestination(folder = "") else picked)
            }
            if (newFolder) OutlinedTextField(r.moveTo?.folder.orEmpty(), { r = r.copy(moveTo = RuleDestination(folder = it.take(200))) }, label = { Text(t("New folder name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (r.moveTo?.folder != null) Text(t("The folder is looked up by name in whichever account the mail arrives in, and made there the first time it is needed."), color = c.text3, fontSize = 12.sp)
            RuleSwitch(t("Mark it as read"), r.markRead) { r = r.copy(markRead = it) }
            RuleSwitch(t("Flag it"), r.star) { r = r.copy(star = it) }
            if (tags.isNotEmpty()) {
                Text(t("Tag it with"), color = c.text, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (tag in tags) {
                        val on = tag.keyword in r.tags
                        Text(
                            tag.name, color = if (on) c.primaryFg else c.text2, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.primaryBg else Color.Transparent)
                                .border(1.dp, if (on) c.primaryBg else c.lineStrong, RoundedCornerShape(50))
                                .clickable { r = r.copy(tags = if (on) r.tags - tag.keyword else r.tags + tag.keyword) }.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            RuleSwitch(t("Forward a copy to"), forwardOn) { forwardOn = it }
            if (forwardOn) OutlinedTextField(forwardTyped, { forwardTyped = it.take(1300) }, label = { Text(t("Addresses to forward to")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            val snoozes = RULE_SNOOZES.let { list -> if (r.snooze != null && list.none { it.first == r.snooze }) list + (r.snooze to tn(r.snooze?.hours ?: 0, "snooze for {n} hour", "snooze for {n} hours")) else list }
            Choose(snoozes.firstOrNull { it.first == r.snooze }?.second.orEmpty(), snoozes, r.snooze, label = t("Snooze it")) { r = r.copy(snooze = it) }
            if (r.snooze != null) Text(t("Only mail that stays in the inbox is snoozed, and for you alone: it comes back at the top of the inbox at that time, in your time zone."), color = c.text3, fontSize = 12.sp)

            RuleTestBox(mail.api, r.match, r.conditions, r.exceptions, r.accountId)

            Row(Modifier.fillMaxWidth().clickable { r = r.copy(stopProcessing = !r.stopProcessing) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(!r.stopProcessing, { r = r.copy(stopProcessing = !it) }, colors = CheckboxDefaults.colors(checkedColor = c.primaryBg, checkmarkColor = c.primaryFg, uncheckedColor = c.text3))
                Text(t("Keep checking the rules below this one"), color = c.text, fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth().clickable { runNow = !runNow }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(runNow, { runNow = it }, colors = CheckboxDefaults.colors(checkedColor = c.primaryBg, checkmarkColor = c.primaryFg, uncheckedColor = c.text3))
                Text(t("Also run it on the inbox now"), color = c.text, fontSize = 14.sp)
            }
            problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(c.primaryBg).clickable(enabled = !busy, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) { Text(if (busy) t("Saving") else if (rule == null) t("Add rule") else t("Save rule"), color = c.primaryFg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            onDelete?.let { delete ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy, onClick = delete),
                    contentAlignment = Alignment.Center,
                ) { Text(t("Delete"), color = c.important, fontSize = 14.sp) }
            }
        }
    }
}
