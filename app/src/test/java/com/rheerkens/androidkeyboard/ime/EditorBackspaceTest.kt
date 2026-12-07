package com.rheerkens.androidkeyboard.ime

import android.view.inputmethod.InputConnection
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

/**
 * An editor like Samsung Notes: it overrides deleteSurroundingText but not
 * deleteSurroundingTextInCodePoints, whose inherited version deletes nothing there.
 */
class EditorBackspaceTest {
    private var text = ""
    private val keys = mutableListOf<Int>()

    private val connection = Proxy.newProxyInstance(InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
        when (method.name) {
            "getSelectedText" -> null
            "getTextBeforeCursor" -> text.takeLast(args!![0] as Int)
            "deleteSurroundingText" -> { text = text.dropLast(args!![0] as Int); true }
            "deleteSurroundingTextInCodePoints" -> true
            "sendKeyEvent" -> { keys += (args!![0] as android.view.KeyEvent).action; true }
            else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
        }
    } as InputConnection

    @Test fun backspaceDeletesOneCharacterInAnEditorWithoutCodePointDeletes() {
        text = "Hello"
        EditorBridge { connection }.deleteBackward()
        assertEquals("Hell", text)
    }

    @Test fun backspaceDeletesBothHalvesOfASurrogatePair() {
        text = "Hi 😀"
        EditorBridge { connection }.deleteBackward()
        assertEquals("Hi ", text)
    }

    @Test fun backspaceInAnEmptyFieldStillSendsADeleteKey() {
        text = ""
        EditorBridge { connection }.deleteBackward()
        assertEquals(2, keys.size)
    }
}
