package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.models.label

import com.rheerkens.androidkeyboard.settings.BottomKey
import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.dictionary.KeyboardLanguage
import com.rheerkens.androidkeyboard.dictionary.LanguagePackState
import com.rheerkens.androidkeyboard.keyboard.TypingKeyboard
import com.rheerkens.androidkeyboard.settings.KeyArrangement
import com.rheerkens.androidkeyboard.ui.SlimIcons
import java.util.Locale

/**
 * Your languages first: use, turn on or off, or remove them here, and pick the letter layouts of
 * each language that is on. The download catalog stays behind Add a language; downloads in
 * progress or failed stay visible while it is closed.
 */
@Composable
fun LanguagesScreen(modifier: Modifier) {
    val s by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val packs by AppGraph.languagePacks.state.collectAsStateWithLifecycle()
    val all = AppGraph.languages.languages
    val onPhone = all.filter { it.bundled || it.id in packs.installed }
    val available = all.filter { !it.bundled && it.id !in packs.installed }
    val current = AppGraph.currentKeyboard(s)
    val installed = remember(packs.installed) { AppGraph.installedKeyboards() }
    val usableIds = installed.map { it.id }
    var removing by remember { mutableStateOf<KeyboardLanguage?>(null) }
    var catalogOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    // Downloads in progress or failed show even with the catalog closed.
    val active = available.filter { it.id in packs.downloads || it.id in packs.errors }

    val cancel = stringResource(R.string.ui_cancel)
    removing?.let { language ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.languages_remove_title, language.name)) },
            text = { Text(stringResource(R.string.languages_remove_info)) },
            confirmButton = {
                TextButton(onClick = { AppGraph.deleteLanguage(language.id); removing = null }) {
                    Text(stringResource(R.string.languages_remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(cancel) } },
        )
    }

    // Announce transitions, not every change in the percentage.
    var previousInstalled by remember { mutableStateOf(packs.installed) }
    var finished by remember { mutableStateOf<KeyboardLanguage?>(null) }
    androidx.compose.runtime.LaunchedEffect(packs.installed) {
        finished = all.firstOrNull { it.id in packs.installed && it.id !in previousInstalled }
        previousInstalled = packs.installed
    }
    val list = rememberLazyListState()
    RevealSettingHighlight(list)
    // Keep completion composed even when a download was started far down the catalog.
    Column(modifier.fillMaxWidth()) {
        finished?.let { language ->
            Note(stringResource(R.string.languages_ready, language.localizedName()),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
            item(key = "summary") { PageSummary(stringResource(R.string.languages_typing_in, current.fullLabel)) }
            item(key = "yours") {
                val anyLast = onPhone.any { language -> isLastLanguage(language, installed, s.enabledKeyboards) }
                val layoutsOn = usableIds.count { it in s.enabledKeyboards }
                val hints = listOfNotNull(
                    stringResource(R.string.languages_tap).takeIf { onPhone.size > 1 },
                    stringResource(R.string.languages_keep_one).takeIf { anyLast },
                    stringResource(R.string.languages_layout_info),
                    stringResource(if (s.bottomKey == BottomKey.EMOJI) R.string.languages_switch_emoji else R.string.languages_switch_globe).takeIf { layoutsOn > 1 },
                )
                SettingsGroup(stringResource(R.string.languages_yours), footer = hints.joinToString(" ")) {
                    onPhone.forEachIndexed { index, language ->
                        val options = installed.filter { it.language.id == language.id }
                        val enabled = options.any { it.id in s.enabledKeyboards }
                        val inUse = current.language.id == language.id
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        InstalledLanguageRow(
                            language = language,
                            enabled = enabled,
                            inUse = inUse,
                            last = isLastLanguage(language, installed, s.enabledKeyboards),
                            layoutLabel = current.layoutLabel,
                            onUse = {
                                // As before: the current layout, else the first one that's on, else its own.
                                val preferred = current.takeIf { it.language.id == language.id }
                                    ?: options.firstOrNull { it.id in s.enabledKeyboards } ?: options.firstOrNull()
                                if (preferred != null) AppGraph.settings.update { it.selectKeyboard(preferred.id, usableIds) }
                            },
                            onEnabled = { on -> AppGraph.settings.update { it.setLanguageEnabled(language.id, on, usableIds) } },
                            onRemove = { removing = language },
                        )
                        // A language written in the Latin alphabet also offers the other letter layouts.
                        if (enabled && options.size > 1) {
                            LayoutChips(
                                language, options, s.enabledKeyboards, onlyOneOn = layoutsOn == 1,
                                // A search for layouts lands on those of the language you type in.
                                modifier = if (inUse) settingHighlight("Layouts") else Modifier,
                            ) { keyboard -> AppGraph.settings.update { it.tapLayout(keyboard.id, usableIds) } }
                        }
                    }
                }
            }
            if (active.isNotEmpty() && !catalogOpen) {
                item(key = "active") {
                    SettingsGroup(stringResource(R.string.languages_downloads)) { active.forEach { DownloadRow(it, packs) } }
                }
            }
            if (available.isNotEmpty()) {
                if (!catalogOpen) {
                    item(key = "add") {
                        MainAction(stringResource(R.string.languages_add), { catalogOpen = true }, icon = SlimIcons.Plus)
                    }
                } else {
                    item(key = "catalog") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            GroupTitle(stringResource(R.string.languages_add), Modifier.weight(1f))
                            TextButton(
                                onClick = { catalogOpen = false },
                                modifier = Modifier.padding(end = 8.dp).heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.ui_done)) }
                        }
                        SettingsGroup {
                            available.forEach { DownloadRow(it, packs) }
                            TextButton(
                                onClick = { catalogOpen = false },
                                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.ui_done)) }
                        }
                    }
                }
            }
            item(key = "about") {
                SettingsGroup {
                    DisclosureRow(stringResource(R.string.languages_about), aboutOpen, { aboutOpen = !aboutOpen })
                    if (aboutOpen) {
                        GroupText(
                            stringResource(R.string.languages_about_info),
                        )
                    }
                }
            }
            item(key = "end") { Text("", Modifier.padding(8.dp)) }
        }
    }
}

