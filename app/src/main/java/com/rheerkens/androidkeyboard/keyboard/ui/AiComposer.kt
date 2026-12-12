package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.rheerkens.androidkeyboard.ai.actionResource
import com.rheerkens.androidkeyboard.ai.chipResource
import com.rheerkens.androidkeyboard.ai.labelResource
import com.rheerkens.androidkeyboard.ai.rowResource
import com.rheerkens.androidkeyboard.ai.speedResource
import com.rheerkens.androidkeyboard.ai.valueResource
import com.rheerkens.androidkeyboard.R

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions as TextKeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.ai.AiAction
import com.rheerkens.androidkeyboard.ai.AiComposerLink
import com.rheerkens.androidkeyboard.ai.AiService
import com.rheerkens.androidkeyboard.ai.AiSetup
import com.rheerkens.androidkeyboard.ai.AiTask
import com.rheerkens.androidkeyboard.ai.ImageApi
import com.rheerkens.androidkeyboard.ai.ImageModel
import com.rheerkens.androidkeyboard.ai.ImageQuality
import com.rheerkens.androidkeyboard.ai.PromptApi
import com.rheerkens.androidkeyboard.ai.TextApi
import com.rheerkens.androidkeyboard.clipboard.ClipEntry
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The keyboard's AI: the prompt window sits just above the keyboard, over the app, which doesn't move
 * (a real text box, typed into like any app's, with the defaults chip and Create). A card above the
 * strip offers a finished image; the app moves up above that card, so its text box stays in view.
 */

/** Controls with nothing to do yet (Create before anything is typed). */
internal const val DIMMED_ALPHA = 0.45f

/** The prompt's words while Improve rewrites them: faded, yet above 4.5:1 contrast. */
private const val IMPROVING_ALPHA = 0.7f

/** Between the keyboard's top and the card above it. */
private val CARD_GAP = 4.dp

/**
 * Shown just above the keyboard (an [AbovePopup] anchored to the keyboard's top): a finished image or a
 * failure, if any. Its height goes to [KeyboardActions.onAiOverlayHeight], so the app moves up above it
 * instead of being covered.
 */
@Composable
internal fun AiOverlay(ai: AiUi, widthDp: Float, viewportHeightDp: Float, actions: KeyboardActions) {
    val width = (widthDp - 12f).coerceAtLeast(200f).dp
    // The room above the keyboard (its top on the screen: the keyboard's own window is only as tall
    // as the keys), so nothing grows off the screen in landscape or with a floating keyboard near the top.
    var above by remember { mutableStateOf(viewportHeightDp.dp) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val gap = with(density) { CARD_GAP.roundToPx() }
    val report = remember(actions, gap) { { height: Int -> actions.onAiOverlayHeight(if (height > 0) height + gap else 0) } }
    val showing = when {
        ai.ready != null -> 1
        ai.failure != null -> 2
        else -> 0
    }
    DisposableEffect(showing) {
        if (showing == 0) report(0)
        onDispose { report(0) }
    }
    Box(Modifier.fillMaxWidth().height(0.dp).onGloballyPositioned { coordinates ->
        above = with(density) { coordinates.positionOnScreen().y.toDp() }
    }) {
        val maxHeight = (above - 16.dp).coerceIn(96.dp, 420.dp)
        when (showing) {
            // Keyed by the card's image or failure: a newer one starts a fresh card, so a press still held
            // on the old one can't act on it.
            1 -> ai.ready?.let { ready ->
                androidx.compose.runtime.key(ready.entry.key) { AbovePopup(gap = CARD_GAP) { AiReadyCard(ready, width, maxHeight, actions, report) } }
            }
            2 -> ai.failure?.let { failure ->
                androidx.compose.runtime.key(failure.id) { AbovePopup(gap = CARD_GAP) { AiFailureCard(failure, width, actions, report) } }
            }
        }
    }
}

/** What the prompt window's controls do ([com.rheerkens.androidkeyboard.ai.AiPromptActivity]). */
internal interface AiComposerActions {
    /** Create (or Enter): the image starts in the background and the window closes. */
    fun onSubmit()
    /** ✕, Back or a tap outside: the window closes; its words come back next time. */
    fun onClose()
    fun onStop(id: Long)
    /** The defaults chip: shows (or hides) the service, model and quality under the prompt. */
    fun onToggleOptions()
    /** The AI settings page (key, server address, token); with [setting], that row's editor opens. */
    fun onOpenSettings(setting: String?)
    /** The service, model or quality picked under the chip, remembered for the next images. */
    fun onSelectService(service: AiService)
    fun onSelectModel(id: String)
    fun onSelectQuality(quality: ImageQuality)
    /** The picture button under the box: shows (or hides) the tray of recent images and Photos. */
    fun onToggleTray()
    /** Photos in the tray: the system's photo picker. */
    fun onPickPhotos()
    /** Android asks before each one-frame capture. The user reviews it before attaching it. */
    fun onTakeScreenshot()
    /** A recent image in the tray, added to the prompt. */
    fun onAddRecent(entry: ClipEntry)
    /** ✕ on an added picture: it isn't sent. */
    fun onRemoveImage(id: Long)
    /** Improve: the AI rewrites the prompt; again while it works stops it. */
    fun onImprove()
    /** Undo after Improve: the words from before. */
    fun onUndoImprove()
    /** The action chip: shows (or hides) the list of what the window can do. */
    fun onToggleActions()
    /** An action from the chip's list: create an image, read text, rewrite. */
    fun onSelectAction(action: AiAction)
    /** Stop while Read text or Rewrite waits for its answer. */
    fun onStopText()
    /** A ready-made instruction under Rewrite's text ("More formal"): it goes in the box and runs. */
    fun onPreset(instruction: String)
    /** Insert (Read text) or Replace (Rewrite): the answer goes into the app's field and the window closes. */
    fun onUseResult()
    fun onCopyResult()
    /** ✕ on the answer: back to the field's own text (Rewrite) or the pictures (Read text). */
    fun onDiscardResult()
}

/** Rewrite's ready-made instructions: the chip's label, and what it asks for. */
private val REWRITE_PRESETS = listOf(
    R.string.ai_fix to R.string.ai_fix_prompt,
    R.string.ai_formal to R.string.ai_formal_prompt,
    R.string.ai_friendly to R.string.ai_friendly_prompt,
    R.string.ai_shorter to R.string.ai_shorter_prompt,
)

/**
 * The prompt window's card, just above the keyboard: images being made (each with Stop), the prompt,
 * then the defaults chip, ✕ and Create; the chip's choices open below them. The prompt is a real text
 * field with the focus, so the keyboard, its mic and other voice tools type into it.
 */
@Composable
internal fun AiPromptCard(
    ai: AiUi,
    prompt: TextFieldValue,
    onPromptChange: (TextFieldValue) -> Unit,
    focus: FocusRequester,
    clock: () -> Long,
    actions: AiComposerActions,
    modifier: Modifier = Modifier,
) {
    val c = LocalKeyboardColors.current
    Column(
        modifier.shadow(8.dp, RoundedCornerShape(16.dp))
            .background(c.background, RoundedCornerShape(16.dp))
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
    ) {
        // The header, a quieter tier than the tools: the defaults chip, and ✕. With the chip's choices
        // open (just under it), the AI settings and Done take ✕'s place.
        Row(verticalAlignment = Alignment.CenterVertically) {
            // What the window does, then its defaults: that chip takes what room is left, and shortens its
            // label only when that runs out.
            ActionChip(ai, actions, Modifier.offset(x = (-4).dp))
            Box(Modifier.weight(1f)) { ModelChip(ai, actions) }
            if (ai.optionsOpen) {
                CardIcon(SlimIcons.Gear, stringResource(R.string.ai_ui_settings), header = true) { actions.onOpenSettings(null) }
                HeaderPill(stringResource(R.string.ui_done), stringResource(R.string.ai_ui_done_options), actions::onToggleOptions)
            } else {
                // Its 48 dp target reaches into the card's margin, so the circle lines up with the box's edge.
                CardIcon(SlimIcons.Close, stringResource(R.string.ai_ui_close_prompt), Modifier.offset(x = 8.dp), header = true, onTap = actions::onClose)
            }
        }
        // Between the header and the box: what scrolls when the room above the keyboard runs out (a short
        // screen, landscape), so the header, the box and Create always stay in reach.
        val pictures = ai.action != AiAction.REWRITE && ai.images.isNotEmpty()
        val textPanel = (ai.action == AiAction.READ_TEXT && ai.textResult != null) || ai.action == AiAction.REWRITE
        if (ai.optionsOpen || ai.actionsOpen || ai.tasks.isNotEmpty() || pictures || textPanel) {
            val scroll = rememberScrollState()
            val fade = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() }
            Column(
                Modifier.weight(1f, fill = false)
                    // A cut-off edge fades out, so what is above or below shows it is there to scroll to.
                    .drawWithContent {
                        drawContent()
                        if (scroll.canScrollBackward) {
                            drawRect(Brush.verticalGradient(listOf(c.background.copy(alpha = 0.85f), Color.Transparent), endY = fade),
                                size = Size(size.width, fade))
                        }
                        if (scroll.canScrollForward) {
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.background.copy(alpha = 0.85f)), startY = size.height - fade,
                                endY = size.height), topLeft = Offset(0f, size.height - fade), size = Size(size.width, fade))
                        }
                    }
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ai.actionsOpen) ActionList(ai.action, actions)
                if (ai.optionsOpen) AiOptions(ai, actions)
                // Keyed, so a row that goes away (its image arrived) can't hand its Stop press to the next one.
                ai.tasks.forEach { task -> androidx.compose.runtime.key(task.id) { RunningRow(task, clock, actions) } }
                if (pictures) AddedPictures(ai.images, actions)
                when (ai.action) {
                    AiAction.READ_TEXT -> ai.textResult?.let { TextResult(it, rewrite = false, ai.textRunning, actions) }
                    AiAction.REWRITE -> {
                        val result = ai.textResult
                        if (result != null) TextResult(result, rewrite = true, ai.textRunning, actions)
                        else FieldTextPanel(ai.field)
                        if (canRun(ai, prompt.text)) RewritePresets(ai.textRunning || ai.setup != null, actions)
                    }
                    else -> Unit
                }
            }
            // Outside the scroll, so the box always keeps its 8 dp.
            Spacer(Modifier.height(8.dp))
        }
        // The box takes the full width: the words wrap only at its edge.
        PromptField(prompt, onPromptChange, focus,
            stringResource(when {
                ai.action == AiAction.READ_TEXT -> R.string.ai_read_hint
                ai.action == AiAction.REWRITE -> R.string.ai_rewrite_hint
                ai.images.isNotEmpty() -> R.string.ai_ui_describe_edit
                ai.tasks.isEmpty() -> R.string.ai_ui_describe_image
                else -> R.string.ai_ui_describe_another
            }),
            stringResource(when (ai.action) {
                AiAction.READ_TEXT -> R.string.ai_read_label
                AiAction.REWRITE -> R.string.ai_rewrite_label
                else -> R.string.ai_ui_prompt
            }),
            ai.improving, actions, Modifier.fillMaxWidth(),
            // With the choices, the list or the tray open, the box gives them the room; its words scroll inside it.
            maxLines = if (ai.optionsOpen || ai.actionsOpen || ai.trayOpen || textPanel) 2 else 5)
        // Under the box, next to the button it is about (Improve, or Photos in the tray).
        ai.note?.let { note ->
            Text(note.text, color = if (note.warn) c.amber else c.muted, fontSize = 13.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        // The tray opens just above the tools, so the picture button stays where it was tapped.
        if (ai.trayOpen && ai.action != AiAction.REWRITE) PictureTray(ai, actions)
        // The tools under the box, like a chat app's: what goes in on the left, the action's button on the right.
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ai.action != AiAction.REWRITE) AddPictureButton(ai.trayOpen, ai.images.size, actions, Modifier.offset(x = (-4).dp))
            // Improve takes the room between, and shortens its label before Create would.
            if (ai.action == AiAction.CREATE_IMAGE) {
                Box(Modifier.weight(1f).padding(end = 8.dp)) {
                    ImproveButton(ai.improving, undo = ai.beforeImprove != null && !ai.improving, prompt.text.isNotBlank(), actions)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            RunButton(ai, canRun(ai, prompt.text), actions)
        }
    }
}

