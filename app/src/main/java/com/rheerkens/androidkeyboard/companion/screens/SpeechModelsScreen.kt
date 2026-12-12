package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.models.label

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import android.os.StatFs
import android.text.format.Formatter
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.models.DeleteResult
import com.rheerkens.androidkeyboard.models.ModelCatalog
import com.rheerkens.androidkeyboard.models.ModelInfo
import com.rheerkens.androidkeyboard.models.ModelStoreState
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Every speech model in one list, grouped by language support. Each row says whether the model is
 * active, downloaded or not yet on the phone, and offers the matching action: use, download (it
 * becomes active when it finishes), cancel, retry or delete. Tapping a name shows its details.
 */
@Composable
fun SpeechModelsScreen(modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by AppGraph.models.state.collectAsStateWithLifecycle()
    // Re-read when models are added or removed and every 5% of a download's progress.
    val downloadSteps = state.downloads.mapValues { (it.value * 20).toInt() }
    val freeSpace = { StatFs(context.filesDir.absolutePath).availableBytes }
    var freeBytes by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.installed, state.usedMb, downloadSteps, state.errors) {
        freeBytes = withContext(Dispatchers.IO) { freeSpace() }
    }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Pair<String, DeleteResult>?>(null) }
    var pendingFocus by remember { mutableStateOf(false) }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            PageSummary(stringResource(R.string.models_storage, state.usedMb,
                freeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: "…"))
        }
        listOf(true to R.string.models_multilingual, false to R.string.models_english).forEach { (multilingual, title) ->
            item(key = "group-$title") { GroupTitle(stringResource(title)) }
            val group = ModelCatalog.models.filter { it.languages.isNotEmpty() == multilingual }
                .sortedByDescending { it.recommended }
            items(group, key = { it.id }) { model ->
                val result = feedback?.takeIf { it.first == model.id }?.second
                ModelRow(model, state, result, focusResult = result != null && pendingFocus,
                    onFocused = { pendingFocus = false },
                    onDelete = { deleting = model.id; feedback = null },
                    clearFeedback = { feedback = null })
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        item {
            Note(stringResource(R.string.models_provenance), Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp))
        }
    }
    deleting?.let { id ->
        val model = ModelCatalog.byId(id)
        if (model == null) { deleting = null; return@let }
        // Keep the text and the consent in sync even if a different download finishes meanwhile.
        val active = rememberSaveable(id) { state.activeId == id }
        AlertDialog(
            onDismissRequest = { if (!removing) deleting = null },
            title = { Text(stringResource(R.string.models_delete_title, model.name)) },
            text = {
                Text(stringResource(if (active) R.string.models_delete_active_space else R.string.models_delete_space,
                    stringResource(R.string.picker_size_mb, model.sizeMb)),
                    modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(enabled = !removing, onClick = {
                    if (removing) return@TextButton
                    removing = true
                    scope.launch {
                        try {
                            val result = AppGraph.speechEngine.deleteWhenIdle(AppGraph.models, id, active)
                            feedback = id to result
                            pendingFocus = result != DeleteResult.InUse
                        } finally {
                            removing = false
                            deleting = null
                        }
                    }
                }) { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !removing, onClick = { deleting = null }) { Text(stringResource(R.string.ui_keep)) } },
        )
    }
}

