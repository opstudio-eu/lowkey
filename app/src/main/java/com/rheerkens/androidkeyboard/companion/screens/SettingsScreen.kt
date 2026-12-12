package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.keyboard.ui.ColorRole
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.ImeAction
import com.rheerkens.androidkeyboard.companion.SettingEntry
import android.os.Build
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.rheerkens.androidkeyboard.companion.SettingsSearchIndex
import com.rheerkens.androidkeyboard.companion.settingsIndex
import com.rheerkens.androidkeyboard.companion.settingKeywordResources
import com.rheerkens.androidkeyboard.companion.settingLabelResources
import com.rheerkens.androidkeyboard.companion.titleResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.backup.BackupContents
import com.rheerkens.androidkeyboard.backup.BackupReadException
import com.rheerkens.androidkeyboard.backup.BackupReadFailure
import kotlinx.coroutines.launch
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.clipboard.PhotoAccess
import com.rheerkens.androidkeyboard.companion.Destination
import com.rheerkens.androidkeyboard.models.ModelStoreState
import com.rheerkens.androidkeyboard.models.SpeechLanguage
import com.rheerkens.androidkeyboard.models.fixedTranscriptLanguage
import com.rheerkens.androidkeyboard.models.resolveLanguage
import com.rheerkens.androidkeyboard.models.speechLanguageCode
import com.rheerkens.androidkeyboard.settings.AutoStop
import com.rheerkens.androidkeyboard.settings.ClipExpiry
import com.rheerkens.androidkeyboard.settings.BottomKey
import com.rheerkens.androidkeyboard.settings.LoupeCorners
import com.rheerkens.androidkeyboard.settings.ModelRetention
import com.rheerkens.androidkeyboard.settings.Settings
import com.rheerkens.androidkeyboard.settings.StickSpeed
import com.rheerkens.androidkeyboard.settings.ThemeMode
import com.rheerkens.androidkeyboard.ui.SlimIcons
import com.rheerkens.androidkeyboard.updates.acceptsReleaseUpdates
import java.util.Locale

/** Which settings page to show. Each value is its own page; none of them scrolls to an index. */
enum class SettingsFocus { TOP, VOICE, KEYBOARD, CLIPBOARD, APPEARANCE }

private typealias Update = ((Settings) -> Settings) -> Unit

