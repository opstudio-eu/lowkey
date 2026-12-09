package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.ai.AiConnection
import com.rheerkens.androidkeyboard.ai.AiService
import com.rheerkens.androidkeyboard.ai.ImageModel
import com.rheerkens.androidkeyboard.ai.ImageQuality
import com.rheerkens.androidkeyboard.ai.Secret
import com.rheerkens.androidkeyboard.ai.gallerySupported
import com.rheerkens.androidkeyboard.settings.Settings

/**
 * Settings › Experimental: features still being tried out. For now, AI on the keyboard (✨),
 * with OpenAI or the user's own OpenAI-compatible server, which creates images; later actions (such
 * as cleaning up text) share the same connection.
 */
@Composable
fun ExperimentalScreen(modifier: Modifier) {
    val s by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val saved by AppGraph.secrets.saved.collectAsStateWithLifecycle()
    val refused by AppGraph.secrets.refused.collectAsStateWithLifecycle()
    val update: ((Settings) -> Settings) -> Unit = { AppGraph.settings.update(it) }
    val serviceLabels = AiService.entries.associateWith {
        if (it == AiService.OPENAI) it.label else stringResource(R.string.experimental_server_own)
    }
    val serviceDetails = AiService.entries.associateWith {
        stringResource(if (it == AiService.OPENAI) R.string.experimental_provider_openai else R.string.experimental_provider_server)
    }
    val modelDetails = ImageModel.entries.associate { model ->
        val fast = model == ImageModel.FLARE
        val speed = stringResource(if (fast) R.string.experimental_images_quick else R.string.experimental_images_detailed)
        val description = stringResource(if (fast) R.string.experimental_images_quick_help else R.string.experimental_images_detailed_help)
        model.id to "$speed · $description"
    }
    val qualityLabels = ImageQuality.entries.associateWith {
        stringResource(when (it) {
            ImageQuality.LOW -> R.string.experimental_quality_fast
            ImageQuality.MEDIUM -> R.string.experimental_quality_balanced
            ImageQuality.HIGH -> R.string.experimental_quality_best
        })
    }
    val qualityDetails = ImageQuality.entries.associateWith {
        val detail = stringResource(when (it) {
            ImageQuality.LOW -> R.string.experimental_quality_fast_help
            ImageQuality.MEDIUM -> R.string.experimental_quality_balanced_help
            ImageQuality.HIGH -> R.string.experimental_quality_best_help
        })
        if (s.aiService == AiService.OPENAI) stringResource(R.string.experimental_quality_cost, detail, it.cost.substringAfter(' ')) else detail
    }
    // A search result for a row below the fold scrolls it into view.
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    RevealSettingHighlight(list)
    LazyColumn(modifier.fillMaxWidth(), state = list) {
        item { PageSummary(stringResource(R.string.experimental_intro)) }
        item {
            SettingsGroup(stringResource(R.string.experimental_keyboard)) {
                val keyAdvice = stringResource(R.string.experimental_key_advice)
                SwitchRow(
                    stringResource(R.string.experimental_keyboard), s.aiKeyboard, { v -> update { it.copy(aiKeyboard = v) } },
                    subtitle = stringResource(R.string.experimental_keyboard_detail),
                    highlightTitle = "AI on the keyboard",
                )
                if (s.aiKeyboard) {
                    ChoiceDialogRow(
                        stringResource(R.string.experimental_service), AiService.entries, s.aiService, serviceLabels::getValue,
                        { v -> update { it.copy(aiService = v) } },
                        detail = serviceDetails::getValue, highlightTitle = "AI service",
                    )
                    when (s.aiService) {
                        AiService.OPENAI -> SecretRow(
                            stringResource(R.string.experimental_key_title), Secret.OPENAI_API_KEY, saved[Secret.OPENAI_API_KEY],
                            refused = AppGraph.secrets.isRefused(Secret.OPENAI_API_KEY, saved, refused),
                            help = stringResource(R.string.experimental_key_charge),
                            required = true, field = stringResource(R.string.experimental_key),
                            replacement = stringResource(R.string.experimental_new_key), placeholder = "sk-…",
                            link = stringResource(R.string.experimental_key_create) to "https://platform.openai.com/api-keys",
                            looksWrong = { if (it.startsWith("sk-")) null else keyAdvice }, highlightTitle = "OpenAI API key",
                        )
                        AiService.OWN_SERVER -> {
                            ServerAddressRow(s.aiServerUrl) { v -> update { it.copy(aiServerUrl = v) } }
                            SecretRow(
                                stringResource(R.string.experimental_token_title), Secret.SERVER_TOKEN, saved[Secret.SERVER_TOKEN],
                                refused = AppGraph.secrets.isRefused(Secret.SERVER_TOKEN, saved, refused),
                                help = stringResource(R.string.experimental_token_help),
                                required = false, field = stringResource(R.string.experimental_token),
                                replacement = stringResource(R.string.experimental_new_token), highlightTitle = "Access token",
                            )
                        }
                    }
                }
            }
        }
        if (s.aiKeyboard) item {
            SettingsGroup(stringResource(R.string.experimental_create_image), footer = stringResource(R.string.experimental_options_help)) {
                when (s.aiService) {
                    AiService.OPENAI -> {
                        val models = (ImageModel.entries.map { it.id } + s.imageModel).distinct()
                        ChoiceDialogRow(
                            stringResource(R.string.experimental_image_model), models, s.imageModel,
                            { id -> ImageModel.entries.firstOrNull { it.id == id }?.label ?: id },
                            { v -> update { it.copy(imageModel = v) } },
                            detail = modelDetails::get, highlightTitle = "Image model",
                        )
                    }
                    AiService.OWN_SERVER -> {
                        TextSettingRow(
                            stringResource(R.string.experimental_server_model),
                            s.imageServerModel.ifBlank { stringResource(R.string.experimental_server_default) }, initial = s.imageServerModel,
                            placeholder = stringResource(R.string.experimental_model_placeholder),
                            help = stringResource(R.string.experimental_model_help), highlightTitle = "Server model",
                        ) { v -> update { it.copy(imageServerModel = v) } }
                        TextSettingRow(
                            stringResource(R.string.experimental_text_model),
                            s.promptServerModel.ifBlank { stringResource(R.string.experimental_server_default) }, initial = s.promptServerModel,
                            placeholder = stringResource(R.string.experimental_model_placeholder),
                            help = stringResource(R.string.experimental_text_model_help), highlightTitle = "Text model",
                        ) { v -> update { it.copy(promptServerModel = v) } }
                    }
                }
                ChoiceDialogRow(
                    stringResource(R.string.experimental_quality), ImageQuality.entries, s.imageQuality, qualityLabels::getValue,
                    { v -> update { it.copy(imageQuality = v) } },
                    detail = qualityDetails::getValue, highlightTitle = "Image quality",
                )
                SwitchRow(
                    stringResource(R.string.experimental_gallery), s.saveImagesToGallery && gallerySupported,
                    { v -> update { it.copy(saveImagesToGallery = v) } },
                    subtitle = stringResource(if (gallerySupported) R.string.experimental_gallery_detail else R.string.experimental_gallery_version),
                    enabled = gallerySupported, highlightTitle = "Save to Gallery",
                )
            }
        }
        if (s.aiKeyboard) item {
            SettingsGroup(stringResource(R.string.experimental_sent)) {
                GroupText(stringResource(R.string.experimental_sent_detail))
                if (s.aiService == AiService.OWN_SERVER) GroupText(stringResource(R.string.experimental_api_detail))
            }
        }
        item { Spacer(Modifier.padding(12.dp)) }
    }
}

