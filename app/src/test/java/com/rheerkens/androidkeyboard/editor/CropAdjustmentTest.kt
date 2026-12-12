package com.rheerkens.androidkeyboard.editor

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class CropAdjustmentTest {
    @Test fun eachStepChangesOnlyTheChosenEdge() {
        val full = Rect(0f, 0f, 100f, 80f)
        assertEquals(Rect(5f, 0f, 100f, 80f), adjustCropEdge(full, full, CropEdge.LEFT, 5f))
        assertEquals(Rect(0f, 5f, 100f, 80f), adjustCropEdge(full, full, CropEdge.TOP, 5f))
        assertEquals(Rect(0f, 0f, 95f, 80f), adjustCropEdge(full, full, CropEdge.RIGHT, -5f))
        assertEquals(Rect(0f, 0f, 100f, 75f), adjustCropEdge(full, full, CropEdge.BOTTOM, -5f))
    }

    @Test fun clampToImageAndPreserveAMinimumCrop() {
        val full = Rect(0f, 0f, 100f, 80f)
        assertEquals(full, adjustCropEdge(full, full, CropEdge.LEFT, -25f))
        val tiny = Rect(0f, 0f, 3f, 9f)
        assertTrue(adjustCropEdge(tiny, tiny, CropEdge.RIGHT, -100f).width >= 1f)
        assertTrue(adjustCropEdge(full, full, CropEdge.LEFT, 200f).width >= cropMinimumSide(full))
    }
}