@Composable
private fun ModelRow(model: ModelInfo, state: ModelStoreState, result: DeleteResult?,
    focusResult: Boolean, onFocused: () -> Unit, onDelete: () -> Unit, clearFeedback: () -> Unit) {
    val store = AppGraph.models
    val colors = MaterialTheme.colorScheme
    val installed = model.id in state.installed
    val active = installed && model.id == state.activeId
    val progress = state.downloads[model.id]
    val error = state.errors[model.id]
    val size = stringResource(R.string.picker_size_mb, model.sizeMb)
    val nameFocus = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    val context = LocalContext.current
    val focusWithTalkBack = result != null && result != DeleteResult.InUse &&
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    val resultAnchor = remember { FocusReturnAnchor() }.takeIf { focusWithTalkBack }
    LaunchedEffect(result, installed, progress != null, focusResult) {
        if (result == null) return@LaunchedEffect
        if (progress != null || (result == DeleteResult.Deleted && installed && model.id in store.state.value.installed)) {
            clearFeedback()
            return@LaunchedEffect
        }
        if (!focusResult) return@LaunchedEffect
        if (resultAnchor != null) {
            resultAnchor.restore(accessibilityOnly = true)
        } else if (inputMode.inputMode == InputMode.Keyboard) {
            withFrameNanos { }
            nameFocus.requestFocus()
        }
        onFocused()
    }
    var details by rememberSaveable(model.id) { mutableStateOf(false) }
    val cancelDownload = stringResource(R.string.languages_cancel_download, model.name)
    val useModel = stringResource(R.string.languages_use, model.name)
    val detailsState = stringResource(if (details) R.string.ui_expanded else R.string.ui_collapsed)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Only the name toggles details, so each action button keeps its own accessible label.
            Column(Modifier.weight(1f).heightIn(min = 64.dp).focusRequester(nameFocus)
                .clickable(role = Role.Button, onClickLabel = stringResource(if (details) R.string.models_hide_details else R.string.models_show_details)) { details = !details }
                .semantics { stateDescription = detailsState }
                .padding(start = 20.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.Center) {
                Text(model.name, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
                Text(when {
                    active -> stringResource(R.string.models_active) + " · " + size
                    installed -> stringResource(R.string.models_installed) + " · " + size
                    progress != null -> stringResource(R.string.models_progress, (progress * 100).toInt(), size)
                    else -> stringResource(R.string.models_not_downloaded) + " · " + size
                } + if (model.recommended) " · " + stringResource(R.string.models_recommended) else "",
                    color = if (active) colors.primary else colors.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.Medium else null,
                    style = MaterialTheme.typography.bodySmall)
            }
            when {
                progress != null -> TextButton(onClick = { store.cancelDownload(model.id) }) {
                    Text(stringResource(R.string.ui_cancel), Modifier.clearAndSetSemantics { contentDescription = cancelDownload })
                }
                installed -> {
                    if (active) Icon(SlimIcons.Check, null, Modifier.padding(horizontal = 8.dp).size(22.dp), tint = colors.primary)
                    else FilledTonalButton(onClick = { clearFeedback(); store.setActive(model.id) }) {
                        Text(stringResource(R.string.ui_use), Modifier.clearAndSetSemantics { contentDescription = useModel })
                    }
                    IconButton(onClick = onDelete, Modifier.offset(x = 8.dp)) {
                        Icon(SlimIcons.Trash, stringResource(R.string.models_delete, model.name), tint = colors.onSurfaceVariant)
                    }
                }
                else -> OutlinedButton(onClick = { clearFeedback(); store.download(model.id) },
                    contentPadding = PaddingValues(horizontal = 16.dp)) {
                    Icon(SlimIcons.Download, null, Modifier.size(18.dp).padding(end = 4.dp))
                    val action = stringResource(if (error != null) R.string.ui_retry else R.string.ui_download)
                    val actionLabel = stringResource(if (error != null) R.string.models_retry else R.string.models_download, model.name, size)
                    Text(action, Modifier.clearAndSetSemantics { contentDescription = actionLabel })
                }
            }
        }
        if (result != null) {
            // Show the reason immediately. Announce retry only after recording has ended.
            val busy = if (result == DeleteResult.InUse) {
                val recording by AppGraph.speechEngine.sessionActive.collectAsStateWithLifecycle(initialValue = true)
                recording
            } else false
            val message = when (result) {
                DeleteResult.Deleted, DeleteResult.NotInstalled -> stringResource(R.string.models_deleted, model.name)
                DeleteResult.ActiveModelProtected -> stringResource(R.string.models_protected, model.name)
                DeleteResult.InUse -> stringResource(if (busy) R.string.models_delete_in_use else R.string.models_delete_retry)
                DeleteResult.Failed -> stringResource(R.string.models_delete_failed, model.name)
            }
            val success = result == DeleteResult.Deleted || result == DeleteResult.NotInstalled
            val live = if (resultAnchor == null && !busy)
                Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
            FocusReturnAction(resultAnchor, message, Modifier.fillMaxWidth().then(live)) { target ->
                Text(message, target.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                    color = if (success) colors.onSurfaceVariant else colors.error, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (progress != null) LinearProgressIndicator(progress = { progress },
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
        if (error != null && progress == null) Text(stringResource(R.string.voice_download_failed, error.label()),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            color = colors.error, style = MaterialTheme.typography.bodySmall)
        if (details) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val intro = when (model.id) {
                "whisper-distil-large-v3.5" -> stringResource(R.string.models_distil_detail)
                "whisper-turbo" -> stringResource(R.string.models_turbo_detail)
                else -> null
            }
            val detail = stringResource(if (model.languages.isEmpty()) R.string.models_english_detail else R.string.models_multilingual_detail)
            Text(listOfNotNull(intro, detail).joinToString(" "), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.models_source, stringResource(if (model.languages.isEmpty()) R.string.models_english else R.string.models_multilingual), model.source, model.license),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (active) Text(stringResource(R.string.models_active_info),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
