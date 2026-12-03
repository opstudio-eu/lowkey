package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.keyboard.KeyboardPlacement
import com.rheerkens.androidkeyboard.keyboard.PlacementFrame
import com.rheerkens.androidkeyboard.keyboard.PlacementMode
import com.rheerkens.androidkeyboard.settings.InputMode
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlin.math.roundToInt

/**
 * The keyboard, laid out left to right whatever the system language (all of Lowkey's keyboards are
 * written left to right; an RTL language must not mirror the keys), with text that grows with the
 * system font size up to [MAX_KEYBOARD_FONT_SCALE] (beyond, labels overflow keys of fixed height).
 */
@Composable
fun KeyboardRoot(state: KeyboardUiState, clock: () -> Long, actions: KeyboardActions) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalDensity provides Density(base.density, base.fontScale.coerceAtMost(MAX_KEYBOARD_FONT_SCALE)),
    ) { KeyboardFrame(state, clock, actions) }
}

/** Largest system font scale the keyboard's text follows: a 21 sp key label then still fits a 48 dp key. */
const val MAX_KEYBOARD_FONT_SCALE = 1.3f

/** One coordinate system drives both the visible panel and the IME touch region. */
@Composable
private fun KeyboardFrame(state: KeyboardUiState, clock: () -> Long, actions: KeyboardActions) {
    val density = LocalDensity.current
    val colors = state.colors
    var menu by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf(false) }
    var editing by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf(false) }
    var draft by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf<KeyboardPlacement?>(null) }
    val placement = draft ?: state.placement
    LaunchedEffect(state.inputSession, state.resizeOnOpen) {
        if (state.resizeOnOpen) { actions.onPrepareResize(); editing = true }
    }
    DisposableEffect(menu, actions) {
        actions.onLayoutBackHandler(if (menu) ({ menu = false; true }) else null)
        onDispose { actions.onLayoutBackHandler(null) }
    }
    val nav = with(density) { WindowInsets.navigationBars.union(WindowInsets.captionBar).getBottom(this).toDp().value }
    val width = state.viewportWidthDp
    val height = state.viewportHeightDp
    val minimized = state.minimized && !editing && !menu
    val compactHeight = when {
        editing || menu -> null
        state.mode == InputMode.VOICE && !state.pickerOpen -> (com.rheerkens.androidkeyboard.voice.ui.VOICE_ROW_DP + 1).toFloat()
        else -> null
    }
    val frame = placement.frame(width, height, compactHeight, state.keyRows, minimized = minimized)
    val floating = frame.mode == PlacementMode.FLOATING
    val floatingHandle = floating && !minimized
    val rail = if (frame.mode == PlacementMode.ONE_HANDED && width - frame.width >= 40f) 44f else 0f
    val leftRail = rail > 0 && placement.rightHand
    val panelHeight = frame.height - if (floatingHandle) 24f else 0f
    val displayed = state.copy(rowHeightDp = frame.rowHeight.roundToInt(), minimized = minimized,
        toolsOpen = menu, toolsReturnToMinimized = state.minimized,
        placement = placement, splitGapDp = frame.splitGap, contentWidthDp = frame.width,
        belowPanelDp = if (floatingHandle) 24f else 0f)

    fun save(value: KeyboardPlacement) { actions.onSavePlacement(state.profile, value); draft = null }
    val routed = object : KeyboardActions by actions {
        override fun onOpenTools() {
            if (state.mode == InputMode.VOICE) actions.onToggleMode()
            editing = false; menu = !menu
        }
        override fun onResizeKeyboard() { actions.onPrepareResize(); menu = false; editing = true }
        override fun onSelectPlacementMode(mode: PlacementMode) {
            save(placement.copy(mode = mode, automatic = false)); menu = false; editing = false
        }
        override fun onOpenDictionary() { menu = false; actions.onOpenDictionary() }
        override fun onOpenKeyboardSettings() { menu = false; actions.onOpenKeyboardSettings() }
        override fun onOpenSettings() { menu = false; actions.onOpenSettings() }
        override fun onAiButton() { menu = false; editing = false; actions.onAiButton() }
        override fun onToggleMode() { menu = false; editing = false; actions.onToggleMode() }
        override fun onOpenVoicePicker() { menu = false; editing = false; actions.onOpenVoicePicker() }
        override fun onOpenVoiceSettings() { menu = false; actions.onOpenVoiceSettings() }
        override fun onSetMinimized(minimized: Boolean) {
            menu = false; editing = false; actions.onSetMinimized(minimized)
        }
    }
    // Dispose gesture detectors and popups when their coordinate system or editor changes.
    key(state.inputSession, state.profile, frame.mode, width, height, state.keyRows) {
        CompositionLocalProvider(LocalKeyboardColors provides colors) {
            Box(Modifier.fillMaxWidth().height(((if (floating) height else height - frame.top) + nav).dp)
                // Docked, the frame paints the colour and any image once, edge to edge and under the
                // navigation bar; floating, only the panel does, so the app shows around it.
                .then(if (floating) Modifier else Modifier.keyboardBackground(colors, state.background))) {
                Row(Modifier.offset(x = (frame.left - if (leftRail) rail else 0f).dp, y = (if (floating) frame.top else 0f).dp)
                    .width((frame.width + rail).dp).height(frame.height.dp)
                    .onGloballyPositioned { coordinates ->
                        val at = coordinates.positionInWindow()
                        actions.onPlacementBounds(at.x.roundToInt(), at.y.roundToInt(),
                            (at.x + coordinates.size.width).roundToInt(), (at.y + coordinates.size.height).roundToInt(), floating)
                    }) {
                    @Composable fun SideControls() {
                        Column(Modifier.width(rail.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                            StripIconButton(SlimIcons.Move, stringResource(R.string.key_one_handed_side)) { save(placement.copy(rightHand = !placement.rightHand)) }
                            StripIconButton(SlimIcons.Resize, stringResource(R.string.key_full_width)) { save(placement.copy(mode = PlacementMode.NORMAL, automatic = false)) }
                        }
                    }
                    if (leftRail) SideControls()
                    Column(Modifier.width(frame.width.dp)
                        .then(if (floating) Modifier.keyboardBackground(colors, state.background) else Modifier)) {
                        // Above the drag handle, so the emoji panel's corner tab can reach over it.
                        Box(Modifier.height(panelHeight.dp).fillMaxWidth().zIndex(1f)) {
                            Box(if (editing) Modifier.clearAndSetSemantics {} else Modifier) {
                                KeyboardContent(displayed, clock, routed, drawBackground = false)
                            }
                            if (editing) ResizeOverlay(placement, frame, width, height, state.keyRows, { draft = it }, ::save) { editing = false }
                        }
                        if (floatingHandle) {
                            PlacementDragTarget(stringResource(R.string.resize_move_floating), Modifier.fillMaxWidth().height(24.dp),
                                placement, { base, delta -> base.move(width, height, delta.x, delta.y, state.keyRows) }, { draft = it }, ::save,
                                movements = moveActions())
                        }
                    }
                    if (rail > 0f && !leftRail) SideControls()
                }
            }
        }
    }
}

