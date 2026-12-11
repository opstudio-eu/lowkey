package com.rheerkens.androidkeyboard.ime

import android.view.KeyEvent.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HardwareShortcutTest {
    private val chord = META_CTRL_ON or META_ALT_LEFT_ON

    @Test fun explicitChordsAndCancel() {
        assertEquals(HardwareShortcut.DICTATE, hardwareShortcut(KEYCODE_D, chord, false))
        assertEquals(HardwareShortcut.CANCEL_DICTATION, hardwareShortcut(KEYCODE_D, chord or META_SHIFT_ON, false))
        assertEquals(HardwareShortcut.RECOVER, hardwareShortcut(KEYCODE_R, chord, false))
        assertEquals(HardwareShortcut.CLIPBOARD, hardwareShortcut(KEYCODE_V, chord, false))
    }

    @Test fun ordinaryTypingAndAltGrRemainAvailableToHost() {
        assertNull(hardwareShortcut(KEYCODE_D, 0, false))
        assertNull(hardwareShortcut(KEYCODE_V, META_CTRL_ON, true))
        assertNull(hardwareShortcut(KEYCODE_V, META_CTRL_ON or META_ALT_RIGHT_ON, false))
        assertNull(hardwareShortcut(KEYCODE_V, chord or META_META_ON, false))
        assertNull(hardwareShortcut(KEYCODE_R, chord or META_SHIFT_ON, false))
    }

    @Test fun navigationOnlyBelongsToOpenChooser() {
        assertNull(hardwareShortcut(KEYCODE_DPAD_LEFT, 0, false))
        assertNull(hardwareShortcut(KEYCODE_ENTER, 0, false))
        assertNull(hardwareShortcut(KEYCODE_ESCAPE, 0, false))
        assertEquals(HardwareShortcut.OLDER, hardwareShortcut(KEYCODE_DPAD_RIGHT, META_CAPS_LOCK_ON, true))
        assertEquals(HardwareShortcut.NEWER, hardwareShortcut(KEYCODE_DPAD_LEFT, 0, true))
        assertEquals(HardwareShortcut.PASTE, hardwareShortcut(KEYCODE_ENTER, 0, true))
        assertEquals(HardwareShortcut.CLOSE, hardwareShortcut(KEYCODE_ESCAPE, 0, true))
        assertNull(hardwareShortcut(KEYCODE_DPAD_LEFT, META_SHIFT_ON, true))
    }
    @Test fun disabledShortcutsLeaveBothChordsAndNavigationToTheHost() {
        for (code in listOf(KEYCODE_D, KEYCODE_R, KEYCODE_V)) {
            assertNull(hardwareShortcut(code, META_CTRL_ON or META_ALT_LEFT_ON, false, enabled = false))
        }
        assertNull(hardwareShortcut(KEYCODE_ENTER, 0, true, enabled = false))
    }
}
