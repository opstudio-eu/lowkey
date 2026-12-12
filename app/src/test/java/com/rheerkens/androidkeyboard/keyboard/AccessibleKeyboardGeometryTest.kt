package com.rheerkens.androidkeyboard.keyboard

import org.junit.Assert.*
import org.junit.Test

class AccessibleKeyboardGeometryTest {
    @Test fun ordinaryLayoutIsUnchanged() {
        assertEquals(KeyboardTextMetrics(), keyboardTextMetrics(1f))
        val placement = KeyboardPlacement()
        assertEquals(placement.frame(411f, 900f),
            placement.frame(411f, 900f, text = keyboardTextMetrics(1f)))
    }

    @Test fun largeTextReservesMoreSpaceForKeysAndStatus() {
        val text = keyboardTextMetrics(2f)
        val normal = KeyboardPlacement().frame(411f, 900f, rows = 5)
        val large = KeyboardPlacement().frame(411f, 900f, rows = 5, text = text)
        assertTrue(large.rowHeight >= 60f)
        assertTrue(large.height > normal.height)
        assertTrue(text.stripControls > KeyboardTextMetrics().stripControls)
    }

    @Test fun enlargedKeysLeaveAtLeastThirtyPercentForTheHostInShortWindows() {
        for ((width, height) in listOf(720f to 360f, 320f to 420f))
            for (scale in listOf(1.3f, 1.5f, 2f))
                for (mode in PlacementMode.entries) {
                    val frame = KeyboardPlacement(mode = mode).frame(width, height, rows = 5,
                        text = keyboardTextMetrics(scale))
                    assertTrue("$mode at ${scale}x: ${frame.height} in ${height}dp",
                        height - frame.height >= height * .30f - .01f)
                }
    }

    @Test fun largeTextDoesNotPermanentlyResizeSavedKeysWhenMoving() {
        val text = keyboardTextMetrics(2f)
        val saved = KeyboardPlacement(mode = PlacementMode.FLOATING, floatingRowHeight = 48f)
        val moved = saved.move(411f, 900f, 0f, -8f, text = text)
        assertEquals(48f, moved.floatingRowHeight)
        assertTrue(moved.frame(411f, 900f, text = text).top < saved.frame(411f, 900f, text = text).top)
    }
}
