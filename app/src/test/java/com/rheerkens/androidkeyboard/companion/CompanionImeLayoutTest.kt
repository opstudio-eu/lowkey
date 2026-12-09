package com.rheerkens.androidkeyboard.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionImeLayoutTest {
    @Test fun smallWindowsKeepNavigationWhenTheImeIsHidden() {
        assertFalse(shouldCompactCompanionForIme(240, 0f))
    }

    @Test fun shortAreaAboveImeUsesOnlyTheStatusBar() {
        assertTrue(shouldCompactCompanionForIme(411, 302f))
        assertTrue(shouldCompactCompanionForIme(320, 200f))
    }

    @Test fun tallAreaAboveImeKeepsPageHeader() {
        assertFalse(shouldCompactCompanionForIme(850, 335f))
    }
}
