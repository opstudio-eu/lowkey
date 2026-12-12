package com.rheerkens.androidkeyboard.companion

import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.keyboard.ui.ColorRole
import com.rheerkens.androidkeyboard.updates.acceptsReleaseUpdates
import java.text.Normalizer

/**
 * One searchable setting or settings page. [title] is the row's exact label on [destination], so
 * opening a result can point at that row; a page itself has [highlight] off. [keywords] hold the
 * other words people use for it ("dark mode" for Theme).
 */
data class SettingEntry(
    val title: String,
    val destination: Destination,
    val keywords: List<String> = emptyList(),
    val highlight: Boolean = true,
    /** A part of the page the setting is in, such as a tab, added to [location]. */
    val section: String? = null,
) {
    /** Where the setting lives, e.g. "Settings › Keyboard", for the result's second line. */
    val location: String
        get() = locationWith { it.title }

    internal fun locationWith(sectionOf: (String) -> String = { it }, titleOf: (Destination) -> String): String =
        destinationPath(destination)
            // A page result names where the page is; anything on a page names the page.
            .let { if (highlight || section != null || title != destination.title) it else it.dropLast(1) }
            .ifEmpty { listOf(destination) }
            .map(titleOf)
            .plus(listOfNotNull(section?.let(sectionOf)))
            .joinToString(" › ")
}

// Search and display use localized labels; the canonical English title still identifies the row.
internal val settingLabelResources = mapOf(
    "Auto-capitalize" to R.string.settings_capitalization,
    "Autocorrect" to R.string.settings_autocorrect,
    "Suggestion strip" to R.string.settings_suggestions,
    "My words" to R.string.settings_my_words,
    "Learn from my typing" to R.string.settings_learning,
    "Forget what Lowkey learned" to R.string.settings_forget_learning,
    "Number row" to R.string.settings_number_row,
    "Pointing stick" to R.string.settings_pointing_stick,
    "Pointing stick speed" to R.string.settings_pointing_speed,
    "Key beside Space" to R.string.settings_space_neighbor,
    "Vibrate on key press" to R.string.settings_vibrate,
    "Resize and move" to R.string.settings_resize,
    "Split on large screens" to R.string.settings_split,
    "Reset size and position" to R.string.settings_geometry_reset,
    "App language" to R.string.settings_app_language,
    "Keyboard shortcuts" to R.string.settings_shortcuts,
    "Show with a physical keyboard" to R.string.settings_show_physical,
    "Voice typing" to R.string.tab_voice,
    "Dictate from the keys" to R.string.voice_from_keys,
    "Start recording right away" to R.string.voice_start_immediately,
    "Remember keys or voice" to R.string.voice_remember_mode,
    "Keep dictating" to R.string.voice_continue,
    "Show words as you speak" to R.string.voice_live_text,
    "Stop after silence" to R.string.voice_stop_silence,
    "Dictation recovery without a time limit" to R.string.voice_recovery_no_limit,
    "Voice language" to R.string.voice_language_label,
    "Keep model loaded" to R.string.voice_memory_keep,
    "Match the spelling of my words" to R.string.dictionary_match_case,
    "Use speech rules" to R.string.dictionary_rules_use,
    "Speech rules" to R.string.dictionary_rules,
    "Theme" to R.string.settings_theme,
    "Shaded number row" to R.string.settings_number_shaded,
    "Keep copied clips" to R.string.settings_keep_clips,
    "Recent screenshots" to R.string.settings_screenshots,
    "Magnifier position" to R.string.settings_magnifier,
    "Export words and settings" to R.string.settings_export,
    "Import words and settings" to R.string.settings_import,
    "Layouts" to R.string.search_layouts_label,
    "Updates" to R.string.updates_title,
    "Diagnostics" to R.string.diagnostics_title,
    "Dictation audio" to R.string.diagnostics_audio_input,
    "AI on the keyboard" to R.string.experimental_keyboard,
    "AI service" to R.string.experimental_service,
    "OpenAI API key" to R.string.experimental_key_title,
    "Access token" to R.string.experimental_token_title,
    "Server address" to R.string.experimental_address_title,
    "Image model" to R.string.experimental_image_model,
    "Server model" to R.string.experimental_server_model,
    "Text model" to R.string.experimental_text_model,
    "Image quality" to R.string.experimental_quality,
    "Save to Gallery" to R.string.experimental_gallery,
    "Check for updates automatically" to R.string.updates_auto,
    "Custom" to R.string.theme_custom_option,
    "Colors" to R.string.theme_colors,
    "Background image" to R.string.theme_background_image,
    "Advanced colors" to R.string.theme_advanced,
    "Contrast" to R.string.theme_contrast,
    "Restore default colors" to R.string.theme_restore_colors,
)

