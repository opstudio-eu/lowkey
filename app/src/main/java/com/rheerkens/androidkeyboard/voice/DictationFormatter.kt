package com.rheerkens.androidkeyboard.voice

import com.rheerkens.androidkeyboard.dictionary.PhraseRule
import com.rheerkens.androidkeyboard.dictionary.PhraseRuleApplier

/** Turns a final transcript into the text inserted in the editor. Pure; no Android types. */
object DictationFormatter {

    data class Result(val text: String, val rulesApplied: Int)

    /**
     * 1. Collapses whitespace.
     * 2. Applies enabled phrase rules when [applyRules] is on.
     * 3. Capitalizes the first letter when [capitalize] is true. Otherwise preserves the
     *    recognizer's case unless a known common word starts a mid-sentence insertion.
     * 4. Restores the exact spelling of saved [terms] (`t3 code` → `T3 Code`, `Adb` → `adb`) when
     *    [matchTermCase] is on.
     */
    fun format(
        raw: String,
        applyRules: Boolean = false,
        rules: List<PhraseRule> = emptyList(),
        matchTermCase: Boolean = false,
        terms: List<String> = emptyList(),
        capitalize: Boolean? = null,
        canLowercaseFirstWord: (String) -> Boolean = { false },
    ): Result {
        var text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return Result("", 0)
        var applied = 0
        if (applyRules) {
            val r = PhraseRuleApplier.apply(text, rules)
            text = r.text
            applied = r.appliedCount
        }
        if (capitalize == true) text = text.replaceFirstChar { it.uppercaseChar() }
        if (capitalize == false) {
            val first = text.takeWhile { it.isLetter() || it == '\'' || it == '’' }.replace('’', '\'')
            val titleCased = first.length > 1 && first[0].isUpperCase() &&
                first.drop(1).all { it.isLowerCase() || it == '\'' }
            if (titleCased && !first.startsWith("I'") &&
                terms.none { it.equals(first, ignoreCase = true) || it.startsWith("$first ", ignoreCase = true) } &&
                canLowercaseFirstWord(first)) text = text.replaceFirstChar { it.lowercaseChar() }
        }
        // Last, so exact spelling wins over sentence capitalization (`adb` stays `adb`).
        if (matchTermCase && terms.isNotEmpty()) {
            val termRules = terms.filter { it.isNotBlank() }
                .mapIndexed { i, t -> PhraseRule(id = -1L - i, spoken = t, written = t.trim()) }
            text = PhraseRuleApplier.apply(text, termRules).text
        }
        return Result(text, applied)
    }

}