private fun isLastLanguage(
    language: KeyboardLanguage,
    installed: List<TypingKeyboard>,
    enabledKeyboards: Collection<String>,
): Boolean {
    val enabled = installed.any { it.language.id == language.id && it.id in enabledKeyboards }
    return enabled && installed.none { it.language.id != language.id && it.id in enabledKeyboards }
}

/**
 * A chip per letter layout of [language]: its own first, then the alternatives. Every chip that's
 * on is one stop of the language switcher. Chips sit in a fixed grid, so a checkmark appearing
 * never moves the others.
 */
@Composable
private fun LayoutChips(
    language: KeyboardLanguage,
    options: List<TypingKeyboard>,
    enabledKeyboards: Set<String>,
    onlyOneOn: Boolean,
    modifier: Modifier,
    onTap: (TypingKeyboard) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        val columns = when {
            fontScale >= 1.6f -> 1
            fontScale >= 1.2f -> 2
            maxWidth >= 560.dp -> KeyArrangement.entries.size
            else -> 3
        }
        Column {
            options.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { keyboard ->
                        val on = keyboard.id in enabledKeyboards
                        val required = on && onlyOneOn
                        val requiredLabel = stringResource(R.string.languages_last_layout)
                        FilterChip(
                            selected = on,
                            onClick = { onTap(keyboard) },
                            enabled = !required,
                            // The chip's description names the language too; don't read the label twice.
                            label = { Text(keyboard.layoutLabel, Modifier.clearAndSetSemantics {}, maxLines = 1) },
                            leadingIcon = if (on) ({ Icon(SlimIcons.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                            modifier = Modifier.weight(1f).semantics {
                                contentDescription = "${language.name}, ${keyboard.layoutLabel}"
                                if (required) stateDescription = requiredLabel
                            },
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun InstalledLanguageRow(
    language: KeyboardLanguage,
    enabled: Boolean,
    inUse: Boolean,
    last: Boolean,
    layoutLabel: String,
    onUse: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val name = language.localizedName()
    val lastLabel = stringResource(R.string.languages_last_language)
    val inUseLabel = stringResource(R.string.languages_in_use)
    val onLabel = stringResource(R.string.languages_on)
    val offLabel = stringResource(R.string.languages_off)
    val enabledLabel = stringResource(R.string.languages_enabled, name)
    val status = listOfNotNull(
        language.localizedName().takeIf { !it.equals(language.name, ignoreCase = true) },
        when {
            inUse -> stringResource(R.string.languages_in_use_layout, layoutLabel)
            enabled -> onLabel
            else -> offLabel
        },
        stringResource(R.string.languages_built_in).takeIf { language.bundled },
    ).joinToString(" · ")
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f)
                .clickable(enabled = !inUse, role = Role.Button, onClickLabel = stringResource(R.string.languages_use, name), onClick = onUse)
                .semantics { stateDescription = if (inUse) inUseLabel else if (enabled) onLabel else offLabel }
                .padding(vertical = 14.dp),
        ) {
            Text(language.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (inUse) FontWeight.SemiBold else null)
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (inUse) MaterialTheme.colorScheme.primary else muted)
        }
        if (!language.bundled) {
            IconButton(onClick = onRemove, enabled = !last) {
                Icon(
                    SlimIcons.Trash,
                    contentDescription = stringResource(R.string.languages_remove_name, name),
                    tint = muted.copy(alpha = if (last) 0.38f else 1f),
                )
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = onEnabled,
            enabled = !last,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp).semantics {
                contentDescription = enabledLabel
                if (last) stateDescription = lastLabel
            },
        )
    }
}

@Composable
private fun DownloadRow(language: KeyboardLanguage, packs: LanguagePackState) {
    val name = language.localizedName()
    val cancel = stringResource(R.string.ui_cancel)
    val cancelLabel = stringResource(R.string.languages_cancel_download, name)
    val progress = packs.downloads[language.id]
    val error = packs.errors[language.id]
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(enabled = progress == null, role = Role.Button, onClickLabel = stringResource(R.string.languages_download, name)) {
                    AppGraph.languagePacks.download(language.id)
                }
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(language.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    listOfNotNull(language.localizedName().takeIf { !it.equals(language.name, ignoreCase = true) }, downloadSize(language))
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            if (progress != null) {
                TextButton(
                    onClick = { AppGraph.cancelDownload(language.id) },
                    modifier = Modifier.semantics { contentDescription = cancelLabel },
                ) { Text(cancel) }
            } else {
                IconButton(onClick = { AppGraph.languagePacks.download(language.id) }) {
                    Icon(
                        SlimIcons.Download,
                        contentDescription = stringResource(if (error != null) R.string.languages_retry_download else R.string.languages_download, name),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        error?.let {
            Text(
                stringResource(R.string.voice_download_failed, it.label()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (progress != null) {
            Note(stringResource(R.string.languages_started, name),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            ) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
                Text(
                    "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

/** What a download transfers: the pinned file as base64 text, a third larger. */
@Composable
internal fun downloadSize(language: KeyboardLanguage): String {
    return stringResource(R.string.languages_size, downloadMegabytes(language))
}

internal fun downloadMegabytes(language: KeyboardLanguage): Double =
    language.sourceBytes * 4 / 3 / 100_000 / 10.0

@Composable
private fun KeyboardLanguage.localizedName(): String {
    val displayLocale = LocalConfiguration.current.locales[0]
    return Locale.forLanguageTag(id.replace('_', '-')).getDisplayName(displayLocale)
}
