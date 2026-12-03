package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.Destination
import com.rheerkens.androidkeyboard.companion.settingsIndex
import com.rheerkens.androidkeyboard.dictionary.DictionaryStore
import com.rheerkens.androidkeyboard.dictionary.PersonalTerm
import com.rheerkens.androidkeyboard.dictionary.PhraseRule
import com.rheerkens.androidkeyboard.ui.SlimIcons

/** The tab labels; settings search entries name them as their section. */
internal val DICTIONARY_TABS = listOf("My words", "Speech rules")

@Composable
fun DictionaryScreen(modifier: Modifier) {
    var chosenTab by rememberSaveable { mutableIntStateOf(0) }
    val highlighter = LocalSettingHighlighter.current
    // A settings search result opens the tab its row is on (the index names the tab).
    val wanted = highlighter?.target?.let { target ->
        when (settingsIndex.firstOrNull { it.destination == Destination.DICTIONARY && it.title == target }?.section) {
            DICTIONARY_TABS[0] -> 0
            DICTIONARY_TABS[1] -> 1
            else -> null
        }
    }
    LaunchedEffect(wanted) { if (wanted != null) chosenTab = wanted }
    val tab = wanted ?: chosenTab
    fun choose(index: Int) {
        highlighter?.clear()
        chosenTab = index
    }
    Column(modifier) {
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf(R.string.settings_my_words, R.string.dictionary_rules).forEachIndexed { index, label ->
                Tab(selected = tab == index, onClick = { choose(index) }, text = { Text(stringResource(label)) })
            }
        }
        if (tab == 0) WordsTab() else RulesTab()
    }
}

/** The count (or search result) on the left, the tab's main Add action on the right. */
@Composable
private fun SummaryWithAction(summary: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            summary,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        androidx.compose.material3.Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(SlimIcons.Plus, null, Modifier.padding(end = 6.dp))
            Text(action)
        }
    }
}

@Composable
private fun WordsTab() {
    val store = AppGraph.dictionary
    val state by store.state.collectAsStateWithLifecycle()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<PersonalTerm?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PersonalTerm?>(null) }
    val shown = filterTerms(state.terms, query)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val list = rememberLazyListState()
    // The dictation setting sits below the whole word list, just before the end spacer.
    RevealSettingHighlight(list) { (list.layoutInfo.totalItemsCount - 2).takeIf { it >= 0 } }
    LazyColumn(Modifier.fillMaxWidth(), state = list) {
        item(key = "summary") {
            SummaryWithAction(wordsSummary(shown.size, state.terms.size, query), stringResource(R.string.dictionary_add_word)) { adding = true }
        }
        if (state.terms.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    stringResource(R.string.dictionary_no_words),
                    stringResource(R.string.dictionary_words_intro),
                )
            }
        } else {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.dictionary_search)) },
                    leadingIcon = { Icon(SlimIcons.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { query = "" }) { Icon(SlimIcons.Close, stringResource(R.string.ui_clear_search)) }
                    }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        items(shown.size, key = { shown[it].id }) { index ->
            val term = shown[index]
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ui_edit)) { editing = term }
                    .padding(start = 20.dp, end = 8.dp)
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    term.text,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                IconButton(onClick = { deleting = term }) {
                    Icon(SlimIcons.Trash, stringResource(R.string.models_delete, term.text), tint = muted)
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (state.terms.isNotEmpty()) item(key = "meaning") {
            Text(
                stringResource(R.string.dictionary_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
            )
        }
        item(key = "dictation") {
            SettingsGroup(stringResource(R.string.dictionary_when_dictating), Modifier.padding(top = 4.dp)) {
                SwitchRow(
                    stringResource(R.string.dictionary_match_case), settings.matchTermCase,
                    { on -> AppGraph.settings.update { it.copy(matchTermCase = on) } },
                    subtitle = stringResource(R.string.dictionary_match_case_info),
                    highlightTitle = "Match the spelling of my words",
                )
            }
        }
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }

    if (adding || editing != null) {
        val original = editing
        val resources = LocalResources.current
        fun validationError(text: String): String? = when (termError(text, state.terms, original?.id)) {
            TermError.MISSING -> resources.getString(R.string.dictionary_word_missing)
            TermError.TOO_LONG -> resources.getString(R.string.dictionary_word_too_long, MAX_WORD_LENGTH)
            TermError.DUPLICATE -> resources.getString(R.string.dictionary_duplicate, text.trim())
            null -> null
        }
        TermDialog(
            initial = original?.text.orEmpty(),
            title = if (original == null) stringResource(R.string.dictionary_add_word_title) else stringResource(R.string.dictionary_edit_word),
            validate = ::validationError,
            onDismiss = { adding = false; editing = null },
            onSave = { text ->
                if (original == null) {
                    when (store.addTerm(text)) {
                        is DictionaryStore.AddResult.Added -> null
                        DictionaryStore.AddResult.AlreadyExists -> resources.getString(R.string.dictionary_duplicate, text.trim())
                        DictionaryStore.AddResult.Invalid -> resources.getString(R.string.dictionary_invalid, MAX_WORD_LENGTH)
                    }
                } else {
                    if (store.editTerm(original.id, text)) null else validationError(text) ?: resources.getString(R.string.dictionary_save_failed)
                }
            },
            onDelete = original?.let { term -> { editing = null; deleting = term } },
        )
    }
    deleting?.let { term ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.dictionary_delete_word, term.text),
            text = stringResource(R.string.dictionary_delete_word_info),
            onConfirm = { store.deleteTerm(term.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun TermDialog(
    initial: String,
    title: String,
    validate: (String) -> String?,
    onDismiss: () -> Unit,
    onSave: (String) -> String?,
    onDelete: (() -> Unit)?,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val e = validate(text) ?: onSave(text)
        if (e == null) onDismiss() else error = e
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    label = { Text(stringResource(R.string.dictionary_word_phrase)) },
                    placeholder = { Text(stringResource(R.string.dictionary_word_example)) },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    supportingText = {
                        Text(error ?: stringResource(R.string.dictionary_word_limit, text.trim().length, MAX_WORD_LENGTH))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text(stringResource(R.string.ui_save)) } },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
            }
        },
    )
}

