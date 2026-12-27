package email.dakiya.android.ui.list

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.data.SwipeAction
import email.dakiya.android.ui.theme.Dk
import kotlin.math.abs
import kotlin.math.roundToInt

/** Which way a touch on a row turned out to go. */
enum class SwipeDirection { Sideways, UpDown }

/** What letting go of a swiped row does. */
enum class SwipeOutcome { Archive, Delete }

/**
 * The rules that keep a row from being archived or deleted by accident:
 *  - a touch becomes a swipe only once it has moved clearly sideways: past the touch slop, and at least twice as far
 *    across as up or down. Anything else is the list scrolling;
 *  - letting go acts only once the row is past half its width. How fast the finger was moving never decides it, so
 *    a quick, slanted scroll can never archive a message.
 */
object SwipeRules {
    const val THRESHOLD = 0.5f

    /** Null while it is too early to tell. */
    fun direction(dx: Float, dy: Float, slop: Float): SwipeDirection? = when {
        abs(dy) > slop && abs(dy) * 2 >= abs(dx) -> SwipeDirection.UpDown
        abs(dx) > slop && abs(dx) > abs(dy) * 2 -> SwipeDirection.Sideways
        abs(dx) > slop * 3 || abs(dy) > slop * 3 -> SwipeDirection.UpDown
        else -> null
    }

    /** Past this, letting go acts. */
    fun armed(offset: Float, width: Int): Boolean = width > 0 && abs(offset) >= width * THRESHOLD

    fun outcome(offset: Float, width: Int): SwipeOutcome? = when {
        !armed(offset, width) -> null
        offset > 0 -> SwipeOutcome.Archive
        else -> SwipeOutcome.Delete
    }
}

/**
 * A row that can be swiped right to archive and left to delete, under [SwipeRules]. The phone gives a short buzz
 * the moment the row is far enough to act, and the action's mark lights up; back short of it, nothing happens.
 */
@Composable
fun SwipeRow(right: SwipeAction, left: SwipeAction, onAct: (SwipeAction) -> Unit, content: @Composable () -> Unit) {
    val c = Dk.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    var armed by remember { mutableStateOf(false) }
    val act by rememberUpdatedState(onAct)
    val rightAction by rememberUpdatedState(right)
    val leftAction by rememberUpdatedState(left)
    // A direction set to do nothing does not move at all.
    fun allowed(offset: Float) = if (offset > 0) rightAction != SwipeAction.Nothing else leftAction != SwipeAction.Nothing

    Box(
        Modifier
            .onSizeChanged { width = it.width }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var dx = 0f
                    var dy = 0f
                    // First, which way it is going; the list keeps every touch that is not clearly sideways.
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!change.pressed || change.isConsumed) return@awaitEachGesture
                        val move = change.positionChange()
                        dx += move.x
                        dy += move.y
                        when (SwipeRules.direction(dx, dy, slop)) {
                            SwipeDirection.UpDown -> return@awaitEachGesture
                            SwipeDirection.Sideways -> { change.consume(); break }
                            null -> {}
                        }
                    }
                    // Then the row follows the finger.
                    var position = offset.value
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        position += change.positionChange().x
                        if (!allowed(position)) position = 0f
                        change.consume()
                        val now = SwipeRules.armed(position, width)
                        if (now != armed) {
                            armed = now
                            if (now) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        val at = position
                        scope.launch { offset.snapTo(at) }
                    }
                    val outcome = SwipeRules.outcome(position, width)
                    armed = false
                    scope.launch {
                        if (outcome == null) {
                            offset.animateTo(0f, tween(180))
                        } else {
                            offset.animateTo(if (outcome == SwipeOutcome.Archive) width.toFloat() else -width.toFloat(), tween(160))
                            // SwipeOutcome names the direction: right is the first, left the second.
                            act(if (outcome == SwipeOutcome.Archive) rightAction else leftAction)
                            // Undone, the row comes back in place.
                            offset.snapTo(0f)
                        }
                    }
                }
            },
    ) {
        val value = offset.value
        if (value != 0f) {
            val toEnd = value > 0
            val action = if (toEnd) right else left
            val lit = SwipeRules.armed(value, width)
            Row(
                Modifier.matchParentSize().background(if (lit) c.lineStrong else c.selected).padding(horizontal = 24.dp),
                horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(when (action) { SwipeAction.Archive -> Icons.Filled.Archive; SwipeAction.ReplyLater -> Icons.AutoMirrored.Filled.Reply; else -> Icons.Filled.Delete }, null, tint = if (lit) c.text else c.text3)
                Spacer(Modifier.width(8.dp))
                Text(action.label, color = if (lit) c.text else c.text3, fontSize = 13.sp)
            }
        }
        Box(Modifier.offset { IntOffset(value.roundToInt(), 0) }) { content() }
    }
}
