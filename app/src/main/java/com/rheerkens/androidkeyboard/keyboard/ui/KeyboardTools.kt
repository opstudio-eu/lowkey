package com.rheerkens.androidkeyboard.keyboard.ui

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    // The editing row takes a slim strip; the three rows of tiles share the rest.
    val rowHeight = ((panelHeight - 12 - EDIT_ROW_DP) / 3f).coerceAtLeast(50f).dp
    Column(Modifier.height(panelHeight.dp).verticalScroll(rememberScrollState()).padding(6.dp)) {
        EditRow(actions)
        val rows = listOf(
            listOf(Tool(stringResource(R.string.tools_size), SlimIcons.Resize, tap = actions::onResizeKeyboard),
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
        )
        rows.forEach { row ->
            Row(Modifier.height(rowHeight)) {
                row.forEach { tool ->
                    ToolTile(tool, Modifier.weight(1f).fillMaxHeight())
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
private fun EditRow(actions: KeyboardActions) {
    val c = LocalKeyboardColors.current
    Row(Modifier.fillMaxWidth().height(EDIT_ROW_DP.dp)) {
        for (action in EditAction.entries) {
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
                    Text(label, fontSize = 10.sp, lineHeight = 12.sp, color = c.keyText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private const val EDIT_ROW_DP = 44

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
