package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.keyboard.BarSwipe
import com.rheerkens.androidkeyboard.keyboard.barSwipe
import com.rheerkens.androidkeyboard.ui.SlimIcons
import com.rheerkens.androidkeyboard.voice.VoiceState

/**
 * Shared entry point in the compact bar and the expanded keyboard's top row: the microphone, and
 * three small dots beside it that open a menu ([moreLabel]). Holding the microphone opens the
 * same menu.
 */
@Composable
fun VoiceEntryButton(state: VoiceState, actions: KeyboardActions, onTap: () -> Unit, onMore: () -> Unit,
    moreLabel: String) {
    val c = LocalKeyboardColors.current
    val permission = state == VoiceState.NoPermission
    val status = stringResource(when (state) {
        VoiceState.NoPermission -> R.string.voice_panel_mic_needed
        VoiceState.NoModel -> R.string.voice_entry_no_model
        else -> R.string.voice_entry_ready
    })
    Row(Modifier.fillMaxHeight()) {
        PressTarget(stringResource(R.string.voice_entry), Modifier.width(40.dp).fillMaxHeight().semantics {
            stateDescription = status
        }, onDown = actions::onKeyDown,
            onTap = onTap, onLongPress = onMore, longPressLabel = moreLabel) { pressed ->
            Icon(SlimIcons.Mic, null, tint = when {
                pressed -> c.enter
                permission -> c.muted
                state == VoiceState.NoModel -> c.amber
                else -> c.keyText
            }, modifier = Modifier.padding(start = 12.dp).size(22.dp))
        }
        // Dots look like a menu button, so they are one: a tap opens what holding the microphone opens.
        PressTarget(moreLabel, Modifier.width(48.dp).fillMaxHeight(), onDown = actions::onKeyDown, onTap = onMore) { pressed ->
            MenuDots(if (pressed) c.enter else c.muted, Modifier)
        }
    }
}

/** A vertical "more" mark: three 3 dp dots. */
@Composable
internal fun MenuDots(color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { Box(Modifier.size(3.dp).background(color, CircleShape)) }
    }
}
/** Vertical size gestures yield immediately to horizontal scrolling, and never steal Backspace. */
@Composable
internal fun Modifier.keyboardBarSwipe(minimized: Boolean, onToggle: () -> Unit): Modifier {
    val toggle by rememberUpdatedState(onToggle)
    return pointerInput(minimized) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (minimized && down.position.x >= size.width - 72.dp.toPx()) return@awaitEachGesture
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    ?: break
                val delta = change.position - down.position
                val held = change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                when (barSwipe(delta.x, delta.y, minimized, 24.dp.toPx(), held,
                    horizontalSlop = viewConfiguration.touchSlop)) {
                    BarSwipe.TOGGLE -> {
                        change.consume()
                        toggle()
                        break
                    }
                    BarSwipe.IGNORE -> break
                    BarSwipe.PENDING -> if (!change.pressed) break
                }
            }
        }
    }
}
