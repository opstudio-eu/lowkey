package com.rheerkens.androidkeyboard.ai

import com.rheerkens.androidkeyboard.R

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.view.HapticFeedbackConstantsCompat
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.clipboard.ClipEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.CompanionLinks
import com.rheerkens.androidkeyboard.companion.Destination
import com.rheerkens.androidkeyboard.companion.theme.resolveDark
import com.rheerkens.androidkeyboard.keyboard.ui.AiComposerActions
import com.rheerkens.androidkeyboard.keyboard.ui.AiPromptCard
import com.rheerkens.androidkeyboard.keyboard.ui.ScreenshotPreview
import com.rheerkens.androidkeyboard.keyboard.ui.AiUi
import com.rheerkens.androidkeyboard.keyboard.ui.LocalKeyboardColors
import com.rheerkens.androidkeyboard.keyboard.ui.StripNote
import com.rheerkens.androidkeyboard.keyboard.ui.canRun
import com.rheerkens.androidkeyboard.keyboard.ui.resolveKeyboardColors

/**
 * The image prompt, in a card just above the keyboard (over the app, which doesn't move), opened by ✨. Its box
 * is a real text field with the focus, so the keyboard types into it like into any app's (Backspace,
 * the mic, the clipboard row and other voice tools all work), and the app below doesn't move. Create
 * hands the prompt to the keyboard ([AiComposerHost]), which makes the image for the field the window
 * was opened from; the window closes and that field gets the focus back.
 */
class AiPromptActivity : ComponentActivity() {
    private var prompt by mutableStateOf(TextFieldValue(""))
    private var optionsOpen by mutableStateOf(false)
    private var note by mutableStateOf<StripNote?>(null)
    /** Create started an image: the words don't come back as a draft. */
    private var submitted = false
    /** Which prompt the keyboard opened this window for ([AiComposerHost.submitImagePrompt]). */
    private var session = -1
    private var trayOpen by mutableStateOf(false)

    /** Android's photo picker or capture permission dialog is open. Keep the prompt and its draft. */
    private var picking = false
    private var captureOpen by mutableStateOf(false)
    private var screenPreview by mutableStateOf<Bitmap?>(null)
    private var captureJob: Job? = null
    private val focused = MutableStateFlow(false)
    /** Counts returns from the photo picker: each one gives the box the focus and the keyboard back. */
    private var refocus by mutableStateOf(0)

    /** Improve's request while it runs. */
    private var improver: AiClient? = null
    private var improving by mutableStateOf(false)
    /** The words before Improve, offered by Undo until the improved prompt ([improved]) is changed. */
    private var beforeImprove by mutableStateOf<String?>(null)
    private var improved: String? = null

    /** What the window does, picked on its action chip. */
    private var action by mutableStateOf(AiAction.CREATE_IMAGE)
    /** Keep each action's words separate while switching back and forth in the window. */
    private val drafts = mutableMapOf<AiAction, TextFieldValue>()
    private var actionsOpen by mutableStateOf(false)
    /** The app field's text when ✨ opened, for Rewrite. */
    private var field: FieldText? = null
    /** Read text's or Rewrite's request while it runs. */
    private var texter: AiClient? = null
    private var textRunning by mutableStateOf(false)
    /** Read text's or Rewrite's answer; a further Rewrite changes it rather than the field's text. */
    private var result by mutableStateOf<String?>(null)