/**
 * [next], the prompt as typed, on one line and within the length limit: line breaks (pasted, or typed
 * by a physical keyboard's Enter) become spaces, and the cursor stays where it was meant to be.
 */
internal fun flattenPrompt(next: TextFieldValue): TextFieldValue {
    if (next.text.none { it == '\n' || it == '\r' } && next.text.length <= ImageApi.MAX_PROMPT_CHARS) return next
    fun flat(text: String) = text.replace(Regex("[\\r\\n]+"), " ")
    val text = flat(next.text).take(ImageApi.MAX_PROMPT_CHARS)
    // Each run of breaks becomes one space: the cursor moves by what was taken out before it.
    fun at(index: Int) = flat(next.text.substring(0, index.coerceIn(0, next.text.length))).length.coerceAtMost(text.length)
    return TextFieldValue(text, TextRange(at(next.selection.start), at(next.selection.end)))
}

/** A line break was typed (one more break and one more character than before): Enter, from a physical keyboard. */
internal fun typedLineBreak(before: String, after: String): Boolean =
    after.length == before.length + 1 && after.count { it == '\n' } == before.count { it == '\n' } + 1

/**
 * The prompt: a text field like any app's, marked ([AiComposerLink.PROMPT_FIELD]) so the keyboard
 * shows Create on Enter. A typed line break creates the image too; pasted ones become spaces.
 */