@Composable
fun SettingsScreen(
    modifier: Modifier,
    focus: SettingsFocus,
    navigate: (Destination) -> Unit,
    resizeKeyboard: () -> Unit = {},
    search: SettingsSearch? = null,
    testAnchor: FocusReturnAnchor? = null,
) {
    val s by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val models by AppGraph.models.state.collectAsStateWithLifecycle()
    val keyboardTheme by AppGraph.keyboardTheme.theme.collectAsStateWithLifecycle()
    val update: Update = { t -> AppGraph.settings.update(t) }
    val photos = rememberPhotoAccess()
    val photosGranted = photos.access == PhotoAccess.ALL

    val list = rememberLazyListState()
    RevealSettingHighlight(list)
    LazyColumn(modifier.fillMaxWidth(), state = list) {
        when (focus) {
            SettingsFocus.TOP -> {
                if (search != null) searchField(search)
                if (search != null && search.query.isNotBlank()) searchResults(search)
                else topPage(s, models, photosGranted, keyboardTheme.enabled, navigate)
            }
            SettingsFocus.KEYBOARD -> keyboardPage(s, update, navigate, resizeKeyboard, testAnchor)
            SettingsFocus.VOICE -> voicePage(s, models, update, navigate)
            SettingsFocus.CLIPBOARD -> {
                item {
                    val expires = ClipExpiry.entries.associateWith {
                        stringResource(when (it) {
                            ClipExpiry.OFF -> R.string.settings_clips_off
                            ClipExpiry.TEN_MINUTES -> R.string.settings_clip_expire_ten
                            ClipExpiry.ONE_HOUR -> R.string.settings_clip_expire_hour
                            ClipExpiry.ONE_DAY -> R.string.settings_clip_expire_day
                            ClipExpiry.UNTIL_RESTART -> R.string.settings_clip_expire_restart
                        })
                    }
                    val kept = stringResource(R.string.settings_clip_expire_restart_info)
                    val forgotten = stringResource(R.string.settings_clip_expire_info)
                    SettingsGroup(stringResource(R.string.settings_clipboard_group)) {
                        ChoiceDialogRow(
                            stringResource(R.string.settings_keep_clips), ClipExpiry.entries, s.clipExpiry, expires::getValue,
                            { v -> update { it.copy(clipExpiry = v) } },
                            subtitle = stringResource(if (s.clipExpiry == ClipExpiry.OFF) R.string.settings_clips_off_hint else R.string.settings_keep_clips_info),
                            detail = { if (it.millis == null) kept else forgotten },
                            highlightTitle = "Keep copied clips",
                        )
                        SwitchRow(
                            stringResource(R.string.settings_screenshots), s.recentScreenshots && photosGranted,
                            { v ->
                                if (v && !photosGranted) photos.request()
                                else update { it.copy(recentScreenshots = v) }
                            },
                            subtitle = stringResource(R.string.settings_screenshots_info) +
                                if (photosGranted) "" else " " + stringResource(R.string.settings_screenshots_permission),
                            highlightTitle = "Recent screenshots",
                        )
                    }
                }
                if (s.recentScreenshots && !photosGranted) item {
                    PhotoAccessCard(
                        photos, { update { it.copy(recentScreenshots = false) } },
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                item {
                    val labels = mapOf(
                        LoupeCorners.TOP to stringResource(R.string.settings_magnifier_top),
                        LoupeCorners.LEFT to stringResource(R.string.settings_magnifier_left),
                        LoupeCorners.RIGHT to stringResource(R.string.settings_magnifier_right),
                    )
                    val details = mapOf(
                        LoupeCorners.TOP to stringResource(R.string.settings_magnifier_top_info),
                        LoupeCorners.LEFT to stringResource(R.string.settings_magnifier_left_info),
                        LoupeCorners.RIGHT to stringResource(R.string.settings_magnifier_right_info),
                    )
                    SettingsGroup(stringResource(R.string.settings_image_editor)) {
                        ChoiceDialogRow(
                            stringResource(R.string.settings_magnifier), LoupeCorners.entries, s.loupeCorners, labels::getValue,
                            { v -> update { it.copy(loupeCorners = v) } },
                            subtitle = stringResource(R.string.settings_magnifier_info),
                            detail = details::getValue,
                            highlightTitle = "Magnifier position",
                        )
                    }
                }
            }
            SettingsFocus.APPEARANCE -> item {
                SettingsGroup {
                    val modes = mapOf(
                        ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                        ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                    )
                    val systemDetail = stringResource(R.string.settings_theme_system_info)
                    ChoiceDialogRow(
                        stringResource(R.string.settings_theme), ThemeMode.entries, s.theme, modes::getValue, { v -> update { it.copy(theme = v) } },
                        subtitle = stringResource(R.string.settings_theme_info),
                        detail = { if (it == ThemeMode.SYSTEM) systemDetail else null },
                        highlightTitle = "Theme",
                    )
                    LinkRow(
                        stringResource(R.string.page_keyboard_theme),
                        stringResource(if (keyboardTheme.enabled) R.string.settings_theme_custom_info else R.string.settings_theme_standard_info),
                    ) {
                        navigate(Destination.KEYBOARD_THEME)
                    }
                    SwitchRow(
                        stringResource(R.string.settings_number_shaded), s.shadeNumberRow, { value -> update { it.copy(shadeNumberRow = value) } },
                        stringResource(if (keyboardTheme.enabled) R.string.settings_number_shaded_custom else R.string.settings_number_shaded_standard),
                        highlightTitle = "Shaded number row",
                    )
                }
            }
        }
        item { Spacer(Modifier.padding(12.dp)) }
    }
}

/** The Settings tab's search: the query lives in the app shell, so Back from a result returns to the results. */
class SettingsSearch(val query: String, val onQueryChange: (String) -> Unit, val onOpen: (SettingEntry) -> Unit)

private fun LazyListScope.searchField(search: SettingsSearch) {
    item(key = "search") {
        val keyboard = LocalSoftwareKeyboardController.current
        val searchLabel = stringResource(R.string.settings_search)
        OutlinedTextField(
            value = search.query,
            onValueChange = search.onQueryChange,
            placeholder = { Text(searchLabel, Modifier.clearAndSetSemantics {}) },
            leadingIcon = { Icon(SlimIcons.Search, null) },
            trailingIcon = if (search.query.isNotEmpty()) ({
                IconButton(onClick = { search.onQueryChange("") }) {
                    Icon(SlimIcons.Close, stringResource(R.string.settings_search_clear))
                }
            }) else null,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            // The placeholder goes once there's a query; TalkBack keeps naming the field.
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { contentDescription = searchLabel },
        )
    }
}

private fun LazyListScope.searchResults(search: SettingsSearch) {
    item(key = "results") {
        val resources = LocalResources.current
        // The resource instance can stay the same when its locale changes.
        val locale = LocalConfiguration.current.locales
        val index = remember(resources, locale) {
            fun label(entry: SettingEntry): String {
                val resource = settingLabelResources[entry.title] ?: if (entry.title == entry.destination.title) {
                    entry.destination.titleResource()
                } else null
                return resource?.let(resources::getString) ?: entry.title
            }
            fun location(entry: SettingEntry) = entry.locationWith(
                sectionOf = { section -> settingLabelResources[section]?.let(resources::getString) ?: section },
                titleOf = { resources.getString(it.titleResource()) },
            )
            val visible = if (Build.VERSION.SDK_INT >= 33) settingsIndex else settingsIndex.filterNot { it.title == "App language" }
            SettingsSearchIndex(visible, labelOf = ::label, locationOf = ::location, extraKeywordsOf = { entry ->
                val aliases = settingKeywordResources[entry.title]
                    ?.let(resources::getString)?.split(',').orEmpty()
                val roleLabels = if (entry.destination == Destination.KEYBOARD_THEME) {
                    when (entry.title) {
                        "Colors" -> ColorRole.entries.filter { it.seed != null }
                        "Advanced colors" -> ColorRole.overridable
                        else -> emptyList()
                    }.map { resources.getString(it.labelResource) }
                } else emptyList()
                aliases + roleLabels
            })
        }
        val matches = remember(index, search.query) { index.search(search.query) }
        if (matches.isEmpty()) {
            EmptyState(
                stringResource(R.string.settings_search_empty),
                stringResource(R.string.settings_search_no_match, search.query.trim()),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Column {
                // Announced as the count changes while typing.
                GroupTitle(
                    pluralStringResource(R.plurals.settings_result_count, matches.size, matches.size),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                SettingsGroup {
                    matches.forEach { (entry, label, location) -> LinkRow(label, location) { search.onOpen(entry) } }
                }
            }
        }
    }
}

private fun LazyListScope.topPage(
    s: Settings,
    models: ModelStoreState,
    photosGranted: Boolean,
    customKeyboardTheme: Boolean,
    navigate: (Destination) -> Unit,
) {
    item(key = "keyboard") {
        SettingsGroup {
            LinkRow(stringResource(R.string.page_settings_keyboard), stringResource(R.string.settings_keyboard_summary)) {
                navigate(Destination.SETTINGS_KEYBOARD)
            }
            LinkRow(stringResource(R.string.home_languages), AppGraph.currentKeyboard(s).fullLabel) { navigate(Destination.LANGUAGES) }
            val themeName = stringResource(when (s.theme) {
                ThemeMode.SYSTEM -> R.string.settings_theme_system
                ThemeMode.LIGHT -> R.string.settings_theme_light
                ThemeMode.DARK -> R.string.settings_theme_dark
            })
            LinkRow(
                stringResource(R.string.page_settings_appearance),
                stringResource(if (customKeyboardTheme) R.string.settings_theme_custom_summary else R.string.settings_theme_summary, themeName),
            ) { navigate(Destination.SETTINGS_APPEARANCE) }
            LinkRow(
                stringResource(R.string.page_settings_clipboard),
                stringResource(if (s.recentScreenshots && photosGranted) R.string.settings_screenshots_on else R.string.settings_screenshots_off),
            ) {
                navigate(Destination.SETTINGS_CLIPBOARD)
            }
        }
    }
    item(key = "voice") {
        SettingsGroup {
            LinkRow(stringResource(R.string.tab_voice), models.activeModel?.name ?: stringResource(R.string.voice_setup)) {
                navigate(Destination.MODELS)
            }
        }
    }
    item(key = "experimental") {
        val label = stringResource(R.string.page_settings_experimental)
        SettingsGroup {
            val service = if (s.aiService == com.rheerkens.androidkeyboard.ai.AiService.OPENAI) s.aiService.label
                else stringResource(R.string.experimental_server_own)
            val summary = if (s.aiKeyboard) stringResource(R.string.settings_ai_on, service)
                else stringResource(R.string.settings_ai_off)
            LinkRow(label, summary) { navigate(Destination.SETTINGS_EXPERIMENTAL) }
        }
    }
    item(key = "backup") { BackupSettings() }
    item(key = "app") {
        SettingsGroup(stringResource(R.string.settings_app)) {
            if (Build.VERSION.SDK_INT >= 33) {
                val context = LocalContext.current
                val locale = LocalConfiguration.current.locales[0]
                LinkRow(stringResource(R.string.settings_app_language), locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) },
                    highlightTitle = "App language") {
                    val uri = android.net.Uri.fromParts("package", context.packageName, null)
                    try {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, uri))
                    } catch (_: android.content.ActivityNotFoundException) {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                    }
                }
            }
            LinkRow(stringResource(R.string.page_try_it), stringResource(R.string.settings_try_hint)) {
                navigate(Destination.TRY_IT)
            }
            val summaryRes = when {
                !acceptsReleaseUpdates(BuildConfig.APPLICATION_ID) -> R.string.settings_update_summary_preview
                s.checkForUpdates -> R.string.settings_update_summary_on
                else -> R.string.settings_update_summary_off
            }
            LinkRow(
                stringResource(R.string.page_about),
                stringResource(summaryRes, BuildConfig.VERSION_NAME),
            ) { navigate(Destination.ABOUT) }
        }
    }
    item(key = "credit") { OpStudioCredit(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
}

/** Everything about typing on the keys, on one page: what you change most comes first. */
private fun LazyListScope.keyboardPage(s: Settings, update: Update, navigate: (Destination) -> Unit,
    resizeKeyboard: () -> Unit, testAnchor: FocusReturnAnchor?) {
    item {
        SettingsGroup(stringResource(R.string.settings_typing)) {
            SwitchRow(
                stringResource(R.string.settings_capitalization), s.autoCapitalize, { v -> update { it.copy(autoCapitalize = v) } },
                subtitle = stringResource(R.string.settings_capitalization_hint),
                highlightTitle = "Auto-capitalize",
            )
            SwitchRow(
                stringResource(R.string.settings_autocorrect), s.autocorrect, { v -> update { it.copy(autocorrect = v) } },
                subtitle = stringResource(R.string.settings_autocorrect_hint),
                highlightTitle = "Autocorrect",
            )
            SwitchRow(
                stringResource(R.string.settings_suggestions), s.suggestionStrip, { v -> update { it.copy(suggestionStrip = v) } },
                subtitle = stringResource(R.string.settings_suggestions_hint),
                highlightTitle = "Suggestion strip",
            )
            LinkRow(stringResource(R.string.settings_my_words), stringResource(R.string.settings_my_words_hint)) {
                navigate(Destination.DICTIONARY)
            }
        }
    }
    item { LearningSettings(s, update) }
    item {
        SettingsGroup(stringResource(R.string.settings_keys)) {
            SwitchRow(
                stringResource(R.string.settings_number_row), s.numberRow, { value -> update { it.copy(numberRow = value) } },
                subtitle = stringResource(R.string.settings_number_row_hint),
                highlightTitle = "Number row",
            )
            SwitchRow(
                stringResource(R.string.settings_pointing_stick), s.pointingStick, { v -> update { it.copy(pointingStick = v) } },
                subtitle = stringResource(R.string.settings_pointing_stick_hint),
                highlightTitle = "Pointing stick",
            )
            val slowStickHint = stringResource(R.string.settings_pointing_slow)
            val speeds = mapOf(
                StickSpeed.SLOW to stringResource(R.string.settings_speed_slow),
                StickSpeed.NORMAL to stringResource(R.string.settings_speed_normal),
                StickSpeed.FAST to stringResource(R.string.settings_speed_fast),
                StickSpeed.FASTEST to stringResource(R.string.settings_speed_fastest),
            )
            ChoiceDialogRow(
                stringResource(R.string.settings_pointing_speed), StickSpeed.entries, s.stickSpeed, speeds::getValue,
                { v -> update { it.copy(stickSpeed = v) } },
                subtitle = stringResource(R.string.settings_pointing_speed_hint),
                detail = { if (it == StickSpeed.SLOW) slowStickHint else null },
                enabled = s.pointingStick,
                highlightTitle = "Pointing stick speed",
            )
            val bottomKeyLabels = mapOf(
                BottomKey.EMOJI to stringResource(R.string.settings_space_emoji),
                BottomKey.LANGUAGE to stringResource(R.string.settings_space_language),
            )
            val emojiHint = stringResource(R.string.settings_space_emoji_hint)
            val languageHint = stringResource(R.string.settings_space_language_hint)
            ChoiceDialogRow(
                stringResource(R.string.settings_space_neighbor), BottomKey.entries, s.bottomKey, bottomKeyLabels::getValue,
                { value -> update { it.copy(bottomKey = value) } },
                detail = { if (it == BottomKey.EMOJI) emojiHint else languageHint },
                highlightTitle = "Key beside Space",
            )
            SwitchRow(
                stringResource(R.string.settings_vibrate), s.vibrateOnKeyPress, { v -> update { it.copy(vibrateOnKeyPress = v) } },
                subtitle = stringResource(R.string.settings_vibrate_hint),
                highlightTitle = "Vibrate on key press",
            )
        }
    }
    item {
        var confirmReset by rememberSaveable { mutableStateOf(false) }
        SettingsGroup(stringResource(R.string.settings_geometry)) {
            LinkRow(
                stringResource(R.string.settings_resize), stringResource(R.string.settings_resize_hint),
                highlightTitle = "Resize and move", focusAnchor = testAnchor, onClick = resizeKeyboard,
            )
            SwitchRow(
                stringResource(R.string.settings_split), s.placement.automaticSplit,
                { value -> update { it.copy(placement = it.placement.withAutomaticSplit(value)) } },
                subtitle = stringResource(R.string.settings_split_hint),
                highlightTitle = "Split on large screens",
            )
            ActionRow(stringResource(R.string.settings_geometry_reset), highlightTitle = "Reset size and position") { confirmReset = true }
        }
        if (confirmReset) {
            AlertDialog(
                onDismissRequest = { confirmReset = false },
                title = { Text(stringResource(R.string.settings_geometry_confirm)) },
                text = { Text(stringResource(R.string.settings_geometry_confirm_hint)) },
                confirmButton = {
                    TextButton(onClick = {
                        update { it.copy(placement = it.placement.resetGeometry()) }
                        confirmReset = false
                    }) { Text(stringResource(R.string.settings_reset)) }
                },
                dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.voice_cancel)) } },
            )
        }
    }
    item {
        SettingsGroup(stringResource(R.string.settings_physical)) {
            SwitchRow(
                stringResource(R.string.settings_show_physical), s.showWithPhysicalKeyboard, { v -> update { it.copy(showWithPhysicalKeyboard = v) } },
                subtitle = stringResource(R.string.settings_show_physical_hint),
                highlightTitle = "Show with a physical keyboard",
            )
            SwitchRow(
                stringResource(R.string.settings_shortcuts), s.hardwareShortcuts,
                { v -> update { it.copy(hardwareShortcuts = v) } },
                subtitle = stringResource(R.string.settings_physical_shortcuts),
                highlightTitle = "Keyboard shortcuts",
            )
        }
    }
}

