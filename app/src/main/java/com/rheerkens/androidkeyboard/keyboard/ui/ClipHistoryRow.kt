package com.rheerkens.androidkeyboard.keyboard.ui

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rheerkens.androidkeyboard.clipboard.ClipEntry
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Recent clips and screenshots, newest first, scrolling sideways. Used by the minimized bar and by
 * the full keyboard's strip while no word is being typed. Tap to paste, hold to preview, or use
 * the shared actions button, then choose a clip, to avoid holding or sliding.
 */
@Composable
fun ClipHistoryRow(clips: List<ClipChip>, session: Int, actions: KeyboardActions, modifier: Modifier, chipHeight: Dp) {
    val listState = rememberLazyListState()
    // A lazy list keeps its first visible item in place when items are inserted before it, which
    // would push a new clip off-screen to the left. Show the newest item whenever one arrives and
    // each time the keyboard opens.
    val newest = clips.firstOrNull()?.entry?.key
    var panel by remember(session) { mutableStateOf<ClipPanel?>(null) }
    var choosing by remember(session) { mutableStateOf(false) }
    var chooseFocusKey by remember(session) { mutableStateOf<String?>(null) }
    val opener = remember { ClipButtonFocus() }
    val first = remember { FocusRequester() }
    var restoreFocus by remember(session) { mutableStateOf(false) }
    fun close() { choosing = false; panel = null; restoreFocus = true }
    fun select(entry: ClipEntry, preview: Boolean = false) {
        choosing = false
        panel = ClipPanel(entry.key, preview)
    }
    val selected = panel?.let { current -> clips.firstOrNull { it.entry.key == current.key } }
    val active = choosing || selected != null
    val chooserTitle = stringResource(R.string.clip_choose_item)
    LaunchedEffect(newest, session) {
        if (clips.isNotEmpty() && !active) listState.scrollToItem(0)
    }
    LaunchedEffect(panel, selected?.entry?.key, restoreFocus) {
        if (panel != null && selected == null) close()
        else if (restoreFocus && !active && clips.isNotEmpty()) {
            opener.request()
            restoreFocus = false
        } else if (restoreFocus && clips.isEmpty()) restoreFocus = false
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (clips.isNotEmpty()) ClipActionButton(
            if (active) SlimIcons.Close else SlimIcons.More,
            stringResource(if (active) R.string.clip_close_actions else R.string.clip_actions),
            focus = opener,
            onFeedback = actions::onKeyDown,
        ) {
            if (active) close()
            else if (clips.size == 1) select(clips.first().entry)
            else {
                chooseFocusKey = clips.getOrNull(listState.firstVisibleItemIndex)?.entry?.key
                choosing = true
            }
        }
        if (selected != null) {
            val showingPreview = panel?.preview == true
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                ClipActionRow(selected, actions, showingPreview,
                    onPreview = { select(selected.entry, !showingPreview) },
                    onClose = ::close)
                if (showingPreview) AbovePopup { ClipPreview(selected.entry, editArmed = null, actions) }
            }
        } else {
            Column(Modifier.weight(1f).fillMaxHeight().then(
                if (choosing) Modifier.semantics { paneTitle = chooserTitle } else Modifier)) {
                if (choosing) Text(chooserTitle, color = LocalKeyboardColors.current.keyText,
                    fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp))
                LazyRow(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                items(clips, key = { it.entry.key }) { chip ->
                    val firstChoice = choosing && chip.entry.key == chooseFocusKey
                    HistoryChip(chip, if (choosing) (chipHeight - 8.dp).coerceAtLeast(26.dp) else chipHeight, actions, choosing,
                        modifier = if (firstChoice) Modifier.focusRequester(first) else Modifier,
                        onActions = { select(chip.entry) },
                        onPreview = { select(chip.entry, preview = true) })
                    if (firstChoice) LaunchedEffect(Unit) { first.requestFocus() }
                }
                }
            }
        }
    }
}

