package com.rheerkens.androidkeyboard.dictionary

import java.util.WeakHashMap

/** One suggestion slot. [isPersonal] marks saved terms; [isLiteral] marks the typed word itself. */
data class Suggestion(
    val text: String,
    val isPersonal: Boolean = false,
    val isLiteral: Boolean = false,
    /** Characters before the cursor this replaces (a saved multi-word term); 0 = the current word. */
    val replaceChars: Int = 0,
    /** Non-null only for a catalog-backed emoji that requires an explicit tap. */
    val emojiName: String? = null,
)

/**
 * Suggestions and autocorrect over a language [Lexicon] (AOSP word list) plus personal terms.
 * Personal terms keep their exact case and rank first; dictionary words follow the typed case
 * (`Kot` → `Kotlin`, `KO` → `KOTLIN`). Unknown words get spelling corrections from [Corrector].
 * [lexicon] is a provider so the word list can load in the background; [keys] are the letter
 * keys typed on, whose neighbours count as likely slips.
 */
class Suggester(private val lexicon: () -> Lexicon, private val keys: KeyGrid = KeyGrid.QWERTY,
    private val secondaryLexicons: () -> List<Lexicon> = { emptyList() },
    private val dictionariesReady: Boolean = true) {
    /** A suggester over a fixed word list, most frequent first (tests and fallbacks). */
    constructor(words: List<String>) : this(constant(Lexicon.fromWords(words)))

    /**
     * Spelling searches already done, per word list by lowercase word and candidate count. One
     * keystroke asks [autocorrection] and [suggest] for the same search, the slowest step of both.
     * Word lists are weak keys, so the results never keep a replaced list in memory.
     */
    private val searches = WeakHashMap<Lexicon, HashMap<Pair<String, Int>, List<Correction>>>()

    /** [Corrector.corrections] with this suggester's keys, done once per word list and word. */
    private fun corrections(typed: String, lexicon: Lexicon, limit: Int, checkActive: () -> Unit): List<Correction> {
        val key = typed.lowercase() to limit
        synchronized(searches) { searches[lexicon]?.get(key) }?.let { return it }
        val found = Corrector.corrections(typed, lexicon, limit, keys, checkActive)
        synchronized(searches) {
            val done = searches.getOrPut(lexicon) { HashMap() }
            if (done.size >= MAX_SEARCHES) done.clear()
            done[key] = found
        }
        return found
    }

    /** Ranked candidates for [typed], best first. Empty [typed] returns newest personal terms. */
    @JvmOverloads
    fun suggest(typed: String, terms: List<PersonalTerm>, limit: Int = 3,
        checkActive: () -> Unit = {}): List<Suggestion> {
        if ('’' in typed) {
            return suggest(typed.replace('’', '\''), terms, limit, checkActive).map {
                if (it.isPersonal) it else it.copy(text = it.text.replace('\'', '’'))
            }
        }
        checkActive()
        val newestFirst = terms.sortedByDescending { it.addedAt }
        if (typed.isEmpty()) {
            return newestFirst.take(limit).map { Suggestion(it.text, isPersonal = true) }
        }
        val lower = typed.lowercase()
        val seen = HashSet<String>()
        val out = ArrayList<Suggestion>()
        fun add(s: Suggestion) {
            if (out.size < limit && seen.add(s.text.lowercase())) out += s
        }

        // 1. Personal terms whose whole text starts with the prefix (e.g. "t3" → "T3 Code").
        newestFirst.filter { it.text.lowercase().startsWith(lower) && it.text.length > typed.length }
            .sortedBy { it.text.length }
            .forEach { add(Suggestion(it.text, isPersonal = true)) }
        if (out.size >= limit) return out
        // 2. Exact personal term with different case ("viewmodel" → "ViewModel").
        for (term in newestFirst) {
            if (term.text.equals(typed, ignoreCase = true) && term.text != typed) {
                add(Suggestion(term.text, isPersonal = true))
                if (out.size >= limit) return out
            }
        }
        // 3. Personal multiword terms where a later word starts with the prefix ("comp" → "Jetpack Compose").
        for (term in newestFirst) {
            if (' ' in term.text && term.text.split(' ').drop(1).any { it.lowercase().startsWith(lower) }) {
                add(Suggestion(term.text, isPersonal = true))
                if (out.size >= limit) return out
            }
        }
        val lexicons = listOf(lexicon()) + secondaryLexicons()
        // Explicit safe corrections and contractions (`cant` → `can't`, `its` → `it's`) must
        // survive prefix completions.
        lexicons.mapNotNull { it.whitelist[lower] }.forEach { add(Suggestion(matchCase(typed, it))) }
        // Short words don't go through spelling-distance search. Offer an accented form as a
        // tap target, but don't decide whether an ambiguous word like "ou" should become "où".
        if (lower.length <= 2 && lower.all(Char::isLetter)) {
            run {
                val lex = lexicons.first()
                val folded = lex.folding.fold(lower)
                var best: String? = null
                var frequency = -1
                lex.forEachAccentedForm(folded) { word, normalized, count ->
                    if (word.firstOrNull()?.isLowerCase() == true && normalized != lower &&
                        normalized.length == lower.length && count > frequency &&
                        lower.indices.all { i -> lower[i] == folded[i] || lower[i] == normalized[i] }) {
                        best = word
                        frequency = count
                    }
                }
                best?.let { add(Suggestion(matchCase(typed, it))) }
            }
        }
        if (out.size >= limit) return out
        val isWord = Corrector.looksLikeAWord(typed)
        if (isWord) {
            interleave(lexicons.map { lex -> Corrector.apostropheForms(typed, lex).map { it.first } })
                .forEach { add(Suggestion(it)) }
            if (out.size >= limit) return out
        }
        // The first completion always precedes any spelling search. If it fills the strip,
        // there is no need to scan any of the language pools.
        val completions = interleave(lexicons.map { lex -> lex.completions(typed, limit * 2).map { it.first } })
        if (completions.isNotEmpty()) {
            add(Suggestion(matchCase(typed, completions.first())))
            if (out.size >= limit) return out
        }
        val corrections = if (isWord && lexicons.none { it.contains(typed) }) {
            interleave(lexicons.map { lex ->
                checkActive()
                listOfNotNull(lex.whitelist[lower]) + corrections(typed, lex, limit, checkActive).map { it.word }
            })
        } else emptyList()
        // 4. Keep the best completion, but reserve a slot for a spelling correction: a typo
        //    can also happen to prefix a rare word ("teh" → "tehran" versus "the").
        if (completions.isNotEmpty()) {
            corrections.firstOrNull()?.let { add(Suggestion(matchCase(typed, it))) }
            completions.drop(1).forEach { word -> add(Suggestion(matchCase(typed, word))) }
        }
        corrections.forEach { add(Suggestion(matchCase(typed, it))) }
        return out
    }

    /**
     * What autocorrect should turn [word] into when Space is pressed, or null to leave it.
     * 1. A word saved exactly is never changed (`ADB` stays `ADB` even if `adb` is saved too).
     * 2. A saved term with different case wins (`viewmodel` → `ViewModel`).
     * 3. A dictionary rule of the keyboard's language (`dont` → `don't`, Polish `juz` → `już`).
     * 4. A close match to a single-word saved term (`kotln` → `Kotlin`).
     * 5. The dictionary corrector (`teh` → `the`), conservative by design. When the languages
     *    typed in disagree, the clearly stronger fix wins; a close call leaves the word alone.
     */
    @JvmOverloads
    fun autocorrection(word: String, terms: List<PersonalTerm>, atSentenceStart: Boolean = true,
        checkActive: () -> Unit = {}): String? = decide(word, terms, atSentenceStart, search = true, checkActive)

    /**
     * [autocorrection] without the spelling search: a few hash lookups, for a Space pressed
     * before the background search has finished. Returns a fix only when [autocorrection] would
     * return the same one (`dont` → `don't`), else null.
     */
    fun quickAutocorrection(word: String, terms: List<PersonalTerm>, atSentenceStart: Boolean = true): String? =
        decide(word, terms, atSentenceStart, search = false) {}

    private fun decide(word: String, terms: List<PersonalTerm>, atSentenceStart: Boolean, search: Boolean,
        checkActive: () -> Unit): String? {
        checkActive()
        if (terms.any { it.text == word }) return null
        terms.firstOrNull { it.text.equals(word, ignoreCase = true) }?.let { return it.text }
        if ('’' in word) {
            return decide(word.replace('’', '\''), terms, atSentenceStart, search, checkActive)?.replace('\'', '’')
        }
        // Missing words in a temporary fallback list must not look like foreign-language typos.
        if (!dictionariesReady) return null
        val lex = lexicon()
        val secondary = secondaryLexicons()
        val primaryRule = Corrector.rule(word, lex, atSentenceStart)
        // A valid word in another participating language is not a typo in this one, unless it is
        // rare there and this language has a sure fix (`im`, odd in Dutch, is `I'm` in English).
        if (secondary.any { other ->
                other.contains(word) &&
                    (primaryRule !is Corrector.Rule.Replace || (other.frequency(word) ?: 0) >= RARE_IN_OTHER_LANGUAGE)
            }) return null
        if (primaryRule is Corrector.Rule.Replace) {
            // Another language's sure fix that differs (German `Probe`, Polish `próbę`) is a tie.
            val conflict = secondary.any { other ->
                (Corrector.rule(word, other, atSentenceStart) as? Corrector.Rule.Replace)?.word.let { it != null && it != primaryRule.word }
            }
            return primaryRule.word.takeIf { !conflict }
        }
        if (Corrector.looksLikeAWord(word) && word.length >= 4 && !lex.contains(word)) {
            // Edit distances to every saved term are too slow for the input thread; without
            // them a saved term could still win, so the quick answer is "not sure".
            if (!search && terms.any { ' ' !in it.text }) return null
            if (terms.isNotEmpty()) {
                val lower = word.lowercase()
                var best: String? = null
                var distance = Double.MAX_VALUE
                for (term in terms) {
                    if (' ' in term.text) continue
                    val d = Corrector.distance(lower, term.text.lowercase(), 1.0, keys, lex.folding)
                    if (d <= 1.0 && d < distance) {
                        best = term.text
                        distance = d
                    }
                }
                if (best != null) return best
            }
        }
        // Preserve language-specific casing/accent rules for known words in the active language.
        if (primaryRule == Corrector.Rule.Keep && lex.contains(word)) return null
        // Two common words written as one (Dutch `thuiswerkdag`) are a word, though not in the list,
        // unless a common whole word is very close: `onderwerk` is a slip of `onderwerp`.
        val compound = (listOf(lex) + secondary).any { Compounds.isCompound(word, it) }
        val fixes = (listOf(lex) + secondary).mapNotNull { language ->
            checkActive()
            if (search) {
                // The keyboard's own language is the likelier one: `dne` is `done`, not Dutch `de`.
                Corrector.autoFix(word, language, atSentenceStart, keys, checkActive,
                    search = { corrections(word, language, Corrector.AUTOFIX_CANDIDATES, checkActive) })
                    ?.let { if (language === lex) it.copy(score = it.score + PRIMARY_LEAD) else it }
            } else {
                (Corrector.rule(word, language, atSentenceStart) as? Corrector.Rule.Replace)
                    ?.let { AutoFix(it.word, Double.MAX_VALUE, certain = true) }
            }
        }
        // Without the search a sure fix still wins over any found later; anything else is unsure.
        if (!search) return pick(fixes.filter { it.certain })
        if (compound) return pick(fixes.filter { it.certain || it.score >= COMPOUND_OVERRIDE })
        if (fixes.isNotEmpty()) return pick(fixes)
        // No whole word is close: a slip in one part of a compound (`toetsenbrodinstellingen`).
        return pick((listOf(lex) + secondary).mapNotNull { language -> Compounds.repair(word, language, keys, checkActive) })
    }

    /**
     * The participating language the words in [before] are written in: 0 for the keyboard's
     * language, n for the nth of [secondaryLexicons]. Each of the last [CONTEXT_WORDS] complete
     * words votes for the language whose list has it clearly more often than every other's; a
     * language with at least [MIN_CONTEXT_VOTES] votes and twice as many as any other leads.
     * Otherwise, and with one language, the keyboard's language leads. The word being typed at
     * the end of [before] doesn't vote.
     */
    fun contextLanguage(before: String): Int {
        val lexicons = listOf(lexicon()) + secondaryLexicons()
        if (lexicons.size < 2 || before.isEmpty()) return 0
        val words = CONTEXT_WORD.findAll(before).map { it.value }.toList()
            .let { if (before.last().isLetter() || before.last() == '\'' || before.last() == '’') it.dropLast(1) else it }
        val votes = IntArray(lexicons.size)
        for (word in words.takeLast(CONTEXT_WORDS)) {
            if (word.length < 2) continue
            val frequency = lexicons.map { it.frequency(word) ?: 0 }
            val best = frequency.indices.maxBy { frequency[it] }
            if (frequency[best] > 0 && frequency.indices.all { it == best || frequency[it] + VOTE_MARGIN <= frequency[best] }) {
                votes[best]++
            }
        }
        val lead = votes.indices.maxBy { votes[it] }
        return if (votes[lead] >= MIN_CONTEXT_VOTES && votes.indices.all { it == lead || 2 * votes[it] <= votes[lead] }) lead else 0
    }

    /**
     * This suggester with participating language [lead] ([contextLanguage]) in the keyboard
     * language's place: its words come first in the strip, and it gets the keyboard language's
     * edge when autocorrect fixes disagree. Key distances still follow the keyboard.
     */
    fun leading(lead: Int): Suggester {
        if (lead == 0) return this
        val lexicons = listOf(lexicon()) + secondaryLexicons()
        val first = lexicons.getOrNull(lead) ?: return this
        val rest = lexicons.filterIndexed { i, _ -> i != lead }
        return Suggester({ first }, keys, { rest }, dictionariesReady)
    }

    /**
     * A saved multiword term that the text just before the cursor spells with different case
     * (`t3 code` → `T3 Code`). Returns the number of characters to replace and the term, or null.
     * Matches only at a word boundary, and never changes text that already matches exactly.
     */
    fun protectedPhrase(before: String, terms: List<PersonalTerm>): Pair<Int, String>? {
        for (term in terms.filter { ' ' in it.text }.sortedByDescending { it.text.length }) {
            val n = term.text.length
            if (before.length < n) continue
            val tail = before.substring(before.length - n)
            if (!tail.equals(term.text, ignoreCase = true) || tail == term.text) continue
            val boundary = before.length == n || !before[before.length - n - 1].let { it.isLetterOrDigit() || it == '_' }
            if (boundary) return n to term.text
        }
        return null
    }

    companion object {
        /**
         * Frequency (0–255) at which a word in another participating language blocks a sure fix
         * in the keyboard's language: Polish `im` (159) stays, the Dutch list's `im` (119) doesn't.
         */
        private const val RARE_IN_OTHER_LANGUAGE = 128

        /** Searches kept per word list; the keyboard makes a new suggester for every keystroke. */
        private const val MAX_SEARCHES = 32
        /** Complete words before the cursor that decide the language written in. */
        private const val CONTEXT_WORDS = 8

        /** Votes the language written in needs before it leads. */
        private const val MIN_CONTEXT_VOTES = 2

        /**
         * Frequency (0–255) by which a word must be more common in one language than in every
         * other to vote for it: `the` (English 255, 120 as an extra word in Dutch) votes English,
         * `in`, common in both, votes for neither.
         */
        private const val VOTE_MARGIN = 40

        private val CONTEXT_WORD = Regex("""[\p{L}'’]+""")
        /**
         * Score a whole-word fix needs to win over reading the word as a compound. Up to 2 every
         * swapped-letter slip of a long Dutch word was still fixed and no compound of two common
         * words was changed; higher, slips start to be read as compounds.
         */
        private const val COMPOUND_OVERRIDE = 2.0

        /** Score lead a spelling fix needs over a different one from another language. */
        private const val LANGUAGE_MARGIN = 1.0

        /**
         * Score head start of the keyboard's own language when languages disagree. Larger values
         * fix more typos in that language but break more in the other one; 1.0 balances both.
         */
        private const val PRIMARY_LEAD = 1.0

        /**
         * The fix to apply when languages may disagree: a sure (rule) fix beats spelling search
         * results, and a search result needs a clear lead. Two sure fixes that differ, or a close
         * call, leave the word alone.
         */
        private fun pick(fixes: List<AutoFix>): String? {
            val ranked = fixes.groupBy { it.word }
                .map { (_, same) -> same.maxWith(compareBy<AutoFix> { it.certain }.thenBy { it.score }) }
                .sortedWith(compareByDescending<AutoFix> { it.certain }.thenByDescending { it.score })
            val best = ranked.firstOrNull() ?: return null
            val second = ranked.getOrNull(1) ?: return best.word
            return when {
                best.certain -> best.word.takeIf { !second.certain }
                else -> best.word.takeIf { best.score - second.score >= LANGUAGE_MARGIN }
            }
        }

        /** Compare rank within each dictionary; raw frequencies across languages aren't comparable. */
        private fun interleave(lists: List<List<String>>): List<String> = buildList {
            for (rank in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
                lists.forEach { it.getOrNull(rank)?.let(::add) }
            }
        }

        private fun constant(lexicon: Lexicon): () -> Lexicon = { lexicon }

        /**
         * Places ranked candidates into three strip slots so that the middle always shows what
         * Space will insert: the [autocorrect] replacement (typed word on the left), or else the
         * typed word itself (best candidate on the left, next on the right).
         */
        fun arrangeForStrip(typed: String, ranked: List<Suggestion>, autocorrect: Suggestion? = null,
            emoji: Suggestion? = null): List<Suggestion?> {
            if (typed.isEmpty()) {
                return listOf(ranked.getOrNull(1), ranked.getOrNull(0), ranked.getOrNull(2))
            }
            val literal = Suggestion(typed, isLiteral = true)
            val others = ranked.filterNot { it.text == typed }
            val slots = if (autocorrect == null) {
                // Space keeps the typed word, so it sits in the middle; candidates go left and right.
                listOf(others.getOrNull(0), literal, others.getOrNull(1))
            } else {
                val best = if (autocorrect.replaceChars > 0) autocorrect else others.firstOrNull { it.text == autocorrect.text } ?: autocorrect
                listOf(literal, best, others.firstOrNull { it.text != best.text })
            }
            // Preserve the Space slot and saved-term priority; emoji are optional side suggestions.
            // An emoticon (":D") is what was typed, not a guess from its last letter: it always shows.
            val show = emoji?.emojiName != null && (emoji.replaceChars > 0 || slots[2]?.isPersonal != true)
            return if (show) slots.take(2) + emoji!! else slots
        }

        fun matchCase(typed: String, word: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } &&
                typed.any { it.isLetter() } -> word.uppercase()
            typed.firstOrNull()?.isUpperCase() == true ->
                word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}
