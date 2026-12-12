package com.rheerkens.androidkeyboard.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.rheerkens.androidkeyboard.keyboard.PlacementPreferences
import com.rheerkens.androidkeyboard.keyboard.EmojiHistory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Persistent settings shared by the companion app and the input method (same process).
 * Reads once at start-up and writes through on every [update].
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    val current: Settings get() = _settings.value

    /**
     * Applies [transform] and saves the result as one step, so updates from other threads (a
     * finished download enabling its language) can't save an older snapshot over a newer one.
     */
    fun update(transform: (Settings) -> Settings) = synchronized(lock) {
        _settings.update(transform)
        save(_settings.value)
    }

    private val lock = Any()

    /** A backup may travel to another device. Only include transferable settings. */
    fun exportValues(): Map<String, Any> = synchronized(lock) { portableSettings(prefs.all) }

    /**
     * Recheck the entire snapshot before editing. A legacy backup may contain local choices,
     * such as the server that receives this device's access token. Never overwrite those.
     */
    fun importValues(values: Map<String, Any>) = synchronized(lock) {
        val restored = portableSettings(values)
        if (restored.isEmpty()) return@synchronized
        prefs.edit(commit = true) {
            for (key in portableKeys) remove(key)
            for ((key, value) in restored) {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
        }
        _settings.value = load()
    }

    private fun load(): Settings {
        val d = Settings()
        // Before keyboards had arrangements, only languages were stored (always QWERTY).
        val (enabled, current) = loadKeyboards(
            enabledIds = prefs.getStringSet(K_KEYBOARDS, null) ?: prefs.getStringSet(K_LAYOUTS, null),
            currentId = prefs.getString(K_KEYBOARD, null) ?: prefs.getString(K_LAYOUT, null),
            default = d,
        )
        return Settings(
            placement = PlacementPreferences.decode(
                prefs.getString("keyboard_placement", null),
                enumOr(prefs.getString(K_HEIGHT, null), d.keyboardHeight).rowHeightDp.toFloat(),
            ),
            keyboardHeight = enumOr(prefs.getString(K_HEIGHT, null), d.keyboardHeight),
            numberRow = prefs.getBoolean(K_NUMBER_ROW, d.numberRow),
            pointingStick = prefs.getBoolean(K_POINTING_STICK, d.pointingStick),
            stickSpeed = enumOr(prefs.getString(K_STICK_SPEED, null), d.stickSpeed),
            bottomKey = enumOr(prefs.getString("bottom_key", null), d.bottomKey),
            recentEmoji = EmojiHistory.decode(prefs.getString("recent_emoji", null)),
            vibrateOnKeyPress = prefs.getBoolean(K_VIBRATE, d.vibrateOnKeyPress),
            autoCapitalize = prefs.getBoolean(K_AUTOCAP, d.autoCapitalize),
            autocorrect = prefs.getBoolean(K_AUTOCORRECT, d.autocorrect),
            suggestionStrip = prefs.getBoolean(K_STRIP, d.suggestionStrip),
            learnFromTyping = prefs.getBoolean(K_LEARN, d.learnFromTyping),
            enabledKeyboards = enabled,
            currentKeyboard = current,
            showWithPhysicalKeyboard = prefs.getBoolean(K_SHOW_WITH_PHYSICAL, d.showWithPhysicalKeyboard),
            hardwareShortcuts = prefs.getBoolean(K_HARDWARE_SHORTCUTS, d.hardwareShortcuts),
            recentScreenshots = prefs.getBoolean(K_SCREENSHOTS, d.recentScreenshots),
            clipExpiry = enumOr(prefs.getString(K_CLIP_EXPIRY, null), d.clipExpiry),
            dismissedLanguageHints = prefs.getStringSet(K_LANGUAGE_HINTS, null)?.toSet() ?: d.dismissedLanguageHints,
            autoStartVoice = prefs.getBoolean(K_AUTOSTART, d.autoStartVoice),
            keyboardFirstDictation = prefs.getBoolean(K_KEYBOARD_FIRST, d.keyboardFirstDictation),
            rememberLastMode = prefs.getBoolean(K_REMEMBER, d.rememberLastMode),
            liveTextInEditor = prefs.getBoolean(K_LIVE, d.liveTextInEditor),
            autoStop = enumOr(prefs.getString(K_AUTOSTOP, null), d.autoStop),
            keepDictationRecovery = prefs.getBoolean(K_RECOVERY_NO_LIMIT, d.keepDictationRecovery),
            continuousDictation = prefs.getBoolean(K_CONTINUOUS, d.continuousDictation),
            applyPhraseRules = prefs.getBoolean(K_RULES, d.applyPhraseRules),
            theme = enumOr(prefs.getString(K_THEME, null), d.theme),
            shadeNumberRow = prefs.getBoolean(K_SHADE_NUMBER_ROW, d.shadeNumberRow),
            loupeCorners = enumOr(prefs.getString(K_LOUPE_CORNERS, null), d.loupeCorners),
            aiKeyboard = prefs.getBoolean(K_AI_KEYBOARD, d.aiKeyboard),
            aiService = enumOr(prefs.getString(K_AI_SERVICE, null), d.aiService),
            aiServerUrl = prefs.getString(K_AI_SERVER, null) ?: d.aiServerUrl,
            imageModel = prefs.getString(K_IMAGE_MODEL, null)?.takeIf { it.isNotBlank() } ?: d.imageModel,
            imageServerModel = prefs.getString(K_IMAGE_SERVER_MODEL, null) ?: d.imageServerModel,
            imageQuality = enumOr(prefs.getString(K_IMAGE_QUALITY, null), d.imageQuality),
            promptServerModel = prefs.getString(K_PROMPT_SERVER_MODEL, null) ?: d.promptServerModel,
            saveImagesToGallery = prefs.getBoolean(K_IMAGE_GALLERY, d.saveImagesToGallery),
            checkForUpdates = prefs.getBoolean(K_CHECK_UPDATES, d.checkForUpdates),
            matchTermCase = prefs.getBoolean(K_TERM_CASE, d.matchTermCase),
            speechLanguage = prefs.getString(K_SPEECH_LANGUAGE, null) ?: d.speechLanguage,
            modelRetention = enumOr(prefs.getString(K_MODEL_RETENTION, null), d.modelRetention),
            audioInput = enumOr(prefs.getString(K_AUDIO_INPUT, null), d.audioInput),
            lastMode = enumOr(prefs.getString(K_LAST_MODE, null), d.lastMode),
            minimizedWithPhysicalKeyboard = prefs.getBoolean(K_MINIMIZED_PHYSICAL, d.minimizedWithPhysicalKeyboard),
            minimizedWithoutPhysicalKeyboard = prefs.getBoolean(K_MINIMIZED_TOUCH, d.minimizedWithoutPhysicalKeyboard),
            compactExpandHintSeen = prefs.getBoolean("compact_expand_hint_seen", d.compactExpandHintSeen),
            setupSkipped = prefs.getBoolean("setup_skipped", d.setupSkipped),
            clipEditHintSeen = prefs.getBoolean("clip_edit_hint_seen", d.clipEditHintSeen),
            clipLessonDismissed = prefs.getBoolean("clip_lesson_dismissed", d.clipLessonDismissed),
            tourSeen = prefs.getBoolean("gesture_tour_seen", d.tourSeen),
        )
    }

    private fun save(s: Settings) = prefs.edit {
        putString("keyboard_placement", s.placement.encode())
        putString(K_HEIGHT, s.keyboardHeight.name)
        putBoolean(K_NUMBER_ROW, s.numberRow)
        putBoolean(K_POINTING_STICK, s.pointingStick)
        putString(K_STICK_SPEED, s.stickSpeed.name)
        putString("bottom_key", s.bottomKey.name)
        putString("recent_emoji", EmojiHistory.encode(s.recentEmoji))
        putBoolean(K_VIBRATE, s.vibrateOnKeyPress)
        putBoolean(K_AUTOCAP, s.autoCapitalize)
        putBoolean(K_AUTOCORRECT, s.autocorrect)
        putBoolean(K_STRIP, s.suggestionStrip)
        putBoolean(K_LEARN, s.learnFromTyping)
        putStringSet(K_KEYBOARDS, s.enabledKeyboards)
        putString(K_KEYBOARD, s.currentKeyboard)
        remove(K_LAYOUTS)
        remove(K_LAYOUT)
        putBoolean(K_SHOW_WITH_PHYSICAL, s.showWithPhysicalKeyboard)
        putBoolean(K_HARDWARE_SHORTCUTS, s.hardwareShortcuts)
        putBoolean(K_SCREENSHOTS, s.recentScreenshots)
        putString(K_CLIP_EXPIRY, s.clipExpiry.name)
        putStringSet(K_LANGUAGE_HINTS, s.dismissedLanguageHints)
        putBoolean(K_AUTOSTART, s.autoStartVoice)
        putBoolean(K_KEYBOARD_FIRST, s.keyboardFirstDictation)
        putBoolean(K_REMEMBER, s.rememberLastMode)
        putBoolean(K_LIVE, s.liveTextInEditor)
        putString(K_AUTOSTOP, s.autoStop.name)
        putBoolean(K_RECOVERY_NO_LIMIT, s.keepDictationRecovery)
        putBoolean(K_CONTINUOUS, s.continuousDictation)
        putBoolean(K_RULES, s.applyPhraseRules)
        putString(K_THEME, s.theme.name)
        putBoolean(K_SHADE_NUMBER_ROW, s.shadeNumberRow)
        putString(K_LOUPE_CORNERS, s.loupeCorners.name)
        putBoolean(K_AI_KEYBOARD, s.aiKeyboard)
        putString(K_AI_SERVICE, s.aiService.name)
        putString(K_AI_SERVER, s.aiServerUrl)
        putString(K_IMAGE_MODEL, s.imageModel)
        putString(K_IMAGE_SERVER_MODEL, s.imageServerModel)
        putString(K_IMAGE_QUALITY, s.imageQuality.name)
        putString(K_PROMPT_SERVER_MODEL, s.promptServerModel)
        putBoolean(K_IMAGE_GALLERY, s.saveImagesToGallery)
        putBoolean(K_CHECK_UPDATES, s.checkForUpdates)
        putBoolean(K_TERM_CASE, s.matchTermCase)
        putString(K_SPEECH_LANGUAGE, s.speechLanguage)
        putString(K_MODEL_RETENTION, s.modelRetention.name)
        putString(K_AUDIO_INPUT, s.audioInput.name)
        putString(K_LAST_MODE, s.lastMode.name)
        putBoolean(K_MINIMIZED_PHYSICAL, s.minimizedWithPhysicalKeyboard)
        putBoolean(K_MINIMIZED_TOUCH, s.minimizedWithoutPhysicalKeyboard)
        putBoolean("compact_expand_hint_seen", s.compactExpandHintSeen)
        putBoolean("setup_skipped", s.setupSkipped)
        putBoolean("clip_edit_hint_seen", s.clipEditHintSeen)
        putBoolean("clip_lesson_dismissed", s.clipLessonDismissed)
        putBoolean("gesture_tour_seen", s.tourSeen)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    internal companion object {
        /**
         * Enabled and current keyboard ids from what is stored, in today's form (see
         * `TypingKeyboard.id`). Nothing stored falls back to [default]'s, and the current keyboard
         * is always one of the enabled ones. Ids the catalog doesn't know are dropped later, when
         * the keyboard resolves them.
         */
        fun loadKeyboards(enabledIds: Set<String>?, currentId: String?, default: Settings): Pair<Set<String>, String> {
            val enabled = enabledIds?.map(::keyboardId)?.toSet()?.ifEmpty { null } ?: default.enabledKeyboards
            val current = currentId?.let(::keyboardId)?.takeIf { it in enabled }
                ?: default.currentKeyboard.takeIf { it in enabled }
                ?: enabled.sorted().first()
            return enabled to current
        }

        /**
         * A stored keyboard id in today's form. Up to 0.5.5 only English (US) and Dutch existed,
         * stored as `EN_US` or `EN_US:AZERTY`; both are QWERTY languages, so `:QWERTY` means their
         * own layout (`en_US`).
         */
        fun keyboardId(stored: String): String {
            val language = stored.substringBefore(':')
            val legacy = LEGACY_LANGUAGES[language] ?: return stored
            val arrangement = stored.substringAfter(':', "")
            return if (arrangement.isEmpty() || arrangement == "QWERTY") legacy else "$legacy:$arrangement"
        }

        private val LEGACY_LANGUAGES = mapOf("EN_US" to "en_US", "NL_NL" to "nl")

        const val K_HEIGHT = "keyboard_height"
        const val K_NUMBER_ROW = "number_row"
        const val K_POINTING_STICK = "pointing_stick"
        const val K_STICK_SPEED = "stick_speed"
        const val K_LOUPE_CORNERS = "loupe_corner_choice"
        const val K_CHECK_UPDATES = "check_for_updates"
        const val K_AI_KEYBOARD = "ai_keyboard"
        const val K_AI_SERVICE = "ai_service"
        const val K_AI_SERVER = "ai_server_url"
        const val K_IMAGE_MODEL = "image_model"
        const val K_IMAGE_QUALITY = "image_quality"
        const val K_PROMPT_SERVER_MODEL = "prompt_server_model"
        const val K_IMAGE_SERVER_MODEL = "image_server_model"
        const val K_IMAGE_GALLERY = "image_save_to_gallery"
        const val K_VIBRATE = "vibrate"
        const val K_AUTOCAP = "auto_capitalize"
        const val K_AUTOCORRECT = "autocorrect"
        const val K_STRIP = "suggestion_strip"
        const val K_LEARN = "learn_from_typing"
        /** Language-only keys from before arrangements; read once to migrate. */
        const val K_LAYOUTS = "enabled_layouts"
        const val K_LAYOUT = "current_layout"
        const val K_KEYBOARDS = "enabled_keyboards"
        const val K_KEYBOARD = "current_keyboard"
        const val K_AUTOSTART = "auto_start_voice"
        const val K_KEYBOARD_FIRST = "keyboard_first_dictation"
        const val K_REMEMBER = "remember_last_mode"
        const val K_LIVE = "live_text"
        const val K_AUTOSTOP = "auto_stop"
        const val K_RECOVERY_NO_LIMIT = "dictation_recovery_no_time_limit"
        const val K_CONTINUOUS = "continuous"
        const val K_RULES = "apply_phrase_rules"
        const val K_THEME = "theme"
        const val K_SHADE_NUMBER_ROW = "shade_number_row"
        const val K_TERM_CASE = "match_term_case"
        const val K_SPEECH_LANGUAGE = "speech_language"
        const val K_MODEL_RETENTION = "model_retention"
        const val K_AUDIO_INPUT = "audio_input"
        const val K_LAST_MODE = "last_mode"
        const val K_SHOW_WITH_PHYSICAL = "show_with_physical_keyboard"
        const val K_HARDWARE_SHORTCUTS = "hardware_shortcuts"
        const val K_SCREENSHOTS = "recent_screenshots"
        const val K_CLIP_EXPIRY = "clip_expiry"
        const val K_LANGUAGE_HINTS = "dismissed_language_hints"
        const val K_MINIMIZED_PHYSICAL = "minimized_with_physical_keyboard"
        const val K_MINIMIZED_TOUCH = "minimized_without_physical_keyboard"

        // A new preference stays local until explicitly added. In particular, never import AI
        // settings, learning consent, recording or transcript retention, clipboard or update policy.
        private val portableBooleans = setOf(
            K_NUMBER_ROW, K_POINTING_STICK, K_VIBRATE, K_AUTOCAP, K_AUTOCORRECT, K_STRIP,
            K_SHOW_WITH_PHYSICAL, K_HARDWARE_SHORTCUTS, K_RULES, K_TERM_CASE,
            K_SHADE_NUMBER_ROW, K_MINIMIZED_PHYSICAL, K_MINIMIZED_TOUCH,
        )
        private val portableStrings = setOf(
            "keyboard_placement", K_HEIGHT, K_STICK_SPEED, "bottom_key", K_LAYOUT, K_KEYBOARD,
            K_THEME, K_LOUPE_CORNERS, K_SPEECH_LANGUAGE, K_MODEL_RETENTION,
        )
        private val portableSets = setOf(K_LAYOUTS, K_KEYBOARDS)
        private val portableKeys = portableBooleans + portableStrings + portableSets

        /** Bound the layout list and reject text that cannot be stored in the preferences XML. */
        private fun validText(text: String, limit: Int) = text.length <= limit &&
            text.none { it < ' ' && it != '\n' && it != '\r' && it != '\t' }

        /** Only values with the type used by [load] may reach SharedPreferences. */
        fun portableSettings(values: Map<String, *>): Map<String, Any> = buildMap {
            for ((key, value) in values) {
                when (key) {
                    in portableBooleans -> require(value is Boolean)
                    in portableStrings -> require(value is String && validText(value, if (key == "keyboard_placement") 8192 else 256))
                    in portableSets -> require(value is Set<*> && value.size <= 512 &&
                        value.all { it is String && validText(it, 256) })
                    else -> continue
                }
                put(key, requireNotNull(value))
            }
        }
    }
}