/** Learning from typing (opt-in), and forgetting what was learned. */
@Composable
private fun LearningSettings(s: Settings, update: Update) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.settings_learning_group)) {
        SwitchRow(
            stringResource(R.string.settings_learning), s.learnFromTyping, { v -> update { it.copy(learnFromTyping = v) } },
            subtitle = stringResource(R.string.settings_learning_hint),
            highlightTitle = "Learn from my typing",
        )
        ActionRow(stringResource(R.string.settings_forget_learning), highlightTitle = "Forget what Lowkey learned") { confirm = true }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.settings_forget_learning_confirm)) },
            text = { Text(stringResource(R.string.settings_forget_learning_hint)) },
            confirmButton = {
                TextButton(onClick = { AppGraph.personalModel.forget(); confirm = false }) { Text(stringResource(R.string.settings_forget), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.voice_cancel)) } },
        )
    }
}

private fun LazyListScope.voicePage(s: Settings, models: ModelStoreState, update: Update, navigate: (Destination) -> Unit) {
    val keysFirst = s.keyboardFirstDictation
    item {
        SettingsGroup(
            stringResource(R.string.voice_starting),
            // The settings of the separate voice mode show only once it is in use.
            footer = if (keysFirst) stringResource(R.string.voice_separate_footer) else null,
        ) {
            SwitchRow(
                stringResource(R.string.voice_from_keys), keysFirst, { v -> update { it.copy(keyboardFirstDictation = v) } },
                subtitle = if (keysFirst) stringResource(R.string.voice_keys_return)
                else stringResource(R.string.voice_mic_opens),
                highlightTitle = "Dictate from the keys",
            )
        }
    }
    if (!keysFirst) item {
        SettingsGroup(stringResource(R.string.voice_separate_mode)) {
            SwitchRow(
                stringResource(R.string.voice_start_immediately), s.autoStartVoice, { v -> update { it.copy(autoStartVoice = v) } },
                subtitle = stringResource(R.string.voice_start_immediately_hint),
                highlightTitle = "Start recording right away",
            )
            SwitchRow(
                stringResource(R.string.voice_remember_mode), s.rememberLastMode, { v -> update { it.copy(rememberLastMode = v) } },
                subtitle = stringResource(R.string.voice_reopen_mode),
                highlightTitle = "Remember keys or voice",
            )
            SwitchRow(
                stringResource(R.string.voice_continue), s.continuousDictation, { v -> update { it.copy(continuousDictation = v) } },
                subtitle = stringResource(R.string.voice_continue_hint),
                highlightTitle = "Keep dictating",
            )
        }
    }
    item {
        SettingsGroup(stringResource(R.string.voice_while_speaking)) {
            SwitchRow(
                stringResource(R.string.voice_live_text), s.liveTextInEditor, { v -> update { it.copy(liveTextInEditor = v) } },
                subtitle = stringResource(R.string.voice_live_text_hint),
                highlightTitle = "Show words as you speak",
            )
            val manualStop = stringResource(R.string.voice_stop_manual)
            val timedStop = stringResource(R.string.voice_stop_timing)
            val stopLabels = AutoStop.entries.associateWith {
                if (it == AutoStop.OFF) stringResource(R.string.voice_stop_off)
                else stringResource(R.string.voice_stop_after_seconds, (it.millis / 1000).toInt())
            }
            ChoiceDialogRow(
                stringResource(R.string.voice_stop_silence), AutoStop.entries, s.autoStop, stopLabels::getValue,
                { v -> update { it.copy(autoStop = v) } },
                detail = { if (it == AutoStop.OFF) manualStop else timedStop },
                highlightTitle = "Stop after silence",
            )
            SwitchRow(
                stringResource(R.string.voice_recovery_no_limit), s.keepDictationRecovery,
                { v -> update { it.copy(keepDictationRecovery = v) } },
                subtitle = stringResource(R.string.voice_recovery_no_limit_hint),
                highlightTitle = "Dictation recovery without a time limit",
            )
        }
    }
    item { SettingsGroup(stringResource(R.string.voice_language_group)) { VoiceLanguage(s, models.activeModel, update) } }
    item { ModelMemory(s, update) }
    item {
        SettingsGroup(stringResource(R.string.voice_related)) {
            LinkRow(stringResource(R.string.voice_models), stringResource(R.string.voice_models_manage)) { navigate(Destination.SPEECH_MODELS) }
            LinkRow(stringResource(R.string.tab_dictionary), stringResource(R.string.voice_dictionary_hint)) { navigate(Destination.DICTIONARY) }
        }
    }
}

