package com.rheerkens.androidkeyboard.settings

import com.rheerkens.androidkeyboard.ai.ContentReports
import com.rheerkens.androidkeyboard.ai.ImageModel
import com.rheerkens.androidkeyboard.ai.ImageQuality
import com.rheerkens.androidkeyboard.ai.AiService
import com.rheerkens.androidkeyboard.keyboard.PlacementPreferences

/** Keyboard key-row height preset. */
enum class KeyboardHeight(val label: String, val rowHeightDp: Int) {
    COMPACT("Compact", 42),
    NORMAL("Normal", 48),
    TALL("Tall", 56),
}

/**
 * Alternative letter arrangements for Latin-script keyboard languages (`TypingKeyboard`), as
 * three rows of key labels (top to bottom), in
 * their usual phone form: the letter rows of the traditional layout, with the keys around them
 * (Shift, Backspace, the bottom row, numbers and symbols) the same for all of them. Rows with
 * fewer than ten keys are centred; the third row sits between Shift and Backspace. The top row's
 * keys also offer the digits 1–0 on long-press. Accented letters stay on long-press of their
 * base letter, also for AZERTY and QWERTZ, whose desktop forms have keys of their own for them.
 */
enum class KeyArrangement(val label: String, val rows: List<String>) {
    QWERTY("QWERTY", listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")),
    /** French and Belgian. Phones put the apostrophe after N, where desktop AZERTY has the comma. */
    AZERTY("AZERTY", listOf("azertyuiop", "qsdfghjklm", "wxcvbn'")),
    /** German, Austrian, Swiss and most of Central Europe. */
    QWERTZ("QWERTZ", listOf("qwertzuiop", "asdfghjkl", "yxcvbnm")),
    /** Simplified Dvorak; the semicolon before Q is left out (it's on the symbols layer). */
    DVORAK("Dvorak", listOf("',.pyfgcrl", "aoeuidhtns", "qjkxbmwvz")),
    COLEMAK("Colemak", listOf("qwfpgjluy;", "arstdhneio", "zxcvbkm")),
}

enum class AutoStop(val label: String, val millis: Long) {
    OFF("Off", 0),
    TWO_SECONDS("2 s", 2_000),
    FOUR_SECONDS("4 s", 4_000),
}

/** How long copied clips stay in the keyboard's clipboard history, since copied or last pasted. */
enum class ClipExpiry(val label: String, val millis: Long?) {
    TEN_MINUTES("10 minutes", 600_000),
    ONE_HOUR("1 hour", 3_600_000),
    ONE_DAY("1 day", 86_400_000),
    UNTIL_RESTART("Until the keyboard restarts", null),
}

/** Time to keep native model resources after a dictation ends, not after hiding the IME. */
enum class ModelRetention(val label: String, val millis: Long?) {
    IMMEDIATE("Release after dictation", 0),
    THIRTY_SECONDS("30 seconds", 30_000),
    TWO_MINUTES("2 minutes", 120_000),
    FIVE_MINUTES("5 minutes", 300_000),
    FIFTEEN_MINUTES("15 minutes", 900_000),
    UNTIL_CLOSED("Until app closes", null),
}

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Where dictation audio comes from. Test clips exist only in debug builds (Diagnostics page). */
enum class AudioInput(val label: String) {
    MICROPHONE("Microphone"),
    TEST_CLIPS("Test clips (debug)"),
}

enum class InputMode { KEYS, VOICE }

/**
 * How far the cursor moves for a slide from the pointing stick: [scale] times the characters (and lines) of
 * [SLOW], which moves one character per quarter of a letter key.
 */
enum class StickSpeed(val label: String, val scale: Float) {
    SLOW("Slow", 1f),
    NORMAL("Normal", 2f),
    FAST("Fast", 3f),
    FASTEST("Very fast", 4f),
}

enum class BottomKey(val label: String) { EMOJI("Emoji"), LANGUAGE("Language switch") }

/**
 * Which two canvas corners the image editor's loupe may dock in (indices as in
 * `LoupePlacement.corners`): the top ones stay clear of either hand, the left ones of a right hand
 * and the right ones of a left hand.
 */
enum class LoupeCorners(val label: String, val corners: List<Int>) {
    TOP("Top", listOf(0, 1)),
    LEFT("Left", listOf(0, 2)),
    RIGHT("Right", listOf(1, 3)),
}

/** Every user-visible setting. Immutable snapshot; see [SettingsStore]. */
data class Settings(
    val placement: PlacementPreferences = PlacementPreferences(),
    // Keyboard
    val keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL,
    val numberRow: Boolean = false,
    /** The pointing stick, a red dot on G's bottom-right corner (on most layouts): slide from it to move the cursor. */
    val pointingStick: Boolean = true,
    val stickSpeed: StickSpeed = StickSpeed.NORMAL,
    val bottomKey: BottomKey = BottomKey.EMOJI,
    val recentEmoji: List<String> = emptyList(),
    val vibrateOnKeyPress: Boolean = true,
    val autoCapitalize: Boolean = true,
    val autocorrect: Boolean = true,
    val suggestionStrip: Boolean = true,
    /**
     * Learn from what you type (opt-in): next-word predictions, completions in context, and
     * corrections you undid. Stays on the phone, outside backups; never in sensitive fields.
     */
    val learnFromTyping: Boolean = false,
    /**
     * Ids of the keyboards the globe key cycles through (`TypingKeyboard.id`: `pl` for Polish
     * on its own layout, `en_US:AZERTY` for an alternative one). Only English (US) is built in;
     * a keyboard counts once its language's word list is on the phone.
     */
    val enabledKeyboards: Set<String> = setOf(DEFAULT_KEYBOARD),
    val currentKeyboard: String = DEFAULT_KEYBOARD,
    /** Keep the keyboard on screen with a physical keyboard connected (Android hides it otherwise). */
    val showWithPhysicalKeyboard: Boolean = true,
    /**
     * Show recent screenshots next to clipboard history in the minimized bar. On by default; they
     * appear once all photos are allowed (Home's setup step 5 or the Settings switch asks).
     */
    val recentScreenshots: Boolean = true,
    val clipExpiry: ClipExpiry = ClipExpiry.ONE_HOUR,
    /** Languages the phone uses whose suggestion on Home ("Add Dutch") the user declined. */
    val dismissedLanguageHints: Set<String> = emptySet(),
    // Voice
    val keyboardFirstDictation: Boolean = true,
    val autoStartVoice: Boolean = true,
    val rememberLastMode: Boolean = true,
    val liveTextInEditor: Boolean = true,
    val autoStop: AutoStop = AutoStop.OFF,
    val continuousDictation: Boolean = false,
    val applyPhraseRules: Boolean = false,
    val matchTermCase: Boolean = true,
    /**
     * Preferred speech language code for multilingual models (`auto` = detect,
     * [FOLLOW_KEYBOARD] = the current keyboard language's).
     */
    val speechLanguage: String = FOLLOW_KEYBOARD,
    val modelRetention: ModelRetention = ModelRetention.TWO_MINUTES,
    // Appearance
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Draw the number row in its own colour (the function keys' unless the keyboard theme changes it), apart from the letters. */
    val shadeNumberRow: Boolean = true,
    // Updates
    /** Check GitHub for a newer release about once a day and when the app opens. */
    val checkForUpdates: Boolean = true,
    // Image editor
    val loupeCorners: LoupeCorners = LoupeCorners.TOP,
    // Experimental: AI actions (the API key and token live in `SecretStore`, never here)
    /** Show ✨ on the keyboard: a prompt box that creates images (Settings › Experimental). */
    val aiKeyboard: Boolean = false,
    val aiService: AiService = AiService.OPENAI,
    /** Address of the user's own OpenAI-compatible server, used with [AiService.OWN_SERVER]. */
    val aiServerUrl: String = "",
    /** OpenAI image model id. */
    val imageModel: String = ImageModel.FLARE.id,
    /** Model sent to the user's own server; empty sends none. */
    val imageServerModel: String = "",
    val imageQuality: ImageQuality = ImageQuality.LOW,
    /** Text model on the user's own server, for Improve in the prompt box; empty sends none. */
    val promptServerModel: String = "",
    /** Also save each created image to the photo gallery (Pictures/Lowkey), not only to the clipboard. */
    val saveImagesToGallery: Boolean = false,
    /**
     * Also block other content the provider's safety check flags. Sexual content involving a child is
     * always blocked, and a Play build ignores a saved false (see [com.rheerkens.androidkeyboard.ai.ContentSafetyPolicy]).
     */
    val aiSafetyStrict: Boolean = true,
    /** Where a content report is posted from the app. A placeholder until a real https address is published. */
    val aiReportEndpoint: String = ContentReports.PLACEHOLDER_ENDPOINT,
    /**
     * The service the user agreed to send to, from [com.rheerkens.androidkeyboard.ai.AiDisclosure.acceptanceKey].
     * Empty until they tap Continue on the first send. A different service asks again.
     */
    val aiSendNotice: String = "",
    // Diagnostics
    val audioInput: AudioInput = AudioInput.MICROPHONE,
    // Keyboard state that is remembered between sessions
    val lastMode: InputMode = InputMode.KEYS,
    /** Show only the slim bar until the user expands it, remembered with and without a physical keyboard. */
    val minimizedWithPhysicalKeyboard: Boolean = true,
    val minimizedWithoutPhysicalKeyboard: Boolean = false,
    val compactExpandHintSeen: Boolean = false,
    /** The gesture tour has been opened: it opens by itself only once, after the first setup. */
    val tourSeen: Boolean = false,
) {
    /** Selects an installed layout and remembers it, enabling it if necessary. */
    fun selectKeyboard(id: String, usable: List<String>): Settings =
        if (id in usable) copy(enabledKeyboards = enabledKeyboards + id, currentKeyboard = id) else this

    /** Turns a language's layouts on/off; even the built-in language is optional. */
    fun setLanguageEnabled(languageId: String, enabled: Boolean, usable: List<String>): Settings {
        val options = usable.filter { it.substringBefore(':') == languageId }
        if (options.isEmpty()) return this
        if (enabled && options.any { it in enabledKeyboards }) return this
        val next = if (enabled) enabledKeyboards + options.first()
            else enabledKeyboards.filterNot { it.substringBefore(':') == languageId }.toSet()
        val remaining = usable.filter { it in next }
        if (remaining.isEmpty()) return this
        return copy(enabledKeyboards = next,
            currentKeyboard = currentKeyboard.takeIf { it in remaining } ?: remaining.first())
    }

    /**
     * Turns keyboard [id] on or off. [usable] lists, in globe order, the ids of every keyboard
     * whose word list is on the phone: the last usable one that is on stays on, and the current
     * keyboard moves to the first usable one if it is turned off.
     */
    fun toggleKeyboard(id: String, usable: List<String>): Settings {
        val next = if (id in enabledKeyboards) enabledKeyboards - id else enabledKeyboards + id
        val stillUsable = usable.filter { it in next }
        if (stillUsable.isEmpty()) return this
        val current = if (currentKeyboard in stillUsable) currentKeyboard else stillUsable.first()
        return copy(enabledKeyboards = next, currentKeyboard = current)
    }

    /**
     * A tap on a layout on the languages page: turns keyboard [id] on or off like
     * [toggleKeyboard]. Turning on another layout of the language being typed in also switches to
     * it: that is why it was picked.
     */
    fun tapLayout(id: String, usable: List<String>): Settings {
        val next = toggleKeyboard(id, usable)
        val turnedOn = id !in enabledKeyboards && id in next.enabledKeyboards
        val sameLanguage = id.substringBefore(':') == next.currentKeyboard.substringBefore(':')
        return if (turnedOn && sameLanguage) next.selectKeyboard(id, usable) else next
    }

    companion object {
        /** English (US) on its own (QWERTY) layout: built in, so always usable. */
        const val DEFAULT_KEYBOARD = "en_US"

        /** [speechLanguage] value: dictate in the language the keyboard is set to. */
        const val FOLLOW_KEYBOARD = "keyboard"
    }
}