@Composable
private fun PromptField(
    value: TextFieldValue, onChange: (TextFieldValue) -> Unit, focus: FocusRequester, hint: String, description: String, improving: Boolean,
    actions: AiComposerActions, modifier: Modifier = Modifier, maxLines: Int = 5,
) {
    val c = LocalKeyboardColors.current
    BasicTextField(
        value = value,
        onValueChange = { next ->
            when {
                typedLineBreak(value.text, next.text) -> actions.onSubmit()
                // Typing (or dictating) while Improve works stops it (the window does): the words typed win.
                // Not readOnly instead: that ends the input session, the keyboard hides, and with it the window.
                else -> onChange(flattenPrompt(next))
            }
        },
        textStyle = TextStyle(color = c.keyText, fontSize = 16.sp, lineHeight = 22.sp),
        cursorBrush = SolidColor(c.enter),
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Go,
            platformImeOptions = PlatformImeOptions(AiComposerLink.PROMPT_FIELD),
        ),
        keyboardActions = TextKeyboardActions(onGo = { actions.onSubmit() }),
        modifier = modifier.focusRequester(focus)
            .semantics { contentDescription = description },
        decorationBox = { inner ->
            // Outlined like a focused text box, as it is; a little faded while Improve rewrites it, still readable.
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .background(c.key, RoundedCornerShape(12.dp)).border(2.dp, c.enter, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp).alpha(if (improving) IMPROVING_ALPHA else 1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.text.isEmpty()) {
                    Text(hint, color = c.muted, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        },
    )
}

/**
 * Improve, beside the picture button: the AI rewrites the prompt into a more vivid, specific one. While
 * it works it shows a ring and Stop; once done it turns into Undo ([undo]), which brings the words
 * back, until they change.
 */
@Composable
private fun ImproveButton(improving: Boolean, undo: Boolean, hasText: Boolean, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    val enabled = improving || undo || hasText
    val description = stringResource(when {
        improving -> R.string.ai_ui_stop_improve
        undo -> R.string.ai_ui_undo_improve
        else -> R.string.ai_ui_improve_prompt
    })
    PressTarget(description,
        Modifier.height(48.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (!enabled) disabled()
        },
        onTap = when {
            undo -> actions::onUndoImprove
            enabled -> actions::onImprove
            else -> null
        }) { pressed ->
        // As wide as Improve in every state, so its edge doesn't jump from Improve to Stop to Undo.
        Row(
            Modifier.fillMaxHeight().widthIn(min = 108.dp).padding(vertical = 4.dp).alpha(if (enabled) 1f else DIMMED_ALPHA)
                .background(if (pressed) c.keyPressed else c.keyMod, RoundedCornerShape(20.dp))
                .padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                when {
                    improving -> CircularProgressIndicator(Modifier.size(16.dp), color = c.enter, trackColor = c.keyPressed,
                        strokeWidth = 2.dp)
                    undo -> Icon(SlimIcons.Undo, null, tint = c.enter, modifier = Modifier.size(18.dp))
                    else -> Icon(SlimIcons.Wand, null, tint = c.enter, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(when {
                    improving -> R.string.ai_ui_stop
                    undo -> R.string.tools_undo
                    else -> R.string.ai_ui_improve
                }),
                color = c.keyText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/**
 * Whether the window's action has something to send: words for an image, a picture to read, text in
 * the field (or an earlier suggestion) to rewrite. Read text's and Rewrite's words are optional.
 */
internal fun canRun(ai: AiUi, words: String): Boolean = when (ai.action) {
    AiAction.READ_TEXT -> ai.images.isNotEmpty()
    AiAction.REWRITE -> (ai.textResult ?: ai.field?.source).let { !it.isNullOrBlank() && it.length <= TextApi.MAX_REWRITE_CHARS }
    else -> words.isNotBlank()
}

/**
 * The action's button at the tools row's end: Create, Read or Rewrite; what the service still needs
 * (Add key); Stop while Read text or Rewrite waits. The keyboard's Enter matches it in every state.
 */
@Composable
private fun RunButton(ai: AiUi, canRun: Boolean, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    val setup = ai.setup
    // Not while Improve rewrites the words: Create would send the old ones. Stop first, or wait.
    val ready = ai.textRunning || (!ai.improving && (setup != null || canRun))
    val button = stringResource(ai.action.button)
    val setupAction = setup?.let { stringResource(it.actionResource) }
    PressTarget(
        when {
            ai.textRunning -> stringResource(if (ai.action == AiAction.READ_TEXT) R.string.ai_stop_read else R.string.ai_stop_rewrite)
            ai.improving -> stringResource(R.string.ai_ui_create_wait, button)
            setupAction != null -> stringResource(R.string.ai_ui_in_settings, setupAction)
            !canRun && ai.action == AiAction.READ_TEXT -> stringResource(R.string.ai_add_to_read)
            !canRun && ai.action == AiAction.REWRITE -> rewriteProblem(ai.textResult ?: ai.field?.source)
            else -> button
        },
        Modifier.height(48.dp).then(if (ready) Modifier else Modifier.semantics { disabled() }),
        onTap = when {
            !ready -> null
            ai.textRunning -> actions::onStopText
            setup != null -> ({ actions.onOpenSettings(setup.setting) })
            else -> actions::onSubmit
        }) { pressed ->
        Row(
            Modifier.fillMaxHeight().padding(vertical = 4.dp).alpha(if (ready) 1f else DIMMED_ALPHA)
                .background(if (pressed) c.enterPressed else c.enter, RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ai.textRunning) {
                CircularProgressIndicator(Modifier.size(14.dp), color = c.enterInk, trackColor = c.enterInk.copy(alpha = .3f),
                    strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                when {
                    ai.textRunning -> stringResource(R.string.ai_ui_stop)
                    ai.improving -> button
                    else -> setupAction ?: button
                },
                color = c.enterInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
    }
}

private fun AiAction.icon(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    AiAction.READ_TEXT -> SlimIcons.TextScan
    AiAction.REWRITE -> SlimIcons.Rewrite
    else -> SlimIcons.Sparkle
}

/** The card's first chip: what the window does ("Image", "Read", "Rewrite"). Tap for the list. */
@Composable
private fun ActionChip(ai: AiUi, actions: AiComposerActions, modifier: Modifier = Modifier) {
    val c = LocalKeyboardColors.current
    val short = stringResource(if (ai.action.text) ai.action.button else R.string.ai_image_short)
    val expandedStatus = stringResource(if (ai.actionsOpen) R.string.ui_expanded else R.string.ui_collapsed)
    PressTarget(
        stringResource(R.string.ai_change_action, stringResource(ai.action.label)),
        modifier.height(48.dp).semantics { stateDescription = expandedStatus },
        onTap = actions::onToggleActions,
    ) { pressed ->
        Row(
            Modifier.fillMaxHeight().padding(vertical = 8.dp).padding(end = 6.dp)
                .background(if (pressed) c.keyPressed else c.keyOn, RoundedCornerShape(16.dp))
                .border(if (ai.actionsOpen) 1.5.dp else 1.dp, if (ai.actionsOpen) c.enter else c.divider, RoundedCornerShape(16.dp))
                .padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(ai.action.icon(), null, tint = c.enter, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(short, color = c.keyText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(2.dp))
            Icon(if (ai.actionsOpen) SlimIcons.ChevronUp else SlimIcons.ChevronDown, null, tint = c.muted,
                modifier = Modifier.size(14.dp))
        }
    }
}

/** The action chip's list: each action with a line about it; the one picked is tinted and outlined. */
@Composable
private fun ActionList(current: AiAction, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AiAction.CHOICES.forEach { action ->
            val selected = action == current
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .selectable(selected, interactionSource = source, indication = null, role = Role.RadioButton) {
                        actions.onSelectAction(action)
                    }
                    .background(
                        when {
                            pressed -> c.keyPressed
                            selected -> c.keyOn
                            else -> c.key
                        },
                        shape,
                    )
                    .then(if (selected) Modifier.border(1.5.dp, c.enter, shape) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(action.icon(), null, tint = c.enter, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(action.label), color = c.keyText, fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                    Text(stringResource(action.detail), color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (selected) Icon(SlimIcons.Check, null, tint = c.enter, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Read text's or Rewrite's answer, in full (the card's middle scrolls), with Copy and Insert (or
 * Replace), which puts it into the app's field. ✕ drops it.
 */
@Composable
private fun TextResult(text: String, rewrite: Boolean, running: Boolean, actions: AiComposerActions) {
    val title = stringResource(if (rewrite) R.string.ai_suggestion else R.string.ai_found)
    val use = stringResource(if (rewrite) R.string.ai_replace else R.string.ai_ui_insert)
    val c = LocalKeyboardColors.current
    Column(
        Modifier.fillMaxWidth().background(c.key, RoundedCornerShape(12.dp)).border(1.dp, c.divider, RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, bottom = 4.dp)
            .alpha(if (running) IMPROVING_ALPHA else 1f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.weight(1f).semantics { heading() })
            CardIcon(SlimIcons.Close, stringResource(if (rewrite) R.string.ai_discard_suggestion else R.string.ai_discard_text),
                onTap = actions::onDiscardResult)
        }
        Text(text, color = c.keyText, fontSize = 15.sp, lineHeight = 21.sp,
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            CardButton(stringResource(R.string.tools_copy), stringResource(R.string.ai_copy_text), primary = false, onTap = if (running) null else actions::onCopyResult)
            Spacer(Modifier.width(6.dp))
            CardButton(use, stringResource(if (rewrite) R.string.ai_replace_text else R.string.ai_insert_text),
                primary = true, onTap = if (running) null else actions::onUseResult)
        }
    }
}

@Composable
private fun rewriteProblem(source: String?): String = when {
    source == null -> stringResource(R.string.ai_field_unreadable)
    source.isBlank() -> stringResource(R.string.ai_field_empty)
    else -> stringResource(R.string.ai_field_limit, TextApi.MAX_REWRITE_CHARS)
}

/** What Rewrite will change: the selection, or the field's whole text; or why there is nothing. */
@Composable
private fun FieldTextPanel(field: com.rheerkens.androidkeyboard.ai.FieldText?) {
    val c = LocalKeyboardColors.current
    val source = field?.source
    if (source.isNullOrBlank() || source.length > TextApi.MAX_REWRITE_CHARS) {
        Text(
            rewriteProblem(source),
            color = c.amber, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        return
    }
    Column(
        Modifier.fillMaxWidth().background(c.key, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(stringResource(if (field.hasSelection) R.string.ai_selection else R.string.ai_your_text), color = c.muted, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(source.trim(), color = c.keyText, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Ready-made instructions for Rewrite ([REWRITE_PRESETS]); a tap puts it in the box and rewrites. */
@Composable
private fun RewritePresets(disabled: Boolean, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).alpha(if (disabled) DIMMED_ALPHA else 1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        REWRITE_PRESETS.forEach { (labelId, instructionId) ->
            val label = stringResource(labelId)
            val instruction = stringResource(instructionId)
            ScrollTap(stringResource(R.string.ai_preset, label), Modifier.height(48.dp), onTap = if (disabled) null else ({ actions.onPreset(instruction) })) { pressed ->
                Box(
                    Modifier.fillMaxHeight().background(if (pressed) c.keyPressed else c.keyMod, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = c.keyText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** First of the tools, like a chat app's attach button: opens the tray of pictures to add. */
@Composable
private fun AddPictureButton(open: Boolean, count: Int, actions: AiComposerActions, modifier: Modifier = Modifier) {
    val c = LocalKeyboardColors.current
    val expandedStatus = stringResource(if (open) R.string.ui_expanded else R.string.ui_collapsed)
    val attached = if (count == 0) "" else ", " + pluralStringResource(R.plurals.ai_ui_attached, count, count)
    PressTarget(stringResource(if (open) R.string.ai_ui_hide_pictures else R.string.ai_ui_add_picture) + attached,
        modifier.size(48.dp).semantics { stateDescription = expandedStatus },
        onTap = actions::onToggleTray) { pressed ->
        Box(
            Modifier.fillMaxSize().padding(4.dp)
                .background(
                    when {
                        pressed -> c.keyPressed
                        open -> c.keyOn
                        else -> c.keyMod
                    },
                    CircleShape,
                )
                .then(if (open) Modifier.border(1.5.dp, c.enter, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SlimIcons.ImageAdd, null, tint = c.keyText, modifier = Modifier.size(22.dp))
        }
        // How many pictures go along, also when their row has scrolled out of view.
        if (count > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp).size(18.dp)
                    .border(1.5.dp, c.background, CircleShape).padding(1.dp).background(c.enter, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$count", color = c.enterInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** The pictures that go with the prompt, each with ✕; the service changes or combines them. */
@Composable
private fun AddedPictures(images: List<com.rheerkens.androidkeyboard.ai.PromptImage>, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    Row(Modifier.fillMaxWidth()) {
        images.forEachIndexed { i, image ->
            androidx.compose.runtime.key(image.id) {
                // A 56 dp picture, and room on its right for a full 48 dp ✕ target that stays off the picture's
                // middle: a tap there (to look at it) doesn't take it out.
                Box(Modifier.width(80.dp).height(56.dp)) {
                    val thumb = image.thumbnail
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(c.key)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp)),
                    ) {
                        if (thumb != null) {
                            Image(thumb.asImageBitmap(), stringResource(R.string.ai_ui_picture_num, i + 1), Modifier.fillMaxSize(),
                                contentScale = if (image.fromScreen) ContentScale.Fit else ContentScale.Crop)
                        }
                    }
                        ScrollTap(stringResource(R.string.ai_ui_remove_picture, i + 1), Modifier.align(Alignment.TopEnd).size(48.dp),
                        onTap = { actions.onRemoveImage(image.id) }) { pressed ->
                        // On the picture's top-right corner.
                        Box(
                            Modifier.align(Alignment.TopStart).offset(x = 12.dp).size(24.dp)
                                .background(if (pressed) c.keyPressed else c.keyMod, CircleShape)
                                .border(1.dp, c.divider, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(SlimIcons.Close, null, tint = c.keyText, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The whole frame that Read would send. The projection has already stopped. */
@Composable
internal fun ScreenshotPreview(bitmap: Bitmap, onCancel: () -> Unit, onUse: () -> Unit) {
    val c = LocalKeyboardColors.current
    Column(
        Modifier.fillMaxSize().background(c.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.ai_capture_review), color = c.keyText, fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Image(bitmap.asImageBitmap(), stringResource(R.string.ai_capture_preview),
            Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
        Text(stringResource(R.string.ai_capture_notice), color = c.keyText, fontSize = 14.sp, lineHeight = 20.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            val discard = stringResource(R.string.ai_capture_discard)
            val use = stringResource(R.string.ai_capture_use)
            CardButton(discard, discard, primary = false, onTap = onCancel)
            CardButton(use, use, primary = true, onTap = onUse)
        }
    }
}

/** Photos, a fresh screenshot for Read text, and recent images. */
@Composable
private fun PictureTray(ai: AiUi, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    val room = ai.images.size < ImageApi.MAX_INPUT_IMAGES
    val title = if (room) stringResource(if (ai.action == AiAction.READ_TEXT) R.string.ai_add_to_read else R.string.ai_ui_add_to_edit)
        else stringResource(R.string.ai_ui_pictures_full, ImageApi.MAX_INPUT_IMAGES)
    val removeFirst = stringResource(R.string.ai_ui_photo_remove_first)
    val titleColor = if (room) c.muted else c.keyText
    val sources = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ai.action == AiAction.READ_TEXT) {
                PictureSource(SlimIcons.Screenshot, stringResource(R.string.ai_capture_title),
                    stringResource(R.string.ai_capture_action), if (room && !ai.textRunning) actions::onTakeScreenshot else null)
            }
            PictureSource(SlimIcons.Photos, stringResource(R.string.ai_ui_photos),
                stringResource(R.string.ai_ui_choose_photos), if (room) actions::onPickPhotos else null)
        }
    }
    if (ai.recentImages.isEmpty()) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            sources()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                Text(if (!room) removeFirst else stringResource(if (ai.action == AiAction.READ_TEXT)
                    R.string.ai_capture_hint else R.string.ai_ui_photos_source),
                    color = c.muted, fontSize = 12.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(if (room) title else "$title. $removeFirst", color = titleColor, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            sources()
            ai.recentImages.forEach { entry ->
                androidx.compose.runtime.key(entry.key) {
                    val thumb = when (entry) {
                        is ClipEntry.Image -> entry.thumbnail
                        is ClipEntry.Screenshot -> entry.thumbnail
                        is ClipEntry.Text -> null
                    }
                    val label = stringResource(if (entry is ClipEntry.Screenshot) R.string.ai_ui_add_screenshot else R.string.ai_ui_add_copied_image)
                    ScrollTap(label, Modifier.size(64.dp).alpha(if (room) 1f else DIMMED_ALPHA),
                        onTap = if (room) ({ actions.onAddRecent(entry) }) else null) { pressed ->
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(c.key)
                            .border(if (pressed) 2.dp else 1.dp, if (pressed) c.enter else c.divider, RoundedCornerShape(10.dp))) {
                            if (thumb != null) {
                                Image(thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PictureSource(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, description: String, onTap: (() -> Unit)?,
) {
    val c = LocalKeyboardColors.current
    ScrollTap(description, Modifier.height(64.dp).alpha(if (onTap == null) DIMMED_ALPHA else 1f), onTap) { pressed ->
        Column(
            Modifier.fillMaxHeight().widthIn(min = 64.dp, max = 116.dp)
                .background(if (pressed) c.keyPressed else c.keyMod, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, tint = c.keyText, modifier = Modifier.size(22.dp))
            Text(label, color = c.keyText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The defaults, like a chat app's model chip: "Flare · Fast · ≈$0.01". Tap for the choices. */
@Composable
private fun ModelChip(ai: AiUi, actions: AiComposerActions, modifier: Modifier = Modifier) {
    val c = LocalKeyboardColors.current
    val label = chipLabel(ai)
    val expandedStatus = stringResource(if (ai.optionsOpen) R.string.ui_expanded else R.string.ui_collapsed)
    PressTarget(
        stringResource(if (ai.action.text) R.string.ai_text_options else R.string.ai_ui_image_options, label),
        modifier.height(48.dp).widthIn(max = 320.dp)
            .semantics { stateDescription = expandedStatus },
        onTap = actions::onToggleOptions,
    ) { pressed ->
        // 32 dp shown: the header is a quieter tier than the 40 dp tools under the box.
        Row(
            Modifier.fillMaxHeight().padding(vertical = 8.dp)
                .background(if (pressed) c.keyPressed else c.key, RoundedCornerShape(16.dp))
                .then(if (ai.optionsOpen) Modifier.border(1.5.dp, c.enter, RoundedCornerShape(16.dp)) else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).background(if (ai.setup != null) c.amber else c.green, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(label, color = c.keyText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(4.dp))
            Icon(if (ai.optionsOpen) SlimIcons.ChevronUp else SlimIcons.ChevronDown, null, tint = c.muted,
                modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Always the service first: "OpenAI · Flare · Fast · ≈$0.01", "Your server · Fast", or what it still needs,
 * "OpenAI · key needed". The own server's model shows in the options.
 */
@Composable
private fun chipLabel(ai: AiUi): String {
    val service = if (ai.service == AiService.OPENAI) "OpenAI" else stringResource(R.string.ai_ui_your_server)
    ai.setup?.let { return "$service · ${stringResource(it.chipResource)}" }
    if (ai.action.text) {
        val model = if (ai.service == AiService.OPENAI) PromptApi.OPENAI_MODEL_LABEL else ai.textServerModel
        return service + model.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    }
    val quality = stringResource(ai.imageQuality.labelResource)
    return if (ai.service == AiService.OPENAI) {
        val model = ImageModel.entries.firstOrNull { it.id == ai.imageModel }?.short ?: ai.imageModel
        "$service · $model · $quality · ≈${ai.imageQuality.cost.substringAfter(' ')}"
    } else {
        "$service · $quality"
    }
}

/**
 * The defaults chip's choices, under the prompt while open: the service, then its model (or what it
 * still needs, or the server's address), then the quality, each one row of switches. A shortcut opens
 * the AI settings; Done folds them away.
 */
@Composable
private fun AiOptions(ai: AiUi, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    val openAi = ai.service == AiService.OPENAI
    // The header above says what is open, with the AI settings and Done.
    Column(Modifier.fillMaxWidth()) {
        OptionRow(stringResource(R.string.experimental_service)) {
            Segment("OpenAI", null, openAi, Modifier.weight(1f)) { actions.onSelectService(AiService.OPENAI) }
            Segment(stringResource(R.string.ai_ui_your_server), null, !openAi, Modifier.weight(1f)) { actions.onSelectService(AiService.OWN_SERVER) }
        }
        val setup = ai.setup
        when {
            setup != null -> OptionRow(stringResource(setup.rowResource)) {
                val action = stringResource(setup.actionResource)
                InfoRow(stringResource(setup.valueResource), warn = true, action = action,
                    description = stringResource(R.string.ai_ui_in_settings, action), modifier = Modifier.weight(1f)) {
                    actions.onOpenSettings(setup.setting)
                }
            }
            openAi && ai.action.text -> Unit
            openAi -> OptionRow(stringResource(R.string.ai_ui_model)) {
                ImageModel.entries.forEach { model ->
                    Segment(model.short, stringResource(model.speedResource), ai.imageModel == model.id, Modifier.weight(1f)) {
                        actions.onSelectModel(model.id)
                    }
                }
            }
            else -> OptionRow(stringResource(R.string.ai_ui_server)) {
                val model = if (ai.action.text) ai.textServerModel else ai.serverModel
                InfoRow(ai.serverHost + model.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(), warn = false,
                    action = stringResource(R.string.ui_edit), description = stringResource(R.string.ai_ui_edit_address),
                    modifier = Modifier.weight(1f)) {
                    actions.onOpenSettings(AiSetup.NO_SERVER.setting)
                }
            }
        }
        if (!ai.action.text) {
            OptionRow(stringResource(R.string.experimental_quality)) {
                ImageQuality.entries.forEach { quality ->
                    Segment(stringResource(quality.labelResource), if (openAi) "≈${quality.cost.substringAfter(' ')}" else null,
                        ai.imageQuality == quality, Modifier.weight(1f)) { actions.onSelectQuality(quality) }
                }
            }
        }
    }
}

/**
 * A finished image: its thumbnail (tap it, the text or ⌃ for a larger preview), Insert where the app
 * takes images, and dismiss. Nothing goes in until a tap. The app moves up above the whole card,
 * preview included, so its text box stays in view for pasting.
 */
@Composable
private fun AiReadyCard(ready: AiReady, width: Dp, maxHeight: Dp, actions: KeyboardActions, report: (Int) -> Unit) {
    val c = LocalKeyboardColors.current
    var preview by remember(ready.entry.key) { mutableStateOf(false) }
    // While the preview is open the card stays; its 30 s start again once it closes.
    LaunchedEffect(preview) { actions.onAiCardHold(preview) }
    Column(
        Modifier.width(width).onSizeChanged { report(it.height) }.shadow(8.dp, RoundedCornerShape(14.dp))
            .background(c.background, RoundedCornerShape(14.dp)).border(1.dp, c.divider, RoundedCornerShape(14.dp))
            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    ) {
        if (preview) {
            val big by produceState<Bitmap?>(null, ready.entry.key) {
                value = withContext(Dispatchers.IO) { actions.loadPreview(ready.entry) }
            }
            val shown = big ?: ready.entry.thumbnail
            if (shown != null) {
                // Sized to the picture, so the rounded corners are the picture's; at most about half
                // the room above the keyboard, so the chat keeps some of its messages.
                val cap = (maxHeight * 0.5f).coerceIn(48.dp, 200.dp)
                Box(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Image(shown.asImageBitmap(), stringResource(R.string.ai_ui_image_preview),
                        Modifier.heightIn(max = cap).aspectRatio(shown.width.toFloat() / shown.height.coerceAtLeast(1), matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = stringResource(R.string.ai_ui_hide_preview)) { preview = false },
                        contentScale = ContentScale.Crop)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val thumb = ready.entry.thumbnail
            val copiedOnly = !ready.pasteable && ready.onClipboard
            val previewAction = stringResource(if (preview) R.string.ai_ui_hide_preview else R.string.ai_ui_preview_image)
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = thumb != null, onClickLabel = previewAction) {
                        preview = !preview
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (thumb != null && !preview) {
                    Image(thumb.asImageBitmap(), null, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f).padding(vertical = 2.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(stringResource(if (copiedOnly) R.string.ai_ui_image_copied else R.string.ai_ui_image_ready),
                        color = c.keyText, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        stringResource(when {
                            copiedOnly -> R.string.ai_ui_paste_hint
                            !ready.pasteable -> R.string.ai_ui_in_history
                            ready.onClipboard -> R.string.ai_ui_also_copied
                            else -> R.string.ai_ui_also_in_history
                        }),
                        color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // The same spot expands and collapses the preview.
            if (thumb != null) {
                CardIcon(if (preview) SlimIcons.ChevronDown else SlimIcons.ChevronUp,
                    previewAction) { preview = !preview }
            }
            // Change it: the prompt window opens with this image added.
            CardIcon(SlimIcons.Wand, stringResource(R.string.ai_ui_ai_edit)) { actions.onEditAiResult(ready.entry.key) }
            if (ready.pasteable) {
                Spacer(Modifier.width(4.dp))
                CardButton(stringResource(R.string.ai_ui_insert), stringResource(R.string.ai_ui_insert_image), primary = true) {
                    actions.onInsertAiResult(ready.entry.key)
                }
            }
            CardIcon(SlimIcons.Close, stringResource(R.string.ai_ui_dismiss_image)) { actions.onDismissAiResult(ready.entry.key) }
        }
    }
}

/** An action that failed: why, Try again (the composer with its prompt) and dismiss. */
@Composable
private fun AiFailureCard(failure: AiFailure, width: Dp, actions: KeyboardActions, report: (Int) -> Unit) {
    val c = LocalKeyboardColors.current
    Row(
        Modifier.width(width).onSizeChanged { report(it.height) }.shadow(8.dp, RoundedCornerShape(14.dp))
            .background(c.background, RoundedCornerShape(14.dp)).border(1.dp, c.divider, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(c.amber, CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 2.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            // Which prompt failed: several can run, and the user may have looked away meanwhile.
            Text(stringResource(R.string.ai_ui_create_failed, failure.prompt), color = c.keyText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(failure.message, color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(4.dp))
        val action = failure.fixLabel ?: stringResource(R.string.ui_retry)
        // The way forward, so it is the card's filled button; ✕ stays tonal.
        CardButton(action, if (failure.fixLabel != null) stringResource(R.string.ai_ui_in_settings, action)
            else stringResource(R.string.ai_ui_try_again, failure.prompt.take(60)),
            primary = true) { actions.onRetryAiFailure(failure.id) }
        Spacer(Modifier.width(4.dp))
        CardIcon(SlimIcons.Close, stringResource(R.string.ime_prompt_dismiss)) { actions.onDismissAiResult(failure.cardId) }
    }
}

/**
 * A round icon button on the cards, like the strip's ✕: 34 dp shown, 48 dp to touch. In the prompt
 * card's [header], 32 dp, as tall as the chip beside it.
 */
@Composable
private fun CardIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, modifier: Modifier = Modifier,
    header: Boolean = false, onTap: () -> Unit,
) {
    val c = LocalKeyboardColors.current
    PressTarget(description, modifier.size(48.dp), onTap = onTap) { pressed ->
        Box(Modifier.fillMaxSize().padding(if (header) 8.dp else 7.dp).background(if (pressed) c.keyPressed else c.keyMod, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.keyText, modifier = Modifier.size(if (header) 16.dp else 18.dp))
        }
    }
}

/** A text button in the prompt card's header, as tall as the chip: 32 dp shown, 48 dp to touch. */
@Composable
private fun HeaderPill(label: String, description: String, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    PressTarget(description, Modifier.height(48.dp), onTap = onTap) { pressed ->
        Box(
            Modifier.fillMaxHeight().padding(vertical = 8.dp)
                .background(if (pressed) c.keyPressed else c.keyMod, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = c.enter, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CardButton(label: String, description: String, primary: Boolean, onTap: (() -> Unit)?) {
    val c = LocalKeyboardColors.current
    PressTarget(description, Modifier.height(48.dp).semantics { if (onTap == null) disabled() }, onTap = onTap) { pressed ->
        Box(
            Modifier.fillMaxHeight().padding(vertical = 4.dp)
                .background(
                    when {
                        primary && pressed -> c.enterPressed
                        primary -> c.enter
                        pressed -> c.keyPressed
                        else -> c.keyMod
                    },
                    RoundedCornerShape(20.dp),
                ).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = if (primary) c.enterInk else c.keyText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** An image being made: what was asked, how long it has taken, and Stop. */
@Composable
private fun RunningRow(task: AiTask, clock: () -> Long, actions: AiComposerActions) {
    val c = LocalKeyboardColors.current
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(task.id) {
        while (true) {
            now = clock()
            delay(1_000)
        }
    }
    val seconds = ((now - task.startedAtMs) / 1000).coerceAtLeast(0)
    val runningLabel = stringResource(R.string.ai_ui_creating, task.prompt.take(80))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), color = c.enter, trackColor = c.keyPressed, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        // The timer stays out of TalkBack's reading; the row says what it is.
        Text("“${task.prompt}”", color = c.keyText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { contentDescription = runningLabel })
        Text(if (seconds < 60) "${seconds}s" else "${seconds / 60}:${"%02d".format(seconds % 60)}", color = c.keyText,
            fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp).clearAndSetSemantics {})
        CardButton(stringResource(R.string.ai_ui_stop), stringResource(R.string.ai_ui_stop_task, task.prompt.take(60)), primary = false) {
            actions.onStop(task.id)
        }
    }
}


/**
 * A button inside something that scrolls (the tray, the pictures): a standard click, so a swipe that
 * starts on it scrolls instead of tapping. No [onTap]: disabled.
 */
@Composable
private fun ScrollTap(
    description: String, modifier: Modifier, onTap: (() -> Unit)?,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(pressed: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier.clickable(source, indication = null, enabled = onTap != null, role = Role.Button) { onTap?.invoke() }
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) { content(pressed) }
}

/** A label and its switches on one line. */
@Composable
private fun OptionRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = LocalKeyboardColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.width(62.dp))
        Row(Modifier.weight(1f).height(46.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** One switch of a row: the picked one is tinted and outlined. */
@Composable
private fun Segment(title: String, detail: String?, selected: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier.fillMaxHeight()
            .selectable(selected, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onTap)
            .semantics(mergeDescendants = true) { contentDescription = title + (detail?.let { ", $it" } ?: "") }
            .background(
                when {
                    pressed -> c.keyPressed
                    selected -> c.keyOn
                    else -> c.key
                },
                shape,
            )
            .then(if (selected) Modifier.border(1.5.dp, c.enter, shape) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = c.keyText, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) {
            Text(detail, color = c.muted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

/** A value set in the AI settings (the server, a missing key), with a button that opens it there. */
@Composable
private fun InfoRow(text: String, warn: Boolean, action: String, description: String, modifier: Modifier, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    // The whole row opens it; the button is the cue.
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.key)
            .clickable(onClickLabel = description, onClick = onTap).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = if (warn) c.amber else c.keyText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        PanelButton(action, description, icon = null, background = c.keyMod, height = 42.dp, onTap = onTap)
    }
}

@Composable
private fun PanelButton(label: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector?,
    background: Color, height: Dp = 48.dp, ink: Color? = null, onTap: () -> Unit) {
    val c = LocalKeyboardColors.current
    PressTarget(description, Modifier.height(height), onTap = onTap) { pressed ->
        Row(
            Modifier.fillMaxHeight().padding(vertical = 4.dp)
                .background(if (pressed) c.keyPressed else background, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = c.keyText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, color = ink ?: c.keyText, fontSize = 13.sp, fontWeight = if (ink != null) FontWeight.Bold else FontWeight.SemiBold)
        }
    }
}

/**
 * ✨ at the strip's right end: opens the prompt window. While images are being made a ring turns
 * around it, with their number when several.
 */
@Composable
internal fun AiButton(running: Int, actions: KeyboardActions) {
    val c = LocalKeyboardColors.current
    val label = stringResource(R.string.ai_ui_create_ai) +
        if (running == 0) "" else ", " + pluralStringResource(R.plurals.ai_ui_running, running, running)
    PressTarget(label, Modifier.width(48.dp).height(44.dp), onTap = actions::onAiButton) { pressed ->
        Box(
            Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 3.dp)
                .background(if (pressed) c.keyPressed else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (running > 0) {
                CircularProgressIndicator(Modifier.size(34.dp), color = c.enter, trackColor = c.enter.copy(alpha = .25f), strokeWidth = 3.dp)
            }
            Icon(SlimIcons.Sparkle, null, tint = c.enter, modifier = Modifier.size(if (running > 0) 18.dp else 22.dp))
            if (running > 1) {
                Text("$running", color = c.enterInk, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).background(c.enter, RoundedCornerShape(7.dp))
                        .padding(horizontal = 4.dp))
            }
        }
    }
}