/** Keyboard selection stays in the IME window so the editor never loses input focus. */
@Composable
internal fun ShortcutClipBar(choice: ShortcutClipChoice, actions: KeyboardActions, modifier: Modifier) {
    val c = LocalKeyboardColors.current
    val entry = choice.entry
    val title = stringResource(R.string.clip_keyboard_position, choice.position, choice.count)
    val instructions = stringResource(R.string.clip_keyboard_controls)
    val (label, thumbnail) = when (entry) {
        is ClipEntry.Text -> entry.text.trim().replace(Regex("\\s+"), " ").take(120) to null
        is ClipEntry.Image -> stringResource(R.string.clip_choose_image) to entry.thumbnail
        is ClipEntry.Screenshot -> stringResource(R.string.clip_choose_screenshot) to entry.thumbnail
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ClipActionButton(SlimIcons.Close, stringResource(R.string.clip_close_actions),
            onFeedback = actions::onKeyDown, onTap = actions::closeShortcutClipboard)
        val shape = RoundedCornerShape(8.dp)
        Row(Modifier.weight(1f).fillMaxHeight().padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
            .background(c.key, shape).border(2.dp, c.enter, shape)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.clip_paste_action),
                onClick = actions::pasteShortcutClipboard)
            .semantics {
                contentDescription = "$title. $label. $instructions"
                liveRegion = LiveRegionMode.Polite
            }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (thumbnail != null) Thumbnail(thumbnail, 28.dp)
            Column(Modifier.weight(1f).padding(horizontal = 4.dp).clearAndSetSemantics {}) {
                Text(label, color = c.keyText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FittedKeyLabel("$title · $instructions", c.keyText, 11, androidx.compose.ui.text.font.FontWeight.Medium)
            }
        }
    }
}

private data class ClipPanel(val key: String, val preview: Boolean = false)

@Composable
private fun ClipActionRow(
    chip: ClipChip, actions: KeyboardActions, showingPreview: Boolean,
    onPreview: () -> Unit, onClose: () -> Unit,
) {
    val title = stringResource(R.string.clip_actions)
    val firstAction = remember(chip.entry.key) { ClipButtonFocus() }
    Row(Modifier.fillMaxWidth().semantics { paneTitle = title }, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            ClipActionButton(SlimIcons.Search, stringResource(
                if (showingPreview) R.string.clip_hide_preview else R.string.clip_show_preview),
                focus = firstAction, onFeedback = actions::onKeyDown, onTap = onPreview)
            if (chip.entry !is ClipEntry.Text) {
                ClipActionButton(SlimIcons.Edit, stringResource(R.string.clip_edit_image), onFeedback = actions::onKeyDown) {
                    onClose()
                    actions.onEditClip(chip.entry)
                }
            }
            if (chip.pasteable) {
                ClipActionButton(SlimIcons.Clipboard, stringResource(R.string.clip_paste_action), onFeedback = actions::onKeyDown) {
                    onClose()
                    actions.onPasteHistory(chip.entry)
                }
            }
        }
    }
    LaunchedEffect(firstAction) { withFrameNanos { }; firstAction.request() }
}