/** A key or token: shows whether one is saved (and its last four characters), and edits it in a dialog. */
@Composable
private fun SecretRow(
    title: String, secret: Secret, hint: String?, help: String, required: Boolean,
    /** Whether the selected AI service refused the saved value. */
    refused: Boolean = false,
    /** The field's own short label (the dialog's title already names it), and its placeholder. */
    field: String, replacement: String, placeholder: String? = null,
    /** A link above [help]: its words and where it leads (where to get the key). */
    link: Pair<String, String>? = null,
    /** An advisory for a value that looks unusual; Save still works, and the link stays. */
    looksWrong: (String) -> String? = { null },
    highlightTitle: String,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // "ends in …a1B2", kept on one line, so the last characters don't read as a word.
    val ends = hint?.let { "…\u2060" + it.removePrefix("…") }
    val state = when {
        ends == null -> stringResource(if (required) R.string.experimental_not_set else R.string.experimental_none)
        refused -> stringResource(R.string.experimental_refused_suffix, ends)
        else -> stringResource(R.string.experimental_saved_suffix, ends)
    }
    ValueRow(title, state, warn = (hint == null && required) || refused, highlightTitle) { open = true }
    if (open) {
        var text by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        // Remove takes a second tap: the dialog is usually opened to replace a key, not to lose it.
        var confirmRemove by remember { mutableStateOf(false) }
        val hasSpaces = stringResource(R.string.experimental_credential_space)
        val storeFailed = stringResource(R.string.experimental_credential_store)
        ExperimentalInputDialog(
            onDismissRequest = { open = false },
            title = title,
            text = {
                Column {
                    if (refused && ends != null) {
                        Text(stringResource(R.string.experimental_credential_refused, ends),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    val advisory = text.trim().takeIf { it.isNotEmpty() }?.let(looksWrong)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; error = null },
                        label = { Text(if (hint == null) field else replacement) },
                        placeholder = placeholder?.let { { Text(it) } },
                        singleLine = true,
                        // Red only for what stops Save; an unusual-looking key is just advised on.
                        isError = error != null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        // Keys are pasted, not typed. The clipboard is read only on this tap.
                        trailingIcon = {
                            TextButton(onClick = { clipboard.getText()?.text?.trim()?.let { text = it; error = null } }) {
                                Text(stringResource(R.string.tools_paste))
                            }
                        },
                        supportingText = {
                            Column {
                                if (error != null) Text(error!!)
                                else if (advisory != null) Text(advisory, color = MaterialTheme.colorScheme.tertiary)
                                if (link != null) Text(modifier = Modifier.padding(top = 4.dp), text = androidx.compose.ui.text.buildAnnotatedString {
                                    withLink(androidx.compose.ui.text.LinkAnnotation.Url(link.second,
                                        androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(
                                            color = MaterialTheme.colorScheme.primary,
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)))) { append(link.first) }
                                })
                                Text(help)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().focusOnOpen(),
                    )
                }
            },
            confirmButton = {
                // Nothing to save until something is pasted or typed.
                TextButton(enabled = text.isNotBlank(), onClick = {
                    when {
                        text.isBlank() -> Unit
                        text.trim().any { it.isWhitespace() } -> error = hasSpaces
                        !AppGraph.secrets.set(secret, text) -> error = storeFailed
                        else -> open = false
                    }
                }) { Text(stringResource(R.string.ui_save)) }
            },
            dismissButton = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hint != null) TextButton(onClick = {
                        if (confirmRemove) { AppGraph.secrets.set(secret, null); open = false } else confirmRemove = true
                    }) {
                        Text(stringResource(if (confirmRemove) R.string.experimental_confirm_remove else R.string.languages_remove),
                            color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.ui_cancel)) }
                }
            },
        )
    }
}