internal val settingKeywordResources = mapOf(
    "Theme" to R.string.search_theme_keywords,
    "Vibrate on key press" to R.string.search_vibration_keywords,
    "Keep copied clips" to R.string.search_clipboard_keywords,
    "Clipboard & images" to R.string.search_clipboard_keywords,
    "Export words and settings" to R.string.search_backup_keywords,
    "Import words and settings" to R.string.search_restore_keywords,
    "Languages & layouts" to R.string.search_languages_keywords,
    "Voice typing" to R.string.search_voice_keywords,
    "My words" to R.string.search_dictionary_keywords,
    "Autocorrect" to R.string.search_autocorrect_keywords,
    "Auto-capitalize" to R.string.search_caps_keywords,
    "Number row" to R.string.search_digits_keywords,
    "Layouts" to R.string.search_languages_keywords,
    "Pointing stick" to R.string.search_cursor_keywords,
    "Resize and move" to R.string.search_resize_keywords,
    "Stop after silence" to R.string.search_silence_keywords,
    "Keep model loaded" to R.string.search_memory_keywords,
    "Learn the gestures" to R.string.search_gestures_keywords,
    "Updates" to R.string.search_updates_keywords,
)

private fun page(title: String, destination: Destination, vararg keywords: String) =
    SettingEntry(title, destination, keywords.toList(), highlight = false)

private fun themePart(title: String, vararg keywords: String) =
    SettingEntry(title, Destination.KEYBOARD_THEME, keywords.toList(), highlight = false, section = "Custom")

private fun row(title: String, destination: Destination, vararg keywords: String) =
    SettingEntry(title, destination, keywords.toList())

/**
 * Every setting in the companion app, in the order the pages show them. The titles must match the
 * rows on their pages; a unit test checks that each title appears on its screen.
 */
