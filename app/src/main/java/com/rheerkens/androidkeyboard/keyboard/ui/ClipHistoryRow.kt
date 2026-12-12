package com.rheerkens.androidkeyboard.keyboard.ui

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.clipboard.ClipEntry
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Recent clips and screenshots, newest first, scrolling sideways. Used by the minimized bar and by
 * the full keyboard's strip while no word is being typed. Tap a clip to paste or hold to preview it.
 */
@Composable
fun ClipHistoryRow(
    clips: List<ClipChip>, session: Int, actions: KeyboardActions, modifier: Modifier, chipHeight: Dp,
    allowHint: Boolean,
) {
    val listState = rememberLazyListState()
    // A lazy list keeps its first visible item in place when items are inserted before it, which
    // would push a new clip off-screen to the left. Show the newest item whenever one arrives and
    // each time the keyboard opens.
    val newest = clips.firstOrNull()?.entry?.key
    var previewKey by remember(session) { mutableStateOf<String?>(null) }
    val preview = clips.firstOrNull { it.entry.key == previewKey }?.entry
    LaunchedEffect(newest, session) {
        if (clips.isNotEmpty() && preview == null) listState.scrollToItem(0)
    }
    LaunchedEffect(previewKey, preview) {
        if (preview == null) previewKey = null
    }
    // LazyRow can precompose off-screen items. Only teach the gesture over a visible thumbnail.
    val visibleImage by remember(clips, listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            layout.visibleItemsInfo.firstNotNullOfOrNull { item ->
                val entry = clips.getOrNull(item.index)?.entry
                if (entry != null && entry.key == item.key && entry !is ClipEntry.Text &&
                    item.offset >= layout.viewportStartOffset && item.offset + item.size <= layout.viewportEndOffset
                ) entry.key else null
            }
        }
    }
    val hintTarget = if (allowHint && preview == null && !listState.isScrollInProgress) visibleImage else null
    var showingHint by remember(session, hintTarget) { mutableStateOf(false) }
    LaunchedEffect(session, hintTarget) {
        if (hintTarget == null) return@LaunchedEffect
        val duration = actions.takeClipEditHint() ?: return@LaunchedEffect
        showingHint = true
        delay(duration)
        showingHint = false
    }
    Box(modifier) {
        LazyRow(
            Modifier.fillMaxWidth().fillMaxHeight(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            items(clips, key = { it.entry.key }) { chip ->
                HistoryChip(
                    chip, chipHeight, actions,
                    showEditHint = showingHint && hintTarget == chip.entry.key,
                    onDismissHint = { showingHint = false },
                    onDismissPreview = { previewKey = null; showingHint = false },
                    onPreview = { previewKey = chip.entry.key },
                )
            }
        }
        if (preview != null) {
            key(preview.key) {
                AbovePopup {
                    ClipPreview(preview, editArmed = null, actions, onClose = { previewKey = null })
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
        is ClipEntry.Image -> stringResource(R.string.clip_copied_image) to entry.thumbnail
        is ClipEntry.Screenshot -> stringResource(R.string.clip_screenshot) to entry.thumbnail
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ClipActionButton(SlimIcons.Close, stringResource(R.string.clip_close_picker),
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

@Composable
private fun ClipActionButton(icon: ImageVector, label: String,
    onFeedback: () -> Unit, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    Box(Modifier.size(width = 48.dp, height = 44.dp)
        .clickable(role = Role.Button) { onFeedback(); onTap() }
        .semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).background(c.key, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.keyText, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ClipEditHint(onDismiss: () -> Unit) {
    val colors = LocalKeyboardColors.current
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val width = with(LocalDensity.current) { (windowWidth.toDp() - 24.dp).coerceIn(100.dp, 292.dp) }
    var anchorX by remember { mutableStateOf<Int?>(null) }
    val tail = 11.dp
    AbovePopup(gap = 2.dp, onAnchorX = { anchorX = it }) {
        val radius = with(LocalDensity.current) { 12.dp.toPx() }
        val depth = with(LocalDensity.current) { tail.toPx() }
        val shape = remember(anchorX, radius, depth) {
            GenericShape { size, _ ->
                val right = size.width
                val bottom = size.height - depth
                val r = minOf(radius, right / 4f, bottom / 2f)
                val tip = (anchorX?.toFloat() ?: right / 2f).coerceIn(r, right - r)
                moveTo(r, 0f)
                lineTo(right - r, 0f)
                quadraticTo(right, 0f, right, r)
                lineTo(right, bottom - r)
                quadraticTo(right, bottom, right - r, bottom)
                // Curve the bottom edge down towards the thumbnail, even at either screen edge.
                lineTo(minOf(right - r, tip + r), bottom)
                cubicTo(tip + r * .45f, bottom, tip + r * .35f, size.height, tip, size.height)
                cubicTo(tip - r * .35f, size.height, tip - r * .45f, bottom, maxOf(r, tip - r), bottom)
                lineTo(r, bottom)
                quadraticTo(0f, bottom, 0f, bottom - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }
        }
        Row(
            Modifier.widthIn(max = width).shadow(6.dp, shape)
                .background(colors.popup, shape).border(1.dp, colors.enter, shape)
                .padding(start = 12.dp, bottom = tail),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.clip_edit_hint), color = colors.keyText,
                fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            StripIconButton(SlimIcons.Close, stringResource(R.string.clip_dismiss_hint), onTap = onDismiss)
        }
    }
}

/** One line of text, or an image thumbnail. */
@Composable
private fun HistoryChip(
    chip: ClipChip, height: Dp, actions: KeyboardActions,
    showEditHint: Boolean, onDismissHint: () -> Unit,
    onDismissPreview: () -> Unit, onPreview: () -> Unit,
) {
    val c = LocalKeyboardColors.current
    val latest by rememberUpdatedState(actions)
    val dismissPreview by rememberUpdatedState(onDismissPreview)
    val openPreview by rememberUpdatedState(onPreview)
    var pressed by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    /** While previewing an image, the finger has slid up onto the preview: release opens the editor. */
    var editArmed by remember { mutableStateOf(false) }
    val editable = chip.entry !is ClipEntry.Text
    val shape = RoundedCornerShape(8.dp)
    val entry = chip.entry
    val previewLabel = stringResource(R.string.clip_show_preview)
    val editLabel = stringResource(R.string.clip_edit_image)
    val description = when (entry) {
        is ClipEntry.Text -> stringResource(R.string.clip_paste_text, entry.text.take(120))
        is ClipEntry.Image -> if (chip.pasteable) stringResource(R.string.clip_paste_image) else stringResource(R.string.clip_image_unsupported)
        is ClipEntry.Screenshot -> if (chip.pasteable) stringResource(R.string.clip_paste_screenshot) else stringResource(R.string.clip_screenshot_unsupported)
    }
    fun activate() {
        latest.onKeyDown()
        if (chip.pasteable) {
            dismissPreview()
            latest.onPasteHistory(entry)
        } else {
            openPreview()
        }
    }
    Box(
        Modifier
            .height(height)
            .clip(shape)
            .background(if (pressed) c.keyMod else c.key)
            .then(if (showEditHint && !pressed) Modifier.border(2.dp, c.enter, shape) else Modifier)
            // Tap pastes; a sideways drag before the long-press timeout is left to the row's
            // scrolling; a hold previews; sliding up onto an image preview and releasing edits it.
            .pointerInput(entry.key, chip.pasteable) {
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
                            ChipGesture.TAP -> activate()
                            ChipGesture.HOLD -> {
                                latest.onKeyDown()
                                dismissPreview()
                                previewing = true
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) {
                                        if (editArmed) latest.onEditClip(entry)
                                        else openPreview()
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
            }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(if (chip.pasteable) null else previewLabel) {
                    activate()
                    true
                }
                customActions = buildList {
                    add(CustomAccessibilityAction(previewLabel) { actions.onKeyDown(); onPreview(); true })
                    if (editable) add(CustomAccessibilityAction(editLabel) {
                        actions.onKeyDown()
                        onDismissPreview()
                        actions.onEditClip(entry)
                        true
                    })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (previewing) AbovePopup { ClipPreview(entry, editArmed, actions) }
        else if (showEditHint && !pressed) ClipEditHint(onDismissHint)
        when (entry) {
            is ClipEntry.Text -> Text(
                entry.text.trim().replace(Regex("\\s+"), " "),
                color = c.chipText, fontSize = if (height > 30.dp) 13.sp else 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp).padding(horizontal = 10.dp),
            )
            is ClipEntry.Image -> Thumbnail(entry.thumbnail, height)
            is ClipEntry.Screenshot -> Thumbnail(entry.thumbnail, height)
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

/** The full text or image; null [editArmed] means the preview stays open after the gesture. */
@Composable
private fun ClipPreview(
    entry: ClipEntry, editArmed: Boolean?, actions: KeyboardActions, onClose: (() -> Unit)? = null,
) {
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
    val title = stringResource(R.string.clip_preview)
    Column(
        Modifier
            .shadow(8.dp, shape)
            .background(c.popup, shape)
            .border(1.dp, if (editArmed == true) c.enter else c.popupBorder, shape)
            .padding(6.dp)
            .semantics { paneTitle = title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val bitmap = loaded?.bitmap ?: small
        if (entry is ClipEntry.Text) {
            Text(
                entry.text, color = c.keyText, fontSize = 14.sp,
                modifier = Modifier.widthIn(max = maxWidth).heightIn(max = maxPreviewHeight)
                    .verticalScroll(rememberScrollState()).padding(6.dp),
            )
        } else if (bitmap != null) {
            // Leave room for the preview controls and adjacent app content on short screens.
            val widthLimit = minOf(300.dp, maxWidth)
            val heightLimit = if (editArmed == null) (configuration.screenHeightDp / 3).coerceIn(80, 300).dp else 380.dp
            val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
            val w = minOf(widthLimit, heightLimit * ratio)
            val h = w / ratio
            Image(
                bitmap.asImageBitmap(), title, Modifier.size(w, h).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Fit,
            )
        } else if (editArmed == null) {
            val message = if (loaded == null) R.string.clip_preview_loading else R.string.clip_preview_unavailable
            Text(stringResource(message), color = c.keyText, fontSize = 14.sp,
                modifier = Modifier.padding(8.dp))
        }
        if (entry !is ClipEntry.Text && editArmed != null) {
            val cue = if (editArmed) R.string.clip_release_edit else R.string.clip_slide_edit
            val ink = if (editArmed) c.enterInk else c.keyText
            Row(
                Modifier.padding(top = if (bitmap == null) 0.dp else 6.dp)
                    .widthIn(max = maxWidth).heightIn(min = 34.dp)
                    .background(if (editArmed) c.enter else c.keyMod, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (editArmed) SlimIcons.Check else SlimIcons.ChevronUp, null, tint = ink, modifier = Modifier.size(16.dp))
                Text(stringResource(cue), color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (onClose != null) {
            Row(Modifier.align(Alignment.End)) {
                if (entry !is ClipEntry.Text) {
                    Text(
                        stringResource(R.string.clip_edit),
                        color = c.enterInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp)).background(c.enter)
                            .clickable(role = Role.Button) {
                                actions.onKeyDown()
                                onClose()
                                actions.onEditClip(entry)
                            }.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                ClipActionButton(SlimIcons.Close, stringResource(R.string.clip_close_preview), actions::onKeyDown, onClose)
            }
        }
    }
}

private data class LoadedPreview(val bitmap: Bitmap?)

private enum class ChipGesture { TAP, HOLD, CANCEL }
