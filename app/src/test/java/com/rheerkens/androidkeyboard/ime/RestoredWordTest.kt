package com.rheerkens.androidkeyboard.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoredWordTest {
    @Test fun anEditedRestoredWordStillKeepsItsSpelling() {
        val restored = RestoredWord(start = 7)
        assertTrue(restored.isAtCursor(EditorContext("please teh"), 10 to 10))
        assertTrue(restored.isAtCursor(EditorContext("please tehe"), 11 to 11))
        assertTrue(restored.isAtCursor(EditorContext("please te"), 9 to 9))
    }

    @Test fun protectionDoesNotApplyToAnotherWordOrSelection() {
        val restored = RestoredWord(start = 7)
        assertFalse(restored.isAtCursor(EditorContext("please teh "), 11 to 11))
        assertFalse(restored.isAtCursor(EditorContext("please teh tehe"), 15 to 15))
        assertFalse(restored.isAtCursor(EditorContext("please teh"), 10 to 14))
        assertFalse(restored.isAtCursor(EditorContext("please teh"), null))
    }
}