@Composable
private fun ResizeOverlay(placement: KeyboardPlacement, frame: PlacementFrame, width: Float, height: Float, rows: Int,
    preview: (KeyboardPlacement?) -> Unit, save: (KeyboardPlacement) -> Unit, done: () -> Unit) {
    val c = LocalKeyboardColors.current
    val floating = frame.mode == PlacementMode.FLOATING
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).border(2.dp, c.enter, RoundedCornerShape(12.dp))
        .pointerInput(Unit) { detectTapGestures {} }) {
        PlacementDragTarget(stringResource(R.string.resize_top), Modifier.align(Alignment.TopCenter).size(48.dp, 28.dp), placement,
            { base, delta -> base.resizeVertical(width, height, delta.y, false, rows) }, preview, save)
        PlacementDragTarget(stringResource(R.string.resize_bottom), Modifier.align(Alignment.BottomCenter).size(48.dp, 28.dp), placement,
            { base, delta -> base.resizeVertical(width, height, delta.y, true, rows) }, preview, save,
            movements = resizeActions(Offset(0f, 8f), Offset(0f, -8f)))
        if (frame.mode == PlacementMode.NORMAL || floating) {
            for (left in listOf(true, false)) {
                PlacementDragTarget(if (left) stringResource(R.string.resize_left) else stringResource(R.string.resize_right),
                    Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).size(28.dp, 48.dp), placement,
                    { base, delta -> base.resizeWidth(width, height, delta.x, fromLeft = left) }, preview, save,
                    movements = resizeActions(Offset(if (left) -8f else 8f, 0f), Offset(if (left) 8f else -8f, 0f)))
            }
        } else if (frame.mode == PlacementMode.ONE_HANDED) {
            val right = floating || !placement.rightHand
            PlacementDragTarget(stringResource(R.string.resize_width), Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).size(28.dp, 48.dp), placement,
                { base, delta -> base.resizeWidth(width, height, delta.x) }, preview, save,
                movements = resizeActions(Offset(if (right) 8f else -8f, 0f), Offset(if (right) -8f else 8f, 0f)))
        }
        if (frame.mode == PlacementMode.SPLIT) {
            PlacementDragTarget(stringResource(R.string.resize_gap), Modifier.align(Alignment.TopCenter).offset(x = (frame.splitGap / 2f).dp, y = 52.dp).size(28.dp, 40.dp), placement,
                { base, delta -> base.copy(splitGap = (frame.splitGap + delta.x * 2f).coerceIn(16f, (width - 360f).coerceAtLeast(16f))) }, preview, save,
                movements = resizeActions(Offset(8f, 0f), Offset(-8f, 0f)))
        }
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            StripIconButton(SlimIcons.Undo, stringResource(R.string.resize_reset)) {
                save(KeyboardPlacement(mode = placement.mode, automatic = placement.automatic, rightHand = placement.rightHand))
            }
            PlacementDragTarget(stringResource(R.string.resize_move), Modifier.size(60.dp), placement,
                { base, delta -> base.move(width, height, delta.x, delta.y, rows) }, preview, save, icon = true,
                movements = moveActions().let { if (floating || frame.mode == PlacementMode.NORMAL) it else it.take(2) })
            StripIconButton(SlimIcons.Check, stringResource(R.string.resize_done), onTap = done)
        }
    }
}

