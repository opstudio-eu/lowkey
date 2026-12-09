package com.rheerkens.androidkeyboard.companion.screens

import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.theme.isDark
import com.rheerkens.androidkeyboard.ui.SlimIcons

/** A quiet shared editor; its draft stays with the companion navigation state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardTestSheet(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onClose: () -> Unit,
    onSetupVoice: () -> Unit,
    resizeKeyboard: Boolean = false,
) {
    val compact = LocalConfiguration.current.screenHeightDp < 480
    val colors = MaterialTheme.colorScheme
    if (compact) {
        // A draggable sheet's restored anchor can stay behind the IME after rotation.
        // In a short window, position the simple editor directly in the remaining space.
        Dialog(onDismissRequest = onClose,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                window?.let {
                    WindowCompat.getInsetsController(it, it.decorView).apply {
                        isAppearanceLightStatusBars = false
                        isAppearanceLightNavigationBars = !colors.isDark
                    }
                }
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.matchParentSize().pointerInput(onClose) { detectTapGestures { onClose() } })
                Surface(Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    shape = BottomSheetDefaults.ExpandedShape, color = BottomSheetDefaults.ContainerColor) {
                    KeyboardTestEditor(draft, onDraftChange, onClose, onSetupVoice, resizeKeyboard, compact = true)
                }
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onClose,
            // The modal already applies IME insets. Keep its painted surface below the status
            // bar, not just its contents, so white icons stay over the scrimmed blue header.
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            sheetMaxWidth = 640.dp,
            properties = ModalBottomSheetProperties(
                isAppearanceLightStatusBars = false,
                isAppearanceLightNavigationBars = !colors.isDark,
            ),
        ) {
            KeyboardTestEditor(draft, onDraftChange, onClose, onSetupVoice, resizeKeyboard, compact = false)
        }
    }
}

@Composable
private fun KeyboardTestEditor(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onClose: () -> Unit,
    onSetupVoice: () -> Unit,
    resizeKeyboard: Boolean,
    compact: Boolean,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val testInput = stringResource(R.string.test_input)
    val context = LocalContext.current
    val models by AppGraph.models.state.collectAsStateWithLifecycle()
    var hasMic by remember { mutableStateOf(AppGraph.hasMicPermission(context)) }
    var focused by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { hasMic = AppGraph.hasMicPermission(context); onPauseOrDispose { } }
    val voiceReady = hasMic && models.activeModel?.id?.let { it in models.installed } == true
    val colors = MaterialTheme.colorScheme
    val fieldShape = RoundedCornerShape(18.dp)
    val options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences,
        platformImeOptions = if (resizeKeyboard) PlatformImeOptions(privateImeOptions = "lowkey.resize") else null)
    fun clear() {
        onDraftChange(TextFieldValue())
        focus.requestFocus()
        keyboard?.show()
    }
    if (compact) {
        // In a short IME-resized window a handle and a 56 dp OutlinedTextField can
        // use up all available height. Keep the editor and close action on one row.
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val style = MaterialTheme.typography.bodyLarge.merge(TextStyle(color = colors.onSurface))
            BasicTextField(value = draft, onValueChange = onDraftChange,
                textStyle = style, cursorBrush = SolidColor(colors.primary), maxLines = 2, keyboardOptions = options,
                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = testInput }.testTag("quick_test_input"),
                decorationBox = { input ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        .border(1.dp, if (focused) colors.primary else colors.outlineVariant, fieldShape)
                        .padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (draft.text.isEmpty()) Text(stringResource(R.string.test_placeholder),
                            style = style, color = colors.onSurfaceVariant, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        input()
                    }
                })
            if (draft.text.isNotEmpty()) IconButton(onClick = ::clear) {
                Icon(SlimIcons.Trash, stringResource(R.string.test_clear))
            }
            IconButton(onClick = onClose) { Icon(SlimIcons.Close, stringResource(R.string.test_close)) }
        }
    } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.test_title), modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 26.sp))
            IconButton(onClick = onClose) { Icon(SlimIcons.Close, stringResource(R.string.test_close)) }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 104.dp).background(colors.surfaceContainerLow, fieldShape)
            .border(1.dp, if (focused) colors.primary else colors.outlineVariant, fieldShape)) {
            BasicTextField(value = draft, onValueChange = onDraftChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface, fontSize = 17.sp),
                cursorBrush = SolidColor(colors.primary), keyboardOptions = options, minLines = 2, maxLines = 5,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = testInput }.testTag("quick_test_input"),
                decorationBox = { input ->
                    Box(Modifier.padding(start = 16.dp, end = 56.dp, top = 14.dp, bottom = 44.dp)) {
                        if (draft.text.isEmpty()) Text(stringResource(R.string.test_placeholder), style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant)
                        input()
                    }
                })
            if (draft.text.isNotEmpty()) IconButton(onClick = ::clear, modifier = Modifier.align(Alignment.BottomEnd)) {
                Icon(SlimIcons.Trash, stringResource(R.string.test_clear), tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        if (!voiceReady) TextButton(onClick = onSetupVoice, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(SlimIcons.Mic, null, Modifier.size(20.dp))
                Text(stringResource(R.string.test_voice), Modifier.weight(1f))
                Icon(SlimIcons.ChevronRight, null, Modifier.size(18.dp))
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.requestFocus()
        keyboard?.show()
    }
}