val settingsIndex: List<SettingEntry> = listOfNotNull(
    // Keyboard
    page("Keyboard", Destination.SETTINGS_KEYBOARD, "keys", "size", "typing"),
    row("Auto-capitalize", Destination.SETTINGS_KEYBOARD, "capitals", "capital letters", "uppercase", "sentence case", "shift", "typing"),
    row("Autocorrect", Destination.SETTINGS_KEYBOARD, "auto-correct", "typos", "spelling", "correction", "spell check", "typing"),
    row("Suggestion strip", Destination.SETTINGS_KEYBOARD, "word suggestions", "predictions", "next word", "autocomplete", "typing"),
    row("Learn from my typing", Destination.SETTINGS_KEYBOARD, "learning", "personal", "predict", "next word", "privacy"),
    row("Forget what Lowkey learned", Destination.SETTINGS_KEYBOARD, "clear learned words", "delete", "reset predictions", "privacy"),
    row("Number row", Destination.SETTINGS_KEYBOARD, "numbers", "digits", "1-0"),
    row("Pointing stick", Destination.SETTINGS_KEYBOARD, "trackpoint", "red dot", "cursor", "trackpad", "move the cursor", "slide", "g key"),
    row("Pointing stick speed", Destination.SETTINGS_KEYBOARD, "trackpoint speed", "cursor speed", "sensitivity", "faster", "slower", "red dot"),
    row("Key beside Space", Destination.SETTINGS_KEYBOARD, "emoji key", "globe", "language switch key", "smiley", "spacebar"),
    row("Vibrate on key press", Destination.SETTINGS_KEYBOARD, "vibration", "haptic", "haptics", "feedback", "buzz", "key feedback"),
    row("Resize and move", Destination.SETTINGS_KEYBOARD, "size", "height", "width", "position", "bigger", "smaller", "one-handed", "floating"),
    row("Split on large screens", Destination.SETTINGS_KEYBOARD, "split keyboard", "tablet", "foldable"),
    row("Reset size and position", Destination.SETTINGS_KEYBOARD, "default size", "restore"),
    row("Keyboard shortcuts", Destination.SETTINGS_KEYBOARD, "ctrl", "alt", "sneltoets", "raccourci"),
    row("Show with a physical keyboard", Destination.SETTINGS_KEYBOARD, "hardware keyboard", "bluetooth", "external keyboard", "minimized"),
    // Languages
    page("Languages & layouts", Destination.LANGUAGES, "keyboard languages", "add a language", "download", "remove", "word list", "dictionary"),
    // The layout chips under the language you type in.
    row("Layouts", Destination.LANGUAGES, "keyboard layouts", "qwerty", "azerty", "qwertz", "dvorak", "colemak", "switch language", "keyboard in use"),
    // Appearance
    page("Appearance", Destination.SETTINGS_APPEARANCE, "look", "colors", "colours"),
    row("Theme", Destination.SETTINGS_APPEARANCE, "dark mode", "light mode", "night", "dark theme", "system"),
    page("Keyboard theme", Destination.KEYBOARD_THEME, "custom colors", "colours", "standard colors"),
    row("Shaded number row", Destination.SETTINGS_APPEARANCE, "number row color", "digits", "1-0", "function keys", "colours"),
    // Shown on the Keyboard theme page once Custom is chosen.
    themePart("Colors", "colours", "swatches", "hex", *ColorRole.entries.filter { it.seed != null }.map { it.label }.toTypedArray()),
    themePart("Background image", "wallpaper", "photo", "picture", "dimming", "remove image"),
    themePart("Advanced colors", "colours", "override", *ColorRole.overridable.map { it.label }.toTypedArray()),
    themePart("Contrast", "readable", "readability", "legibility"),
    themePart("Restore default colors", "reset colors", "standard colors"),
    // Backup
    row("Export words and settings", Destination.SETTINGS, "backup", "save", "transfer", "new phone", "dictionary"),
    row("Import words and settings", Destination.SETTINGS, "restore", "backup", "transfer", "new phone", "dictionary"),
    // Clipboard
    page("Clipboard & images", Destination.SETTINGS_CLIPBOARD, "copy", "paste", "clips"),
    row("Keep copied clips", Destination.SETTINGS_CLIPBOARD, "clipboard history", "expire", "forget", "clips", "privacy"),
    row("Recent screenshots", Destination.SETTINGS_CLIPBOARD, "screenshot", "photos", "images", "clipboard", "photo access"),
    row("Magnifier position", Destination.SETTINGS_CLIPBOARD, "loupe", "zoom", "image editor", "draw", "markup"),
    // Experimental
    page("Experimental", Destination.SETTINGS_EXPERIMENTAL, "labs", "beta", "preview", "ai"),
    row("AI on the keyboard", Destination.SETTINGS_EXPERIMENTAL, "ai", "image generation", "generate image", "ai image",
        "openai", "picture", "meme", "sticker", "sparkle", "create image", "assistant", "read text", "ocr", "scan text",
        "screenshot", "capture screen", "read screen", "rewrite", "rephrase", "formal", "grammar"),
    row("AI service", Destination.SETTINGS_EXPERIMENTAL, "openai", "own server", "provider", "image generation"),
    row("OpenAI API key", Destination.SETTINGS_EXPERIMENTAL, "api key", "openai", "key", "image generation"),
    row("Image model", Destination.SETTINGS_EXPERIMENTAL, "gpt image", "flare", "sunburst", "image generation"),
    row("Server model", Destination.SETTINGS_EXPERIMENTAL, "model", "own server", "image generation"),
    row("Text model", Destination.SETTINGS_EXPERIMENTAL, "model", "own server", "improve prompt", "chat", "read text", "rewrite", "vision"),
    row("Image quality", Destination.SETTINGS_EXPERIMENTAL, "fast", "best", "cost", "image generation"),
    row("Access token", Destination.SETTINGS_EXPERIMENTAL, "bearer", "token", "password", "own server", "image generation"),
    row("Server address", Destination.SETTINGS_EXPERIMENTAL, "own server", "url", "endpoint", "tailscale", "image generation"),
    row("Save to Gallery", Destination.SETTINGS_EXPERIMENTAL, "gallery", "photos", "save image", "created images"),
    // Voice
    page("Voice typing", Destination.MODELS, "speech recognition", "voice", "microphone", "mic"),
    page("Speech models", Destination.SPEECH_MODELS, "speech model", "whisper", "download model", "delete model", "change model", "offline",
        "storage", "space", "free space", "disk"),
    page("Dictation settings", Destination.SETTINGS_VOICE, "dictation", "voice settings", "speech", "microphone"),
    row("Dictate from the keys", Destination.SETTINGS_VOICE, "keyboard-first", "mic", "microphone", "voice mode"),
    row("Start recording right away", Destination.SETTINGS_VOICE, "auto-start", "autostart", "listen", "voice mode"),
    row("Remember keys or voice", Destination.SETTINGS_VOICE, "last mode", "reopen", "voice mode"),
    row("Keep dictating", Destination.SETTINGS_VOICE, "continuous dictation", "continuous", "voice mode"),
    row("Show words as you speak", Destination.SETTINGS_VOICE, "live text", "preview", "provisional", "underline"),
    row("Stop after silence", Destination.SETTINGS_VOICE, "auto stop", "silence", "timeout", "pause"),
    row("Dictation recovery without a time limit", Destination.SETTINGS_VOICE, "recover", "timeout", "discard"),
    row("Voice language", Destination.SETTINGS_VOICE, "speech language", "dictation language", "same as keyboard"),
    row("Keep model loaded", Destination.SETTINGS_VOICE, "memory", "ram", "unload", "model memory", "speed", "faster", "performance"),
    // Dictionary
    page("My words", Destination.DICTIONARY, "dictionary", "personal dictionary", "custom words", "names", "add word"),
    row("Match the spelling of my words", Destination.DICTIONARY, "capitals", "case", "dictation", "spelling").copy(section = "My words"),
    row("Use speech rules", Destination.DICTIONARY, "speech rules", "replace", "phrase", "replacement", "dictation").copy(section = "Speech rules"),
    // App
    row("App language", Destination.SETTINGS, "locale", "app language", "taal", "langue"),
    page("Try it", Destination.TRY_IT, "test", "test typing", "test dictation", "test fields"),
    page("Learn the gestures", Destination.TOUR, "tour", "tutorial", "help", "how to", "tips", "move the cursor", "select text",
        "delete words", "slide", "swipe", "trackpad"),
    page("About & updates", Destination.ABOUT, "about", "version", "privacy", "licenses", "open source", "source code", "credits"),
    // At the top of About & updates.
    page("Updates", Destination.ABOUT, "check for updates", "new version", "upgrade", "install update"),
    // UI Preview builds install updates by hand, so they have no automatic checks.
    row("Check for updates automatically", Destination.ABOUT, "automatic updates", "notifications", "auto update")
        .takeIf { acceptsReleaseUpdates(BuildConfig.APPLICATION_ID) },
    // At the end of About & updates.
    row("Diagnostics", Destination.ABOUT, "crash reports", "crashes", "voice sessions", "logs", "debug", "bug report"),
    // Debug builds only, where the bundled test clips exist.
    row("Dictation audio", Destination.ABOUT, "test clips", "microphone", "emulator").takeIf { BuildConfig.DEBUG },
)

