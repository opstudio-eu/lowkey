package com.rheerkens.androidkeyboard.ime

/** The last word restored by Undo, anchored in the current editor until its next boundary. */
internal data class RestoredWord(val start: Int) {
    fun isAtCursor(context: EditorContext, selection: Pair<Int, Int>?): Boolean {
        val cursor = selection?.first ?: return false
        val length = context.before.takeLastWhile(EditorBridge::isWordChar).length
        return start >= 0 && length > 0 && cursor == selection.second && cursor - length == start
    }
}
