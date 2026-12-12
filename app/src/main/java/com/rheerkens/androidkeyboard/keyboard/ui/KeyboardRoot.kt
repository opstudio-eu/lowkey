package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import com.rheerkens.androidkeyboard.clipboard.ClipboardContent
import com.rheerkens.androidkeyboard.keyboard.KeyboardLayout
import com.rheerkens.androidkeyboard.keyboard.KeyboardState
import com.rheerkens.androidkeyboard.keyboard.KEYBOARD_GRIP_SPACE_DP
import com.rheerkens.androidkeyboard.models.ModelStoreState
import com.rheerkens.androidkeyboard.settings.InputMode
import com.rheerkens.androidkeyboard.ui.SlimIcons
import com.rheerkens.androidkeyboard.voice.VoiceState
import com.rheerkens.androidkeyboard.voice.ui.ModelPicker
import com.rheerkens.androidkeyboard.voice.ui.VoiceRow

/** Everything the keyboard UI renders. Produced by the input method service. */
data class KeyboardUiState(
    val mode: InputMode,
    val keyboard: KeyboardState,
    val layout: KeyboardLayout,
    val strip: StripState,
    val voice: VoiceState,
    val models: ModelStoreState,
    val pickerOpen: Boolean,
    val enterKind: EnterKind,
    val rowHeightDp: Int,
    /** The palette to draw with: the standard one for the app theme, or the custom one. */
    val colors: KeyboardColors,
    /** The custom theme's background image, decoded; null for none or when it could not be loaded. */
    val background: KeyboardBackgroundImage? = null,
    /** Show only the slim bar (keys mode, minimized by the user). */
    val minimized: Boolean = false,
    val showExpandHint: Boolean = false,
    /** Recent clips and screenshots, newest first: the slim bar, and the strip when no word is typed. */
    val clipHistory: List<ClipChip> = emptyList(),
    val shortcutClip: ShortcutClipChoice? = null,
    /** Changes each time the keyboard opens; the clip row then scrolls back to the newest item. */
    val inputSession: Int = 0,
    /** What the minimized bar's Backspace fan offers in this editor. */
    val fan: FanSpec = FanSpec(action = null, newLine = false),
    /** What a Backspace slide into the editor points at; null when not aiming. */
    val wordAim: WordAim? = null,
    val placement: com.rheerkens.androidkeyboard.keyboard.KeyboardPlacement = com.rheerkens.androidkeyboard.keyboard.KeyboardPlacement(rowHeight = rowHeightDp.toFloat()),
    val profile: com.rheerkens.androidkeyboard.keyboard.PlacementProfile = com.rheerkens.androidkeyboard.keyboard.PlacementProfile.COMPACT_PORTRAIT,
    val viewportWidthDp: Float = 360f,
    val viewportHeightDp: Float = 700f,
    val resizeOnOpen: Boolean = false,
    val toolsOpen: Boolean = false,
    /** The size to return to when quick settings close. */
    val toolsReturnToMinimized: Boolean = false,
    val splitGapDp: Float = 0f,
    val contentWidthDp: Float = 360f,
    val numberRow: Boolean = false,
    /** Whether the pointing stick, the red dot on G's corner, is on (Settings › Pointing stick). */
    val pointingStick: Boolean = true,
    /** How far a slide from the pointing stick moves the cursor: a multiple of the slowest speed. */
    val stickSpeed: Float = 2f,
    val emojiOpen: Boolean = false,
    /**
     * Keyboard below this panel, in dp: the drag handle of a floating keyboard. The emoji panel's
     * corner tab reaches down over it to the keyboard's edge.
     */
    val belowPanelDp: Float = 0f,
    val emojiCatalog: com.rheerkens.androidkeyboard.keyboard.EmojiCatalog? = null,
    /** Searching emoji: the letter keys type into this search instead of the editor. */
    val emojiSearch: EmojiSearchState? = null,
    val recentEmoji: List<String> = emptyList(),
    /** The enabled, installed keyboards in globe order, offered by holding the emoji key. */
    val keyboards: List<com.rheerkens.androidkeyboard.keyboard.TypingKeyboard> = emptyList(),
    /** ✨ and the AI cards above the strip (Settings › Experimental). */
    val ai: AiUi = AiUi(),
    val canRecoverDictation: Boolean = false,
) {
    /** Keep panel height stable when switching to the existing four-row symbol layouts. */
    val keyRows: Int get() = if (numberRow) 5 else 4
}

