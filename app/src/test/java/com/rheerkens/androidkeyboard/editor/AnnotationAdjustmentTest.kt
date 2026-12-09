package com.rheerkens.androidkeyboard.editor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class AnnotationAdjustmentTest {
    private val canvas = Area(10f, 20f, 210f, 220f)

    @Test fun placeAMarkWithoutRequiringACanvasGesture() {
        val rectangle = defaultAnnotation(ShapeKind.RECTANGLE, canvas, -1, 2f, true)
        assertEquals(110f, rectangle.centerX)
        assertEquals(120f, rectangle.centerY)
        assertEquals(100f, rectangle.x2 - rectangle.x1)
        assertTrue(rectangle.filled)
        assertFalse(defaultAnnotation(ShapeKind.LINE, canvas, -1, 2f, true).filled)
    }

    @Test fun moveResizeAndRotateWithSeparateCommands() {
        val shape = defaultAnnotation(ShapeKind.OVAL, canvas, -1, 2f, false)
        val slid = shape.adjustAnnotation(AnnotationField.X, 10f, canvas) as Mark.Shape
        assertEquals(shape.centerX + 10f, slid.centerX)
        val wider = slid.adjustAnnotation(AnnotationField.WIDTH, 5f, canvas) as Mark.Shape
        assertEquals(105f, wider.x2 - wider.x1, .01f)
        assertEquals(100f, wider.y2 - wider.y1, .01f)
        val turned = wider.adjustAnnotation(AnnotationField.ANGLE, 15f, canvas) as Mark.Shape
        assertEquals(15f, turned.rotation)
    }

    @Test fun endpointAndNoteMovementStayOnTheImage() {
        val arrow = defaultAnnotation(ShapeKind.ARROW, canvas, -1, 2f, false)
        val changed = arrow.adjustAnnotation(AnnotationField.END_Y, 300f, canvas) as Mark.Shape
        assertEquals(canvas.bottom, changed.y2)
        assertEquals(arrow.y1, changed.y1)
        val note = Mark.Label(25f, 50f, "Example", -1, 20f, 150f)
        val moved = note.adjustAnnotation(AnnotationField.X, 500f, canvas) as Mark.Label
        assertTrue(moved.x < canvas.right)
        assertEquals(note.text, moved.text)
    }

    @Test fun changingNotePositionDoesNotChangeLineWrapping() {
        val note = Mark.Label(25f, 50f, "Example", -1, 20f, 50f)
        val moved = note.adjustAnnotation(AnnotationField.X, 10f, canvas)
            .adjustAnnotation(AnnotationField.Y, 5f, canvas) as Mark.Label
        assertEquals(35f, moved.x)
        assertEquals(55f, moved.y)
        assertEquals(note.maxWidth, moved.maxWidth)
    }

    @Test fun zoomAndPanCanBeAppliedWithoutAPinch() {
        val zoomed = ViewZoom().adjustView(ViewCommand.ZOOM_IN, 400f, 200f)
        assertTrue(zoomed.zoom > 1f)
        assertEquals(zoomed, zoomed.adjustView(ViewCommand.PAN_LEFT, 400f, 200f)
            .adjustView(ViewCommand.PAN_RIGHT, 400f, 200f))
        assertEquals(ViewZoom(), zoomed.adjustView(ViewCommand.FIT, 400f, 200f))
        assertEquals(Offset.Zero, ViewZoom().adjustView(ViewCommand.PAN_DOWN, 400f, 200f).pan)
    }
}