@Composable
private fun moveActions() = listOf(
    stringResource(R.string.resize_move_up) to Offset(0f, -8f),
    stringResource(R.string.resize_move_down) to Offset(0f, 8f),
    stringResource(R.string.resize_move_left) to Offset(-8f, 0f),
    stringResource(R.string.resize_move_right) to Offset(8f, 0f),
)

@Composable
private fun resizeActions(increase: Offset, decrease: Offset) = listOf(
    stringResource(R.string.resize_increase) to increase,
    stringResource(R.string.resize_decrease) to decrease,
)

/** Accumulate motion from gesture start; recomposition never changes the gesture's baseline. */
@Composable
private fun PlacementDragTarget(label: String, modifier: Modifier, value: KeyboardPlacement,
    transform: (KeyboardPlacement, Offset) -> KeyboardPlacement, preview: (KeyboardPlacement?) -> Unit,
    save: (KeyboardPlacement) -> Unit, icon: Boolean = false,
    movements: List<Pair<String, Offset>> = resizeActions(Offset(0f, -8f), Offset(0f, 8f))) {
    val density = LocalDensity.current.density
    val latestValue by rememberUpdatedState(value)
    val latestTransform by rememberUpdatedState(transform)
    val latestPreview by rememberUpdatedState(preview)
    val latestSave by rememberUpdatedState(save)
    val c = LocalKeyboardColors.current
    Box(modifier.semantics {
        contentDescription = label
        customActions = movements.map { (name, delta) ->
            CustomAccessibilityAction(name) { latestSave(latestTransform(latestValue, delta)); true }
        }
    }.pointerInput(Unit) {
        var start = latestValue
        var delta = Offset.Zero
        var next = start
        var operation = latestTransform
        detectDragGestures(
            onDragStart = { start = latestValue; operation = latestTransform; delta = Offset.Zero; next = start },
            onDragCancel = { latestPreview(null) },
            onDragEnd = { latestSave(next) },
        ) { change, amount ->
            change.consume(); delta += amount / density
            next = operation(start, delta); latestPreview(next)
        }
    }, contentAlignment = Alignment.Center) {
        if (icon) Icon(SlimIcons.Move, null, tint = c.keyText, modifier = Modifier.size(28.dp))
        else Box(Modifier.size(20.dp, 6.dp).background(c.enter, RoundedCornerShape(3.dp)))
    }
}