/**
 * The microphone stays on the left in both keyboard forms. During dictation its slot becomes
 * Cancel, with Stop and insert at the right. The model picker expands above that voice row.
 */
@Composable
internal fun KeyboardContent(
    state: KeyboardUiState,
    clock: () -> Long,
    actions: KeyboardActions,
    /** False when the placement frame already paints the background (and any image) behind it. */
    drawBackground: Boolean = true,
) {
    val colors = state.colors
    val text = LocalKeyboardTextMetrics.current
    val minimizeLabel = stringResource(R.string.ime_keyboard_minimize)
    val languageMenu = remember { LanguageMenuState() }
    val strip = state.strip
    val reviewTexts = if (state.mode != InputMode.KEYS || state.minimized || state.emojiOpen || state.toolsOpen ||
        state.shortcutClip != null || state.canRecoverDictation || !strip.enabled || strip.note != null ||
        strip.addPrompt != null || strip.showsClipHistory(state.clipHistory.isNotEmpty())) emptyList()
    else if (strip.typingWord) strip.slots.mapNotNull { it?.takeIf { s -> s.emojiName == null }?.text }
    else listOfNotNull((strip.clipboard as? ClipboardContent.Text)?.takeUnless { it.sensitive }?.text)
    var reviewing by remember(state.inputSession, reviewTexts) { mutableStateOf(false) }
    // A new editor, another panel or a changed keyboard closes the emoji key's language menu.
    LaunchedEffect(state.inputSession, state.mode, state.minimized, state.toolsOpen, state.emojiOpen,
        state.keyboard.keyboard, state.keyboard.layer, state.keyboards, state.pickerOpen, state.shortcutClip != null) {
        languageMenu.close()
    }
    val more = { actions.onDismissExpandHint(); languageMenu.close(); actions.onOpenTools() }
    // Holding the microphone toggles the tools panel, so TalkBack names the direction.
    val moreLabel = if (state.toolsOpen) stringResource(R.string.ime_tools_close) else stringResource(R.string.ime_tools_open)
    val talk = {
        actions.onDismissExpandHint()
        if (state.voice == VoiceState.NoPermission) actions.onOpenSetup() else actions.onToggleMode()
    }
    CompositionLocalProvider(LocalKeyboardColors provides colors, LocalWordAim provides state.wordAim) {
        Box(Modifier.onGloballyPositioned { languageMenu.host = it }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (drawBackground) Modifier.keyboardBackground(colors, state.background) else Modifier)
                    // While the language menu waits for a tap, only the menu is reachable with TalkBack.
                    .then(if (languageMenu.open?.sticky == true) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider)) {
                    // A ready image or a failure floats over the app just above the keyboard.
                    if (!state.minimized && state.ai.available) {
                        AiOverlay(state.ai, state.contentWidthDp, state.viewportHeightDp, actions)
                    }
                }
                if (state.minimized) {
                    MinimizedBar(state, actions, talk, more, moreLabel, showHint = state.showExpandHint)
                } else if (reviewing && reviewTexts.isNotEmpty()) {
                    StripTextReview(reviewTexts,
                        (text.stripControls + KEYBOARD_GRIP_SPACE_DP + state.keyRows * state.rowHeightDp + 4).dp) {
                        reviewing = false
                    }
                } else if (state.mode == InputMode.KEYS) {
                    Box(Modifier.fillMaxWidth().height((text.stripControls + KEYBOARD_GRIP_SPACE_DP).dp)
                        .keyboardBarSwipe(minimized = false) { actions.onSetMinimized(true) }
                        .semantics {
                            customActions = listOf(CustomAccessibilityAction(minimizeLabel) {
                                actions.onSetMinimized(true); true
                            })
                        }) {
                        val search = state.emojiSearch.takeIf { state.emojiOpen && !state.toolsOpen }
                        if (state.shortcutClip != null) {
                            ShortcutClipBar(state.shortcutClip, actions,
                                Modifier.fillMaxSize().padding(top = KEYBOARD_GRIP_SPACE_DP.dp))
                        } else if (search != null) {
                            EmojiSearchBar(search.query, actions,
                                Modifier.fillMaxSize().padding(top = KEYBOARD_GRIP_SPACE_DP.dp))
                        } else Row(Modifier.fillMaxSize().padding(top = KEYBOARD_GRIP_SPACE_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                            VoiceEntryButton(state.voice, actions, talk, more, moreLabel)
                            if (state.canRecoverDictation) {
                                RecoverDictationButton(actions, Modifier.weight(1f).fillMaxHeight())
                            } else SuggestionStrip(strip, state.clipHistory, state.inputSession, actions,
                                undoClear = state.fan.undoClear,
                                allowClipHint = !state.toolsOpen && !state.emojiOpen && state.ai.ready == null && state.ai.failure == null,
                                onReviewText = if (reviewTexts.isEmpty()) null else ({
                                    languageMenu.close()
                                    reviewing = true
                                }))
                            if (state.ai.available) {
                                AiButton(state.ai.tasks.size, actions)
                                // In line with the cards' buttons above it, not on the screen's edge.
                                Spacer(Modifier.width(2.dp))
                            }
                        }
                        KeyboardBarGrip()
                    }
                    if (state.toolsOpen) {
                        KeyboardTools(state, actions)
                    } else if (state.emojiOpen && state.emojiSearch != null) {
                        // The results take one row's worth of height from the keys, so the keyboard keeps its size.
                        val rows = state.keyRows
                        val keyRowHeight = state.rowHeightDp - (EMOJI_RESULTS_DP + rows - 1) / rows
                        EmojiSearchResults(state.emojiSearch, state.emojiCatalog, state.recentEmoji, actions)
                        CompositionLocalProvider(LocalBackspaceSlider provides false) {
                            KeysPanel(state.layout, state.keyboard, keyRowHeight, EnterKind.DONE, actions, state.splitGapDp, rows,
                                state.keyboards, languageMenu, pointingStick = false, stickSpeed = state.stickSpeed)
                        }
                        // Whole dp per row can take a little more than the results need; give that back here.
                        Spacer(Modifier.height(((state.rowHeightDp - keyRowHeight) * rows - EMOJI_RESULTS_DP).dp))
                    } else if (state.emojiOpen) {
                        EmojiPanel(state.emojiCatalog, state.recentEmoji,
                            (state.keyRows * state.rowHeightDp + 4).dp, state.belowPanelDp.dp, actions)
                    } else {
                        KeysPanel(state.layout, state.keyboard, state.rowHeightDp, state.enterKind, actions, state.splitGapDp, state.keyRows,
                            state.keyboards, languageMenu, state.pointingStick, state.stickSpeed)
                    }
                } else {
                    if (state.pickerOpen) {
                        val keysHeight = text.stripControls + KEYBOARD_GRIP_SPACE_DP + state.keyRows * state.rowHeightDp + 4
                        ModelPicker(state.models, (keysHeight - text.voiceControls).coerceAtLeast(1).dp, actions)
                    }
                    Row(Modifier.fillMaxWidth().height(text.voiceControls.dp), verticalAlignment = Alignment.CenterVertically) {
                        VoiceRow(state.voice, state.models, state.pickerOpen, clock, actions,
                            widthDp = state.contentWidthDp, fan = state.fan, onMore = more,
                            moreLabel = moreLabel, canRecoverDictation = state.canRecoverDictation)
                    }
                }
            }
            LanguageMenuOverlay(languageMenu, actions)
        }
    }
}

