package com.rheerkens.androidkeyboard.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorImageFitTest {
    @Test fun portraitUsesTheExtraHeightWithoutCropping() {
        val area = Size(362f, 489f)
        for (height in listOf(1050f, 1556f)) {
            val image = Rect(0f, 0f, 700f, height)
            val fit = fitOf(area, image, ImageInset.value)
            val before = fitOf(area, image, 16f)
            assertTrue(fit.scale > before.scale)
            assertEquals(8f, fit.toView(0f, 0f).y, .001f)
            assertEquals(area.height - 8f, fit.toView(700f, height).y, .001f)
            assertEquals(area.width / 2, fit.toView(350f, height / 2).x, .001f)
        }
    }

    @Test fun wideOffsetCropUsesTheWidthAndPreservesTouchCoordinates() {
        val crop = Rect(73f, 24f, 1073f, 524f)
        val fit = fitOf(Size(360f, 480f), crop, ImageInset.value)
        assertEquals(8f, fit.toView(crop.left, crop.top).x, .001f)
        assertEquals(352f, fit.toView(crop.right, crop.bottom).x, .001f)
        val point = fit.toImage(Offset(180f, 240f))
        assertEquals(crop.center.x, point.x, .001f)
        assertEquals(crop.center.y, point.y, .001f)
    }

    @Test fun cropHandlesHaveClearanceInBothOrientations() {
        for (view in listOf(Size(360f, 480f), Size(640f, 156f))) {
            val fit = fitOf(view, Rect(0f, 0f, 600f, 600f), CropInset.value)
            val start = fit.toView(0f, 0f)
            val end = fit.toView(600f, 600f)
            assertTrue(start.x >= 9f && start.y >= 9f)
            assertTrue(end.x <= view.width - 9f && end.y <= view.height - 9f)
        }
    }
}
