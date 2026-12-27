package email.dakiya.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.ui.theme.Dk

// The quiet form the app's editors share: an icon at the left of each line, words without boxes, thin lines between groups.

/** Where a form line's content starts, past its icon. */
val FORM_INDENT = 64.dp

/** A thin line between a form's groups. */
@Composable
fun FormDivider() = HorizontalDivider(color = Dk.colors.line, modifier = Modifier.padding(start = FORM_INDENT))

/** A line of a form: its icon at the left (or none, continuing the line above), its content beside it. */
@Composable
fun FormLine(icon: ImageVector?, top: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 20.dp), verticalAlignment = if (top) Alignment.Top else Alignment.CenterVertically) {
        Box(Modifier.width(FORM_INDENT).padding(top = if (top) 16.dp else 0.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = Dk.colors.text3, modifier = Modifier.size(22.dp))
        }
        Row(Modifier.weight(1f).padding(vertical = if (top) 14.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/** A text field without a box: the words alone, with a quiet hint while empty. */
@Composable
fun PlainField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, fontSize: TextUnit = 15.sp,
    singleLine: Boolean = false, minLines: Int = 1, caps: KeyboardCapitalization = KeyboardCapitalization.None, keyboard: KeyboardType = KeyboardType.Text,
) {
    val c = Dk.colors
    BasicTextField(
        value, onChange, modifier = modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        textStyle = TextStyle(color = c.text, fontSize = fontSize),
        cursorBrush = SolidColor(c.text),
        keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = c.text3, fontSize = fontSize); inner() } },
    )
}
