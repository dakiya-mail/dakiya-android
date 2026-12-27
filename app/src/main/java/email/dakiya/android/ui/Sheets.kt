package email.dakiya.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Keeps a bottom sheet below the status bar when it opens to the screen's full height. The sheet is drawn in a window
 * of its own that is not told the bar is there, so its title went under the clock; the bar's height is read here, where
 * the sheet is called, in the screen's own window. A shorter sheet is not moved.
 */
@Composable
fun sheetBelowStatusBar(): Modifier = Modifier.padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
