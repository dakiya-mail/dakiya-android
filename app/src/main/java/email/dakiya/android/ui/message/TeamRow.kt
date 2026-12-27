package email.dakiya.android.ui.message

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import email.dakiya.android.api.TeamPerson
import email.dakiya.android.api.TeamPresence
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.PresenceResponse
import email.dakiya.android.api.TeamChange
import email.dakiya.android.api.TeamDraft
import email.dakiya.android.ui.shortTime

/** How a teammate is named: "you", or the part of their address before the @. */
fun teammate(person: TeamPerson?, me: String?): String = when {
    person == null -> t("someone")
    person.id == me -> t("you")
    else -> person.shortName
}

/** Who else is in a conversation, said as the web says it: "maya is replying · sam is looking at it". */
fun describePresence(people: List<TeamPresence>): String {
    fun names(list: List<TeamPresence>): String {
        val short = list.map { it.email.substringBefore('@') }
        return if (short.size <= 2) short.joinToString(t(" and ")) else tn(short.size - 1, "{name} and {n} other", "{name} and {n} others", "name" to short[0])
    }
    val replying = people.filter { it.state == "replying" }
    val viewing = people.filter { it.state == "viewing" }
    return listOfNotNull(
        replying.takeIf { it.isNotEmpty() }?.let { tn(it.size, "{names} is replying", "{names} are replying", "names" to names(it)) },
        viewing.takeIf { it.isNotEmpty() }?.let { tn(it.size, "{names} is looking at it", "{names} are looking at it", "names" to names(it)) },
    ).joinToString(" · ")
}

/**
 * Says, every 15 seconds while this screen is in front, that it has a team conversation open or is replying to it,
 * and that it left when it goes to the background or closes. Nothing is said from the background.
 */
@Composable
fun ReportPresence(api: DakiyaApi, emailId: String?, doing: String, onPeople: (PresenceResponse) -> Unit = {}) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val view = remember { java.util.UUID.randomUUID().toString() }
    androidx.compose.runtime.LaunchedEffect(emailId, doing) {
        if (emailId == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            try {
                while (true) {
                    runCatching { api.reportPresence(emailId, view, doing) }.onSuccess(onPeople)
                    kotlinx.coroutines.delay(15_000)
                }
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { runCatching { api.reportPresence(emailId, view, "gone") } }
            }
        }
    }
}

/** Something that came into a conversation while a reply to it was being written, said as the web says it. */
fun describeTeamChange(change: TeamChange): String {
    val short = change.who.substringBefore('@')
    return if (change.kind == "message") t("{who} wrote again", "who" to change.who) else t("{short} replied", "short" to short)
}

/** Who else has a conversation of a team mailbox open, or is replying to it, as the web shows it. Nothing when nobody is. */
@Composable
fun TeamPresenceLine(presence: List<TeamPresence>, modifier: Modifier = Modifier) {
    if (presence.isEmpty()) return
    val c = Dk.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (presence.first().state == "replying") Icon(Icons.Outlined.Edit, null, tint = c.text2, modifier = Modifier.size(14.dp))
        else Box(Modifier.size(6.dp).clip(CircleShape).background(c.text3))
        Spacer(Modifier.width(6.dp))
        Text(describePresence(presence), color = c.text2, fontSize = 13.sp)
    }
}

/**
 * The replies teammates are writing to a team conversation, as far as they saved them, as the web shows them: who and
 * when, what they say (opened), and Take over for someone who may send from the mailbox.
 */
@Composable
fun TeamDrafts(drafts: List<TeamDraft>, onTakeOver: ((TeamDraft) -> Unit)?, modifier: Modifier = Modifier) {
    if (drafts.isEmpty()) return
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        for (draft in drafts) androidx.compose.runtime.key(draft.id) { TeamDraftCard(draft, onTakeOver?.takeIf { draft.mayTakeOver }?.let { take -> { take(draft) } }) }
    }
}

@Composable
private fun TeamDraftCard(draft: TeamDraft, onTakeOver: (() -> Unit)?) {
    val c = Dk.colors
    var open by androidx.compose.runtime.saveable.rememberSaveable(draft.id) { androidx.compose.runtime.mutableStateOf(false) }
    val name = draft.by.shortName
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth()
            .border(1.dp, c.line, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Edit, null, tint = c.text2, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                t("{name} is writing a reply", "name" to name) + " · " +
                    if (draft.scheduled) t("Set to be sent") else t("saved {time}", "time" to shortTime(draft.updatedAt)),
                color = c.text2, fontSize = 13.sp, modifier = Modifier.weight(1f),
            )
        }
        Row {
            androidx.compose.material3.TextButton(onClick = { open = !open }) { Text(if (open) t("Hide the reply") else t("Show the reply"), color = c.text2, fontSize = 13.sp) }
            if (onTakeOver != null) androidx.compose.material3.TextButton(onClick = onTakeOver) { Text(t("Take over"), color = c.text, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium) }
        }
        if (open) {
            if (draft.to.isNotBlank()) Text(t("To") + ": " + draft.to, color = c.text3, fontSize = 13.sp)
            if (draft.cc.isNotBlank()) Text(t("Cc") + ": " + draft.cc, color = c.text3, fontSize = 13.sp)
            Text(
                draft.text.trim().ifEmpty { t("Nothing written yet.") },
                color = if (draft.text.isBlank()) c.text3 else c.text, fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp).heightIn(max = 320.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
            )
            if (draft.attachments.isNotEmpty()) Text(draft.attachments.joinToString(", ") { it.filename }, color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