/** The own server's address, checked as it is saved. */
@Composable
private fun ServerAddressRow(url: String, onSave: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.experimental_address_title)
    ValueRow(title, url.ifBlank { stringResource(R.string.experimental_not_set) }, warn = url.isBlank(), highlightTitle = "Server address") { open = true }
    if (open) {
        var text by rememberSaveable { mutableStateOf(url) }
        var error by remember { mutableStateOf<String?>(null) }
        val strings = LocalResources.current
        ExperimentalInputDialog(
            onDismissRequest = { open = false },
            title = title,
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    label = { Text(stringResource(R.string.experimental_address_label)) },
                    placeholder = { Text("https://ai.example.net") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
                    ),
                    supportingText = {
                        Text(error ?: stringResource(R.string.experimental_address_help))
                    },
                    modifier = Modifier.fillMaxWidth().focusOnOpen(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val problem = AiConnection.apiBase(AiService.OWN_SERVER, text, allowLocalHttp = BuildConfig.DEBUG).problem
                    if (problem != null && text.isNotBlank()) error = strings.getString(problem.resource)
                    else { onSave(text.trim()); open = false }
                }) { Text(stringResource(R.string.ui_save)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ui_cancel)) } },
        )
    }
}

/** A short free-text setting edited in a dialog. */
@Composable
private fun TextSettingRow(title: String, value: String, initial: String, placeholder: String, help: String, highlightTitle: String, onSave: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ValueRow(title, value, warn = false, highlightTitle) { open = true }
    if (open) {
        var text by rememberSaveable { mutableStateOf(initial) }
        ExperimentalInputDialog(
            onDismissRequest = { open = false },
            title = title,
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(100) },
                    label = { Text(title) },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    supportingText = { Text(help) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = { TextButton(onClick = { onSave(text.trim()); open = false }) { Text(stringResource(R.string.ui_save)) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ui_cancel)) } },
        )
    }
}

/** Keep the form and its actions reachable with both the IME and the largest text size on. */
@Composable
private fun ExperimentalInputDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.matchParentSize().pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } })
            Surface(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().semantics { paneTitle = title },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    text()
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                    ) {
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}

/** A row with a value under its title that opens an editor; [warn] marks something still missing. */
@Composable
private fun ValueRow(title: String, value: String, warn: Boolean, highlightTitle: String, onClick: () -> Unit) {
    val changeLabel = stringResource(R.string.ui_change)
    Column(
        settingHighlight(highlightTitle, onEdit = onClick)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClickLabel = changeLabel, onClick = onClick)
            .semantics { stateDescription = value }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            value, style = MaterialTheme.typography.bodyMedium,
            // Something to do (not set, refused) is advised in the same amber as the keyboard; red is for errors only.
            color = if (warn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        )
    }
}

/** The dialog's field takes focus as it opens, so the keyboard is up for pasting a key or address. */
@Composable
private fun Modifier.focusOnOpen(): Modifier {
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(requester) {
        androidx.compose.runtime.withFrameNanos {}
        runCatching { requester.requestFocus() }
    }
    return focusRequester(requester)
}
