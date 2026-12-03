package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.dictionary.PersonalTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsAndDictionaryTextTest {
    private val terms = listOf(
        PersonalTerm(1, "T3 Code", addedAt = 10),
        PersonalTerm(2, "ViewModel", addedAt = 30),
        PersonalTerm(3, "adb", addedAt = 20),
    )

    @Test fun countsUseSingularForOne() {
        assertEquals("0 words", countLabel(0, "word", "words"))
        assertEquals("1 word", countLabel(1, "word", "words"))
        assertEquals("2 words", countLabel(2, "word", "words"))
    }

    @Test fun searchIgnoresCaseAndSpacesAndListsNewestFirst() {
        assertEquals(listOf(2L, 3L, 1L), filterTerms(terms, "").map { it.id })
        assertEquals(listOf(1L), filterTerms(terms, "  t3 ").map { it.id })
        assertEquals(listOf(2L, 1L), filterTerms(terms, "O").map { it.id })
    }

    @Test fun termValidationFollowsTheStore() {
        assertEquals(TermError.MISSING, termError("   ", terms, null))
        assertEquals(TermError.TOO_LONG, termError("x".repeat(49), terms, null))
        assertNull(termError("x".repeat(48), terms, null))
        assertEquals(TermError.DUPLICATE, termError(" ViewModel ", terms, null))
        // Exact spelling counts: another casing is a separate word, and a word may keep its own text.
        assertNull(termError("viewmodel", terms, null))
        assertNull(termError("ViewModel", terms, 2))
        assertEquals(TermError.DUPLICATE, termError("adb", terms, 2))
    }

    @Test fun ruleStatusShowsInactiveRulesKeepTheirChoice() {
        assertEquals(R.string.languages_on, ruleStatus(enabled = true, active = true))
        assertEquals(R.string.languages_off, ruleStatus(enabled = false, active = true))
        assertEquals(R.string.languages_off, ruleStatus(enabled = false, active = false))
        assertEquals(R.string.dictionary_rule_inactive, ruleStatus(enabled = true, active = false))
    }
}