@Composable
private fun RulesTab() {
    val store = AppGraph.dictionary
    val state by store.state.collectAsStateWithLifecycle()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<PhraseRule?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PhraseRule?>(null) }
    val active = settings.applyPhraseRules
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val list = rememberLazyListState()
    RevealSettingHighlight(list)
    LazyColumn(Modifier.fillMaxWidth(), state = list) {
        item(key = "master") {
            SettingsGroup(
                modifier = Modifier.padding(top = 8.dp),
                footer = if (active) null else stringResource(R.string.dictionary_rules_off_info),
            ) {
                SwitchRow(
                    title = stringResource(R.string.dictionary_rules_use),
                    subtitle = stringResource(R.string.dictionary_rules_info),
                    highlightTitle = "Use speech rules",
                    checked = active,
                    onCheckedChange = { on -> AppGraph.settings.update { it.copy(applyPhraseRules = on) } },
                )
            }
        }
        item(key = "add") {
            SummaryWithAction(rulesSummary(state.rules.size, state.rules.count { it.enabled }, active), stringResource(R.string.dictionary_add_rule)) { adding = true }
        }
        if (state.rules.isEmpty()) {
            item(key = "empty") {
                EmptyState(stringResource(R.string.dictionary_no_rules_yet), stringResource(R.string.dictionary_rules_intro))
            }
        }
        items(state.rules.size, key = { state.rules[it].id }) { index ->
            val rule = state.rules[index]
            val stateLabel = stringResource(ruleStatus(rule.enabled, active))
            val toggleLabel = stringResource(R.string.dictionary_rule_toggle, rule.spoken, rule.written)
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ui_edit)) { editing = rule }
                    .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(rule.written, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.dictionary_rule_spoken, rule.spoken), style = MaterialTheme.typography.bodyMedium, color = muted)
                    Text(
                        stateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (rule.enabled && active) MaterialTheme.colorScheme.primary else muted,
                    )
                }
                // Stays usable while speech rules are off, so a rule can be prepared without losing its choice.
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = { store.setRuleEnabled(rule.id, it) },
                    modifier = Modifier.semantics {
                        contentDescription = toggleLabel
                        stateDescription = stateLabel
                    },
                )
                IconButton(onClick = { deleting = rule }) { Icon(SlimIcons.Trash, stringResource(R.string.dictionary_rule_delete_label, rule.spoken), tint = muted) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }

    if (adding || editing != null) {
        val original = editing
        RuleDialog(
            initial = original,
            onDismiss = { adding = false; editing = null },
            onSave = { spoken, written ->
                if (original == null) store.addRule(spoken, written) else store.editRule(original.id, spoken, written)
            },
            onDelete = original?.let { rule -> { editing = null; deleting = rule } },
        )
    }
    deleting?.let { rule ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.dictionary_rule_delete),
            text = stringResource(R.string.dictionary_rule_delete_info, rule.spoken, rule.written),
            onConfirm = { store.deleteRule(rule.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RuleDialog(initial: PhraseRule?, onDismiss: () -> Unit, onSave: (String, String) -> Boolean, onDelete: (() -> Unit)?) {
    var spoken by rememberSaveable { mutableStateOf(initial?.spoken.orEmpty()) }
    var written by rememberSaveable { mutableStateOf(initial?.written.orEmpty()) }
    var tried by remember { mutableStateOf(false) }
    val spokenMissing = tried && spoken.isBlank()
    val writtenMissing = tried && written.isBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.dictionary_rule_add_title) else stringResource(R.string.dictionary_rule_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    spoken, { spoken = it },
                    label = { Text(stringResource(R.string.dictionary_rule_say)) }, placeholder = { Text("view model") }, singleLine = true,
                    isError = spokenMissing,
                    supportingText = { Text(if (spokenMissing) stringResource(R.string.dictionary_rule_enter_spoken) else stringResource(R.string.dictionary_rule_ignore_case)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    written, { written = it },
                    label = { Text(stringResource(R.string.dictionary_rule_write)) }, placeholder = { Text("ViewModel") }, singleLine = true,
                    isError = writtenMissing,
                    supportingText = { Text(if (writtenMissing) stringResource(R.string.dictionary_rule_enter_written) else stringResource(R.string.dictionary_rule_exact)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                tried = true
                if (spoken.isNotBlank() && written.isNotBlank() && onSave(spoken, written)) onDismiss()
            }) { Text(stringResource(R.string.ui_save)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
            }
        },
    )
}

@Composable
private fun ConfirmDeleteDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } },
    )
}

