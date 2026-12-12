package com.rheerkens.androidkeyboard.ai

import com.rheerkens.androidkeyboard.R

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.view.HapticFeedbackConstantsCompat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.clipboard.ClipEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import com.rheerkens.androidkeyboard.keyboard.ui.AiUi
import com.rheerkens.androidkeyboard.keyboard.ui.LocalKeyboardColors
import com.rheerkens.androidkeyboard.keyboard.ui.StripNote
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

    /** The system's photo picker is open over the window, which stays (and keeps its words) meanwhile. */
    private var picking = false
    /** Counts returns from the photo picker: each one gives the box the focus and the keyboard back. */
    private var refocus by mutableStateOf(0)

    /** Improve's request while it runs. */
    private var improver: AiClient? = null
    private var improving by mutableStateOf(false)
    /** The words before Improve, offered by Undo until the improved prompt ([improved]) is changed. */
    private var beforeImprove by mutableStateOf<String?>(null)
    private var improved: String? = null

    // Registered up front, as activity results must be; the photo picker needs no permission.
    private val pickOne = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picked(listOfNotNull(uri))
    }
    private val pickSome = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ImageApi.MAX_INPUT_IMAGES)) {
        picked(it)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            val view = LocalView.current
            // The keyboard's Enter (Create) dims as the card's Create does: no words yet, or Improve rewriting them.
            val blank = prompt.text.isBlank()
            LaunchedEffect(blank, improving) { host.promptState(blank, improving, session) }
            LaunchedEffect(refocus) {
                focus.requestFocus()
                keyboard?.show()
            }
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
            )
            val actions = remember(host) {
                object : AiComposerActions {
                    // Not while Improve rewrites the words (Create shows dimmed): the old words would go.
                    override fun onSubmit() = if (improving) Unit else submit(host) {
                        if (AppGraph.settings.current.vibrateOnKeyPress) ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.CONFIRM)
                    }
                    override fun onClose() = finish()
                    override fun onStop(id: Long) = host.stopImage(id)
                    // One panel at a time: the choices or the pictures tray, so the card stays short.
                    override fun onToggleOptions() {
                        optionsOpen = !optionsOpen
                        if (optionsOpen) trayOpen = false
                    }
                    override fun onOpenSettings(setting: String?) = openSettings(setting)
                    override fun onSelectService(service: AiService) = AppGraph.settings.update { it.copy(aiService = service) }
                    override fun onSelectModel(id: String) = AppGraph.settings.update { it.copy(imageModel = id) }
                    override fun onSelectQuality(quality: ImageQuality) = AppGraph.settings.update { it.copy(imageQuality = quality) }
                    override fun onToggleTray() {
                        trayOpen = !trayOpen
                        if (trayOpen) optionsOpen = false
                    }
                    override fun onPickPhotos() = pickPhotos(host)
                    override fun onAddRecent(entry: ClipEntry) = host.addPromptImage(entry)
                    override fun onRemoveImage(id: Long) = host.removePromptImage(id)
                    override fun onImprove() = improve(host)
                    override fun onUndoImprove() {
                        val words = beforeImprove ?: return
                        stopImproving()
                        beforeImprove = null
                        prompt = TextFieldValue(words, TextRange(words.length))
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
            if (shown) imeSeen = true
            else if (imeSeen && hasWindowFocus() && !isFinishing && !picking) finish()
            ViewCompat.onApplyWindowInsets(view, insets)
        }
    }

    /** The keyboard has shown for the prompt; once it hides again, the window closes. */
    private var imeSeen = false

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
        super.onStop()
        if (!picking && !isChangingConfigurations && !isFinishing) finishNow()
    }

    override fun onDestroy() {
        stopImproving()
        AiComposerLink.host?.promptState(prompt.text.isBlank(), false, session)
        // Closed without Create (✕, Back, a tap outside, Home): the words come back next time.
        if (isFinishing && !submitted) AiComposerLink.host?.composerClosed(prompt.text, session)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PROMPT = "prompt"
        private const val EXTRA_SESSION = "session"

        /** Opens the window from the keyboard (its own task), with [prompt] already typed, for prompt [session]. */
        fun intent(context: Context, prompt: String, session: Int): Intent =
            Intent(context, AiPromptActivity::class.java)
                .putExtra(EXTRA_PROMPT, prompt)
                .putExtra(EXTRA_SESSION, session)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
