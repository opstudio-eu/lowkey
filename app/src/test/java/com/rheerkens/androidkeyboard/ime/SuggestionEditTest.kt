package com.rheerkens.androidkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionEditTest {
    @Test fun replacesBothSidesWithoutDisturbingPunctuationOrWhitespace() {
        assertEquals(SuggestionEdit(4, 3, "Meeting"), SuggestionEdit.plan("Meet", "ing, tomorrow", false, "Meeting"))
        assertEquals(SuggestionEdit(4, 3, "Meeting"), SuggestionEdit.plan("Meet", "ing tomorrow", false, "Meeting"))
        assertEquals(SuggestionEdit(4, 3, "Meeting "), SuggestionEdit.plan("Meet", "ing", false, "Meeting"))
    }

    @Test fun refusesSelectionsAndDoesNotDoubleExistingSpaces() {
        assertNull(SuggestionEdit.plan("before ", ", after", true, "new"))
        assertNull(SuggestionEdit.plan("he", "", true, "hello"))
        assertNull(SuggestionEdit.plan("he", "ld", true, "hello"))
        assertEquals(SuggestionEdit(3, 0, "new"), SuggestionEdit.plan("before old", " after", false, "new"))
        assertEquals(SuggestionEdit(0, 0, " next"), SuggestionEdit.plan("Hello.", " today", false, "next"))
    }

    @Test fun insertsNextWordBeforeExistingTextAndOnlyReplacesACompletePhrase() {
        assertEquals(SuggestionEdit(0, 0, "next "), SuggestionEdit.plan("Hello ", "world", false, "next"))
        assertEquals(SuggestionEdit(15, 0, "Jetpack Compose"),
            SuggestionEdit.plan("Use jetpack compose", ".", false, "Jetpack Compose", phraseLength = 15))
        assertEquals(false, SuggestionEdit(4, 49, "replacement").fits(10, 49))
        assertEquals(false, SuggestionEdit(49, 0, "replacement").fits(49, 49))
        assertEquals(true, SuggestionEdit(4, 3, "Meeting").fits(4, 49))
    }
}