/** "1 word", "2 rules": English singular and plural. */
internal fun countLabel(n: Int, singular: String, plural: String): String = "$n ${if (n == 1) singular else plural}"

/** Words matching the search (any part, any case), newest first. */
internal fun filterTerms(terms: List<PersonalTerm>, query: String): List<PersonalTerm> {
    val q = query.trim()
    return terms.filter { q.isEmpty() || it.text.contains(q, ignoreCase = true) }.sortedByDescending { it.addedAt }
}

@Composable
internal fun wordsSummary(shown: Int, total: Int, query: String): String {
    val q = query.trim()
    return when {
        q.isEmpty() -> pluralStringResource(R.plurals.dictionary_words, total, total)
        shown == 0 -> stringResource(R.string.dictionary_no_match, q)
        else -> pluralStringResource(R.plurals.dictionary_matches, shown, shown, q)
    }
}

@Composable
internal fun rulesSummary(total: Int, enabled: Int, active: Boolean): String = when {
    total == 0 -> stringResource(R.string.dictionary_no_rules)
    !active -> stringResource(R.string.dictionary_inactive, pluralStringResource(R.plurals.dictionary_rule_count, total, total))
    else -> stringResource(R.string.dictionary_rules_enabled, pluralStringResource(R.plurals.dictionary_rule_count, total, total), enabled)
}

internal fun ruleStatus(enabled: Boolean, active: Boolean): Int = when {
    !enabled -> R.string.languages_off
    active -> R.string.languages_on
    else -> R.string.dictionary_rule_inactive
}

/**
 * Why [text] can't be saved, with the same rules as [DictionaryStore.addTerm] and
 * [DictionaryStore.editTerm]: trimmed, 1 to [MAX_WORD_LENGTH] characters, and no
 * other saved word with exactly this spelling. Null when it can be saved.
 */
internal enum class TermError { MISSING, TOO_LONG, DUPLICATE }

internal fun termError(text: String, terms: List<PersonalTerm>, editingId: Long?): TermError? {
    val clean = text.trim()
    return when {
        clean.isEmpty() -> TermError.MISSING
        clean.length > MAX_WORD_LENGTH -> TermError.TOO_LONG
        terms.any { it.text == clean && it.id != editingId } -> TermError.DUPLICATE
        else -> null
    }
}

/** The longest word or phrase [DictionaryStore] accepts (its own limit is private). */
internal const val MAX_WORD_LENGTH = 48
