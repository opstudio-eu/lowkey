package com.rheerkens.androidkeyboard.keyboard

import com.rheerkens.androidkeyboard.keyboard.ui.previewTextPages
import com.rheerkens.androidkeyboard.keyboard.ui.clipChipLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewTextPagesTest {
    @Test fun shortTextStaysInOnePiece() {
        val text = "  Two lines\nétude • laatste regel  "
        assertEquals(listOf(text), previewTextPages(text))
    }

    @Test fun longTextStaysCompleteAndNeverSplitsAPair() {
        val text = "x".repeat(1599) + "📎" + "y".repeat(1598) + "\r\n" + "fin".repeat(3900)
        val pages = previewTextPages(text)
        assertEquals(text, pages.joinToString(""))
        assertTrue(pages.all { it.length in 1..1600 })
        assertFalse(pages.any { it.last().isHighSurrogate() || it.first().isLowSurrogate() })
        assertFalse(pages.zipWithNext().any { (left, right) -> left.endsWith('\r') && right.startsWith('\n') })
    }

    @Test fun chipIsBoundedButPreviewKeepsAllTwentyThousandCharacters() {
        val text = "a".repeat(119) + "😀" + "b".repeat(19_879)
        val label = clipChipLabel(text)
        assertEquals("a".repeat(119) + "…", label)
        assertEquals(text, previewTextPages(text).joinToString(""))
    }
}
