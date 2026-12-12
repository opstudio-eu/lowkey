package com.rheerkens.androidkeyboard.ai

/**
 * What the keyboard's ✨ AI can do. Each action uses the prompt window above the keyboard, whose action
 * chip picks one ([CHOICES]), and its own API path under the shared connection ([AiConnection]). An
 * image runs in the background as an [AiTask]; Read text and Rewrite answer in the window, which puts
 * their text into the field it was opened from.
 */
enum class AiAction(
    val label: String,
    /** One line about the action, for the action chip's list. */
    val detail: String,
    /** The prompt bar's placeholder. */
    val promptHint: String,
    /** The composer's send button, which Enter matches. */
    val button: String,
    /** Under the API base, e.g. `https://api.openai.com/v1` + `/` + this. */
    val path: String,
) {
    CREATE_IMAGE("Create image", "Describe it; it lands in your clipboard", "Describe an image…", "Create", "images/generations"),
    /** Create image with pictures added to the prompt: the service changes or combines them. */
    EDIT_IMAGE("Change image", "Add pictures and say what to change", "Describe the change…", "Create", "images/edits"),
    /** Text in pictures (a code, a number, an address), with an optional instruction, for the field. */
    READ_TEXT("Read text", "Get a code, number or text from a picture", "What to get from it? (optional)", "Read", CHAT_PATH),
    /** The field's text, or its selection, changed as the user says ("more formal"), proposed before it replaces it. */
    REWRITE("Rewrite", "Polish or change the text you wrote", "How to change it? (optional)", "Rewrite", CHAT_PATH);

    /** Reads or rewrites text with the text model, in the window, instead of making an image. */
    val text: Boolean get() = this == READ_TEXT || this == REWRITE

    companion object {
        /** The action chip's choices; [EDIT_IMAGE] is Create image with pictures added. */
        val CHOICES = listOf(CREATE_IMAGE, READ_TEXT, REWRITE)
    }
}

/**
 * What Rewrite works on, read from the app's field when ✨ opened: the selection if there is one
 * ([hasSelection]), otherwise all of the field's text. [start] is its position in the editor; Replace
 * selects [start] to [end] and writes only if the editor still has [source] there.
 */
data class FieldText(val source: String, val start: Int, val hasSelection: Boolean) {
    val end: Int get() = start + source.length

    companion object {
        /** Read around the cursor; more than this either side, and the field isn't read whole. */
        const val READ_LIMIT = 10_000

        /**
         * From what the editor gave around its cursor, which sits at [cursor] (the selection's start, or -1
         * when the keyboard doesn't know). Null when a selection's position is unknown, or when the field
         * can't be read whole and nothing is selected: either side may have been cut at [READ_LIMIT], or the
         * editor gave less than there is before the cursor. Replace checks the whole field again.
         */
        fun of(before: CharSequence?, selected: CharSequence?, after: CharSequence?, cursor: Int): FieldText? {
            val b = before?.toString().orEmpty()
            val a = after?.toString().orEmpty()
            val s = selected?.toString().orEmpty()
            // A selection needs the editor's own position: text before it may be cut, or repeat what is selected.
            if (s.isNotEmpty()) return if (cursor >= 0) FieldText(s, cursor, hasSelection = true) else null
            val at = if (cursor >= 0) cursor else if (b.length < READ_LIMIT) b.length else return null
            if (b.length != at || b.length >= READ_LIMIT || a.length >= READ_LIMIT) return null
            return FieldText(b + a, 0, hasSelection = false)
        }
    }
}

/**
 * Rewrite's answer as it replaces [source]: the space or line breaks around [source] (Lowkey's own
 * space after a word, say) stay, as the model's answer comes without them.
 */
fun replacementText(rewrite: String, source: String): String {
    if (source.isBlank()) return rewrite
    return source.takeWhile { it.isWhitespace() } + rewrite.trim() + source.takeLastWhile { it.isWhitespace() }
}

/**
 * Where Read text's answer goes in the field: at the cursor, after a space when it would otherwise
 * run into the word before it.
 */
fun insertionText(text: String, before: String): String =
    if (before.isNotEmpty() && !before.last().isWhitespace() && text.isNotEmpty() && !text.first().isWhitespace()) " $text" else text

/** Under the API base: Improve in the prompt window rewrites the prompt with a text model ([PromptApi]). */
const val CHAT_PATH = "chat/completions"

/** One action running in the background, listed in the composer with a Stop button. */
data class AiTask(val id: Long, val action: AiAction, val prompt: String, val startedAtMs: Long)

/** At most this many actions run at once, so a few stray taps can't run up a bill. */
const val MAX_AI_TASKS = 4

/**
 * Whether a finished image may go onto the system clipboard: only if the clip there is the one from
 * when its request was sent ([atSubmit]) or an image Lowkey put there itself since ([lastOwn]), never
 * over something the user copied meanwhile. Times are [android.content.ClipDescription] timestamps.
 */
fun mayReplaceClip(current: Long, atSubmit: Long, lastOwn: Long): Boolean =
    current == atSubmit || (lastOwn != 0L && current == lastOwn)

/** OpenAI image models offered in the menu and Settings; any other id can still be stored. */
enum class ImageModel(val id: String, val label: String, val short: String, val speed: String, val detail: String) {
    FLARE("gpt-image-2.6-flare", "GPT Image 2.6 Flare", "Flare", "Fast, cheapest",
        "Quick everyday pictures and memes, at the lowest price"),
    SUNBURST("gpt-image-2.6-sunburst", "GPT Image 2.6 Sunburst", "Sunburst", "Detailed, slower",
        "Finer detail and readable text in the picture; costs more"),
}

/**
 * The Image API's `quality`: lower is faster and cheaper. [cost] is a rough price for one square
 * image, from OpenAI's published GPT Image prices (low about $0.006, medium $0.05, high $0.21); the
 * model and the prompt change it, and OpenAI's usage page has the real figure.
 */
enum class ImageQuality(val label: String, val api: String, val detail: String, val cost: String) {
    LOW("Fast", "low", "Ready in seconds; fine for memes", "about $0.01"),
    MEDIUM("Balanced", "medium", "Sharper; takes longer", "about $0.05"),
    HIGH("Best", "high", "Most detail; slowest", "about $0.20"),
}
