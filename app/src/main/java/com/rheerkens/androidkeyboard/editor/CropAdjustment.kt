package com.rheerkens.androidkeyboard.editor

import androidx.compose.ui.geometry.Rect

internal enum class CropEdge { LEFT, TOP, RIGHT, BOTTOM }

internal fun cropMinimumSide(full: Rect): Float =
    minOf(full.width, full.height).let { (it * .08f).coerceIn(minOf(1f, it), it) }

/** Shift one edge in image coordinates, leaving the other three edges unchanged. */
internal fun adjustCropEdge(crop: Rect, full: Rect, edge: CropEdge, delta: Float): Rect {
    val min = cropMinimumSide(full)
    return when (edge) {
        CropEdge.LEFT -> crop.copy(left = (crop.left + delta).coerceIn(full.left, (crop.right - min).coerceAtLeast(full.left)))
        CropEdge.TOP -> crop.copy(top = (crop.top + delta).coerceIn(full.top, (crop.bottom - min).coerceAtLeast(full.top)))
        CropEdge.RIGHT -> crop.copy(right = (crop.right + delta).coerceIn((crop.left + min).coerceAtMost(full.right), full.right))
        CropEdge.BOTTOM -> crop.copy(bottom = (crop.bottom + delta).coerceIn((crop.top + min).coerceAtMost(full.bottom), full.bottom))
    }
}