/** How long the speech model stays in memory after a dictation, and what is loaded now. */
@Composable
private fun ModelMemory(s: Settings, update: Update) {
    var details by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.voice_memory)) {
        val retentionLabels = ModelRetention.entries.associateWith { retention ->
            val seconds = retention.millis?.let { (it / 1000).toInt() }
            when {
                seconds == null -> stringResource(R.string.voice_memory_until_closed)
                seconds == 0 -> stringResource(R.string.voice_memory_release)
                seconds < 60 -> pluralStringResource(R.plurals.voice_memory_seconds, seconds, seconds)
                else -> pluralStringResource(R.plurals.voice_memory_minutes, seconds / 60, seconds / 60)
            }
        }
        ChoiceDialogRow(
            stringResource(R.string.voice_memory_keep), ModelRetention.entries, s.modelRetention, retentionLabels::getValue,
            { v -> update { it.copy(modelRetention = v) } },
            subtitle = stringResource(R.string.voice_memory_hint),
            highlightTitle = "Keep model loaded",
        )
        ModelMemoryCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        DisclosureRow(stringResource(R.string.voice_memory_details), details, { details = !details })
        if (details) {
            GroupText(stringResource(R.string.voice_memory_details_body))
        }
    }
}

@Composable
internal fun VoiceLanguage(
    s: Settings, active: com.rheerkens.androidkeyboard.models.ModelInfo?, update: ((Settings) -> Settings) -> Unit,
) {
    val chosen = active?.resolveLanguage(AppGraph.speechLanguage(s))
    val locale = LocalConfiguration.current.locales[0]
    val languageLabels = mapOf(
        SpeechLanguage.AUTO.code to stringResource(R.string.voice_auto),
        "en" to stringResource(R.string.voice_english),
        "nl" to stringResource(R.string.voice_dutch),
        "fr" to stringResource(R.string.voice_french),
    )
    fun languageName(code: String, fallback: String) = languageLabels[code]
        ?: Locale.forLanguageTag(code).getDisplayLanguage(locale).takeUnless { it.isBlank() || it == code } ?: fallback
    if (active != null && chosen != null) {
        fun label(language: SpeechLanguage) = languageName(language.code, language.label)
        val keyboardLanguage = AppGraph.currentLanguage(s)
        val follow = SpeechLanguage(Settings.FOLLOW_KEYBOARD, stringResource(R.string.voice_language_follow))
        // What following the keyboard gives with this model now, e.g. "German".
        val followed = active.resolveLanguage(speechLanguageCode(Settings.FOLLOW_KEYBOARD, keyboardLanguage))
        ChoiceDialogRow(
            stringResource(R.string.voice_language_label), listOf(follow) + active.languages,
            if (s.speechLanguage == Settings.FOLLOW_KEYBOARD) follow else chosen,
            { if (it == follow) "${it.label} (${label(followed ?: chosen)})" else label(it) },
            { v -> update { it.copy(speechLanguage = v.code) } },
            subtitle = stringResource(R.string.voice_language_explain, active.name),
            highlightTitle = "Voice language",
            changeLabel = stringResource(R.string.voice_language_change),
        )
    } else {
        Column(settingHighlight("Voice language").fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.voice_language_label), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (active == null) stringResource(R.string.voice_language_no_model)
                else {
                    val code = active.fixedTranscriptLanguage(AppGraph.speechLanguage(s))
                    stringResource(R.string.voice_language_fixed, code?.let { languageName(it, active.language) } ?: active.language)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Saves the saved words, speech rules and settings to a file the user picks, and reads them back,
 * through Android's file picker (no storage permission).
 */
@Composable
private fun BackupSettings() {
    val context = LocalContext.current
    val readFailed = stringResource(R.string.backup_read_failed)
    val saveFailed = stringResource(R.string.backup_save_failed)
    val applyFailed = stringResource(R.string.backup_apply_failed)
    var failed by rememberSaveable { mutableStateOf(false) }
    val readErrors = BackupReadFailure.entries.associateWith { reason ->
        stringResource(when (reason) {
            BackupReadFailure.NOT_BACKUP -> R.string.backup_not_format
            BackupReadFailure.INVALID_SETTINGS -> R.string.backup_invalid_settings
            BackupReadFailure.TOO_LARGE -> R.string.backup_too_large
            BackupReadFailure.NEWER_VERSION -> R.string.backup_newer_version
        })
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    // Keep only the URI in saved state, not the backup contents. A recreated screen must review
    // the new read before it can apply exactly that object.
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<BackupContents?>(null) }
    var busy by remember { mutableStateOf(false) }
    val importAnchor = remember { FocusReturnAnchor() }
    val resultAnchor = remember { FocusReturnAnchor() }
    var restoreImportFocus by remember { mutableStateOf(false) }
    var focusFeedback by remember { mutableStateOf<ImportFeedback?>(null) }
    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(com.rheerkens.androidkeyboard.backup.BackupFile.MIME),
    ) { uri -> if (uri != null) scope.launch {
        focusFeedback = null
        busy = true
        message = null
        try {
            val result = AppGraph.exportBackup(context, uri)
            failed = result.isFailure
            message = result.getOrElse { saveFailed }
        } finally { busy = false }
    } }
    val import = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingUri = uri.toString() }
    LaunchedEffect(pendingUri) {
        val uri = pendingUri ?: return@LaunchedEffect
        busy = true
        focusFeedback = null
        message = null
        try {
            AppGraph.readBackup(context, android.net.Uri.parse(uri)).fold(
                onSuccess = { pending = it },
                onFailure = { problem ->
                    pendingUri = null
                    message = (problem as? BackupReadException)?.let { readErrors[it.reason] } ?: readFailed
                    failed = true
                    focusFeedback = ImportFeedback.READ_ERROR
                    restoreImportFocus = true
                },
            )
        } finally { busy = false }
    }
    LaunchedEffect(restoreImportFocus, busy, pending, focusFeedback) {
        if (restoreImportFocus && !busy && pending == null) {
            // A focus announcement of the import button can interrupt a separate live result.
            // After a read error or confirmation, let TalkBack read the visible feedback.
            // Keyboard focus returns to Import to allow starting another action.
            // DocumentsUI returns before TalkBack finishes placing its initial focus in our window.
            // Request focus only after the window settles so that default focus cannot override it.
            val settle = if (focusFeedback == ImportFeedback.READ_ERROR) 1000L else 0L
            if (focusFeedback == null || !resultAnchor.restore(accessibilityOnly = true, windowSettleMillis = settle)) {
                importAnchor.restore()
            }
            restoreImportFocus = false
        }
    }
    fun closeReview() { pending = null; pendingUri = null; restoreImportFocus = true }
    SettingsGroup(stringResource(R.string.settings_backup)) {
        ActionRow(stringResource(R.string.settings_export), highlightTitle = "Export words and settings", enabled = !busy) { export.launch(com.rheerkens.androidkeyboard.backup.BackupFile.NAME) }
        ActionRow(stringResource(R.string.settings_import), highlightTitle = "Import words and settings",
            enabled = !busy, focusAnchor = importAnchor) {
            import.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        val feedback = message ?: stringResource(R.string.settings_backup_info)
        FocusReturnAction(resultAnchor.takeIf { focusFeedback != null }, feedback, Modifier.fillMaxWidth()) { target ->
            val feedbackModifier = target.padding(horizontal = 16.dp, vertical = 8.dp).then(
                if (focusFeedback != null) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (message != null && failed) ErrorNotice(feedback, feedbackModifier)
            else Text(feedback, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = feedbackModifier)
        }
    }
    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = ::closeReview,
            title = { Text(stringResource(R.string.backup_review_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val words = pluralStringResource(R.plurals.dictionary_words, backup.terms.size, backup.terms.size)
                    val rules = pluralStringResource(R.plurals.backup_speech_rules, backup.rules.size, backup.rules.size)
                    Text(stringResource(R.string.backup_review_counts, words, rules))
                    if (backup.settings.isNotEmpty()) Text(stringResource(R.string.backup_review_replace))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    closeReview()
                    scope.launch {
                        message = null
                        try {
                            val result = AppGraph.applyBackup(context, backup)
                            failed = result.isFailure
                            message = result.getOrElse { applyFailed }
                            focusFeedback = ImportFeedback.APPLIED
                        } finally { busy = false }
                    }
                }) { Text(stringResource(R.string.backup_review_confirm)) }
            },
            dismissButton = { TextButton(::closeReview) { Text(stringResource(R.string.ui_cancel)) } },
        )
    }
}

private enum class ImportFeedback { READ_ERROR, APPLIED }

/** A row that runs a command (it doesn't open a page), so it has no chevron. */
@Composable
private fun ActionRow(title: String, highlightTitle: String = title, enabled: Boolean = true,
    focusAnchor: FocusReturnAnchor? = null, onClick: () -> Unit) {
    FocusReturnAction(focusAnchor, title, settingHighlight(highlightTitle).fillMaxWidth().heightIn(min = 48.dp),
        enabled, onClick) { target ->
        Text(title, style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = target.padding(horizontal = 16.dp, vertical = 14.dp))
    }
}
