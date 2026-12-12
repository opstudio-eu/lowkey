package com.rheerkens.androidkeyboard.ime

import android.view.KeyEvent.*

internal enum class HardwareShortcut { DICTATE, CANCEL_DICTATION, RECOVER, CLIPBOARD, OLDER, NEWER, PASTE, CLOSE }

/** Reserve exact modifier chords only. Right Alt can be AltGr on international layouts. */
internal fun hardwareShortcut(keyCode: Int, metaState: Int, choosingClip: Boolean, enabled: Boolean = true): HardwareShortcut? {
    if (!enabled) return null
    val shift = metaState and META_SHIFT_MASK != 0
    val ctrl = metaState and META_CTRL_MASK != 0
    val alt = metaState and META_ALT_MASK != 0
    if (metaState and (META_META_MASK or META_SYM_ON or META_FUNCTION_ON or META_ALT_RIGHT_ON) != 0) return null
    if (ctrl && alt) return when (keyCode) {
        KEYCODE_D -> if (shift) HardwareShortcut.CANCEL_DICTATION else HardwareShortcut.DICTATE
        KEYCODE_R -> if (!shift) HardwareShortcut.RECOVER else null
        KEYCODE_V -> if (!shift) HardwareShortcut.CLIPBOARD else null
        else -> null
    }
    if (!choosingClip || ctrl || alt || shift) return null
    return when (keyCode) {
        KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_DOWN -> HardwareShortcut.OLDER
        KEYCODE_DPAD_LEFT, KEYCODE_DPAD_UP -> HardwareShortcut.NEWER
        KEYCODE_ENTER, KEYCODE_NUMPAD_ENTER, KEYCODE_DPAD_CENTER -> HardwareShortcut.PASTE
        KEYCODE_ESCAPE, KEYCODE_BACK -> HardwareShortcut.CLOSE
        else -> null
    }
}
