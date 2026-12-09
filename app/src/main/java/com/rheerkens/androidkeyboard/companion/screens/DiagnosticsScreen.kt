package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.settings.AudioInput
import com.rheerkens.androidkeyboard.ui.SlimIcons
import java.text.DateFormat
import java.util.Date

/**
 * Troubleshooting, at the end of About & updates: a summary first, then the crash reports and
 * voice sessions behind their own rows. Everything shown is already kept on the phone; nothing is
 * recorded or sent from here.
 */
@Composable
fun DiagnosticsSection() {
    val s by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val entries by AppGraph.sessionLog.entries.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) { DateFormat.getTimeInstance(DateFormat.MEDIUM, locale) }
    val shortDate = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale) }
    val fullDate = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM, locale) }
    val clips = AppGraph.testClips
    val crashes by AppGraph.crashLog.entries.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var crashesOpen by rememberSaveable { mutableStateOf(false) }
    var sessionsOpen by rememberSaveable { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        // A search for crash reports or logs lands here, far down the page.
        GroupTitle(stringResource(R.string.diagnostics_title), settingHighlight("Diagnostics"))
        PageSummary(
            when {
                crashes.isNotEmpty() -> pluralStringResource(R.plurals.diagnostics_crash_count, crashes.size, crashes.size)
                else -> stringResource(R.string.diagnostics_none)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (crashes.isNotEmpty()) {
            MainAction(
                stringResource(if (copied) R.string.diagnostics_copied else R.string.diagnostics_copy),
                {
                    clipboard.setText(AnnotatedString(AppGraph.crashLog.report()))
                    copied = true
                },
                icon = if (copied) SlimIcons.Check else SlimIcons.Clipboard,
            )
        }
        SettingsGroup(stringResource(R.string.diagnostics_crashes)) {
            if (crashes.isEmpty()) {
                GroupText(stringResource(R.string.diagnostics_no_reports))
            } else {
                DisclosureRow(
                    pluralStringResource(R.plurals.diagnostics_show_reports, crashes.size, crashes.size),
                    crashesOpen, { crashesOpen = !crashesOpen },
                    summary = stringResource(R.string.diagnostics_latest, shortDate.format(Date(crashes.first().timeMs))),
                )
                if (crashesOpen) {
                    crashes.forEach { c ->
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(fullDate.format(Date(c.timeMs)), fontWeight = FontWeight.SemiBold)
                            Text(technicalLog(c.kind), style = MaterialTheme.typography.bodySmall)
                            c.engineWork?.let {
                                Text(stringResource(R.string.diagnostics_engine, it), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error)
                            }
                            if (c.details.isNotBlank()) {
                                Text(
                                    technicalLog(c.details.lineSequence().take(8).joinToString("\n")),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted,
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { AppGraph.crashLog.clear(); copied = false; crashesOpen = false },
                    modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.diagnostics_clear_crashes)) }
            }
        }
        SettingsGroup(stringResource(R.string.diagnostics_voice_sessions)) {
            if (entries.isEmpty()) {
                GroupText(stringResource(R.string.diagnostics_no_sessions))
            } else {
                DisclosureRow(
                    pluralStringResource(R.plurals.diagnostics_show_sessions, entries.size, entries.size),
                    sessionsOpen, { sessionsOpen = !sessionsOpen },
                    summary = stringResource(R.string.diagnostics_session_summary),
                )
                if (sessionsOpen) {
                    entries.forEach { r ->
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.diagnostics_session_id, r.sessionId), fontWeight = FontWeight.SemiBold)
                                Text(timeFormat.format(Date(r.startedAtMs)), style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                            Text(stringResource(R.string.diagnostics_technical_log), style = MaterialTheme.typography.labelSmall)
                            Text(technicalLog(r.transitions.joinToString(" → ")), fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall)
                            val last = r.transitions.lastOrNull().orEmpty()
                            val outcomeWords = when {
                                last.contains("left in field") -> R.plurals.diagnostics_words_left
                                last.startsWith("cancelled") -> R.plurals.diagnostics_words_discarded
                                else -> R.plurals.diagnostics_words_inserted
                            }
                            val wordCount = pluralStringResource(outcomeWords, r.words, r.words)
                            val latency = r.finalizeLatencyMs?.let {
                                stringResource(R.string.diagnostics_latency, String.format(locale, "%.1f", it / 1000.0))
                            }
                            Text(
                                if (latency == null) wordCount else "$wordCount · $latency",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { AppGraph.sessionLog.clear(); sessionsOpen = false },
                    modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.diagnostics_clear_sessions)) }
            }
        }
        if (clips.isNotEmpty()) {
            SettingsGroup(stringResource(R.string.diagnostics_developer)) {
                val microphone = stringResource(R.string.voice_mic)
                val testAudio = stringResource(R.string.diagnostics_test_audio)
                ChoiceDialogRow(
                    stringResource(R.string.diagnostics_audio_input), AudioInput.entries, s.audioInput,
                    { if (it == AudioInput.TEST_CLIPS) testAudio else microphone },
                    { v -> AppGraph.settings.update { it.copy(audioInput = v) } },
                    subtitle = if (s.audioInput == AudioInput.TEST_CLIPS) {
                        pluralStringResource(R.plurals.diagnostics_test_audio_count, clips.size, clips.size)
                    } else {
                        stringResource(R.string.diagnostics_debug_subtitle)
                    },
                    highlightTitle = "Dictation audio",
                )
            }
        }
    }
}

/** Keep raw technical diagnostics intact, but mark their language for assistive technology. */
private fun technicalLog(text: String) = AnnotatedString(text, SpanStyle(localeList = LocaleList("en")))
