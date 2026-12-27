package email.dakiya.android.ui.message

import email.dakiya.android.ui.DkMenu
import email.dakiya.android.ui.DkMenuItem
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.ui.theme.Dk
import java.util.Locale
import email.dakiya.android.i18n.t

/** Languages offered to translate into, by their English names, as the service is asked for them; the web offers the same. */
val LANGUAGES = listOf(
    t("Arabic"), t("Bengali"), t("Chinese (Simplified)"), t("Chinese (Traditional)"), t("Dutch"), t("English"), t("French"), t("German"), t("Greek"), t("Gujarati"), t("Hebrew"), t("Hindi"),
    t("Indonesian"), t("Italian"), t("Japanese"), t("Korean"), t("Persian"), t("Polish"), t("Portuguese"), t("Punjabi"), t("Russian"), t("Spanish"), t("Swedish"), t("Tagalog"), t("Tamil"),
    t("Thai"), t("Turkish"), t("Ukrainian"), t("Urdu"), t("Vietnamese"),
)

/** The reader's language, by its English name, from the phone's: what summaries are written in and mail is translated into. */
fun readerLanguage(locale: Locale = Locale.getDefault()): String = when {
    locale.language == "zh" -> if (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) t("Chinese (Traditional)") else t("Chinese (Simplified)")
    else -> locale.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && it != locale.language } ?: t("English")
}

/** What AI help gave for the open message, or is still working on: a summary of its conversation, or it translated. */
data class AiResult(
    val translation: Boolean,
    val language: String,
    val busy: Boolean = true,
    /** Above the answer: who wrote it and that it should be checked, or what went wrong. */
    val note: String = "",
    val subject: String? = null,
    val text: String? = null,
)

/** The answer, in a quiet box above the message, short enough to leave the message in view; a translation's language can be changed. */
@Composable
fun AiPanel(result: AiResult, onLanguage: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = Dk.colors
    var choosing by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().border(1.dp, c.line, RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result.busy) CircularProgressIndicator(Modifier.size(12.dp), color = c.text3, strokeWidth = 1.5.dp)
            Text(
                if (result.busy) (if (result.translation) t("Translating into {language}", "language" to result.language) else t("Summarising")) else result.note,
                color = c.text3, fontSize = 12.sp, lineHeight = 15.sp, modifier = Modifier.weight(1f),
            )
            if (result.translation) Box {
                TextButton(enabled = !result.busy, onClick = { choosing = true }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.heightIn(min = 32.dp)) {
                    Text(result.language, color = c.text2, fontSize = 12.sp)
                    Icon(Icons.Filled.ArrowDropDown, t("Translate into"), tint = c.text2, modifier = Modifier.size(16.dp))
                }
                DkMenu(expanded = choosing, onDismissRequest = { choosing = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                    (listOf(readerLanguage()) + LANGUAGES).distinct().forEach { language ->
                        DkMenuItem(language, checked = language == result.language, onClick = { choosing = false; if (language != result.language) onLanguage(language) })
                    }
                }
            }
            if (!result.busy) TextButton(onClick = onClose, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.heightIn(min = 32.dp)) { Text(t("Close"), color = c.text2, fontSize = 12.sp) }
        }
        if (result.subject != null || result.text != null) {
            SelectionContainer {
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(end = 8.dp)) {
                    result.subject?.let { Text(it, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 2.dp)) }
                    result.text?.let { Text(it, color = c.text, fontSize = 14.sp, lineHeight = 19.sp) }
                }
            }
        }
    }
}
