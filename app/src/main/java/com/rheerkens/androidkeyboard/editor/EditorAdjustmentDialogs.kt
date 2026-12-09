package com.rheerkens.androidkeyboard.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlin.math.roundToInt

@Composable
internal fun ViewAdjustmentDialog(
    zoom: ViewZoom, adjust: (ViewCommand) -> ViewZoom, onChange: (ViewZoom) -> Unit, onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.image_view_adjust)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.image_zoom_value, (zoom.zoom * 100).roundToInt()),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                ViewCommand.entries.forEach { command ->
                    val title = stringResource(when (command) {
                        ViewCommand.ZOOM_IN -> R.string.image_zoom_in
                        ViewCommand.ZOOM_OUT -> R.string.image_zoom_out
                        ViewCommand.PAN_LEFT -> R.string.image_pan_left
                        ViewCommand.PAN_RIGHT -> R.string.image_pan_right
                        ViewCommand.PAN_UP -> R.string.image_pan_up
                        ViewCommand.PAN_DOWN -> R.string.image_pan_down
                        ViewCommand.FIT -> R.string.image_fit
                    })
                    val next = adjust(command)
                    // The getter is side effect free; only the click applies the new view.
                    TextButton(onClick = { onChange(next) }, enabled = next != zoom) { Text(title) }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.about_close)) } },
    )
}

@Composable
internal fun AnnotationAdjustmentDialog(
    marks: List<Mark>, initialIndex: Int?, area: Area,
    addShape: (ShapeKind) -> Int, addNote: () -> Unit, editNote: (Int) -> Unit,
    selectShape: (Int, ShapeKind) -> Unit, change: (Int, Mark) -> Unit, remove: (Int) -> Unit, onClose: () -> Unit,
) {
    var index by remember { mutableStateOf(initialIndex) }
    val selected = index?.let { marks.getOrNull(it) }
    var fine by remember { mutableStateOf(false) }
    val largeStep = (minOf(area.right - area.left, area.bottom - area.top) / 20f).roundToInt().coerceAtLeast(1)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.image_annotations)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (selected == null) {
                    for (kind in ShapeKind.entries) {
                        TextButton(onClick = { index = addShape(kind) }) {
                            Text(stringResource(R.string.image_annotation_add_shape, stringResource(kind.labelRes)))
                        }
                    }
                    TextButton(onClick = addNote) { Text(stringResource(R.string.image_note_add_title)) }
                    if (marks.isEmpty()) Text(stringResource(R.string.image_annotation_empty))
                    marks.forEachIndexed { i, mark ->
                        TextButton(onClick = {
                            index = i
                            if (mark is Mark.Shape) selectShape(i, mark.kind)
                        }) { Text(annotationName(i, mark)) }
                    }
                } else {
                    val i = checkNotNull(index)
                    TextButton(onClick = { index = null }) { Text(stringResource(R.string.image_annotations_back)) }
                    Text(annotationName(i, selected), Modifier.semantics { heading() })
                    if (selected is Mark.Label) {
                        TextButton(onClick = { editNote(i) }) { Text(stringResource(R.string.image_note_edit)) }
                    }
                    val fields = when (selected) {
                        is Mark.Label -> listOf(AnnotationField.X, AnnotationField.Y)
                        is Mark.Shape -> if (selected.kind.fillable) listOf(AnnotationField.X, AnnotationField.Y,
                            AnnotationField.WIDTH, AnnotationField.HEIGHT, AnnotationField.ANGLE)
                        else listOf(AnnotationField.START_X, AnnotationField.START_Y, AnnotationField.END_X, AnnotationField.END_Y)
                        is Mark.Stroke -> emptyList()
                    }
                    if (fields.isNotEmpty()) {
                        FilterChip(selected = fine, onClick = { fine = !fine },
                            label = { Text(stringResource(R.string.image_annotation_fine)) })
                    }
                    fields.forEach { field ->
                        val label = stringResource(field.labelRes)
                        val angle = field == AnnotationField.ANGLE
                        val step = if (fine) 1 else if (angle) 15 else largeStep
                        val decrease = selected.adjustAnnotation(field, -step.toFloat(), area)
                        val increase = selected.adjustAnnotation(field, step.toFloat(), area)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(
                                if (angle) R.string.image_annotation_degrees else R.string.crop_edge_value,
                                label, selected.annotationValue(field).roundToInt(),
                            ), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                            IconButton({ change(i, decrease) }, Modifier.size(48.dp), enabled = decrease != selected) {
                                Icon(SlimIcons.Minus, stringResource(R.string.adjust_decrease_named, label))
                            }
                            IconButton({ change(i, increase) }, Modifier.size(48.dp), enabled = increase != selected) {
                                Icon(SlimIcons.Plus, stringResource(R.string.adjust_increase_named, label))
                            }
                        }
                    }
                    TextButton(onClick = { index = null; remove(i) }) { Text(stringResource(R.string.image_annotation_remove)) }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.about_close)) } },
    )
}

@Composable
private fun annotationName(index: Int, mark: Mark): String {
    val name = when (mark) {
        is Mark.Shape -> stringResource(mark.kind.labelRes)
        is Mark.Label -> mark.text
        is Mark.Stroke -> stringResource(R.string.image_annotation_stroke)
    }
    return stringResource(R.string.image_annotation_item, index + 1, name)
}

private val ShapeKind.labelRes get() = when (this) {
    ShapeKind.RECTANGLE -> R.string.image_rectangle
    ShapeKind.OVAL -> R.string.image_circle
    ShapeKind.ARROW -> R.string.image_arrow
    ShapeKind.LINE -> R.string.image_line
}

private val AnnotationField.labelRes get() = when (this) {
    AnnotationField.X -> R.string.image_annotation_x
    AnnotationField.Y -> R.string.image_annotation_y
    AnnotationField.WIDTH -> R.string.image_annotation_width
    AnnotationField.HEIGHT -> R.string.image_annotation_height
    AnnotationField.ANGLE -> R.string.image_annotation_angle
    AnnotationField.START_X -> R.string.image_annotation_start_x
    AnnotationField.START_Y -> R.string.image_annotation_start_y
    AnnotationField.END_X -> R.string.image_annotation_end_x
    AnnotationField.END_Y -> R.string.image_annotation_end_y
}
