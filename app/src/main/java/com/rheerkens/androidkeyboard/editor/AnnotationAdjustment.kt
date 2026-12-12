package com.rheerkens.androidkeyboard.editor

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

internal enum class AnnotationField {
    X, Y, WIDTH, HEIGHT, ANGLE, START_X, START_Y, END_X, END_Y,
}

internal fun defaultAnnotation(kind: ShapeKind, area: Area, color: Int, line: Float, fill: Boolean) =
    Mark.Shape(
        kind, area.left + (area.right - area.left) / 4, area.top + (area.bottom - area.top) / 4,
        area.right - (area.right - area.left) / 4, area.bottom - (area.bottom - area.top) / 4,
        color, line, filled = fill && kind.fillable,
    )

internal fun Mark.annotationValue(field: AnnotationField): Float = when (this) {
    is Mark.Shape -> when (field) {
        AnnotationField.X -> centerX
        AnnotationField.Y -> centerY
        AnnotationField.WIDTH -> abs(x2 - x1)
        AnnotationField.HEIGHT -> abs(y2 - y1)
        AnnotationField.ANGLE -> rotation
        AnnotationField.START_X -> x1
        AnnotationField.START_Y -> y1
        AnnotationField.END_X -> x2
        AnnotationField.END_Y -> y2
    }
    is Mark.Label -> if (field == AnnotationField.X) x else y
    is Mark.Stroke -> 0f
}

internal fun Mark.adjustAnnotation(field: AnnotationField, delta: Float, area: Area): Mark {
    return when (this) {
        is Mark.Shape -> when (field) {
            AnnotationField.X -> movedWithin(delta, 0f, area)
            AnnotationField.Y -> movedWithin(0f, delta, area)
            AnnotationField.ANGLE -> rotatedWithin(rotation + delta, area, snapDegrees = 0f)
            AnnotationField.WIDTH, AnnotationField.HEIGHT -> {
                if (!kind.fillable) return this
                fun adjustedEnd(start: Float, end: Float) = start +
                    (abs(end - start) + delta).coerceAtLeast(1f) * if (end < start) -1f else 1f
                val px = if (field == AnnotationField.WIDTH) adjustedEnd(x1, x2) else x2
                val py = if (field == AnnotationField.HEIGHT) adjustedEnd(y1, y2) else y2
                val (x, y) = toWorld(px, py)
                resizedWithin(ShapeHandle.END, x, y, area)
            }
            else -> {
                if (kind.fillable) return this
                val updated = when (field) {
                    AnnotationField.START_X -> copy(x1 = (x1 + delta).coerceIn(area.left, area.right))
                    AnnotationField.START_Y -> copy(y1 = (y1 + delta).coerceIn(area.top, area.bottom))
                    AnnotationField.END_X -> copy(x2 = (x2 + delta).coerceIn(area.left, area.right))
                    AnnotationField.END_Y -> copy(y2 = (y2 + delta).coerceIn(area.top, area.bottom))
                }
                updated.takeUnless { it.x1 == it.x2 && it.y1 == it.y2 } ?: this
            }
        }
        is Mark.Label -> {
            val px = if (field == AnnotationField.X) (x + delta).coerceIn(area.left, area.right - 1f) else x
            val py = if (field == AnnotationField.Y) (y + delta).coerceIn(area.top, area.bottom - 1f) else y
            // Match moving a note by dragging: change its position, never how its text wraps.
            if (px == x && py == y) this else copy(x = px, y = py)
        }
        is Mark.Stroke -> this
    }
}

internal enum class ViewCommand { ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT, PAN_UP, PAN_DOWN, FIT }

internal fun ViewZoom.adjustView(command: ViewCommand, width: Float, height: Float): ViewZoom {
    if (command == ViewCommand.FIT) return ViewZoom()
    if (width <= 0f || height <= 0f) return this
    val factor = when (command) {
        ViewCommand.ZOOM_IN -> 1.25f
        ViewCommand.ZOOM_OUT -> .8f
        else -> 1f
    }
    val offset = when (command) {
        ViewCommand.PAN_LEFT -> Offset(width / 10f, 0f)
        ViewCommand.PAN_RIGHT -> Offset(-width / 10f, 0f)
        ViewCommand.PAN_UP -> Offset(0f, height / 10f)
        ViewCommand.PAN_DOWN -> Offset(0f, -height / 10f)
        else -> Offset.Zero
    }
    return pinch(factor, Offset(width / 2f, height / 2f), offset, width, height)
}
