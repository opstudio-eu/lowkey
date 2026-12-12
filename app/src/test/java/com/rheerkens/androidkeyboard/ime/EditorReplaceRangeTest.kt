package com.rheerkens.androidkeyboard.ime

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.InputConnection
import com.rheerkens.androidkeyboard.ai.FieldText
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rewrite's Replace: it writes only over the very text it rewrote. */
class EditorReplaceRangeTest {
    /** A text field; [shortBefore] makes it give less text before the cursor than it has, as some editors do. */
    private class Editor(var text: String, var selStart: Int, var selEnd: Int = selStart, val shortBefore: Int? = null) {
        var withholdSelection = false
        var withholdSnapshot = false
        val connection = Proxy.newProxyInstance(InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            when (method.name) {
                "finishComposingText", "beginBatchEdit", "endBatchEdit" -> true
                "setSelection" -> {
                    selStart = args!![0] as Int
                    selEnd = args[1] as Int
                    true
                }
                "getSelectedText" -> if (withholdSelection || selStart == selEnd) null else text.substring(selStart, selEnd)
                "getTextBeforeCursor" -> text.substring(0, selStart).takeLast(minOf(args!![0] as Int, shortBefore ?: Int.MAX_VALUE))
                "getTextAfterCursor" -> text.substring(selEnd).take(args!![0] as Int)
                "getExtractedText" -> if (withholdSnapshot) null else ExtractedText().also {
                    it.text = text
                    it.startOffset = 0
                    it.selectionStart = selStart
                    it.selectionEnd = selEnd
                }
                "commitText" -> {
                    text = text.substring(0, selStart) + args!![0] + text.substring(selEnd)
                    selStart = selStart + args[0].toString().length
                    selEnd = selStart
                    true
                }
                else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
            }
        } as InputConnection
    }

    private fun bridge(editor: Editor) = EditorBridge { editor.connection }.apply {
        editorInfo = EditorInfo().apply { packageName = "test.editor"; fieldId = 1 }
    }

    @Test
    fun replacesTheWholeField() {
        val editor = Editor("hey can u send it", selStart = 17)
        val b = bridge(editor)
        val field = b.fieldText(17, 17)!!
        assertTrue(b.replaceRange(b.captureTarget()!!, field.start, field.end, field.source, "Could you send it?", whole = true))
        assertEquals("Could you send it?", editor.text)
    }

    @Test
    fun replacesOnlyTheSelection() {
        val editor = Editor("Please send the report by Friday.", selStart = 16, selEnd = 22)
        val b = bridge(editor)
        val field = b.fieldText(16, 22)!!
        assertEquals("report", field.source)
        assertTrue(b.replaceRange(b.captureTarget()!!, field.start, field.end, field.source, "quarterly report"))
        assertEquals("Please send the quarterly report by Friday.", editor.text)
    }

    @Test
    fun theWholeFieldIsReplacedOnlyWhileNothingWasAdded() {
        val editor = Editor("hello", selStart = 5)
        val b = bridge(editor)
        val field = b.fieldText(5, 5)!!
        editor.text = "hello world"
        assertFalse(b.replaceRange(b.captureTarget()!!, field.start, field.end, field.source, "Hello.", whole = true))
        assertEquals("hello world", editor.text)
    }

    @Test
    fun anEditorThatGivesLessTextIsNotReadAsWhole() {
        // It has "Dear Sam, " before the cursor but gives only "Sam, ": the whole field can't be known.
        val editor = Editor("Dear Sam, see you", selStart = 10, shortBefore = 5)
        assertEquals(null, bridge(editor).fieldText(10, 10))
    }

    @Test
    fun usesOnlyTheSelectionEvenWhenTheSeparateSelectionReadIsUnavailable() {
        val editor = Editor("private words change me private words", 23, 14)
        editor.withholdSelection = true
        // The last cursor update still said there was no selection.
        assertEquals(FieldText("change me", 14, true), bridge(editor).fieldText(0, 0))
    }

    @Test
    fun neverSubstitutesSurroundingWordsForAnUnreadableSelection() {
        val editor = Editor("private words change me private words", 14, 23)
        editor.withholdSnapshot = true
        editor.withholdSelection = true
        assertEquals(null, bridge(editor).fieldText(14, 23))
        // A stale caret at the start of the actual selection must not expose both sides.
        assertEquals(null, bridge(editor).fieldText(14, 14))
        editor.withholdSelection = false
        assertEquals(FieldText("change me", 14, true), bridge(editor).fieldText(23, 14))
        assertEquals(null, bridge(editor).fieldText(14, 22))
    }

    @Test
    fun insertRequiresACurrentCaretAndNeverReplacesSelectedText() {
        val editor = Editor("Code: old", 6, 9)
        val b = bridge(editor)
        val target = b.captureTarget()!!
        assertFalse(b.insertAtCursor(target, "1234"))
        assertEquals("Code: old", editor.text)
        editor.selStart = 9
        editor.withholdSnapshot = true
        assertFalse(b.insertAtCursor(target, "1234"))
        editor.withholdSnapshot = false
        assertTrue(b.insertAtCursor(target, "1234"))
        assertEquals("Code: old 1234", editor.text)
    }

    @Test
    fun leavesTextAloneWhenItIsNoLongerThere() {
        val editor = Editor("Please send the report by Friday.", selStart = 16, selEnd = 22)
        val b = bridge(editor)
        val field = b.fieldText(16, 22)!!
        // Edited meanwhile: something else now sits at those positions.
        editor.text = "Hi! Please send the report by Friday."
        editor.selStart = 3
        editor.selEnd = 3
        assertFalse(b.replaceRange(b.captureTarget()!!, field.start, field.end, field.source, "quarterly report"))
        assertEquals("Hi! Please send the report by Friday.", editor.text)
        // Nothing moved: the cursor stays where the user left it.
        assertEquals(3 to 3, editor.selStart to editor.selEnd)
        assertEquals(FieldText("report", 16, true), field)
    }
}
