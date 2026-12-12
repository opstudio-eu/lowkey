package com.rheerkens.androidkeyboard.ai

import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenCaptureTest {
    @Test fun packsOnlyVisiblePixelsEvenWithPaddingAndAnUnpaddedLastRow() {
        val source = ByteBuffer.wrap(byteArrayOf(99, 1, 2, 3, 4, 90, 91, 92, 93, 5, 6, 7, 8))
        source.position(1)
        val pixels = screenPixels(source, width = 1, height = 2, rowStride = 8)!!
        assertEquals(1, source.position())
        assertEquals(8, pixels.remaining())
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), ByteArray(8).also { pixels.get(it) })
    }

    @Test fun handlesTightlyPackedRowsAndRefusesIncompleteFrames() {
        val source = ByteBuffer.wrap(ByteArray(16) { it.toByte() })
        val pixels = screenPixels(source, width = 2, height = 2, rowStride = 8)!!
        assertArrayEquals(source.array(), ByteArray(16).also { pixels.get(it) })
        assertNull(screenPixels(source, width = 2, height = 2, rowStride = 7))
        assertNull(screenPixels(source, width = 2, height = 2, rowStride = 12))
    }

    @Test fun liveScreenshotsStayOutOfDraftsAndOtherActions() {
        val picture = InputImage(byteArrayOf(1), "image/png")
        val photo = PromptImage(1, picture, null)
        val capture = PromptImage(2, picture, null, fromScreen = true)
        val pasted = PromptImage(3, picture, null)
        assertEquals(listOf(photo, pasted), listOf(photo, capture, pasted).withoutScreenCaptures())
        assertEquals(emptyList<PromptImage>(), listOf(capture).withoutScreenCaptures())
    }
}
