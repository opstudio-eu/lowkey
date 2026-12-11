package com.rheerkens.androidkeyboard.companion

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.screens.*
import com.rheerkens.androidkeyboard.companion.theme.isDark
import com.rheerkens.androidkeyboard.companion.theme.Brand
import com.rheerkens.androidkeyboard.companion.theme.applyThemeToWindow
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.delay

// A short window must give the remaining height to the scrolling page, not fixed chrome.
internal fun shouldCompactCompanionForIme(heightDp: Int, imeHeightDp: Float): Boolean =
    imeHeightDp > 0f && heightDp - imeHeightDp < 220f

/** Native companion shell. Stored preference keys and IME destinations remain unchanged. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlimApp(pendingDestination: Destination?, onDestinationConsumed: () -> String?) {
    var stackNames by rememberSaveable { mutableStateOf(listOf(Destination.HOME.name)) }
    // Names saved by an older version may be pages that are part of another page now.
    val stack = restoredRoute(stackNames)
    val current = stack.last()
    // Each open page keeps what it remembers (how far it is scrolled, what is expanded) while pages
    // above it are open, so Back returns to it as it was left.
    val pages = rememberSaveableStateHolder()
    var pagesEpoch by rememberSaveable { mutableIntStateOf(0) }
    var testOpen by rememberSaveable { mutableStateOf(false) }
    val testAnchor = remember(current) { FocusReturnAnchor() }
    var restoreTestFocus by remember(current) { mutableStateOf(false) }
    var resizeKeyboard by rememberSaveable { mutableStateOf(false) }
    var testDraft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var themeHasChanges by remember { mutableStateOf(false) }
    var pendingRoute by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var pendingStartsFresh by rememberSaveable { mutableStateOf(false) }
    // Kept while the user opens results, so Back returns to them; a tab tap starts afresh.
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    val highlighter = remember { SettingHighlighter() }
    val ime = rememberImeStatus()
    val setup = keyboardSetupState(ime.enabled, ime.selected)
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val onboarding = current == Destination.HOME && setup != KeyboardSetupState.READY && !settings.setupSkipped
    // Setting the keyboard up here leads straight into the gesture tour, once.
    var cameFromSetup by rememberSaveable { mutableStateOf(false) }
    val pageKey = current.name.takeUnless { onboarding }
    var lastAnimatedPage by rememberSaveable { mutableStateOf<String?>(null) }
    val pageEntry = remember(pageKey) { Animatable(if (pageKey == null || pageKey == lastAnimatedPage) 1f else 0f) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dark = MaterialTheme.colorScheme.isDark
    val home = current == Destination.HOME
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val fontScale = density.fontScale
    val screenWidth = configuration.screenWidthDp
    // Only recompose the shell at the two visibility thresholds during an IME animation.
    val imeInsets = WindowInsets.ime
    val screenHeight = configuration.screenHeightDp
    val keyboardVisible by remember(imeInsets, density) {
        androidx.compose.runtime.derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    val compactForIme by remember(imeInsets, density, screenHeight) {
        androidx.compose.runtime.derivedStateOf {
            shouldCompactCompanionForIme(screenHeight, imeInsets.getBottom(density) / density.density)
        }
    }
    val activity = LocalActivity.current as? androidx.activity.ComponentActivity

    LaunchedEffect(activity, dark, home) {
        activity?.applyThemeToWindow(dark, brandSurround = true, navigationOnSurface = true)
    }

    LaunchedEffect(pageEntry) {
        // Animate only the incoming page. Keeping the old page alive during an animation would
        // also keep its focus, settings effects and saveable state alive during navigation.
        // Compose respects the system animator duration scale, including animations disabled.
        lastAnimatedPage = pageKey
        if (pageEntry.value < 1f) pageEntry.animateTo(1f, tween(210, easing = LinearOutSlowInEasing))
    }
    LaunchedEffect(testOpen, restoreTestFocus, testAnchor) {
        if (!testOpen && restoreTestFocus) {
            testAnchor.restore()
            restoreTestFocus = false
        }
    }
    fun closeTest(restoreFocus: Boolean = true) {
        focus.clearFocus(force = true)
        keyboard?.hide()
        testOpen = false
        restoreTestFocus = restoreFocus
    }
    fun openTest() { focus.clearFocus(force = true); resizeKeyboard = false; testOpen = true }
    fun openResize() { focus.clearFocus(force = true); resizeKeyboard = true; testOpen = true }
    /** [fresh]: a tab was tapped, which starts its page afresh (scrolled to the top, search cleared). */
    fun applyRoute(route: List<String>, fresh: Boolean = false) {
        if (testOpen) closeTest(restoreFocus = false)
        highlighter.clear()
        val open = stack.map { it.name }
        if (fresh) {
            settingsQuery = ""
            open.forEach { pages.removeState("$pagesEpoch:$it") }
            pagesEpoch++
        } else {
            // A page that closes forgets its state: opening it again starts at its top.
            open.filterNot { it in route }.forEach { pages.removeState("$pagesEpoch:$it") }
        }
        stackNames = route
    }
    fun requestRoute(route: List<String>, fresh: Boolean = false) {
        if (current == Destination.KEYBOARD_THEME && themeHasChanges && route != stackNames) {
            pendingRoute = route
            pendingStartsFresh = fresh
        } else {
            applyRoute(route, fresh)
        }
    }
    /** A link on a page: Back returns to that page. */
    fun navigate(destination: Destination) = requestRoute(linkedRoute(stack, destination).map { it.name })
    fun back() = requestRoute(stack.dropLast(1).map { it.name })
    fun openSetting(entry: SettingEntry) {
        focus.clearFocus(force = true)
        keyboard?.hide()
        // Opened over the results, even for a Voice or Dictionary page, so Back returns to them.
        requestRoute(searchResultRoute(entry.destination).map { it.name })
        if (entry.highlight) highlighter.show(entry.title)
    }
    // A row that isn't on screen right now (e.g. hidden by another setting) mustn't flash later.
    LaunchedEffect(highlighter.request) {
        val request = highlighter.request
        if (highlighter.target != null) {
            delay(3_000)
            if (!highlighter.found) highlighter.finish(request)
        }
    }
    LaunchedEffect(pendingDestination) {
        // Opened from the keyboard or a notification: the page with its usual parents under it.
        pendingDestination?.let {
            requestRoute(destinationPath(it).map { page -> page.name })
            // A setting asked for with the page (the keyboard's "Add key"): its row opens its editor.
            onDestinationConsumed()?.let { setting -> highlighter.show(setting, edit = true) }
        }
    }
    BackHandler(enabled = stack.size > 1) { back() }
    LaunchedEffect(onboarding, setup, settings.tourSeen) {
        if (onboarding) {
            cameFromSetup = true
        } else if (offersTour(cameFromSetup, setup, settings.tourSeen)) {
            cameFromSetup = false
            navigate(Destination.TOUR)
        }
    }
    if (onboarding) {
        WelcomeScreen(setup = setup, onSkip = { AppGraph.settings.update { it.copy(setupSkipped = true) } })
        return
    }
    val currentTitle = current.localizedTitle()
    val tabs = listOf(
        Triple(Destination.HOME, Destination.HOME.localizedTitle(), SlimIcons.Home),
        Triple(Destination.MODELS, Destination.MODELS.localizedTitle(), SlimIcons.Mic),
        Triple(Destination.DICTIONARY, Destination.DICTIONARY.localizedTitle(), SlimIcons.Book),
        Triple(Destination.SETTINGS, Destination.SETTINGS.localizedTitle(), SlimIcons.Settings),
    )
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Surface(
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    val backLabel = if (stack.size > 1) stringResource(R.string.page_back_to, stack[stack.lastIndex - 1].localizedTitle()) else null
                    // A tab's own page keeps the logo; a page inside it gets a slim bar with its name.
                    if (compactForIme) {
                        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Brand.Deep))
                    } else if (current.isTab) {
                        if (!home) CompactLowkeyHeader(backLabel, ::back)
                    } else {
                        PageHeader(currentTitle, backLabel, ::back)
                    }
                },
                bottomBar = {
                    if (!keyboardVisible) Column(Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        // Give full labels room at large system text sizes instead of splitting words.
                        val rows = if (fontScale >= 1.5f && screenWidth < 600) tabs.chunked(2) else listOf(tabs)
                        rows.forEach { row ->
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                row.forEach { (destination, label, icon) ->
                                    NavigationBarItem(
                                        // The tab the page belongs to, also when a link on another tab opened it.
                                        selected = tabOf(current) == destination,
                                        // A tab starts afresh, but only once the switch happens (not on Keep editing).
                                        onClick = { requestRoute(destinationPath(destination).map { it.name }, fresh = true) },
                                        icon = { Icon(icon, null) },
                                        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                },
            ) { padding ->
                // Consume scaffold padding before IME padding so nested editing pages can use
                // their own insets without adding the same space twice.
                Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().clipToBounds()) {
                    // Home owns its header inside the page. Keep dark paint under the system icons
                    // even while that header is moving and partially transparent.
                    if (home) Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Brand.Deep))
                    Column(Modifier.fillMaxSize().semantics { paneTitle = currentTitle }.graphicsLayer {
                        val remaining = 1f - pageEntry.value
                        alpha = 1f - .22f * remaining
                        translationY = 8.dp.toPx() * remaining
                    }) {
                        // Voice names itself (Set up voice, Voice is ready); a page inside a tab is named in its bar.
                        if (!compactForIme && (current == Destination.DICTIONARY || current == Destination.SETTINGS)) Text(
                            currentTitle, style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() },
                        )
                        val modifier = Modifier.weight(1f).fillMaxSize()
                        CompositionLocalProvider(LocalSettingHighlighter provides highlighter) {
                            pages.SaveableStateProvider("$pagesEpoch:${current.name}") { when (current) {
                                Destination.HOME -> HomeScreen(modifier, ::navigate, ::openTest, ime, testAnchor)
                                Destination.MODELS -> ModelsScreen(modifier, ::navigate, ::openTest, testAnchor)
                                Destination.DICTIONARY -> DictionaryScreen(modifier)
                                Destination.SETTINGS -> SettingsScreen(
                                    modifier, SettingsFocus.TOP, ::navigate, ::openResize,
                                    search = SettingsSearch(settingsQuery, { settingsQuery = it }, ::openSetting),
                                )
                                Destination.SETTINGS_VOICE -> SettingsScreen(modifier, SettingsFocus.VOICE, ::navigate, ::openResize)
                                Destination.SETTINGS_KEYBOARD -> SettingsScreen(modifier, SettingsFocus.KEYBOARD, ::navigate, ::openResize, testAnchor = testAnchor)
                                Destination.SETTINGS_CLIPBOARD -> SettingsScreen(modifier, SettingsFocus.CLIPBOARD, ::navigate)
                                Destination.SETTINGS_APPEARANCE -> SettingsScreen(modifier, SettingsFocus.APPEARANCE, ::navigate)
                                Destination.TRY_IT -> TryItScreen(modifier)
                                Destination.SETTINGS_EXPERIMENTAL -> ExperimentalScreen(modifier)
                                Destination.TOUR -> TourScreen(modifier, ime, ::navigate, onClose = ::back)
                                Destination.ABOUT -> AboutScreen(modifier)
                                Destination.LANGUAGES -> LanguagesScreen(modifier)
                                Destination.KEYBOARD_THEME -> KeyboardThemeScreen(modifier, onDirtyChange = { themeHasChanges = it })
                                Destination.SPEECH_MODELS -> SpeechModelsScreen(modifier)
                            } }
                        }
                    }
                }
            }
        }
    }
    if (testOpen) KeyboardTestSheet(testDraft, { testDraft = it }, { closeTest() },
        onSetupVoice = { navigate(Destination.MODELS) }, resizeKeyboard = resizeKeyboard)
    pendingRoute?.let { route ->
        DiscardThemeChangesDialog(
            onDiscard = {
                pendingRoute = null
                themeHasChanges = false
                applyRoute(route, pendingStartsFresh)
            },
            onKeepEditing = { pendingRoute = null },
        )
    }
}

@Composable
private fun Destination.localizedTitle() = stringResource(titleResource())

internal fun Destination.titleResource() = when (this) {
    Destination.HOME -> R.string.tab_home
    Destination.MODELS -> R.string.tab_voice
    Destination.DICTIONARY -> R.string.tab_dictionary
    Destination.SETTINGS -> R.string.tab_settings
    Destination.SETTINGS_VOICE -> R.string.voice_settings
    Destination.SETTINGS_KEYBOARD -> R.string.page_settings_keyboard
    Destination.SETTINGS_CLIPBOARD -> R.string.page_settings_clipboard
    Destination.SETTINGS_APPEARANCE -> R.string.page_settings_appearance
    Destination.SETTINGS_EXPERIMENTAL -> R.string.page_settings_experimental
    Destination.TRY_IT -> R.string.page_try_it
    Destination.TOUR -> R.string.home_tour
    Destination.ABOUT -> R.string.page_about
    Destination.LANGUAGES -> R.string.home_languages
    Destination.KEYBOARD_THEME -> R.string.page_keyboard_theme
    Destination.SPEECH_MODELS -> R.string.voice_models
}