@Composable
private fun ClipActionButton(icon: ImageVector, label: String, focus: ClipButtonFocus? = null,
    onFeedback: () -> Unit, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    var focused by remember { mutableStateOf(false) }
    val activate = { onFeedback(); onTap() }
    val interaction = if (focus != null) Modifier else Modifier
        .clickable(role = Role.Button, onClick = activate)
        .semantics { contentDescription = label }
    Box(Modifier.size(width = 48.dp, height = 44.dp).then(interaction),
        contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(8.dp)
        Box(Modifier.size(36.dp).background(c.key, shape).then(
            if (focused) Modifier.border(2.dp, c.enter, shape) else Modifier),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.keyText, modifier = Modifier.size(20.dp))
        }
        if (focus != null) {
            // These two anchors need a real View so TalkBack can focus their native node. A
            // Compose FocusRequester only moves input focus, not the screen reader's focus.
            AndroidView(
                factory = { context ->
                    ImageButton(context).apply {
                        val radius = 8 * resources.displayMetrics.density
                        foreground = RippleDrawable(ColorStateList.valueOf(c.keyText.copy(alpha = .24f).toArgb()),
                            null, GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = radius })
                        background = null
                        isFocusable = true
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                        setOnFocusChangeListener { _, hasFocus -> focused = hasFocus }
                    }
                },
                update = { button ->
                    focus.view = button
                    button.contentDescription = label
                    button.setOnClickListener { activate() }
                },
                onRelease = { if (focus.view === it) focus.view = null },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private class ClipButtonFocus {
    var view: ImageButton? = null
    fun request() {
        val button = view ?: return
        if (!button.isAttachedToWindow) return
        val accessibility = button.context.getSystemService(AccessibilityManager::class.java)
        if (accessibility?.isTouchExplorationEnabled == true) {
            button.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        } else {
            button.requestFocus()
        }
    }
}

/** One line of text, or an image thumbnail. */
@Composable
private fun HistoryChip(
    chip: ClipChip, height: Dp, actions: KeyboardActions, choosing: Boolean,
    modifier: Modifier = Modifier,
    onActions: () -> Unit, onPreview: () -> Unit,
) {
    val c = LocalKeyboardColors.current
    val latest by rememberUpdatedState(actions)
    val openActions by rememberUpdatedState(onActions)
    var pressed by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    /** While previewing an image, the finger has slid up onto the preview: release opens the editor. */
    var editArmed by remember { mutableStateOf(false) }
    val editable = chip.entry !is ClipEntry.Text
    val shape = RoundedCornerShape(8.dp)
    val entry = chip.entry
    val actionsLabel = stringResource(R.string.clip_actions)
    val previewLabel = stringResource(R.string.clip_show_preview)
    val editLabel = stringResource(R.string.clip_edit_image)
    val description = if (choosing) when (entry) {
        is ClipEntry.Text -> stringResource(R.string.clip_choose_text, entry.text.take(120))
        is ClipEntry.Image -> stringResource(R.string.clip_choose_image)
        is ClipEntry.Screenshot -> stringResource(R.string.clip_choose_screenshot)
    } else when (entry) {
        is ClipEntry.Text -> stringResource(R.string.clip_paste_text, entry.text.take(120))
        is ClipEntry.Image -> if (chip.pasteable) stringResource(R.string.clip_paste_image) else stringResource(R.string.clip_image_unsupported)
        is ClipEntry.Screenshot -> if (chip.pasteable) stringResource(R.string.clip_paste_screenshot) else stringResource(R.string.clip_screenshot_unsupported)
    }
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(if (pressed) c.keyMod else c.key)
            .then(if (choosing) Modifier.border(1.dp, c.enter, shape) else Modifier)
            // Tap pastes; a sideways drag before the long-press timeout is left to the row's
            // scrolling; a hold previews; sliding up onto an image preview and releasing edits it.
            .then(if (choosing) Modifier.clickable(role = Role.Button) { actions.onKeyDown(); onActions() }
            else Modifier.pointerInput(entry.key, chip.pasteable) {
                val editLift = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        var gesture = ChipGesture.HOLD
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed ||
                                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                                ) {
                                    gesture = ChipGesture.CANCEL
                                    return@withTimeoutOrNull
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    gesture = ChipGesture.TAP
                                    return@withTimeoutOrNull
                                }
                            }
                        }
                        when (gesture) {
                            ChipGesture.CANCEL -> Unit
                            ChipGesture.TAP -> {
                                latest.onKeyDown()
                                if (chip.pasteable) latest.onPasteHistory(entry) else openActions()
                            }
                            ChipGesture.HOLD -> {
                                latest.onKeyDown()
                                previewing = true
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) {
                                        if (editArmed) latest.onEditClip(entry)
                                        break
                                    }
                                    val armed = editable && change.position.y < -editLift
                                    if (armed != editArmed) {
                                        editArmed = armed
                                        if (armed) latest.onKeyDown()
                                    }
                                }
                            }
                        }
                    } finally {
                        pressed = false
                        previewing = false
                        editArmed = false
                    }
                }
            })
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (chip.pasteable && !choosing) onClick { actions.onKeyDown(); actions.onPasteHistory(entry); true }
                else onClick(actionsLabel) { actions.onKeyDown(); onActions(); true }
                customActions = buildList {
                    add(CustomAccessibilityAction(previewLabel) { actions.onKeyDown(); onPreview(); true })
                    if (editable) add(CustomAccessibilityAction(editLabel) { actions.onKeyDown(); actions.onEditClip(entry); true })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (previewing) AbovePopup { ClipPreview(entry, editArmed, actions) }
        when (entry) {
            is ClipEntry.Text -> Text(
                remember(entry.text) { clipChipLabel(entry.text) },
                color = c.chipText, fontSize = if (height > 30.dp) 13.sp else 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp).padding(horizontal = 10.dp),
            )
            is ClipEntry.Image -> Thumbnail(entry.thumbnail, height)
            is ClipEntry.Screenshot -> Thumbnail(entry.thumbnail, height)
        }
        // A non-pasteable image still opens preview and edit. Keep the action legible
        // independently of the colours of the underlying thumbnail.
        if (editable && !chip.pasteable) {
            Icon(SlimIcons.Edit, null, tint = c.keyText, modifier = Modifier.align(Alignment.BottomEnd)
                .background(c.key, RoundedCornerShape(4.dp)).padding(2.dp).size(16.dp))
        }
    }
}

