package com.rheerkens.androidkeyboard.voice.ui

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.keyboard.ui.KeyboardActions
import com.rheerkens.androidkeyboard.keyboard.ui.LocalKeyboardColors
import com.rheerkens.androidkeyboard.keyboard.ui.PressTarget
import com.rheerkens.androidkeyboard.keyboard.ui.RecoverDictationButton
import com.rheerkens.androidkeyboard.keyboard.ui.VoiceEntryButton
import com.rheerkens.androidkeyboard.keyboard.ui.BackspaceKey
import com.rheerkens.androidkeyboard.keyboard.ui.FanSpec
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.disabled
import com.rheerkens.androidkeyboard.models.ModelStoreState
import com.rheerkens.androidkeyboard.ui.SlimIcons
import com.rheerkens.androidkeyboard.voice.VoiceNotes
import com.rheerkens.androidkeyboard.voice.VoiceOutcome
import com.rheerkens.androidkeyboard.voice.VoiceState
import kotlinx.coroutines.delay

/**
 * The same left-hand microphone as both keyboard forms, replaced by Cancel while recording.
 * Status doubles as the model picker entry; Stop and insert stays at the far right.
 */
@Composable
fun RowScope.VoiceRow(
    state: VoiceState,
    models: ModelStoreState,
    pickerOpen: Boolean,
    clock: () -> Long,
    actions: KeyboardActions,
    widthDp: Float = 360f,
    fan: FanSpec = FanSpec(action = null, newLine = false),
    onMore: () -> Unit = actions::onOpenVoicePicker,
    moreLabel: String = stringResource(R.string.voice_panel_change_model),
    canRecoverDictation: Boolean = false,
) {
    val c = LocalKeyboardColors.current
    val recording = state is VoiceState.Listening || state is VoiceState.Finalizing
    if (recording) {
        PressTarget(stringResource(R.string.voice_panel_cancel), Modifier.width(58.dp).fillMaxHeight(),
            onDown = actions::onKeyDown, onTap = actions::onToggleMode) { pressed ->
            Box(Modifier.size(48.dp, 36.dp),
                contentAlignment = Alignment.Center) {
                Icon(SlimIcons.Close, null, tint = if (pressed) c.enter else c.keyText, modifier = Modifier.size(22.dp))
            }
        }
    } else {
        VoiceEntryButton(state, actions,
            onTap = if (state == VoiceState.NoPermission) actions::onOpenSetup else actions::onTapToTalk,
            onMore = onMore, moreLabel = moreLabel)
    }
    val modelName = models.activeModel?.name ?: stringResource(R.string.voice_panel_model)
    val modelDescription = stringResource(R.string.voice_panel_model_desc, modelName)
    // Keep recording state readable on demand without broadcasting it into the microphone.
    // Backlog is visual only, so jitter around the threshold does not cause repeated speech.
    val announcement = when (state) {
        is VoiceState.Listening -> if (state.loading) stringResource(R.string.voice_panel_loading)
            else stringResource(R.string.voice_panel_listening)
        is VoiceState.Finalizing -> stringResource(R.string.voice_panel_finalizing)
        is VoiceState.Idle -> state.last?.let { VoiceNotes.outcome(LocalResources.current, it) }
        VoiceState.NoModel -> stringResource(R.string.voice_panel_model)
        VoiceState.NoPermission -> stringResource(R.string.voice_panel_mic_needed)
    }
    if (canRecoverDictation) RecoverDictationButton(actions, Modifier.weight(1f).fillMaxHeight())
    else Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics {
                contentDescription = modelDescription
                if (announcement != null) stateDescription = announcement
                if (state !is VoiceState.Listening && announcement != null) liveRegion = LiveRegionMode.Polite
            }
            .clickable(interactionSource = null, indication = null,
                onClickLabel = if (pickerOpen) stringResource(R.string.voice_panel_close_picker) else stringResource(R.string.voice_panel_change_model),
                onClick = actions::onTogglePicker),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            // The visual timer, meter and backlog count must not announce on every tick.
            Modifier.padding(horizontal = 6.dp).clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                is VoiceState.Listening -> {
                    VoiceLevelMeter(state.level, c.green)
                    if (state.loading) {
                        CircularProgressIndicator(Modifier.size(14.dp), color = c.muted, trackColor = c.busy, strokeWidth = 2.dp)
                        Text(stringResource(R.string.voice_panel_loading), color = c.muted, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    } else {
                        ElapsedTime(state.startedAtMs, state.sessionId, clock)
                        if (widthDp >= 412f) {
                            Text(if (state.backlogSeconds >= 2f) stringResource(R.string.voice_panel_catching_up) else modelName,
                                color = c.muted, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is VoiceState.Finalizing -> {
                    CircularProgressIndicator(Modifier.size(16.dp), color = c.green, trackColor = c.busy, strokeWidth = 2.dp)
                    if (state.backlogSeconds >= 1f) {
                        Text(stringResource(R.string.voice_panel_backlog, state.backlogSeconds.toInt()), color = c.muted, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
                is VoiceState.Idle -> if (state.last != null) VoiceOutcomeNote(state.last) else
                    Text(modelName, color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                VoiceState.NoModel -> Text(stringResource(R.string.voice_panel_model), color = c.amber, fontSize = 13.sp)
                VoiceState.NoPermission -> Text(stringResource(R.string.voice_panel_mic_needed), color = c.amber,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    when (state) {
        is VoiceState.Listening ->
            AcceptButton(stringResource(R.string.voice_panel_stop), onTap = actions::onStop)
        is VoiceState.Finalizing ->
            AcceptButton(stringResource(R.string.voice_panel_finalizing), onTap = null)
        else -> BackspaceKey(actions, Modifier.width(58.dp).fillMaxHeight(), sliderInPopup = true, fan = fan)
    }
    Spacer(Modifier.width(4.dp))
}

/** Keep the last dictation outcome visible until the next dictation or mode change. */
@Composable
private fun VoiceOutcomeNote(outcome: VoiceOutcome) {
    val c = LocalKeyboardColors.current
    val warn = outcome is VoiceOutcome.Cancelled || outcome is VoiceOutcome.Notice
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (outcome is VoiceOutcome.Inserted) {
            Icon(SlimIcons.Check, null, tint = c.green, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        // Preserve the user's font scale. In a narrow row the full outcome can scroll,
        // while the parent still exposes the complete message to screen readers.
        key(outcome) {
            BasicText(
                VoiceNotes.outcome(LocalResources.current, outcome),
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = TextStyle(color = if (warn) c.amber else c.muted, fontSize = 13.sp),
            )
        }
    }
}

@Composable
private fun ElapsedTime(startedAtMs: Long, sessionId: Long, clock: () -> Long) {
    var now by remember(sessionId) { mutableLongStateOf(clock()) }
    LaunchedEffect(sessionId) {
        while (true) {
            now = clock()
            delay(250)
        }
    }
    Text(VoiceNotes.elapsed(now - startedAtMs), color = LocalKeyboardColors.current.chipText, fontSize = 14.sp, maxLines = 1)
}

@Composable
internal fun VoiceLevelMeter(level: Float, color: Color) {
    val factors = remember { floatArrayOf(0.55f, 0.9f, 1f, 0.75f, 0.5f) }
    Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        factors.forEach { f ->
            val h by animateDpAsState((4 + 16 * level * f).dp, tween(180), label = "bar")
            Box(Modifier.width(3.dp).height(h).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun AcceptButton(
    description: String,
    onTap: (() -> Unit)?,
) {
    val c = LocalKeyboardColors.current
    PressTarget(description, Modifier.fillMaxHeight().width(58.dp)
        .then(if (onTap == null) Modifier.semantics { disabled() } else Modifier), onTap = onTap) { pressed ->
        Icon(SlimIcons.Check, null, tint = when {
            onTap == null -> c.muted
            pressed -> c.enter
            else -> c.keyText
        }, modifier = Modifier.size(22.dp))
    }
}