    // Registered up front, as activity results must be; the photo picker needs no permission.
    private val pickOne = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picked(listOfNotNull(uri))
    }
    private val pickSome = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ImageApi.MAX_INPUT_IMAGES)) {
        picked(it)
    }
    private val requestCapture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        picking = false
        val grant = it.data
        if (!captureOpen || isFinishing) return@registerForActivityResult
        if (it.resultCode != RESULT_OK || grant == null) {
            endCapture()
            return@registerForActivityResult
        }
        captureJob = lifecycleScope.launch {
            val bitmap = withTimeoutOrNull(8_000L) {
                focused.first { hasFocus -> hasFocus }
                captureFrame(grant)
            }
            captureJob = null
            if (bitmap == null) endCapture(failed = true) else screenPreview = bitmap
        }
    }

    private suspend fun captureFrame(grant: Intent): Bitmap? {
        // Before Android 13 the only way to exclude the preview from task snapshots is a secure
        // window. Clear it only while our own window is empty so a second capture can see the app.
        val legacy = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        if (legacy) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        try {
            delay(300) // Wait for the consent dialog to finish sliding away.
            val insets = ViewCompat.getRootWindowInsets(window.decorView)
            if (!hasWindowFocus() || insets?.isVisible(WindowInsetsCompat.Type.ime()) != false) return null
            return ScreenCaptureService.capture(this, grant)
        } finally {
            if (legacy) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Excluding the task from Recents alone doesn't prevent Android from saving a task image.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        AppGraph.init(this)
        val host = AiComposerLink.host
        if (host == null) {
            // The keyboard isn't running (another keyboard was picked meanwhile): nothing could make the image.
            finish()
            return
        }
        // It appears and goes at once: no window sliding over the app it hands the keyboard back to.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        session = intent.getIntExtra(EXTRA_SESSION, -1)
        action = intent.getStringExtra(EXTRA_ACTION)?.let { name -> AiAction.CHOICES.firstOrNull { it.name == name } }
            ?: AiAction.CREATE_IMAGE
        field = host.fieldText(session)
        trayOpen = action == AiAction.READ_TEXT && host.promptImages.value.isEmpty()
        // The tray, the photo picker and the keyboard's clipboard row all change this list.
        // A read belongs only to those pictures, including while its reply is still on the way.
        lifecycleScope.launch {
            host.promptImages.collect {
                if (action == AiAction.READ_TEXT) {
                    stopText()
                    result = null
                    note = null
                }
            }
        }
        val start = intent.getStringExtra(EXTRA_PROMPT).orEmpty().take(ImageApi.MAX_PROMPT_CHARS)
        prompt = TextFieldValue(start, TextRange(start.length))
        setContent {
            val settings by AppGraph.settings.settings.collectAsState()
            val keyboardTheme by AppGraph.keyboardTheme.theme.collectAsState()
            val secrets by AppGraph.secrets.state.collectAsState()
            val tasks by host.runningImages.collectAsState()
            val images by host.promptImages.collectAsState()
            val recent by host.recentImages.collectAsState()
            val dark = resolveDark(settings.theme, isSystemInDarkTheme())
            val colors = remember(keyboardTheme, dark) { resolveKeyboardColors(keyboardTheme, dark) }
            if (captureOpen) {
                // The window itself is transparent. Remove the prompt and its focused text field so
                // the one frame shows the app the user was replying to, without Lowkey in front.
                BackHandler { endCapture() }
                screenPreview?.let { bitmap ->
                    CompositionLocalProvider(LocalKeyboardColors provides colors) {
                        ScreenshotPreview(bitmap, onCancel = { endCapture() }, onUse = {
                            if (screenPreview === bitmap) {
                                host.addPromptScreenshot(bitmap, session)
                                trayOpen = false
                                endCapture()
                            }
                        })
                    }
                }
                return@setContent
            }
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            val view = LocalView.current
            val ai = AiUi(
                available = true,
                optionsOpen = optionsOpen,
                tasks = tasks,
                note = note,
                service = settings.aiService,
                imageModel = settings.imageModel,
                imageQuality = settings.imageQuality,
                serverModel = settings.imageServerModel,
                setup = aiSetupOf(settings, secrets),
                serverHost = serverHostOf(settings),
                images = images,
                trayOpen = trayOpen,
                recentImages = recent,
                improving = improving,
                beforeImprove = beforeImprove,
                action = action,
                actionsOpen = actionsOpen,
                textRunning = textRunning,
                textResult = result,
                field = field,
                textServerModel = settings.promptServerModel,
            )
            // The keyboard's Enter dims as the card's button does: nothing to send yet, or Improve, Read or Rewrite working.
            val blank = !canRun(ai, prompt.text)
            val busy = improving || textRunning
            LaunchedEffect(blank, busy, action) { host.promptState(blank, busy, action, session) }
            LaunchedEffect(refocus) {
                focus.requestFocus()
                keyboard?.show()
            }
            val actions = remember(host) {
                object : AiComposerActions {
                    // Not while Improve rewrites the words (Create shows dimmed): the old words would go. Not
                    // while Read or Rewrite works either: its button is Stop, Enter waits.
                    override fun onSubmit() = when {
                        submitted || improving || textRunning || captureOpen -> Unit
                        action.text -> runText(host)
                        else -> submit(host) {
                            if (AppGraph.settings.current.vibrateOnKeyPress) ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.CONFIRM)
                        }
                    }
                    override fun onClose() = finish()
                    override fun onStop(id: Long) = host.stopImage(id)
                    // One panel at a time: the actions, the choices or the pictures tray, so the card stays short.
                    override fun onToggleOptions() {
                        optionsOpen = !optionsOpen
                        if (optionsOpen) {
                            trayOpen = false
                            actionsOpen = false
                        }
                    }
                    override fun onOpenSettings(setting: String?) = openSettings(setting)
                    override fun onSelectService(service: AiService) = AppGraph.settings.update { it.copy(aiService = service) }
                    override fun onSelectModel(id: String) = AppGraph.settings.update { it.copy(imageModel = id) }
                    override fun onSelectQuality(quality: ImageQuality) = AppGraph.settings.update { it.copy(imageQuality = quality) }
                    override fun onToggleTray() {
                        trayOpen = !trayOpen
                        if (trayOpen) {
                            optionsOpen = false
                            actionsOpen = false
                        }
                    }
                    override fun onPickPhotos() = pickPhotos(host)
                    override fun onTakeScreenshot() = takeScreenshot(host)
                    override fun onAddRecent(entry: ClipEntry) = host.addPromptImage(entry)
                    override fun onRemoveImage(id: Long) = host.removePromptImage(id)
                    override fun onImprove() = improve(host)
                    override fun onUndoImprove() {
                        val words = beforeImprove ?: return
                        stopImproving()
                        beforeImprove = null
                        prompt = TextFieldValue(words, TextRange(words.length))
                    }
                    override fun onToggleActions() {
                        actionsOpen = !actionsOpen
                        if (actionsOpen) {
                            optionsOpen = false
                            trayOpen = false
                        }
                    }
                    override fun onSelectAction(action: AiAction) = selectAction(host, action)
                    override fun onStopText() = stopText()
                    override fun onPreset(instruction: String) {
                        if (submitted || textRunning) return
                        prompt = TextFieldValue(instruction, TextRange(instruction.length))
                        runText(host)
                    }
                    override fun onUseResult() = useResult(host)
                    override fun onCopyResult() = copyResult()
                    override fun onDiscardResult() {
                        stopText()
                        result = null
                    }
                }
            }
            CompositionLocalProvider(LocalKeyboardColors provides colors) {
                // The window covers the screen, invisibly: the card sits on the keyboard's top edge, over
                // whatever the app shows there, and follows the keyboard as it moves. A tap anywhere
                // else closes it.
                Box(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { finish() } }
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.systemBars))
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    AiPromptCard(ai, prompt, { next ->
                        // Typed into: Improve stops (the words typed win), and its Undo goes once the improved words change.
                        if (next.text != prompt.text && improving) stopImproving()
                        if (next.text != prompt.text && next.text != improved) beforeImprove = null
                        // A note stays while only the cursor moves; new words clear it.
                        if (next.text != prompt.text) note = null
                        prompt = next
                    }, focus, System::currentTimeMillis, actions,
                        Modifier.widthIn(max = 720.dp).fillMaxWidth()
                            // Taps on the card's own empty space stay on the card.
                            .pointerInput(Unit) { detectTapGestures { } })
                }
            }
        }
        // After setContent: a floating window's content sets it to wrap its content in both directions.
        window.apply {
            // A transparent layer over the whole app, which stays as it is, undimmed; the card places
            // itself above the keyboard from the window insets.
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        // Back (or the keyboard's own hide) closes the window with the keyboard: without its keys the
        // prompt has nothing to type with, and a second Back shouldn't be needed.
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { view, insets ->
            val shown = insets.isVisible(WindowInsetsCompat.Type.ime())
            // Only once the window has the focus: until then the keyboard shown is still the app's.
            if (shown) {
                if (hasWindowFocus()) imeSeen = true
            } else if (imeSeen && hasWindowFocus() && !isFinishing && !picking && !captureOpen) {
                // Just after the window took the focus, a hide without a Back since then is the app's (Chrome
                // hides its keyboard as it loses the focus, and that can land after): the keyboard comes back.
                if (SystemClock.uptimeMillis() - focusedAt < APP_HIDE_GRACE_MS && AiComposerLink.backAt < focusedAt) {
                    imeSeen = false
                    refocus++
                } else {
                    finish()
                }
            }
            ViewCompat.onApplyWindowInsets(view, insets)
        }
    }

    /** The keyboard has shown for the prompt; once it hides again, the window closes. */
    private var imeSeen = false
    /** When the window last took the focus ([SystemClock.uptimeMillis]). */
    private var focusedAt = 0L

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        focused.value = hasFocus
        if (!hasFocus && captureJob != null) endCapture(failed = true)
        if (!hasFocus) return
        focusedAt = SystemClock.uptimeMillis()
        // The keyboard stayed up from the app into the window, so no new insets say it is shown.
        if (ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true) imeSeen = true
    }

    private fun takeScreenshot(host: AiComposerHost) {
        if (action != AiAction.READ_TEXT || picking || captureOpen || textRunning || host.promptImageRoom() <= 0) return
        note = null
        captureOpen = true
        picking = true
        imeSeen = false
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
        try {
            val request = ScreenCaptureService.consent(this)
            if (request == null) endCapture(failed = true) else requestCapture.launch(request)
        } catch (_: RuntimeException) {
            endCapture(failed = true)
        }
    }

    private fun endCapture(failed: Boolean = false) {
        captureJob?.cancel()
        captureJob = null
        screenPreview = null
        captureOpen = false
        picking = false
        imeSeen = false
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (failed) note = StripNote(getString(R.string.ai_capture_failed), warn = true)
        refocus++
    }

    /** Photos in the tray: the system's photo picker, for as many pictures as there is room for. */
    private fun pickPhotos(host: AiComposerHost) {
        val room = host.promptImageRoom()
        if (room <= 0 || picking) return
        picking = true
        try {
            if (room == 1) {
                pickOne.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                pickSome.launch(PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly).setMaxItems(room).build())
            }
        } catch (_: RuntimeException) {
            // No photo picker on this phone (ActivityNotFoundException).
            picking = false
            note = StripNote(getString(R.string.ai_ui_no_photo_picker), warn = true)
        }
    }

    private fun picked(uris: List<Uri>) {
        picking = false
        // The window closes when the keyboard hides only once it has shown again.
        imeSeen = false
        refocus++
        if (uris.isEmpty()) return
        AiComposerLink.host?.addPromptPhotos(uris, session)
        trayOpen = false
    }

    /**
     * Improve: the service's text model rewrites the prompt into a clearer, more vivid one, which
     * replaces the words (Undo brings them back). Again while it works stops it.
     */
    private fun improve(host: AiComposerHost) {
        if (improving) {
            stopImproving()
            return
        }
        val settings = AppGraph.settings.current
        val credentials = AppGraph.secrets.state.value
        aiSetupOf(settings, credentials)?.let {
            openSettings(it.setting)
            return
        }
        val version = credentials.getValue(settings.aiSecret).version
        val words = prompt.text
        val imageCount = host.promptImages.value.size
        val client = AiClient()
        improver = client
        improving = true
        note = null
        lifecycleScope.launch {
            val (reply, problem) = withContext(Dispatchers.IO) {
                val check = promptJob(settings, words, { secret, base ->
                    AppGraph.secrets.read(secret, base, version)
                }, BuildConfig.DEBUG, imageCount)
                ensureActive()
                if (!settings.canSendAiRequest(AppGraph.settings.current, version, AppGraph.secrets.state.value)) {
                    null to AiSetupProblem.SETTINGS_CHANGED
                } else check.job?.let(client::improve) to check.problem
            }
            // Stopped, undone or closed meanwhile.
            if (improver !== client) return@launch
            improver = null
            improving = false
            when (reply) {
                null -> note = StripNote(getString(problem?.resource ?: R.string.ai_ui_not_configured), warn = true)
                is PromptReply.Text -> {
                    improved = reply.prompt
                    beforeImprove = words
                    prompt = TextFieldValue(reply.prompt, TextRange(reply.prompt.length))
                }
                // Only said here: a refusal at this endpoint doesn't mark the key refused for Create too.
                is PromptReply.Failed ->
                    note = StripNote(reply.presentation.localized(resources), warn = true)
            }
        }
    }

    /** Another action from the chip: what runs stops, and an answer for the old one goes. */
    private fun selectAction(host: AiComposerHost, next: AiAction) {
        actionsOpen = false
        if (next == action) return
        stopImproving()
        beforeImprove = null
        stopText()
        result = null
        note = null
        drafts[action] = prompt.copy(composition = null)
        prompt = drafts[next] ?: TextFieldValue("")
        action = next
        // Read text needs a picture: the tray opens to add one.
        trayOpen = next == AiAction.READ_TEXT && host.promptImages.value.isEmpty()
    }

    /**
     * Read text or Rewrite: the text model reads the pictures, or rewrites the field's text (or its last
     * suggestion), as the words in the box say. The answer shows in the window, with Insert or Replace.
     */
    private fun runText(host: AiComposerHost) {
        if (submitted || textRunning) return
        val settings = AppGraph.settings.current
        if (!settings.aiKeyboard) {
            note = StripNote(getString(R.string.ai_ui_disabled), warn = true)
            return
        }
        val credentials = AppGraph.secrets.state.value
        aiSetupOf(settings, credentials)?.let {
            openSettings(it.setting)
            return
        }
        val version = credentials.getValue(settings.aiSecret).version
        val words = prompt.text
        val request = when (action) {
            AiAction.READ_TEXT -> {
                if (host.promptImageRoom() + host.promptImages.value.size < ImageApi.MAX_INPUT_IMAGES) {
                    note = StripNote(getString(R.string.ai_ui_wait_picture), warn = true)
                    return
                }
                result = null
                TextRequest.Read(words, host.promptImages.value.map { it.image })
            }
            else -> TextRequest.Rewrite(words, result ?: field?.source.orEmpty())
        }
        val client = AiClient()
        texter = client
        textRunning = true
        note = null
        lifecycleScope.launch {
            val (reply, problem) = withContext(Dispatchers.IO) {
                val check = textJob(settings, request, { secret, base ->
                    AppGraph.secrets.read(secret, base, version)
                }, BuildConfig.DEBUG)
                ensureActive()
                if (!settings.canSendAiRequest(AppGraph.settings.current, version, AppGraph.secrets.state.value)) {
                    null to AiSetupProblem.SETTINGS_CHANGED
                } else check.job?.let(client::text) to check.problem
            }
            // Stopped, switched or closed meanwhile.
            if (texter !== client) return@launch
            texter = null
            textRunning = false
            when (reply) {
                null -> note = StripNote(getString(problem?.resource ?: R.string.ai_ui_not_configured), warn = true)
                is TextReply.Text -> {
                    result = reply.text
                    // The words stay to show what was asked; selected, so the next instruction replaces them.
                    if (prompt.text == words) prompt = TextFieldValue(words, TextRange(0, words.length))
                }
                is TextReply.Failed -> note = StripNote(reply.error.localized(resources), warn = true)
            }
        }
    }

    private fun stopText() {
        texter?.cancel()
        texter = null
        textRunning = false
    }

    /** Insert or Replace: the keyboard puts the answer into the app's field once it is back, and the window closes. */
    private fun useResult(host: AiComposerHost) {
        if (submitted || textRunning) return
        val text = result ?: return
        val problem = host.deliverText(text, action, session)
        if (problem != null) {
            note = StripNote(problem, warn = true)
            return
        }
        submitted = true
        if (AppGraph.settings.current.vibrateOnKeyPress) ViewCompat.performHapticFeedback(window.decorView, HapticFeedbackConstantsCompat.CONFIRM)
        finish()
    }

    private fun copyResult() {
        val text = result ?: return
        val copied = try {
            getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("Lowkey AI", text)) != null
        } catch (_: RuntimeException) {
            false
        }
        note = StripNote(getString(if (copied) R.string.ai_copied else R.string.ai_copy_failed), warn = !copied)
    }

    private fun stopImproving() {
        improver?.cancel()
        improver = null
        improving = false
    }

    /** Create: with nothing set up, the setting that is missing; otherwise the image starts and the window closes. */
    private fun submit(host: AiComposerHost, confirm: () -> Unit) {
        if (submitted) return
        stopImproving()
        val settings = AppGraph.settings.current
        aiSetupOf(settings, AppGraph.secrets.state.value)?.let {
            openSettings(it.setting)
            return
        }
        if (prompt.text.isBlank()) return
        val problem = host.submitImagePrompt(prompt.text, session)
        if (problem != null) {
            note = StripNote(problem, warn = true)
            return
        }
        submitted = true
        confirm()
        finish()
    }

    /** Settings › Experimental (with [setting]'s editor open); the words come back with the next prompt. */
    private fun openSettings(setting: String?) {
        startActivity(CompanionLinks.intent(this, Destination.SETTINGS_EXPERIMENTAL, setting))
        finish()
    }

    /**
     * Gone at once: the window is cleared first, so the system's close animation for its task has
     * nothing to slide over the app it hands the keyboard back to.
     */
    override fun finish() {
        val decor = window.peekDecorView()
        if (decor == null || !decor.isAttachedToWindow || decor.alpha == 0f) {
            finishNow()
            return
        }
        decor.alpha = 0f
        decor.postOnAnimation { finishNow() }
    }

    private fun finishNow() {
        if (isFinishing) return
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /** Away from the window (Home, another app): it closes, as the prompt is for the app below. The photo picker keeps it. */
    override fun onStop() {
        captureJob?.cancel()
        super.onStop()
        if (!picking && !isChangingConfigurations && !isFinishing) finishNow()
    }

    override fun onDestroy() {
        stopImproving()
        stopText()
        AiComposerLink.host?.promptState(prompt.text.isBlank(), false, action, session)
        // Closed without Create (✕, Back, a tap outside, Home): the words come back next time.
        if (isFinishing && !submitted) AiComposerLink.host?.composerClosed(prompt.text, session)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PROMPT = "prompt"
        private const val EXTRA_SESSION = "session"
        private const val EXTRA_ACTION = "action"
        /** How long after the window takes the focus a keyboard hide counts as the app's, not Back. */
        private const val APP_HIDE_GRACE_MS = 1_000L

        /**
         * Opens the window from the keyboard (its own task), with [prompt] already typed, for prompt [session],
         * on [action]'s chip.
         */
        fun intent(context: Context, prompt: String, session: Int, action: AiAction = AiAction.CREATE_IMAGE): Intent =
            Intent(context, AiPromptActivity::class.java)
                .putExtra(EXTRA_PROMPT, prompt)
                .putExtra(EXTRA_SESSION, session)
                .putExtra(EXTRA_ACTION, action.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