@Composable
private fun Thumbnail(bitmap: Bitmap?, height: Dp) {
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), null, Modifier.size(width = height * 4 / 3, height = height), contentScale = ContentScale.Crop)
    } else {
        Icon(SlimIcons.Clipboard, null, tint = LocalKeyboardColors.current.muted, modifier = Modifier.padding(horizontal = 10.dp).size(18.dp))
    }
}

/** The full text or image; null [editArmed] means the preview was opened with the action button. */
@Composable
private fun ClipPreview(entry: ClipEntry, editArmed: Boolean?, actions: KeyboardActions) {
    val c = LocalKeyboardColors.current
    val shape = RoundedCornerShape(12.dp)
    val small = when (entry) {
        is ClipEntry.Text -> null
        is ClipEntry.Image -> entry.thumbnail
        is ClipEntry.Screenshot -> entry.thumbnail
    }
    val loaded by produceState<LoadedPreview?>(null, entry.key) {
        if (entry !is ClipEntry.Text) value = LoadedPreview(withContext(Dispatchers.IO) { actions.loadPreview(entry) })
    }
    val configuration = LocalConfiguration.current
    val maxWidth = (configuration.screenWidthDp - 32).coerceIn(80, 320).dp
    val maxPreviewHeight = (configuration.screenHeightDp / 4).coerceIn(64, 250).dp
    Box(
        Modifier
            .shadow(8.dp, shape)
            .background(c.popup, shape)
            .border(if (editArmed == true) 3.dp else 1.dp, if (editArmed == true) c.enter else c.popupBorder, shape)
            .padding(6.dp),
    ) {
        val bitmap = loaded?.bitmap ?: small
        if (entry is ClipEntry.Text) {
            val title = stringResource(R.string.clip_preview)
            val pages = remember(entry.text) { previewTextPages(entry.text) }
            LazyColumn(
                Modifier.widthIn(max = maxWidth).heightIn(max = maxPreviewHeight).semantics { paneTitle = title },
                contentPadding = PaddingValues(6.dp),
            ) {
                items(pages.size) { i -> Text(pages[i], color = c.keyText, fontSize = 14.sp) }
            }
        } else if (bitmap != null) {
            // Leave room for the action row on short screens and for adjacent app content.
            val widthLimit = minOf(300.dp, maxWidth)
            val heightLimit = if (editArmed == null) (configuration.screenHeightDp / 3).coerceIn(80, 300).dp else 380.dp
            val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
            val w = minOf(widthLimit, heightLimit * ratio)
            val h = w / ratio
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    bitmap.asImageBitmap(), stringResource(R.string.clip_preview), Modifier.size(w, h).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Fit,
                )
                if (editArmed != null) Text(
                    if (editArmed) stringResource(R.string.clip_release_edit) else stringResource(R.string.clip_slide_edit),
                    color = if (editArmed) c.enter else c.muted, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                )
            }
        } else if (editArmed == null) {
            val message = if (loaded == null) R.string.clip_preview_loading else R.string.clip_preview_unavailable
            Text(stringResource(message), color = c.keyText, fontSize = 14.sp,
                modifier = Modifier.padding(8.dp))
        }
    }
}

private data class LoadedPreview(val bitmap: Bitmap?)

private enum class ChipGesture { TAP, HOLD, CANCEL }
