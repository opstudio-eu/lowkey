package com.rheerkens.androidkeyboard.keyboard.ui

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.keyboard.PlacementMode
import com.rheerkens.androidkeyboard.ui.SlimIcons

@Composable
internal fun KeyboardTools(state: KeyboardUiState, actions: KeyboardActions) {
    val effectiveMode = state.placement.frame(state.viewportWidthDp, state.viewportHeightDp).mode
    val widerRequired = stringResource(R.string.tools_wider_required)
    val on = stringResource(R.string.languages_on)
    val off = stringResource(R.string.languages_off)
    fun modeTool(label: String, icon: ImageVector, mode: PlacementMode): Tool {
        val enabled = mode != PlacementMode.SPLIT || state.viewportWidthDp >= 480f
        val selected = effectiveMode == mode
        return Tool(label, icon, selected, enabled,
            if (!enabled) widerRequired else if (selected) on else off, restoresNormal = selected) {
            actions.onSelectPlacementMode(if (selected) PlacementMode.NORMAL else mode)
        }
    }
    val panelHeight = state.keyRows * state.rowHeightDp + 4
    var cursorTools by remember(state.inputSession) { mutableStateOf(false) }
    val textRoom = LocalKeyboardTextMetrics.current.stripControls - 44
    val editHeight = (44 + textRoom).dp
    // At normal text sizes the editing strip leaves room for three rows of tiles.
    // At large sizes all editing and placement commands share the scrollable panel.
    val rowHeight = ((panelHeight - 12 - editHeight.value) / 3f).coerceAtLeast(50f + 3 * textRoom).dp
    Column(Modifier.height(panelHeight.dp).verticalScroll(rememberScrollState()).padding(6.dp)) {
        EditCommands(actions, editHeight, largeText = textRoom > 0)
        if (cursorTools) {
            CursorTools(actions, close = { cursorTools = false })
            return@Column
        }
        state.strip.lastNote?.let { note ->
            val colors = LocalKeyboardColors.current
            var expanded by remember(note.id) { mutableStateOf(false) }
            val status = stringResource(if (expanded) R.string.tools_hide_last_message else R.string.tools_last_message)
            val expansion = stringResource(if (expanded) R.string.ui_expanded else R.string.ui_collapsed)
            Text(status, color = colors.keyText, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = expansion }.padding(10.dp))
            if (expanded) Text(note.text, color = if (note.warn) colors.amber else colors.keyText,
                fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        }
        val tools = listOf(
            listOf(Tool(stringResource(R.string.tools_size), SlimIcons.Resize, tap = actions::onResizeKeyboard),
                Tool(stringResource(R.string.tools_cursor), SlimIcons.Arrow) { cursorTools = true },
                modeTool(stringResource(R.string.tools_one_handed), SlimIcons.OneHand, PlacementMode.ONE_HANDED),
                modeTool(stringResource(R.string.tools_floating), SlimIcons.Floating, PlacementMode.FLOATING)),
            listOf(modeTool(stringResource(R.string.tools_split), SlimIcons.Split, PlacementMode.SPLIT),
                Tool(stringResource(R.string.settings_number_row), SlimIcons.Keyboard, state.numberRow, status = if (state.numberRow) on else off) {
                    actions.onSetNumberRow(!state.numberRow)
                },
                Tool(stringResource(R.string.tab_settings), SlimIcons.Settings, tap = actions::onOpenSettings)),
            listOf(
                Tool(if (state.toolsReturnToMinimized) stringResource(R.string.tools_show) else stringResource(R.string.backspace_minimize),
                    if (state.toolsReturnToMinimized) SlimIcons.Keyboard else SlimIcons.ChevronDown) {
                    actions.onSetMinimized(!state.toolsReturnToMinimized)
                },
                Tool(stringResource(R.string.tools_voice_model), SlimIcons.Models, status = state.models.activeModel?.name ?: stringResource(R.string.tools_choose_model),
                    tap = actions::onOpenVoicePicker),
                Tool(stringResource(R.string.voice_settings), SlimIcons.Mic, tap = actions::onOpenVoiceSettings),
            ),
        ).flatten()
        val columns = if (textRoom > 0) 2 else 3
        tools.chunked(columns).forEach { row ->
            Row(Modifier.height(rowHeight)) {
                row.forEach { tool ->
                    ToolTile(tool, Modifier.weight(1f).fillMaxHeight())
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CursorTools(actions: KeyboardActions, close: () -> Unit) {
    val c = LocalKeyboardColors.current
    var extend by remember { mutableStateOf(false) }
    val title = stringResource(R.string.tools_cursor)
    val label = stringResource(R.string.tools_cursor_extend)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }.padding(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = c.keyText, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(6.dp))
            val done = stringResource(R.string.ui_done)
            PressTarget(done, Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), onTap = close) {
                Text(done, color = c.keyText, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center).padding(8.dp))
            }
        }
        Text(label, color = c.keyText, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(if (extend) c.keyOn else c.keyMod, RoundedCornerShape(8.dp))
                .toggleable(value = extend, role = Role.Switch, onValueChange = { extend = it })
                .padding(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            for ((labelRes, icon, delta) in listOf(
                Triple(R.string.ime_stick_move_left, SlimIcons.ChevronLeft, -1 to 0),
                Triple(R.string.ime_stick_move_right, SlimIcons.ChevronRight, 1 to 0),
                Triple(R.string.ime_stick_move_up, SlimIcons.ChevronUp, 0 to -1),
                Triple(R.string.ime_stick_move_down, SlimIcons.ChevronDown, 0 to 1),
            )) {
                PressTarget(stringResource(labelRes), Modifier.weight(1f).height(48.dp).padding(2.dp),
                    onTap = { actions.onStepCursor(delta.first, delta.second, extend) }) { pressed ->
                    Box(Modifier.fillMaxSize().background(if (pressed) c.keyPressed else c.key, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = c.keyText, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

/**
 * The field's own editing commands, which stay open for the next one: Select all, then Cut or
 * Copy; Paste; Undo.
 */
@Composable
private fun EditCommands(actions: KeyboardActions, minHeight: Dp, largeText: Boolean) {
    val c = LocalKeyboardColors.current
    val columns = if (largeText) 2 else EditAction.entries.size
    for (row in EditAction.entries.chunked(columns)) {
        val height = if (largeText) Modifier.heightIn(min = minHeight).height(IntrinsicSize.Min)
            else Modifier.height(minHeight)
        Row(Modifier.fillMaxWidth().then(height)) {
            for (action in row) {
                val icon = when (action) {
                    EditAction.SELECT_ALL -> SlimIcons.SelectAll
                    EditAction.CUT -> SlimIcons.Cut
                    EditAction.COPY -> SlimIcons.Copy
                    EditAction.PASTE -> SlimIcons.Clipboard
                    EditAction.UNDO -> SlimIcons.Undo
                }
                val label = stringResource(when (action) {
                    EditAction.SELECT_ALL -> R.string.tools_select_all
                    EditAction.CUT -> R.string.tools_cut
                    EditAction.COPY -> R.string.tools_copy
                    EditAction.PASTE -> R.string.tools_paste
                    EditAction.UNDO -> R.string.tools_undo
                })
                PressTarget(label, Modifier.weight(1f).fillMaxHeight().padding(3.dp), onDown = actions::onKeyDown,
                    onTap = { actions.onEditAction(action) }) { pressed ->
                    Column(
                        Modifier.fillMaxSize().background(if (pressed) c.keyPressed else c.keyMod, RoundedCornerShape(10.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(icon, null, tint = c.keyText, modifier = Modifier.size(18.dp))
                        if (largeText) {
                            Text(label, color = c.keyText, fontSize = 10.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                        } else {
                            FittedKeyLabel(label, c.keyText, 10, androidx.compose.ui.text.font.FontWeight.Normal, wrap = true)
                        }
                    }
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private data class Tool(val label: String, val icon: ImageVector, val selected: Boolean = false,
    val enabled: Boolean = true, val status: String? = null, val restoresNormal: Boolean = false, val tap: () -> Unit)

@Composable
private fun ToolTile(tool: Tool, modifier: Modifier) {
    val c = LocalKeyboardColors.current
    val tint = if (tool.enabled) c.keyText else c.muted
    val description = if (tool.restoresNormal) stringResource(R.string.tools_normal, tool.label) else tool.label
    PressTarget(description, modifier.padding(3.dp).semantics {
        if (!tool.enabled) disabled()
        tool.status?.let { stateDescription = it; selected = tool.selected }
    }, onTap = if (tool.enabled) tool.tap else null) { pressed ->
        BoxWithConstraints(Modifier.fillMaxSize().background(if (pressed || tool.selected) c.keyPressed else c.key, RoundedCornerShape(10.dp))) {
            if (tool.selected) Icon(SlimIcons.Check, null, tint = tint,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(14.dp))
            // A short tile drops its status line: the check and the colour still show what is on.
            val roomy = maxHeight >= 58.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(tool.icon, null, tint = tint, modifier = Modifier.size(if (roomy) 23.dp else 20.dp))
                Text(tool.label, fontSize = 12.sp, lineHeight = 14.sp, color = tint, textAlign = TextAlign.Center,
                    maxLines = if (roomy) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (roomy) tool.status?.let { Text(if (tool.enabled) it else stringResource(R.string.tools_wide_only), fontSize = 10.sp, color = tint,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
