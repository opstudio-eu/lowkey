package com.rheerkens.androidkeyboard.voice

import android.content.res.Resources
import com.rheerkens.androidkeyboard.R

/** Short status notes for the one-row voice panel and the keys-mode strip. */
object VoiceNotes {
    fun outcome(resources: Resources, outcome: VoiceOutcome): String = with(resources) {
        when (outcome) {
            is VoiceOutcome.Inserted -> if (outcome.rulesApplied == 0) {
                getQuantityString(R.plurals.voice_note_inserted, outcome.words, outcome.words)
            } else {
                val words = getQuantityString(R.plurals.voice_note_word_count, outcome.words, outcome.words)
                val rules = getQuantityString(R.plurals.voice_note_rules, outcome.rulesApplied, outcome.rulesApplied)
                getString(R.string.voice_note_with_rules, words, rules)
            }
            VoiceOutcome.NoSpeech -> getString(R.string.voice_note_no_speech)
            is VoiceOutcome.Recoverable -> getString(R.string.voice_note_recover)
            is VoiceOutcome.Notice -> outcome.text
            is VoiceOutcome.Cancelled -> when {
                outcome.error != null -> getString(R.string.voice_note_failed, outcome.error)
                outcome.leftInEditor -> getQuantityString(
                    R.plurals.voice_note_left_in_field, outcome.wordsDiscarded, outcome.wordsDiscarded,
                )
                outcome.wordsDiscarded == 0 -> getString(R.string.voice_note_cancelled)
                else -> getQuantityString(R.plurals.voice_note_cancelled_words, outcome.wordsDiscarded, outcome.wordsDiscarded)
            }
        }
    }

    /** `0:07`, `1:05`. */
    fun elapsed(ms: Long): String {
        val secs = (ms.coerceAtLeast(0) / 1000).toInt()
        return "%d:%02d".format(secs / 60, secs % 60)
    }

}
