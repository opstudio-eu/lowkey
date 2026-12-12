package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.models.label

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.Destination
import com.rheerkens.androidkeyboard.companion.theme.isDark
import com.rheerkens.androidkeyboard.models.ModelCatalog
import com.rheerkens.androidkeyboard.ui.SlimIcons

@Composable
fun ModelsScreen(modifier: Modifier, navigate: (Destination) -> Unit, tryKeyboard: () -> Unit,
    testAnchor: FocusReturnAnchor? = null) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val store = AppGraph.models
    val state by store.state.collectAsStateWithLifecycle()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    var hasMic by remember { mutableStateOf(AppGraph.hasMicPermission(context)) }
    var deniedForever by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val micSettingsAnchor = remember { FocusReturnAnchor() }
    var announceMicSettings by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        hasMic = AppGraph.hasMicPermission(context)
        if (hasMic) { denied = false; deniedForever = false; announceMicSettings = false }
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
        denied = !granted
        deniedForever = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        announceMicSettings = deniedForever
    }
    val focusMicSettings = deniedForever &&
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    // Step 2 offers the recommended model, or follows a download started on the Speech models page,
    // including one that failed, so its error and Retry stay visible.
    val model = state.downloads.keys.firstNotNullOfOrNull { ModelCatalog.byId(it) }
        ?: state.errors.keys.firstNotNullOfOrNull { id -> ModelCatalog.byId(id)?.takeIf { id !in state.installed } }
        ?: ModelCatalog.models.first { it.recommended }
    val installed = model.id in state.installed
    val setup = VoiceSetupProgress(hasMic, state, model)
    val modelReady = setup.modelReady
    val step = setup.step
    val showModelManagement = state.installed.isNotEmpty() || state.downloads.isNotEmpty() || state.errors.isNotEmpty()
    val progress = state.downloads[model.id]
    val colors = MaterialTheme.colorScheme
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(if (step == 3) stringResource(R.string.voice_ready) else stringResource(R.string.voice_setup),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
                modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        }
        item {
            VoiceSetupStep(1, if (hasMic) stringResource(R.string.voice_mic) else stringResource(R.string.voice_allow_mic), hasMic, step == 1,
                if (hasMic) stringResource(R.string.voice_mic_allowed) else null) {
                val micMessage = when {
                    deniedForever -> stringResource(R.string.voice_mic_off_settings)
                    denied -> stringResource(R.string.voice_mic_off_retry)
                    else -> stringResource(R.string.voice_mic_privacy)
                }
                if (focusMicSettings) {
                    // The last denial changes the next action. TalkBack can drop a live-region
                    // update as Android returns focus from its permission window, so focus the
                    // explanation once the app window has settled. Do not speak it twice.
                    FocusReturnAction(micSettingsAnchor, micMessage) { target ->
                        Text(micMessage, target, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    LaunchedEffect(micSettingsAnchor) {
                        if (announceMicSettings) {
                            announceMicSettings = false
                            micSettingsAnchor.restore(accessibilityOnly = true, windowSettleMillis = 1000)
                        }
                    }
                } else {
                    Text(micMessage, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Button(onClick = {
                    if (deniedForever) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)))
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(when { deniedForever -> stringResource(R.string.voice_open_settings); denied -> stringResource(R.string.voice_try_again); else -> stringResource(R.string.voice_allow_mic) })
                }
            }
        }
        item {
            VoiceSetupStep(2, if (modelReady) stringResource(R.string.voice_model) else stringResource(R.string.voice_download_model), modelReady,
                step == 2 || progress != null,
                setup.activeModel?.let { stringResource(R.string.voice_model_active, it.name) }) {
                val size = stringResource(R.string.picker_size_mb, model.sizeMb)
                Text(model.name + if (installed) "" else " \u00b7 $size", fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium)
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.voice_download_progress, (model.installedBytes * progress / 1_000_000).toInt(), size),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = { store.cancelDownload(model.id) }) { Text(stringResource(R.string.voice_cancel)) }
                } else {
                    Text(if (installed) stringResource(R.string.voice_downloaded) else stringResource(R.string.voice_works_offline),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    state.errors[model.id]?.let {
                        Text(stringResource(R.string.voice_download_failed, it.label()),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = colors.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(onClick = {
                        if (installed) store.setActive(model.id) else store.download(model.id)
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(when {
                            installed -> stringResource(R.string.voice_use_model)
                            model.id in state.errors -> stringResource(R.string.voice_download_retry_size, size)
                            else -> stringResource(R.string.voice_download_size, size)
                        })
                    }
                    TextButton(onClick = { navigate(Destination.SPEECH_MODELS) },
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.voice_other_model))
                        Icon(SlimIcons.ChevronRight, null, Modifier.padding(start = 4.dp).size(18.dp))
                    }
                }
            }
        }
        item {
            VoiceLanguage(settings, setup.activeModel ?: model) { AppGraph.settings.update(it) }
        }
        item {
            VoiceSetupStep(3, stringResource(R.string.voice_ready_step), step == 3, step == 3) {
                Text(stringResource(R.string.voice_mic_hint), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                val label = stringResource(R.string.voice_try_keyboard)
                FocusReturnAction(testAnchor, label, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    onClick = tryKeyboard) { target ->
                    Surface(modifier = target.fillMaxWidth(), shape = ButtonDefaults.shape,
                        color = colors.primary, contentColor = colors.onPrimary) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(ButtonDefaults.ContentPadding),
                            contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        if (showModelManagement) {
            item(key = "speech-models") {
                LinkRow(stringResource(R.string.voice_models), listOfNotNull(setup.activeModel?.let { stringResource(R.string.voice_model_active, it.name) },
                    stringResource(R.string.voice_models_on_device, state.installed.size),
                    stringResource(R.string.picker_size_mb, state.usedMb)).joinToString(" \u00b7 ")) { navigate(Destination.SPEECH_MODELS) }
            }
            item { LinkRow(stringResource(R.string.voice_settings), stringResource(R.string.voice_settings_summary)) { navigate(Destination.SETTINGS_VOICE) } }
        } else item {
            Text(stringResource(R.string.voice_typing_without), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 24.dp, bottom = 16.dp))
        }
    }
}

@Composable
private fun VoiceSetupStep(number: Int, title: String, complete: Boolean, current: Boolean,
    status: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(when { complete -> R.string.setup_done; current -> R.string.setup_current; else -> R.string.setup_not_started })
    val stepTitle = stringResource(R.string.voice_setup_step_title, number, title)
    val success = if (colors.isDark) Color(0xFF5CD193) else Color(0xFF1E7A4C)
    Row(Modifier.fillMaxWidth().background(if (current) colors.surfaceContainerLow else Color.Transparent,
        RoundedCornerShape(20.dp)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(28.dp).clearAndSetSemantics {}
            .background(when { complete -> success; current -> colors.primary; else -> colors.surfaceContainer }, CircleShape),
            contentAlignment = Alignment.Center) {
            if (complete) Icon(SlimIcons.Check, null, Modifier.size(16.dp), tint = if (colors.isDark) colors.surface else Color.White)
            else Text(number.toString(), color = if (current) colors.onPrimary else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = if (current || complete) FontWeight.SemiBold else FontWeight.Normal,
                color = if (current || complete) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {
                    heading()
                    contentDescription = stepTitle
                    stateDescription = description
                },
                style = MaterialTheme.typography.titleMedium)
            if (status != null) Text(status, color = success, style = MaterialTheme.typography.bodyMedium)
            if (current) content()
        }
    }
}
