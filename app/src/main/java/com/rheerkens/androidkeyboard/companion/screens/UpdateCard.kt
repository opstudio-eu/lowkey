package com.rheerkens.androidkeyboard.companion.screens

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.app.ActivityCompat
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.updates.UpdateFailure
import com.rheerkens.androidkeyboard.updates.AvailableUpdate
import com.rheerkens.androidkeyboard.updates.UpdateState
import com.rheerkens.androidkeyboard.updates.UpdateStatus
import com.rheerkens.androidkeyboard.updates.Updates
import com.rheerkens.androidkeyboard.updates.acceptsReleaseUpdates
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Home: shown only while a newer release is known. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    if (!acceptsReleaseUpdates(BuildConfig.APPLICATION_ID)) return
    val state by AppGraph.updates.state.collectAsStateWithLifecycle()
    if (state.update == null) return
    SlimCard(modifier) { UpdateActions(state) }
}

/**
 * About & updates, under the app's name and version: the current state, the update itself, and
 * the automatic-check switch.
 */
@Composable
fun UpdatesSection() {
    if (!acceptsReleaseUpdates(BuildConfig.APPLICATION_ID)) {
        SettingsGroup(stringResource(R.string.updates_title)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.updates_preview), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.updates_preview_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val state by AppGraph.updates.state.collectAsStateWithLifecycle()
    var canNotify by remember { mutableStateOf(Updates.canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = Updates.canNotify(context)
        onPauseOrDispose { }
    }
    val activity = LocalActivity.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var needsSettings by rememberSaveable { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted && Updates.canNotify(context)
        denied = !canNotify
        // The permission result must never take the user out of Lowkey.
        needsSettings = !canNotify && activity != null && Build.VERSION.SDK_INT >= 33 &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
    }
    val checking = state.status is UpdateStatus.Checking
    val canCheck = !state.busy && state.status !is UpdateStatus.Installing &&
        state.status !is UpdateStatus.AwaitingConfirmation
    fun check() { scope.launch { AppGraph.updates.check(userStarted = true) } }

    Column {
        Text(
            statusLine(state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (state.update != null) {
            // The update itself is the main action; checking again stays quiet.
            SlimCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { UpdateActions(state) }
            TextButton(
                onClick = ::check, enabled = canCheck && !checking,
                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
            ) { Text(if (checking) stringResource(R.string.updates_checking) else stringResource(R.string.updates_check_again)) }
        } else {
            MainAction(if (checking) stringResource(R.string.updates_checking) else stringResource(R.string.updates_check), ::check, enabled = canCheck && !checking)
            if (state.status is UpdateStatus.Failed) {
                ErrorNotice(updateFailureMessage((state.status as UpdateStatus.Failed).reason),
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        SettingsGroup(stringResource(R.string.updates_title)) {
            SwitchRow(
                stringResource(R.string.updates_auto), settings.checkForUpdates,
                { v -> AppGraph.settings.update { it.copy(checkForUpdates = v) } },
                subtitle = stringResource(R.string.updates_auto_note),
                highlightTitle = "Check for updates automatically",
            )
            if (settings.checkForUpdates && !canNotify && Build.VERSION.SDK_INT >= 33) {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    val explanation = when {
                        needsSettings -> R.string.updates_notifications_settings
                        denied -> R.string.updates_notifications_retry
                        else -> R.string.updates_notifications_off
                    }
                    Note(stringResource(explanation), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    TextButton(
                        onClick = {
                            if (needsSettings) {
                                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            } else notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(if (needsSettings) R.string.voice_open_settings else R.string.updates_allow)) }
                }
            }
        }
    }
}

@Composable
private fun statusLine(state: UpdateState): String {
    val locale = LocalResources.current.configuration.locales[0]
    val checked = state.lastCheckedAt?.let {
        val now = System.currentTimeMillis()
        if (now - it in 0 until DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.updates_checked_now)
        else stringResource(R.string.updates_checked_at, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(it)))
    }
    val status = when (val s = state.status) {
        UpdateStatus.Checking -> stringResource(R.string.updates_checking)
        UpdateStatus.UpToDate -> stringResource(R.string.updates_latest)
        is UpdateStatus.Failed -> if (s.update == null) stringResource(R.string.updates_check_failed)
            else stringResource(R.string.updates_available, s.update.versionName)
        UpdateStatus.Idle -> stringResource(if (state.lastCheckedAt == null) R.string.updates_not_checked else R.string.updates_latest)
        else -> state.update?.let { stringResource(R.string.updates_available, it.versionName) }
    }
    return listOfNotNull(status, checked).joinToString(" · ")
}

@Composable
private fun updateFailureMessage(reason: UpdateFailure): String = when (reason) {
    UpdateFailure.InvalidFeed -> stringResource(R.string.updates_error_invalid)
    UpdateFailure.Check -> stringResource(R.string.updates_error_check)
    UpdateFailure.Checksum -> stringResource(R.string.updates_error_checksum)
    is UpdateFailure.DownloadSpace -> stringResource(R.string.updates_error_download_space, reason.neededMb)
    UpdateFailure.Download -> stringResource(R.string.updates_error_download)
    UpdateFailure.InstallerUnavailable -> stringResource(R.string.updates_error_no_installer)
    UpdateFailure.InstallSpace -> stringResource(R.string.updates_error_install_space)
    UpdateFailure.Mismatch -> stringResource(R.string.updates_error_mismatch)
    UpdateFailure.Blocked -> stringResource(R.string.updates_error_blocked)
    UpdateFailure.Install -> stringResource(R.string.updates_error_install)
}

/** Title, progress, and buttons for a known newer release. */
@Composable
private fun UpdateActions(state: UpdateState) {
    val update: AvailableUpdate = state.update ?: return
    val working by AppGraph.updates.working.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    var canInstall by remember { mutableStateOf(Updates.canInstall(context)) }
    LifecycleResumeEffect(Unit) {
        canInstall = Updates.canInstall(context)
        onPauseOrDispose { }
    }
    // Android asks once whether Lowkey may install apps; continue the update when it's allowed.
    val allowInstalls = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        canInstall = Updates.canInstall(context)
        if (canInstall) AppGraph.updates.startUpdate()
    }
    fun update() {
        if (Updates.canInstall(context)) {
            AppGraph.updates.startUpdate()
        } else {
            allowInstalls.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
        }
    }
    fun confirm() {
        // Android's confirmation screen for the waiting install; start over if it's gone.
        if (!Updates.openConfirmation(context)) update()
    }

    val status = state.status
    val title = when (status) {
        is UpdateStatus.Downloading -> stringResource(R.string.updates_downloading, update.versionName)
        is UpdateStatus.Installing -> stringResource(R.string.updates_installing, update.versionName)
        is UpdateStatus.AwaitingConfirmation -> stringResource(R.string.updates_ready, update.versionName)
        else -> stringResource(R.string.updates_available, update.versionName)
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(4.dp))
    when (status) {
        is UpdateStatus.Downloading -> {
            LinearProgressIndicator(
                progress = { (status.bytes.toFloat() / update.sizeBytes).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
            Text(
                stringResource(R.string.updates_progress, status.bytes / MB, update.sizeBytes / MB),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is UpdateStatus.Installing -> Text(
            stringResource(R.string.updates_installing_note),
            style = MaterialTheme.typography.bodySmall,
        )
        is UpdateStatus.AwaitingConfirmation -> Text(
            stringResource(R.string.updates_ready_note),
            style = MaterialTheme.typography.bodySmall,
        )
        is UpdateStatus.Failed -> ErrorNotice(updateFailureMessage(status.reason),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        else -> Text(
            stringResource(R.string.updates_download_note, update.sizeBytes / MB) +
                if (canInstall) "" else " " + stringResource(R.string.updates_install_access_note),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (status) {
            is UpdateStatus.Downloading -> OutlinedButton(onClick = { AppGraph.updates.cancelDownload() }) { Text(stringResource(R.string.ui_cancel)) }
            // Disabled while the APK is still being handed to the installer, when a retry is ignored.
            is UpdateStatus.Installing -> OutlinedButton(onClick = ::update, enabled = !working) { Text(stringResource(R.string.updates_install_again)) }
            is UpdateStatus.AwaitingConfirmation -> Button(onClick = ::confirm) { Text(stringResource(R.string.updates_install)) }
            is UpdateStatus.Failed -> Button(onClick = ::update) { Text(stringResource(R.string.ui_retry)) }
            else -> Button(onClick = ::update) { Text(stringResource(R.string.updates_action)) }
        }
        TextButton(onClick = { uri.openUri(update.releasePage) }) { Text(stringResource(R.string.updates_changes)) }
    }
}

/** Decimal megabytes, as Android's storage settings and GitHub show sizes. */
private const val MB = 1_000_000L
