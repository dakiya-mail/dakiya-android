package email.dakiya.android.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.i18n.tn
import email.dakiya.android.ui.theme.Dk

/** Someone, or a group of people, offered for an address line while it is typed. */
data class Suggestion(val label: String, val detail: String, val addresses: List<String>, val group: Boolean = false, val picture: String? = null)

/**
 * What the last address being typed on a line may be, as the web's recipient field offers: groups by their name, each
 * bringing all its people, then contacts by name or address, those whose name or address begins with it first.
 * Addresses already on the line are not offered again.
 */
fun recipientSuggestions(typed: String, contacts: List<Contact>, groups: List<ContactGroup>, limit: Int = 6): List<Suggestion> {
    val word = typed.substringAfterLast(',').substringAfterLast(';').trim().lowercase()
    if (word.isEmpty() || word.contains('<')) return emptyList()
    val already = parseAddresses(typed.substring(0, maxOf(typed.lastIndexOf(','), typed.lastIndexOf(';'), 0))).toSet()
    val byId = contacts.associateBy { it.id }
    val fromGroups = groups.filter { it.name.lowercase().contains(word) }.mapNotNull { g ->
        val addresses = g.contactIds.mapNotNull { byId[it]?.emails?.firstOrNull()?.lowercase() }.distinct().filter { it !in already }
        if (addresses.isEmpty()) null else Suggestion(g.name, tn(addresses.size, "Group · {n} person", "Group · {n} people"), addresses, group = true)
    }
    fun begins(text: String) = text.lowercase().split(' ', '.', '-', '_', '@').any { it.startsWith(word) }
    val people = contacts.flatMap { c -> c.emails.map { c to it.lowercase() } }
        .filter { (c, address) -> address !in already && (c.name.lowercase().contains(word) || address.contains(word)) }
        .sortedBy { (c, address) -> if (begins(c.name) || address.startsWith(word)) 0 else 1 }
        .distinctBy { it.second }
        .map { (c, address) -> Suggestion(c.name.ifBlank { address }, address, listOf(address), picture = c.photoUrl) }
    return (fromGroups + people).take(limit)
}

private val MENTION = Regex("""(?:^|[\s\u00a0(\[{"'“‘])@([\p{L}\p{M}\p{N}._'’-]{0,40})\z""")

/**
 * The name being typed after an @ that starts a word, at the end of the words before the cursor: "ask @pri" is
 * "pri", and a lone "@" is "". An address being written (me@exam) is not one, nor an @ followed by a space. As the web's.
 */
fun mentionTyped(before: String): String? = MENTION.find(before)?.groupValues?.get(1)

/** The To line with someone mentioned added to it, unless they are already on it, or in Cc or Bcc. */
fun withMentioned(to: String, address: String, vararg others: String): String {
    val wanted = address.lowercase()
    if ((listOf(to) + others).any { line -> parseAddresses(line).any { it == wanted } }) return to
    val kept = to.trim().trimEnd(',', ';').trimEnd()
    return (if (kept.isEmpty()) "" else "$kept, ") + address + ", "
}

/** The line with the address being typed replaced by the ones chosen, ready for the next. */
fun withSuggestion(typed: String, suggestion: Suggestion): String {
    val cut = maxOf(typed.lastIndexOf(','), typed.lastIndexOf(';'))
    val before = if (cut < 0) "" else typed.substring(0, cut + 1).trimEnd() + " "
    return before + suggestion.addresses.joinToString(", ") + ", "
}

/**
 * An address line that puts the cursor at its end when its text is changed from outside (a suggestion taken), so
 * typing goes on after it; [onFocus] says when it is the line being typed on.
 */
@Composable
fun AddressLine(value: String, onValue: (String) -> Unit, label: String, colors: androidx.compose.material3.TextFieldColors, onFocus: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var field by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    if (field.text != value) field = androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    androidx.compose.material3.TextField(
        field, { field = it; onValue(it.text) }, label = { Text(label) }, colors = colors,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email),
    )
}

/** The suggestions under an address line, each a row to tap. */
@Composable
fun RecipientSuggestions(suggestions: List<Suggestion>, api: email.dakiya.android.api.DakiyaApi? = null, pictureOf: (Suggestion) -> List<String> = { listOfNotNull(it.picture) }, onPick: (Suggestion) -> Unit) {
    val c = Dk.colors
    Column(Modifier.fillMaxWidth()) {
        for (s in suggestions) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(s) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // The person's picture as the message list shows it, or their initials; a group has none.
                if (api != null && !s.group) {
                    email.dakiya.android.ui.Avatar(api, s.label, pictureOf(s), size = 30.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(s.label, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.detail, color = c.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