/** Replaces, rather than covers, the active keys. Previewing never calls the editor. */
@Composable
private fun StripTextReview(texts: List<String>, height: Dp, close: () -> Unit) {
    val colors = LocalKeyboardColors.current
    val title = stringResource(R.string.ime_full_text)
    // Measure one bounded page at a time for very large system clipboard items.
    val groups = remember(texts) { texts.map(::previewTextPages) }
    Column(Modifier.fillMaxWidth().height(height).background(colors.popup).semantics { paneTitle = title }) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = colors.keyText, fontSize = 16.sp)
            StripIconButton(SlimIcons.Close, stringResource(R.string.ime_close_text_preview), onTap = close)
        }
        HorizontalDivider(color = colors.popupBorder)
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            groups.forEachIndexed { index, pages ->
                if (index > 0) item { HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.popupBorder) }
                itemsIndexed(pages) { page, value ->
                    Text(value, Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                        .padding(top = if (page == 0) 8.dp else 0.dp, bottom = if (page == pages.lastIndex) 8.dp else 0.dp),
                        color = colors.keyText, fontSize = 16.sp)
                }
            }
        }
    }
}

/**
 * Two fixed controls: microphone and Backspace. Swipe up or use quick settings to expand.
 */
@Composable
private fun MinimizedBar(state: KeyboardUiState, actions: KeyboardActions, talk: () -> Unit,
    more: () -> Unit, moreLabel: String, showHint: Boolean) {
    val c = LocalKeyboardColors.current
    val barHeight = LocalKeyboardTextMetrics.current.minimizedControls
    val showKeyboardLabel = stringResource(R.string.ime_keyboard_show)
    Box(Modifier.fillMaxWidth().height((barHeight + KEYBOARD_GRIP_SPACE_DP).dp)
        .keyboardBarSwipe(minimized = true) { actions.onSetMinimized(false) }
        .semantics {
            customActions = listOf(CustomAccessibilityAction(showKeyboardLabel) {
                actions.onSetMinimized(false); true
            })
        }) {
        val content = Modifier.fillMaxSize().padding(top = KEYBOARD_GRIP_SPACE_DP.dp)
        if (state.shortcutClip != null) ShortcutClipBar(state.shortcutClip, actions, content)
        else Row(content, verticalAlignment = Alignment.CenterVertically) {
            VoiceEntryButton(state.voice, actions, talk, more, moreLabel)
            val note = state.strip.note
            if (state.canRecoverDictation) {
                RecoverDictationButton(actions, Modifier.weight(1f).fillMaxHeight())
            } else if (note != null) {
                Text(note.text, color = if (note.warn) c.amber else c.muted,
                    fontSize = 13.sp, maxLines = if (barHeight > 48) 2 else 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                        .semantics {
                            if (state.voice !is VoiceState.Listening) liveRegion = LiveRegionMode.Polite
                        })
            } else {
                ClipHistoryRow(state.clipHistory, state.inputSession, actions,
                    Modifier.weight(1f).height(barHeight.dp), chipHeight = (barHeight - 12).dp,
                    allowHint = !showHint)
            }
            BackspaceKey(actions, Modifier.padding(end = 6.dp).size(width = 56.dp, height = 48.dp),
                sliderInPopup = true, fan = state.fan)
        }
        KeyboardBarGrip()
        if (showHint) {
            AbovePopup {
                val hint = stringResource(R.string.ime_keyboard_swipe_show)
                PressTarget(hint, onTap = { actions.onSetMinimized(false) }) { pressed ->
                    Text(hint, color = c.keyText, fontSize = 13.sp,
                        modifier = Modifier.background(if (pressed) c.keyPressed else c.popup, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp))
                }
            }
        }
    }
}

@Composable
internal fun RecoverDictationButton(actions: KeyboardActions, modifier: Modifier) {
    val colors = LocalKeyboardColors.current
    Row(modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        PressTarget(stringResource(R.string.ime_dictation_insert_spoken), Modifier.weight(1f).fillMaxHeight(),
            onTap = actions::onRecoverDictation) { pressed ->
            Box(Modifier.fillMaxSize().background(if (pressed) colors.keyPressed else colors.popup),
                contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.ime_dictation_insert), color = colors.keyText, fontSize = 14.sp,
                    maxLines = if (LocalKeyboardTextMetrics.current.minimumRow > 32f) 2 else 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        StripIconButton(com.rheerkens.androidkeyboard.ui.SlimIcons.Close, stringResource(R.string.ime_dictation_discard),
            onTap = actions::onDismissRecoveredDictation)
    }
}

@Composable
private fun BoxScope.KeyboardBarGrip() {
    Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).size(32.dp, 3.dp)
        .background(LocalKeyboardColors.current.toggleVoiceRing, RoundedCornerShape(2.dp)))
}
