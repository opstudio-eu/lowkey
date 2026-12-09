package com.rheerkens.androidkeyboard.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlin.math.roundToInt

@Composable
internal fun CropAdjustmentDialog(
    crop: Rect,
    full: Rect,
    onClose: () -> Unit,
    onApply: (Rect) -> Unit,
) {
    var draft by remember(crop, full) { mutableStateOf(crop) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.crop_adjust_buttons)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.crop_adjust_hint))
                for (edge in CropEdge.entries) {
                    val caption = stringResource(when (edge) {
                        CropEdge.LEFT -> R.string.crop_edge_left
                        CropEdge.TOP -> R.string.crop_edge_top
                        CropEdge.RIGHT -> R.string.crop_edge_right
                        CropEdge.BOTTOM -> R.string.crop_edge_bottom
                    })
                    val horizontal = edge == CropEdge.LEFT || edge == CropEdge.RIGHT
                    val extent = if (horizontal) full.width else full.height
                    val step = (extent * .025f).roundToInt().coerceAtLeast(1).toFloat()
                    val edgePosition = when (edge) {
                        CropEdge.LEFT -> draft.left
                        CropEdge.TOP -> draft.top
                        CropEdge.RIGHT -> draft.right
                        CropEdge.BOTTOM -> draft.bottom
                    }
                    val smaller = adjustCropEdge(draft, full, edge, -step)
                    val larger = adjustCropEdge(draft, full, edge, step)
                    val value = (edgePosition - if (horizontal) full.left else full.top).roundToInt()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.crop_edge_value, caption, value),
                            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                        IconButton({ draft = smaller }, Modifier.size(48.dp), enabled = smaller != draft) {
                            Icon(SlimIcons.Minus, stringResource(R.string.adjust_decrease_named, caption))
                        }
                        IconButton({ draft = larger }, Modifier.size(48.dp), enabled = larger != draft) {
                            Icon(SlimIcons.Plus, stringResource(R.string.adjust_increase_named, caption))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onApply(draft) }) { Text(stringResource(R.string.ui_done)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.ui_cancel)) } },
    )
}
