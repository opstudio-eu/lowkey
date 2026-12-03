package com.rheerkens.androidkeyboard.ime

/** Replaces the word across a caret; a selection isn't a word suggestion target. */
internal data class SuggestionEdit(val before: Int, val after: Int, val text: String) {
    fun fits(leftLength: Int, readLimit: Int): Boolean =
        before < readLimit && after < readLimit && before <= leftLength

    companion object {
        fun plan(left: String, right: String, selected: Boolean, suggestion: String, phraseLength: Int = 0): SuggestionEdit? {
            if (selected) return null
            val before = maxOf(phraseLength, left.takeLastWhile(EditorBridge::isWordChar).length)
            // With no left fragment this is a next-word prediction, not a completion.
            val after = if (before == 0) 0 else right.takeWhile(EditorBridge::isWordChar).length
            val lead = if (before == 0 &&
                left.lastOrNull()?.isWhitespace() == false) " " else ""
            val tail = if (right.length == after || right.getOrNull(after)?.let(EditorBridge::isWordChar) == true) " " else ""
            return SuggestionEdit(before, after, lead + suggestion + tail)
        }
    }
}
