package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.keyboard.KeyboardPlacement
import com.rheerkens.androidkeyboard.keyboard.KeyboardTextMetrics
import com.rheerkens.androidkeyboard.keyboard.keyboardTextMetrics
import com.rheerkens.androidkeyboard.keyboard.PlacementFrame
import com.rheerkens.androidkeyboard.keyboard.PlacementMode
import com.rheerkens.androidkeyboard.settings.InputMode
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlin.math.roundToInt

/**
 * The keyboard, laid out left to right whatever the system language (all of Lowkey's keyboards are
 * written left to right; an RTL language must not mirror the keys). Keep the platform's font
 * scaling and grow the layout rather than overriding the system's density.
 */
@Composable
fun KeyboardRoot(state: KeyboardUiState, clock: () -> Long, actions: KeyboardActions) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalKeyboardTextMetrics provides keyboardTextMetrics(base.fontScale),
    ) { KeyboardFrame(state, clock, actions) }
}

internal val LocalKeyboardTextMetrics = compositionLocalOf { KeyboardTextMetrics() }

/** One coordinate system drives both the visible panel and the IME touch region. */
@Composable
private fun KeyboardFrame(state: KeyboardUiState, clock: () -> Long, actions: KeyboardActions) {
    val density = LocalDensity.current
    val text = LocalKeyboardTextMetrics.current
    val colors = state.colors
    var menu by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf(false) }
    var editing by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf(false) }
    var draft by remember(state.inputSession, state.profile, state.viewportWidthDp, state.viewportHeightDp, state.keyRows) { mutableStateOf<KeyboardPlacement?>(null) }
    val placement = draft ?: state.placement
    LaunchedEffect(state.inputSession, state.resizeOnOpen) {
        if (state.resizeOnOpen) { actions.onPrepareResize(); editing = true }
    }
    LaunchedEffect(state.shortcutClip != null, state.mode) {
        if (state.shortcutClip != null || state.mode == InputMode.VOICE) { editing = false; menu = false }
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
        state.mode == InputMode.VOICE && !state.pickerOpen -> (text.voiceControls + 1).toFloat()
        else -> null
    }
    val frame = placement.frame(width, height, compactHeight, state.keyRows, minimized = minimized, text = text)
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
                                placement, { base, delta -> base.move(width, height, delta.x, delta.y, state.keyRows, text) }, { draft = it }, ::save,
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
    val text = LocalKeyboardTextMetrics.current
    val floating = frame.mode == PlacementMode.FLOATING
    var steps by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).border(2.dp, c.enter, RoundedCornerShape(12.dp))
        .pointerInput(Unit) { detectTapGestures {} }) {
        PlacementDragTarget(stringResource(R.string.resize_top), Modifier.align(Alignment.TopCenter).size(48.dp, 28.dp), placement,
            { base, delta -> base.resizeVertical(width, height, delta.y, false, rows, text) }, preview, save)
        PlacementDragTarget(stringResource(R.string.resize_bottom), Modifier.align(Alignment.BottomCenter).size(48.dp, 28.dp), placement,
            { base, delta -> base.resizeVertical(width, height, delta.y, true, rows, text) }, preview, save,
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
        Column(Modifier.align(Alignment.Center).widthIn(max = 300.dp).padding(horizontal = 8.dp)
            .then(if (steps) Modifier.background(c.popup, RoundedCornerShape(12.dp)) else Modifier)
            .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (steps) PlacementSteps(placement, frame, width, height, rows, text, save)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StripIconButton(SlimIcons.Undo, stringResource(R.string.resize_reset)) {
                    save(KeyboardPlacement(mode = placement.mode, automatic = placement.automatic, rightHand = placement.rightHand))
                }
                if (!steps) PlacementDragTarget(stringResource(R.string.resize_move), Modifier.size(52.dp), placement,
                    { base, delta -> base.move(width, height, delta.x, delta.y, rows, text) }, preview, save, icon = true,
                    movements = moveActions().let { if (floating || frame.mode == PlacementMode.NORMAL) it else it.take(2) })
                StripIconButton(SlimIcons.Check, stringResource(R.string.resize_done), onTap = done)
            }
            Text(stringResource(if (steps) R.string.resize_use_drag else R.string.resize_use_buttons),
                color = if (steps) c.keyText else c.enterInk, fontSize = 13.sp,
                modifier = Modifier.background(if (steps) c.popup else c.enter, RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { steps = !steps }.heightIn(min = 44.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
}

private enum class PlacementDimension(val label: Int) {
    TOP(R.string.resize_top), BOTTOM(R.string.resize_bottom), WIDTH(R.string.resize_width),
    GAP(R.string.resize_gap), HORIZONTAL(R.string.resize_horizontal), VERTICAL(R.string.resize_vertical),
}

@Composable
private fun PlacementSteps(
    placement: KeyboardPlacement, frame: PlacementFrame, width: Float, height: Float, rows: Int,
    text: KeyboardTextMetrics, save: (KeyboardPlacement) -> Unit,
) {
    val c = LocalKeyboardColors.current
    val canMoveHorizontally = frame.mode == PlacementMode.FLOATING || frame.mode == PlacementMode.NORMAL
    val dimensions = buildList {
        add(PlacementDimension.TOP)
        add(PlacementDimension.BOTTOM)
        add(if (frame.mode == PlacementMode.SPLIT) PlacementDimension.GAP else PlacementDimension.WIDTH)
        add(PlacementDimension.VERTICAL)
        if (canMoveHorizontally) add(PlacementDimension.HORIZONTAL)
    }
    var index by remember(frame.mode) { mutableIntStateOf(0) }
    val dimension = dimensions[index]
    val title = stringResource(dimension.label)
    fun change(step: Float): KeyboardPlacement = when (dimension) {
        PlacementDimension.TOP -> placement.resizeVertical(width, height, -step * rows, false, rows, text)
        PlacementDimension.BOTTOM -> placement.resizeVertical(width, height, step * rows, true, rows, text)
        PlacementDimension.WIDTH -> placement.resizeWidth(width, height,
            if (frame.mode == PlacementMode.ONE_HANDED && placement.rightHand) -step else step)
        PlacementDimension.GAP -> placement.copy(splitGap =
            (frame.splitGap + step * 2f).coerceIn(16f, (width - 360f).coerceAtLeast(16f)))
        PlacementDimension.HORIZONTAL -> placement.move(width, height, step, 0f, rows, text)
        PlacementDimension.VERTICAL -> placement.move(width, height, 0f, step, rows, text)
    }
    val nextLabel = stringResource(R.string.resize_choose_adjustment, title)
    Text(nextLabel, fontSize = 13.sp, color = c.keyText,
        modifier = Modifier.clickable(role = Role.Button) { index = (index + 1) % dimensions.size }
            .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 9.dp))
    val positionLabels = when (dimension) {
        PlacementDimension.VERTICAL -> R.string.resize_move_up to R.string.resize_move_down
        PlacementDimension.HORIZONTAL -> R.string.resize_move_left to R.string.resize_move_right
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (increasing in listOf(false, true)) {
            val next = change(if (increasing) 8f else -8f)
            val label = if (positionLabels != null) stringResource(if (increasing) positionLabels.second else positionLabels.first)
                else stringResource(if (increasing) R.string.adjust_increase_named else R.string.adjust_decrease_named, title)
            IconButton(onClick = { save(next) }, modifier = Modifier.size(48.dp), enabled = next != placement) {
                Icon(if (increasing) SlimIcons.Plus else SlimIcons.Minus, label, tint = if (next != placement) c.keyText else c.muted)
            }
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