/** The back stack for a result opened from the Settings search: the results, then the page. */
fun searchResultRoute(destination: Destination): List<Destination> =
    if (destination == Destination.SETTINGS) listOf(destination) else listOf(Destination.SETTINGS, destination)

private val combiningMarks = Regex("\\p{Mn}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

/** Lowercase, without accents, and with punctuation as spaces. */
internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(combiningMarks, "").lowercase().replace(separators, " ").trim()

internal data class SettingResult(val entry: SettingEntry, val label: String, val location: String)

/** Build once per UI language. No resource lookups or keyword normalization while typing. */
internal class SettingsSearchIndex(
    entries: List<SettingEntry> = settingsIndex,
    labelOf: (SettingEntry) -> String = { it.title },
    locationOf: (SettingEntry) -> String = { it.location },
    extraKeywordsOf: (SettingEntry) -> List<String> = { emptyList() },
) {
    private class Field(raw: String) {
        val text = normalizeForSearch(raw)
        private val joined = text.replace(" ", "")
        fun matches(token: String) = text.startsWith(token) || text.contains(" $token") ||
            (token.length >= 3 && joined.contains(token))
    }

    private class Row(val result: SettingResult, aliases: List<String>) {
        private val title = Field(result.label)
        private val location = Field(result.location)
        private val keywords = aliases.map(::Field)

        fun score(query: String, tokens: List<String>): Int {
            if (title.text == query) return 6
            if (title.text.startsWith(query)) return 5
            var titleOnly = true
            var needsLocation = false
            for (token in tokens) {
                if (title.matches(token)) continue
                titleOnly = false
                if (keywords.any { it.matches(token) }) continue
                if (!location.matches(token)) return 0
                needsLocation = true
            }
            return when {
                titleOnly -> 4
                keywords.any { it.text.startsWith(query) } -> 3
                needsLocation -> 1
                else -> 2
            }
        }
    }

    private val rows = entries.map {
        Row(SettingResult(it, labelOf(it), locationOf(it)), it.keywords + it.title + extraKeywordsOf(it))
    }

    fun search(query: String): List<SettingResult> {
        val normalized = normalizeForSearch(query)
        if (normalized.isEmpty()) return emptyList()
        val tokens = normalized.split(' ')
        return rows.mapNotNull { row ->
            val score = row.score(normalized, tokens)
            if (score == 0) null else score to row.result
        }.sortedByDescending { it.first }.map { it.second }
    }
}
