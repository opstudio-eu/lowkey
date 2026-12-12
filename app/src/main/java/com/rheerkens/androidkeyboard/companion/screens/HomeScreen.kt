package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.models.label

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.TextButton
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.Destination
import com.rheerkens.androidkeyboard.companion.KeyboardSetupState
import com.rheerkens.androidkeyboard.companion.SystemImeStatus
import com.rheerkens.androidkeyboard.companion.keyboardSetupState
import com.rheerkens.androidkeyboard.companion.theme.Brand
import com.rheerkens.androidkeyboard.ui.SlimIcons

/**
 * "Add Dutch" when the phone also uses a language that no enabled keyboard covers: one tap
 * downloads its word list (a downloaded language turns on at once) or turns it back on. Typing in
 * a language that isn't on gets many correct words autocorrected; with it on, Lowkey suggests and
 * corrects in both without switching. Dismissing the hint only hides it for that language.
 */
@Composable
private fun LanguageHintRow(settings: com.rheerkens.androidkeyboard.settings.Settings) {
    val packs by AppGraph.languagePacks.state.collectAsStateWithLifecycle()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val hint = remember(settings.enabledKeyboards, settings.dismissedLanguageHints, packs.installed, configuration) {
        val phone = android.content.res.Resources.getSystem().configuration.locales
        com.rheerkens.androidkeyboard.dictionary.languageToSuggest(
            List(phone.size()) { phone[it] }, AppGraph.languages,
            AppGraph.usableKeyboards(settings).map { it.language }, settings.dismissedLanguageHints,
        )
    } ?: return
    val colors = MaterialTheme.colorScheme
    val installed = AppGraph.languagePacks.isInstalled(hint)
    val progress = packs.downloads[hint.id]
    val error = packs.errors[hint.id]
    HorizontalDivider(color = colors.outlineVariant)
    val language = hint.name
    HomeShortcut(
        SlimIcons.Download,
        if (installed) stringResource(R.string.language_hint_enable, language) else stringResource(R.string.language_hint_add, language),
        when {
            progress != null -> stringResource(R.string.language_hint_progress, language, (progress * 100).toInt())
            error != null -> stringResource(R.string.language_hint_failure, error.label())
            else -> stringResource(R.string.language_hint_body, language) +
                if (installed) "" else " · ${downloadSize(hint)}"
        },
    ) {
        if (installed) {
            AppGraph.settings.update { it.setLanguageEnabled(hint.id, true, AppGraph.installedKeyboards().map { k -> k.id }) }
        } else if (progress == null) {
            AppGraph.languagePacks.download(hint.id)
        }
    }
    if (progress == null) {
        val dismissLabel = stringResource(R.string.language_hint_hide, language)
        TextButton(
            onClick = { AppGraph.settings.update { it.copy(dismissedLanguageHints = it.dismissedLanguageHints + hint.id) } },
            modifier = Modifier.semantics { contentDescription = dismissLabel },
        ) { Text(stringResource(R.string.language_hint_skip)) }
    }
}

@Composable
fun HomeScreen(
    modifier: Modifier,
    navigate: (Destination) -> Unit,
    openTest: () -> Unit,
    ime: SystemImeStatus.Status,
    testAnchor: FocusReturnAnchor? = null,
) {
    val context = LocalContext.current
    val models by AppGraph.models.state.collectAsStateWithLifecycle()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    var hasMic by remember(context) { mutableStateOf(AppGraph.hasMicPermission(context)) }
    LifecycleResumeEffect(context) {
        hasMic = AppGraph.hasMicPermission(context)
        onPauseOrDispose { }
    }
    val setup = keyboardSetupState(ime.enabled, ime.selected)
    val model = models.activeModel?.takeIf { it.id in models.installed }
    val voiceReady = model != null && hasMic
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.background(colors.surface)) {
        val contentHeight = (maxHeight - 132.dp).coerceAtLeast(0.dp)
        Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy((-24).dp)) {
            HomeHeader(setup)
            Surface(shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), color = colors.surface) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = contentHeight).padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        UpdateBanner()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(12.dp).border(2.dp, colors.primary, CircleShape))
                            Text(if (voiceReady) stringResource(R.string.home_voice_tag) else stringResource(R.string.home_optional_tag), color = colors.primary,
                                fontSize = 12.sp, letterSpacing = .5.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (voiceReady) stringResource(R.string.home_voice_ready) else stringResource(R.string.home_add_voice),
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp, lineHeight = 34.sp),
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(when {
                            voiceReady -> stringResource(R.string.home_model_ready, model.name)
                            model != null -> stringResource(R.string.home_model_needs_mic, model.name)
                            hasMic -> stringResource(R.string.home_download_offline)
                            else -> stringResource(R.string.home_voice_requirements)
                        }, fontSize = 16.sp, lineHeight = 24.sp, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { navigate(Destination.MODELS) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(28.dp)) {
                            Icon(SlimIcons.Mic, null, Modifier.size(22.dp))
                            Text(if (voiceReady) stringResource(R.string.home_voice_settings) else stringResource(R.string.home_setup_voice),
                                Modifier.padding(start = 10.dp), fontSize = 17.sp)
                        }
                    }
                    Column(Modifier.padding(top = 28.dp)) {
                        Text(stringResource(R.string.home_keyboard_tag), color = colors.onSurfaceVariant, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = .5.sp)
                        HomeShortcut(
                            SlimIcons.Keyboard,
                            when (setup) {
                                KeyboardSetupState.READY -> stringResource(R.string.home_try_keyboard)
                                KeyboardSetupState.NOT_ENABLED -> stringResource(R.string.home_enable)
                                KeyboardSetupState.NOT_SELECTED -> stringResource(R.string.home_choose)
                            },
                            if (setup == KeyboardSetupState.READY) stringResource(R.string.home_test_field) else stringResource(R.string.home_finish_setup),
                            focusAnchor = testAnchor.takeIf { setup == KeyboardSetupState.READY },
                        ) {
                            when (setup) {
                                KeyboardSetupState.READY -> openTest()
                                KeyboardSetupState.NOT_ENABLED -> SystemImeStatus.openInputMethodSettings(context)
                                KeyboardSetupState.NOT_SELECTED -> SystemImeStatus.showPicker(context)
                            }
                        }
                        // The tour needs the keyboard in use: it waits for what you do on it.
                        if (setup == KeyboardSetupState.READY) {
                            HorizontalDivider(color = colors.outlineVariant)
                            HomeShortcut(SlimIcons.Move, stringResource(R.string.home_tour), stringResource(R.string.home_tour_hint)) {
                                navigate(Destination.TOUR)
                            }
                            if (!settings.clipLessonDismissed) {
                                ClipEditLesson(Modifier.padding(bottom = 16.dp), onDismiss = {
                                    AppGraph.settings.update { it.copy(clipLessonDismissed = true) }
                                })
                            }
                        }
                        HorizontalDivider(color = colors.outlineVariant)
                        HomeShortcut(SlimIcons.Globe, stringResource(R.string.home_languages), AppGraph.currentKeyboard(settings).fullLabel) {
                            navigate(Destination.LANGUAGES)
                        }
                        LanguageHintRow(settings)
                    }
                }
            }
        }
        if (remember(scroll) { derivedStateOf { scroll.value > 0 } }.value) {
            Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Brand.Deep))
        }
    }
}
