package email.dakiya.android.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.tn
import email.dakiya.android.api.AiText

/** The ways AI can rewrite what has been written, as the web's Compose offers them. */
val AI_REWRITES get() = listOf("shorter" to t("Shorter"), "longer" to t("Longer"), "formal" to t("More formal"), "friendly" to t("Friendlier"), "proofread" to t("Fix spelling"))

/**
 * A message's body split into what the person wrote and the quoted original below it, so AI writes or rewrites only
 * the first and the quote stays as it was.
 */
fun splitQuote(body: String, quote: String?): Pair<String, String> =
    if (quote != null && quote.isNotEmpty() && body.endsWith(quote)) body.removeSuffix(quote) to quote else body to ""

/**
 * AI help as a bar under the message, just above the keyboard: the message stays in view while it works, and the
 * bar stays open to try again. With something written, it improves that: chips for the set ways (shorter, more
 * formal, spelling fixed...) and a box to say how in the person's own words. With nothing written, or after "Write
 * anew", the box says what the message should say and AI writes it; a reply is drafted from the conversation, so the
 * box may be left empty. [write] and [rewrite] return the new text, or throw with the reason it could not be done.
 */
@Composable
fun AiBar(
    reply: Boolean,
    written: String,
    remaining: Int?,
    write: suspend (instructions: String) -> AiText,
    rewrite: suspend (how: String?, instructions: String?) -> AiText,
    /** The new text, and the subject AI suggests when one was asked for. */
    onText: (AiText) -> Unit,
    onClose: () -> Unit,
    /** Puts back what was there before AI last changed it; null when there is nothing to undo. */
    onUndo: (() -> Unit)? = null,
) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    // Writing anew rather than improving what is there; nothing written always means writing.
    var anew by remember { mutableStateOf(false) }
    val improving = written.isNotBlank() && !anew
    var said by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val ready = busy == null && if (improving) said.isNotBlank() else reply || said.trim().length >= 3

    fun run(what: String, job: suspend () -> AiText) {
        if (busy != null) return
        busy = what
        problem = null
        scope.launch {
            try {
                val answer = job()
                onText(answer.copy(text = answer.text.trim()))
                said = ""
                anew = false
            } catch (e: Exception) {
                problem = e.message ?: t("AI help is not working right now.")
            } finally {
                busy = null
            }
        }
    }
    fun go() {
        if (!ready) return
        if (improving) run("said") { rewrite(null, said.trim()) } else run("write") { write(said.trim()) }
    }

    val chip = { label: String, on: Boolean, action: () -> Unit ->
        @Composable {
            Text(
                label, color = if (busy == null) (if (on) c.text else c.text2) else c.text3, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.selected else Color.Transparent)
                    .border(1.dp, if (on) c.text3 else c.line, RoundedCornerShape(50))
                    .clickable(enabled = busy == null, onClick = action).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
    Column(Modifier.fillMaxWidth().background(c.panel)) {
        // While AI works, the line along the top moves; otherwise it is a hairline.
        if (busy != null) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(1.dp), color = c.text2, trackColor = c.line)
        else androidx.compose.material3.HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (onUndo != null) chip(t("Undo"), false) { onUndo() }()
            if (written.isNotBlank()) {
                if (improving) for ((how, label) in AI_REWRITES) chip(if (busy == how) "$label…" else label, false) { run(how) { rewrite(how, null) } }()
                chip(t("Write anew"), anew) { anew = !anew; problem = null }()
            } else if (reply) {
                chip(if (busy == "write") t("Drafting…") else t("Draft a reply"), false) { run("write") { write(said.trim()) } }()
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 0.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            // A plain field, as tall as its words, rather than Material's 56 dp one.
            androidx.compose.foundation.text.BasicTextField(
                value = said, onValueChange = { said = it.take(if (improving || reply) 1000 else 2000) }, maxLines = 3,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 19.sp, color = c.text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { go() }),
                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                decorationBox = { field ->
                    Box {
                        if (said.isEmpty()) Text(
                            when {
                                improving -> t("Or say how: add a thank you")
                                reply -> t("What the reply should say (optional)")
                                else -> t("What should it say?")
                            },
                            color = c.text3, fontSize = 14.sp, lineHeight = 19.sp,
                        )
                        field()
                    }
                },
            )
            if (busy == "write" || busy == "said") CircularProgressIndicator(Modifier.padding(11.dp).size(18.dp), strokeWidth = 2.dp, color = c.text3)
            else androidx.compose.material3.IconButton(onClick = ::go, enabled = ready, modifier = Modifier.size(40.dp)) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.Send, if (improving) t("Apply") else t("Write it"), tint = if (ready) c.text else c.text3, modifier = Modifier.size(20.dp))
            }
            androidx.compose.material3.IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Close, t("Close AI help"), tint = c.text3, modifier = Modifier.size(20.dp))
            }
        }
        // A problem is said here; otherwise, quietly, where the text goes and how much is left.
        Text(
            // The day's allowance is of requests to the AI service, not of words; it is mentioned once it runs low.
            problem ?: (t("Sent to this server's AI service") + (remaining?.takeIf { it <= 10 }?.let { tn(it, " · {n} request left today", " · {n} requests left today") } ?: "")),
            color = if (problem != null) c.important else c.text3, fontSize = 11.sp, lineHeight = 13.sp,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
        )
    }
}
