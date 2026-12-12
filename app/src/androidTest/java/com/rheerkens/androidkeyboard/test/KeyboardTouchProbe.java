package com.rheerkens.androidkeyboard.test;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.accessibilityservice.AccessibilityServiceInfo;
import java.util.ArrayList;
import java.util.List;

/** Actual IME regression probes. Touch cases use no helper IME or key-event text injection. */
public final class KeyboardTouchProbe extends Instrumentation {
    private static final int LOWKEY_CHORD = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON
        | KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON;
    private Bundle arguments;
    private UiAutomation ui;
    private com.rheerkens.androidkeyboard.settings.Settings savedSettings;
    @Override public void finish(int code, Bundle results) {
        if (savedSettings != null) {
            runOnMainSync(() -> {
                TypingProbeConfig.restore(savedSettings);
                // Instrumentation finish stops the target process; flush pending apply() writes.
                if (!getTargetContext().getSharedPreferences("settings", 0).edit().commit())
                    throw new AssertionError("Could not restore typing preferences");
            });
            savedSettings = null;
        }
        super.finish(code, results);
    }
    @Override public void onCreate(Bundle args) { super.onCreate(args); arguments = args; start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (arguments.getString("probe", "burst").equals("whisper-context")) {
                result.putString("stream", WhisperContextProbe.run(getTargetContext()));
                finish(0, result);
                return;
            }
            if (arguments.getString("probe", "burst").equals("whisper-french")) {
                result.putString("stream", WhisperContextProbe.runFrench(getTargetContext()));
                finish(0, result);
                return;
            }
            if (arguments.getString("typingDefaults", "0").equals("1")) {
                runOnMainSync(() -> savedSettings = TypingProbeConfig.configure());
                TypingProbeConfig.awaitDictionary();
            }
            if (arguments.getString("probe", "burst").equals("context-language")) {
                runOnMainSync(() -> savedSettings = TypingProbeConfig.configureEnglishAndDutch());
                TypingProbeConfig.awaitLexicon("en_US");
                TypingProbeConfig.awaitLexicon("nl");
            }
            if (arguments.getString("probe", "burst").equals("learning")
                    || arguments.getString("probe", "burst").equals("autocomplete-undo")) {
                if (arguments.getString("probe", "burst").equals("autocomplete-undo")
                        && !getTargetContext().getPackageName().endsWith(".uipreview")) {
                    throw new AssertionError("Run autocomplete-undo on an isolated -PuiPreview=true build");
                }
                runOnMainSync(() -> savedSettings = TypingProbeConfig.configureLearning());
                TypingProbeConfig.awaitDictionary();
                TypingProbeConfig.awaitLearningModel();
            }
            if (arguments.getString("probe", "burst").equals("backup")) {
                String[] report = new String[1];
                runOnMainSync(() -> report[0] = TypingProbeConfig.backupRoundTrip(getTargetContext()));
                result.putString("stream", "probe=backup " + report[0] + "\n");
                finish(0, result);
                return;
            }
            if (arguments.getString("probe", "burst").equals("compounds")) {
                runOnMainSync(() -> savedSettings = TypingProbeConfig.configureDutch());
                TypingProbeConfig.awaitDutch();
            }
            if (arguments.getString("probe", "burst").startsWith("dictation")) {
                runOnMainSync(() -> {});
                savedSettings = TypingProbeConfig.configureDictation(!arguments.getString("probe").equals("dictation"));
            }
            if (arguments.getString("probe", "burst").equals("registration")) { registration(result); return; }
            if (arguments.getString("probe", "burst").equals("correction")) { correctionBudget(result); return; }
            if (arguments.getString("probe", "burst").equals("blur")) { blur(result); return; }
            ui = getUiAutomation();
            AccessibilityServiceInfo info = ui.getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            ui.setServiceInfo(info);
            if (arguments.getString("probe", "burst").equals("key-event-passthrough")) { keyEventPassthrough(result); return; }
            if (arguments.getString("probe", "burst").equals("clipboard-shortcut")) { clipboardShortcut(result); return; }
            if (arguments.getString("probe", "burst").equals("layout")) { layout(result); return; }
            if (arguments.getString("probe", "burst").equals("latency")) { latency(result); return; }
            if (arguments.getString("probe", "burst").equals("editor-french")) { editorFrench(result); return; }
            if (arguments.getString("probe", "burst").equals("clipboard-actions")) { clipboardActions(result); return; }
            if (arguments.getString("probe", "burst").equals("text-review")) { textReview(result); return; }
            if (arguments.getString("probe", "burst").equals("focus-return")) { focusReturn(result); return; }
            if (arguments.getString("probe", "burst").equals("annotation-controls")) { annotationControls(result); return; }
            if (arguments.getString("probe", "burst").equals("last-message")) { lastMessage(result); return; }
            if (arguments.getString("probe", "burst").equals("clipboard")) { clipboard(result); return; }
            if (arguments.getString("probe", "burst").equals("number-fields")) { numberFields(result); return; }
            if (arguments.getString("probe", "burst").equals("clip-hygiene")) { clipHygiene(result); return; }
            if (arguments.getString("probe", "burst").equals("dictation-recovery")) { dictationRecovery(result, true); return; }
            if (arguments.getString("probe", "burst").equals("dictation-restart")) { dictationRecovery(result, false); return; }
            if (arguments.getString("probe", "burst").equals("dictation-shortcut")) { dictationRecovery(result, true); return; }
            startActivitySync(new Intent().setClassName(getTargetContext(), "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            AccessibilityNodeInfo launch = waitLabel("Try your keyboard");
            while (launch != null && !launch.performAction(AccessibilityNodeInfo.ACTION_CLICK)) launch = launch.getParent();
            expandKeyboard();
            waitLabel("Switch to voice typing");
            AccessibilityNodeInfo field = waitEditable();
            Bundle blank = new Bundle(); blank.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
            if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, blank)) throw new AssertionError("Cannot clear test editor");
            SystemClock.sleep(1800);
            cancelPointers();
            if (arguments.getString("steady-shift", "0").equals("1")) { waitLabel("Shift on").performAction(AccessibilityNodeInfo.ACTION_CLICK); SystemClock.sleep(300); }
            if (arguments.getString("probe", "burst").equals("numbers")) { numbers(result); return; }
            if (arguments.getString("probe", "burst").equals("placement-buttons")) { placementButtons(result); return; }
            if (arguments.getString("probe", "burst").equals("cursor-buttons")) { cursorButtons(result); return; }
            if (arguments.getString("probe", "burst").equals("context-language")) { contextLanguage(result); return; }
            if (arguments.getString("probe", "burst").equals("learning")) { learning(result); return; }
            if (arguments.getString("probe", "burst").equals("trackpad-edit")) { trackpadEdit(result); return; }
            if (arguments.getString("probe", "burst").equals("compounds")) { compounds(result); return; }
            if (arguments.getString("probe", "burst").equals("caps")) { caps(result); return; }
            if (arguments.getString("probe", "burst").equals("dictation")) { dictation(result); return; }
            if (arguments.getString("probe", "burst").startsWith("autocomplete")) { autocomplete(result); return; }
            if (arguments.getString("probe", "burst").equals("accents")) { accents(result); return; }
            if (arguments.getString("probe", "burst").equals("hold-overlap")) { holdOverlap(result); return; }
            if (arguments.getString("probe", "burst").equals("taps")) { taps(result); return; }
            Rect a = bounds(waitLabel("s")), b = bounds(waitLabel("d"));
            Bundle coordinates = new Bundle(); coordinates.putString("stream", "key s="+a+" d="+b+"\n"); sendStatus(0,coordinates);
            try (java.io.FileOutputStream f = new java.io.FileOutputStream(new java.io.File(getTargetContext().getCacheDir(), "probe-before.png"))) { ui.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,f); }
            String mode = arguments.getString("probe", "burst");
            int count = Integer.parseInt(arguments.getString("count", "30"));
            int interval = Integer.parseInt(arguments.getString("interval", "100"));
            long start = SystemClock.uptimeMillis();
            StringBuilder expected = new StringBuilder();
            for (int i=0; i<count; i++) {
                if (mode.equals("overlap") || mode.startsWith("same-key") || mode.equals("rollover")) {
                    Rect second = mode.startsWith("same-key") ? a : b;
                    long down = SystemClock.uptimeMillis();
                    touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{a});
                    SystemClock.sleep(20);
                    touch(down, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0,1}, new Rect[]{a,second});
                    SystemClock.sleep(20);
                    boolean reverse = mode.equals("same-key-reverse") || mode.equals("rollover");
                    touch(down, MotionEvent.ACTION_POINTER_UP | (reverse ? 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT : 0), new int[]{0,1}, new Rect[]{a,second});
                    SystemClock.sleep(20);
                    touch(down, MotionEvent.ACTION_UP, new int[]{reverse ? 0:1}, new Rect[]{reverse ? a:second});
                    expected.append(mode.startsWith("same-key") ? "ss" : "sd");
                } else {
                    long down = SystemClock.uptimeMillis();
                    Rect key = i%2==0 ? a:b;
                    touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{key});
                    SystemClock.sleep(20);
                    touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{key});
                    expected.append(i%2==0 ? 's':'d');
                }
                SystemClock.sleep(interval);
            }
            long injectionMs = SystemClock.uptimeMillis()-start;
            SystemClock.sleep(1800);
            cancelPointers();
            AccessibilityNodeInfo typed = waitEditable(); typed.refresh();
            String actual = String.valueOf(typed.getText());
            try (java.io.FileOutputStream f = new java.io.FileOutputStream(new java.io.File(getTargetContext().getCacheDir(), "probe-after.png"))) { ui.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,f); }
            String report = "probe="+mode+" expected="+expected.length()+" actual="+actual.length()+" injectionMs="+injectionMs+" text="+actual;
            result.putString("stream", report+"\n");
            if (!expected.toString().equals(actual.toLowerCase(java.util.Locale.ROOT))) throw new AssertionError(report);
            finish(0, result);
        } catch (Throwable e) {
            e.printStackTrace();
            try { if(ui != null) cancelPointers(); } catch(Throwable ignored) {}
            result.putString("stream", "FAIL: "+e+"\n"); finish(1, result);
        }
    }
    private void latency(Bundle result) throws Exception {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(
            getContext().getPackageName(), "com.rheerkens.androidkeyboard.test.LatencyFixtureActivity")
            .putExtra("readDelayMs", Integer.parseInt(arguments.getString("readDelayMs", "5")))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Latency fixture");
        waitLabel("Switch to voice typing");
        // typingDefaults waits for the actual dictionary publication before this fixture opens.
        SystemClock.sleep(500);
        Rect a = bounds(waitLabel("s")), b = bounds(waitLabel("d"));
        clickLabel("Reset latency counters");
        int count = Integer.parseInt(arguments.getString("count", "20"));
        int interval = Integer.parseInt(arguments.getString("interval", "40"));
        long[] releases = new long[count];
        for (int i = 0; i < count; i++) {
            Rect key = i % 2 == 0 ? a : b;
            long down = SystemClock.uptimeMillis();
            touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{key});
            SystemClock.sleep(20);
            releases[i] = SystemClock.uptimeMillis();
            touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{key});
            SystemClock.sleep(interval);
        }
        SystemClock.sleep(1500);
        if (!editorText().equalsIgnoreCase("sd".repeat(count / 2))) throw new AssertionError("Lost/reordered latency input: " + editorText());
        clickLabel("Report latency counters");
        String stats = nodes().stream().map(n -> String.valueOf(n.getText()))
            .filter(s -> s.startsWith("Latency reads=")).findFirst().orElseThrow();
        result.putString("stream", "probe=latency releases=" + java.util.Arrays.toString(releases) + " " + stats + "\n");
        finish(0, result);
    }
    private void holdOverlap(Bundle result) {
        Rect held = bounds(waitLabel("e")), typed = bounds(waitLabel("s"));
        long down = SystemClock.uptimeMillis();
        touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{held});
        SystemClock.sleep(650);
        if (!descriptionContains("Number preview: 3")) throw new AssertionError("Hold popup not open");
        touch(down, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            new int[]{0, 1}, new Rect[]{held, typed});
        SystemClock.sleep(30);
        touch(down, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            new int[]{0, 1}, new Rect[]{held, typed});
        SystemClock.sleep(100);
        if (!editorText().equalsIgnoreCase("s")) throw new AssertionError("Hold committed before release");
        if (!descriptionContains("Number preview: 3")) throw new AssertionError("Other finger dismissed hold");
        touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{held});
        SystemClock.sleep(100);
        if (!editorText().equalsIgnoreCase("s3")) throw new AssertionError("Hold result missing: " + editorText());
        result.putString("stream", "probe=hold-overlap PASS: established popup survives another typing finger\n");
        finish(0, result);
    }
    /** Query Android's parsed registration, not the XML source: disabled languages must not be advertised. */
    @SuppressWarnings("deprecation")
    private void registration(Bundle result) {
        InputMethodManager manager = getTargetContext().getSystemService(InputMethodManager.class);
        InputMethodInfo ours = manager.getInputMethodList().stream()
            .filter(info -> info.getPackageName().equals(getTargetContext().getPackageName()))
            .findFirst().orElseThrow(() -> new AssertionError("Lowkey is not registered as an input method"));
        if (ours.getSubtypeCount() != 1) throw new AssertionError("Expected one unified Lowkey entry, found " + ours.getSubtypeCount());
        InputMethodSubtype subtype = ours.getSubtypeAt(0);
        if (!subtype.getLocale().isEmpty() || !subtype.getLanguageTag().isEmpty())
            throw new AssertionError("Android must not advertise a fixed Lowkey language");
        if (!"keyboard".equals(subtype.getMode())) throw new AssertionError("Lowkey must remain a keyboard input method");
        List<InputMethodSubtype> enabled = manager.getEnabledInputMethodSubtypeList(ours, true);
        if (enabled.size() != 1 || !enabled.get(0).equals(subtype))
            throw new AssertionError("Android's enabled entries differ from the unified registration");
        result.putString("stream", "probe=registration PASS: Android exposes one language-neutral Lowkey keyboard entry\n");
        finish(0, result);
    }

    /** Opens the real editor with a generated fixture; the preview app language must be French. */
    private void editorFrench(Bundle result) throws Exception {
        android.content.Context context = getTargetContext();
        if (!context.getPackageName().endsWith(".uipreview")) {
            throw new AssertionError("Run editor-french on an isolated -PuiPreview=true build");
        }
        java.io.File dir = new java.io.File(context.getCacheDir(), "edits");
        if (!dir.exists() && !dir.mkdirs()) throw new AssertionError("Cannot create image fixture directory");
        java.io.File fixture = java.io.File.createTempFile("editor-probe-", ".png", dir);
        android.app.Activity editor = null;
        try {
            android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(320, 240, android.graphics.Bitmap.Config.ARGB_8888);
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(fixture)) {
                image.eraseColor(0xff104768);
                if (!image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new AssertionError("Cannot write image fixture");
                }
            } finally {
                image.recycle();
            }
            android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(context, context.getPackageName() + ".clipboard", fixture);
            editor = startActivitySync(new Intent()
                .setClassName(context, "com.rheerkens.androidkeyboard.editor.ImageEditorActivity")
                .setData(uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION));
            waitLabel("Modifier l’image");
            waitLabel("Ajouter une légende…");
            waitLabel("Joindre");
            waitLabel("Stylo");
            AccessibilityNodeInfo cropTool = waitLabel("Recadrer");
            while (cropTool != null && !cropTool.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                cropTool = cropTool.getParent();
            }
            if (cropTool == null) throw new AssertionError("Crop tool is not actionable");
            waitLabel("Réinitialiser le cadrage");
        } finally {
            if (editor != null) {
                android.app.Activity opened = editor;
                runOnMainSync(opened::finishAndRemoveTask);
            }
            if (!fixture.delete()) fixture.deleteOnExit();
        }
        result.putString("stream", "probe=editor-french PASS: editor title, caption, attach, pen, and crop control\n");
        finish(0, result);
    }

    private void keyEventPassthrough(Bundle result) {
        String fixture = getContext().getPackageName();
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(fixture,
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLowkeyInputWindow();
        waitHostText(fixture, "", 0);

        // Send events through Android, not via ACTION_SET_TEXT or the soft keys. These are
        // synthetic keyboard events, not evidence about physical-device or AT compatibility.
        keyboardEvent(KeyEvent.KEYCODE_A);
        keyboardEvent(KeyEvent.KEYCODE_B);
        waitHostText(fixture, "ab", 2);
        keyboardEvent(KeyEvent.KEYCODE_DPAD_LEFT);
        waitHostText(fixture, "ab", 1);
        keyboardEvent(KeyEvent.KEYCODE_DEL);
        waitHostText(fixture, "b", 0);
        keyboardEvent(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitHostText(fixture, "b", 1);
        keyboardEvent(KeyEvent.KEYCODE_ENTER);
        keyboardEvent(KeyEvent.KEYCODE_C);
        waitHostText(fixture, "b\nc", 3);

        result.putString("stream", "probe=key-event-passthrough PASS: Android keyboard events reach the multiline host with Lowkey initially visible\n");
        finish(0, result);
    }

    private void waitLowkeyInputWindow() {
        String lowkey = getTargetContext().getPackageName();
        for (int i = 0; i < 80; i++) {
            for (AccessibilityWindowInfo window : ui.getWindows()) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null && lowkey.contentEquals(root.getPackageName())) return;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Lowkey input window was not shown in the fixture");
    }

    private void keyboardEvent(int keyCode) {
        keyboardEvent(keyCode, 0);
    }

    private void keyboardEvent(int keyCode, int modifiers) {
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            KeyEvent event = new KeyEvent(down, SystemClock.uptimeMillis(), action, keyCode,
                0, modifiers, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
            if (!ui.injectInputEvent(event, true)) throw new AssertionError("Keyboard injection refused: " + keyCode);
        }
    }

    private void clipboardShortcut(Bundle result) {
        if (!getTargetContext().getPackageName().endsWith(".uipreview")) {
            throw new AssertionError("Run clipboard-shortcut on an isolated -PuiPreview=true build");
        }
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(getContext().getPackageName(),
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLowkeyInputWindow();
        tap(bounds(waitLabel("Copy text")));
        tap(bounds(waitLabel("Clear clipboard history")));
        waitLabel("Clipboard history cleared");
        tap(bounds(waitLabel("Clear clip")));
        tap(bounds(waitLabel("Copy text")));
        waitShortcutDescription("Paste copied text: MiXeD");
        tap(bounds(waitLabel("Copy marker")));
        waitShortcutDescription("Paste copied text: marker from plain field");

        keyboardEvent(KeyEvent.KEYCODE_V, LOWKEY_CHORD);
        waitShortcutDescription("Clipboard 1 of 2. marker from plain field");
        keyboardEvent(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitShortcutDescription("Clipboard 2 of 2. MiXeD");
        keyboardEvent(KeyEvent.KEYCODE_ESCAPE);
        for (int i = 0; i < 30 && descriptionContains("Clipboard 2 of 2."); i++) SystemClock.sleep(100);
        if (descriptionContains("Clipboard 2 of 2.")) throw new AssertionError("Escape didn't close clipboard");
        waitEditorText("");

        keyboardEvent(KeyEvent.KEYCODE_V, LOWKEY_CHORD);
        waitShortcutDescription("Clipboard 1 of 2. marker from plain field");
        keyboardEvent(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitShortcutDescription("Clipboard 2 of 2. MiXeD");
        keyboardEvent(KeyEvent.KEYCODE_ENTER);
        waitEditorText(ClipboardFixtureActivity.SAMPLE);
        keyboardEvent(KeyEvent.KEYCODE_V, KeyEvent.META_CTRL_ON);
        waitEditorText(ClipboardFixtureActivity.SAMPLE + "marker from plain field");

        tap(bounds(waitLabel("Password editor")));
        for (int i = 0; i < 30 && !waitEditable().isPassword(); i++) SystemClock.sleep(100);
        if (!waitEditable().isPassword()) throw new AssertionError("Password fixture had no password field");
        keyboardEvent(KeyEvent.KEYCODE_V, LOWKEY_CHORD);
        SystemClock.sleep(250);
        if (descriptionContains("Arrows to choose")) throw new AssertionError("Clipboard shortcut exposed a private field");
        result.putString("stream", "probe=clipboard-shortcut PASS: older clip selection, Esc, Enter, host Ctrl+V and sensitive field\n");
        finish(0, result);
    }

    private void waitShortcutDescription(String description) {
        for (int i = 0; i < 50; i++) {
            if (descriptionContains(description)) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Missing shortcut clipboard selection: " + description);
    }

    private void waitHostText(String fixture, String text, int cursor) {
        String observed = "no focused fixture editor";
        for (int i = 0; i < 50; i++) {
            for (AccessibilityNodeInfo node : nodes()) {
                if (fixture.contentEquals(node.getPackageName()) && node.isEditable() && node.isFocused()
                        && "Clipboard test editor".contentEquals(node.getContentDescription())) {
                    String actual = node.getText() == null ? "" : node.getText().toString();
                    int start = node.getTextSelectionStart(), end = node.getTextSelectionEnd();
                    observed = "text length " + actual.length() + ", selection " + start + "–" + end;
                    // Some Android versions omit selection metadata for an empty EditText.
                    if (text.equals(actual) && ((start == cursor && end == cursor)
                            || (text.isEmpty() && start == -1 && end == -1))) return;
                }
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Host field did not reach expected synthetic text length " + text.length()
            + " and cursor " + cursor + "; observed " + observed);
    }

    private void clipboardActions(Bundle result) {
        if (!getTargetContext().getPackageName().endsWith(".uipreview")) {
            throw new AssertionError("Run clipboard-actions on an isolated -PuiPreview=true build");
        }
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(getContext().getPackageName(),
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLabel("Switch to voice typing");
        tap(bounds(waitLabel("Image editor")));
        // The system clipboard outlives instrumentation; a previous probe can seed a text clip.
        // Set up the single-image path first, then also exercise the row with multiple clips.
        tap(bounds(waitLabel("Copy text")));
        tap(bounds(waitLabel("Clear clipboard history")));
        waitLabel("Clipboard history cleared");
        tap(bounds(waitLabel("Clear clip")));
        runOnMainSync(() -> {
            com.rheerkens.androidkeyboard.settings.Settings before = TypingProbeConfig.resetClipEditHint();
            if (savedSettings == null) savedSettings = before;
        });
        tap(bounds(waitLabel("Copy image")));
        Rect image = bounds(waitLabel("Paste copied image"));
        String hint = "Hold this image, then slide up to edit it.";
        waitLabel(hint);
        if (matchingLabel("Edit clipboard image") != null) throw new AssertionError("Unexpected edit button on thumbnail");
        if (matchingLabel("Clipboard actions") != null) throw new AssertionError("Unexpected shared clipboard menu");
        long down = SystemClock.uptimeMillis();
        touchAt(down, MotionEvent.ACTION_DOWN, image.centerX(), image.centerY());
        waitLabel("Slide up to edit");
        if (matchingLabel(hint) != null) throw new AssertionError("Editing hint obscures the preview");
        touchAt(down, MotionEvent.ACTION_UP, image.centerX(), image.centerY());
        waitLabel("Preview");
        tap(bounds(waitLabel("Close clip preview")));
        waitLabel("Paste copied image");

        if (!keyboardAction("Show clip preview")) throw new AssertionError("Missing clip preview accessibility action");
        waitLabel("Preview");
        tap(bounds(waitLabel("Close clip preview")));
        tap(bounds(waitLabel("Paste copied image")));
        waitLabel("Image received: 24x24; permission requested");

        tap(bounds(waitLabel("Plain editor")));
        waitLabel("Copied image. This field doesn't accept images");
        if (matchingLabel(hint) != null) throw new AssertionError("Editing hint repeated in another field");
        tap(bounds(waitLabel("Copy text")));
        waitLabel("Paste copied text: " + ClipboardFixtureActivity.SAMPLE);
        if (matchingLabel("Clipboard actions") != null) throw new AssertionError("Unexpected shared clipboard menu");
        tap(bounds(waitLabel("Copied image. This field doesn't accept images")));
        waitLabel("Preview");
        waitLabel("Edit");
        if (nodes().stream().anyMatch(node -> "Paste this clip".contentEquals(String.valueOf(node.getContentDescription())))) {
            throw new AssertionError("An unsupported target must not offer paste in the preview");
        }
        tap(bounds(waitLabel("Close clip preview")));
        // Return to a field that accepts images to verify the complete edit and attach flow.
        tap(bounds(waitLabel("Image editor")));
        Rect editableImage = bounds(waitLabel("Paste copied image"));
        down = SystemClock.uptimeMillis();
        touchAt(down, MotionEvent.ACTION_DOWN, editableImage.centerX(), editableImage.centerY());
        waitLabel("Slide up to edit");
        int editY = editableImage.top - Math.round(42 * getTargetContext().getResources().getDisplayMetrics().density);
        touchAt(down, MotionEvent.ACTION_MOVE, editableImage.centerX(), editY);
        waitLabel("Release to edit");
        touchAt(down, MotionEvent.ACTION_UP, editableImage.centerX(), editY);
        waitLabel("Edit image");
        tap(bounds(waitLabel("Crop")));
        tap(bounds(waitLabel("Adjust crop with buttons")));
        waitLabel("Left edge: 0 px");
        tap(bounds(waitLabel("Increase: Left edge")));
        waitLabel("Left edge: 1 px");
        tap(bounds(waitLabel("Done")));
        AccessibilityNodeInfo reset = waitLabel("Reset crop");
        while (reset != null && !reset.isClickable()) reset = reset.getParent();
        if (reset == null || !reset.isEnabled()) throw new AssertionError("Crop does not reflect button adjustment");
        setEditorText("Fixture caption");
        clickLabel("Attach");
        waitLabel("Image received: 23x24; permission requested");
        waitEditorText("Fixture caption");
        result.putString("stream", "probe=clipboard-actions PASS: one-time hint, direct paste and preview, accessibility preview, slide to edit, cropped image and caption received, no shared menu\n");
        finish(0, result);
    }

    private void textReview(Bundle result) {
        if (!getTargetContext().getPackageName().endsWith(".uipreview")) {
            throw new AssertionError("Run text-review on an isolated -PuiPreview=true build");
        }
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(getContext().getPackageName(),
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity").putExtra("reviewText", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLabel("Switch to voice typing");
        clickLabel("Copy text");
        clickLabel("Clear clipboard history");
        waitLabel("Clipboard history cleared");
        clickLabel("Clear clip");
        clickLabel("Copy long text");
        clickLabel("View full text");
        waitLabel("Close text preview");
        waitEditorText("");
        clickLabel("Close text preview");
        clickLabel("Copy review text");
        if (!keyboardAction("Show clip preview")) throw new AssertionError("Missing clip preview accessibility action");
        AccessibilityNodeInfo full = waitLabel(ClipboardFixtureActivity.REVIEW_TEXT);
        while (full != null && !full.isScrollable()) full = full.getParent();
        if (full == null || !full.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            throw new AssertionError("Full history preview must scroll");
        }
        waitEditorText("");
        clickLabel("Close clip preview");
        clickLabel("Sensitive clip");
        waitLabel("Paste copied text");
        if (descriptionContains("secret fixture") || nodes().stream().anyMatch(n ->
                String.valueOf(n.getText()).contains("secret fixture")) || matchingLabel("View full text") != null) {
            throw new AssertionError("Sensitive clip is exposed in the preview UI");
        }
        String prefix = "zorbblend";
        String first = prefix + "identicalprefixandfirstending";
        String second = prefix + "identicalprefixandsecondending";
        runOnMainSync(() -> TypingProbeConfig.addPreviewTerms(first, second));
        try {
            setEditorText(prefix);
            waitLabel("Insert " + first);
            waitLabel("Insert " + second);
            clickLabel("View full text");
            waitLabel(first);
            waitLabel(second);
            waitEditorText(prefix);
            clickLabel("Close text preview");
            clickLabel("Insert " + second);
            waitEditorText(second + " ");
        } finally {
            runOnMainSync(() -> TypingProbeConfig.removePreviewTerms(first, second));
        }
        result.putString("stream", "probe=text-review PASS: distinct suggestion endings; normal insertion; current clip preview; history scroll; no paste or sensitive leak\n");
        finish(0, result);
    }

    private void focusReturn(Bundle result) {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int attempt = 0; attempt < 2; attempt++) {
            tap(bounds(waitLabel("Try your keyboard")));
            waitLabel("Close keyboard test");
            if (attempt == 0) clickLabel("Close keyboard test");
            else {
                sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                SystemClock.sleep(450);
                sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            }
            long deadline = SystemClock.uptimeMillis() + 4_000;
            boolean restored = false;
            while (SystemClock.uptimeMillis() < deadline && !restored) {
                restored = nodes().stream().anyMatch(n -> n.isFocused() &&
                    String.valueOf(n.getContentDescription()).startsWith("Try your keyboard"));
                if (!restored) SystemClock.sleep(120);
            }
            if (!restored) throw new AssertionError("Input focus did not return to the test-sheet opener, attempt " + attempt);
        }
        result.putString("stream", "probe=focus-return PASS: input focus returns to test-sheet opener after Close and Back\n");
        finish(0, result);
    }

    private void annotationControls(Bundle result) {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(getContext().getPackageName(),
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Switch to voice typing");
        tap(bounds(waitLabel("Copy image")));
        tap(bounds(waitLabel("Copied image. This field doesn't accept images")));
        tap(bounds(waitLabel("Edit")));
        waitLabel("Edit image");
        Rect drawingArea = bounds(waitLabel("Image being edited"));
        clickLabel("Frame");
        waitLabel("Fill");
        if (!keyboardAction("Thicker") || !keyboardAction("Thinner")) {
            throw new AssertionError("Missing line width adjustments on the slider");
        }
        clickLabel("Blur");
        if (!drawingArea.equals(bounds(waitLabel("Image being edited")))) {
            throw new AssertionError("Switching drawing tools moved the image");
        }
        clickLabel("Blur");
        clickLabel("Original");
        if (matchingLabel("Image being edited") != null) throw new AssertionError("Original still offers drawing");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitLabel("Image being edited");
        clickLabel("Pen");
        tap(bounds(waitLabel("Zoom and pan")));
        waitLabel("Zoom: 100%");
        focusByTab(waitLabel("Zoom in"));
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
        waitLabel("Zoom: 125%");
        tap(bounds(waitLabel("View left")));
        tap(bounds(waitLabel("Fit")));
        waitLabel("Zoom: 100%");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        clickLabel("Annotations");
        clickLabel("Add a note");
        waitLabel("Note on the image");
        setEditorText("Fixture note");
        clickLabel("Add");
        clickLabel("Annotations");
        clickLabel("1 · Fixture note");
        waitLabel("Vertical position: 6 px");
        clickLabel("Increase: Vertical position");
        waitLabel("Vertical position: 7 px");
        clickLabel("All annotations");
        clickLabel("Add shape: Rectangle");
        waitLabel("Horizontal position: 12 px");
        // Adding a shape resizes the dialog. Activate the named control directly, as for the note
        // above, so a change in window bounds cannot send a tap to another row.
        clickLabel("Increase: Horizontal position");
        waitLabel("Horizontal position: 13 px");
        clickLabel("Increase: Width");
        waitLabel("Width: 13 px");
        clickLabel("Increase: Angle");
        waitLabel("Angle: 15°");
        tap(bounds(waitLabel("All annotations")));
        waitLabel("2 · Rectangle");
        tap(bounds(waitLabel("Close")));
        result.putString("stream", "probe=annotation-controls PASS: Tab/DPAD zoom, pan, fit, Back, shape creation, move, resize and rotation, and note positioning without dragging\n");
        finish(0, result);
    }

    private AccessibilityNodeInfo matchingLabel(String label) {
        for (AccessibilityNodeInfo node : nodes())
            if (label.equals(String.valueOf(node.getContentDescription())) || label.equals(String.valueOf(node.getText()))) return node;
        return null;
    }

    private void focusByTab(AccessibilityNodeInfo target) {
        for (int step = 0; step < 15; step++) {
            AccessibilityNodeInfo node = target;
            while (node != null) {
                if (node.refresh() && node.isFocused()) return;
                node = node.getParent();
            }
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
            SystemClock.sleep(120);
        }
        throw new AssertionError("Could not reach action with Tab: " + target.getText());
    }

    private void lastMessage(Bundle result) {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(getContext().getPackageName(),
            "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Switch to voice typing");
        tap(bounds(waitLabel("Plain editor")));
        tap(bounds(waitLabel("Copy text")));
        waitLabel("Paste copied text: " + ClipboardFixtureActivity.SAMPLE);
        tap(bounds(waitLabel("Clear clipboard history")));
        waitLabel("Clipboard history cleared");
        tap(bounds(waitLabel("Restart same editor")));
        waitLabel("Switch to voice typing");
        tap(bounds(waitLabel("Open keyboard tools")));
        tap(bounds(waitLabel("Show last message")));
        waitLabel("Clipboard history cleared");
        tap(bounds(waitLabel("Password editor")));
        tap(bounds(waitLabel("Open keyboard tools")));
        if (nodes().stream().anyMatch(node -> "Show last message".contentEquals(String.valueOf(node.getText()))
            || "Hide last message".contentEquals(String.valueOf(node.getText())))) {
            throw new AssertionError("Last message survived switching to a sensitive field");
        }
        result.putString("stream", "probe=last-message PASS: reread after editor restart, cleared for sensitive input\n");
        finish(0, result);
    }

    private void cursorButtons(Bundle result) {
        setEditorText("test");
        Bundle selection = new Bundle();
        selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 2);
        selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 2);
        if (!waitEditable().performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection))
            throw new AssertionError("Could not place cursor");
        tap(bounds(waitLabel("Open keyboard tools")));
        tap(bounds(waitLabel("Cursor and selection")));
        tap(bounds(waitLabel("Move cursor left")));
        tap(bounds(waitLabel("Extend selection")));
        tap(bounds(waitLabel("Move cursor right")));
        tap(bounds(waitLabel("Cut")));
        waitEditorText("tst");
        result.putString("stream", "probe=cursor-buttons PASS: moved cursor, extended the selection and cut without dragging\n");
        finish(0, result);
    }

    private void placementButtons(Bundle result) {
        tap(bounds(waitLabel("Open keyboard tools")));
        tap(bounds(waitLabel("Size & position")));
        tap(bounds(waitLabel("Adjust with buttons")));
        waitLabel("Adjustment: Resize top edge. Tap to change");
        int previous = bounds(waitLabel("Resize top edge")).centerY();
        tap(bounds(waitLabel("Increase: Resize top edge")));
        int updated = previous;
        for (int i = 0; i < 30 && updated == previous; i++) {
            SystemClock.sleep(60);
            updated = bounds(waitLabel("Resize top edge")).centerY();
        }
        try {
            if (updated >= previous) throw new AssertionError("Top edge did not move up: " + previous + " -> " + updated);
        } finally {
            tap(bounds(waitLabel("Decrease: Resize top edge")));
            tap(bounds(waitLabel("Finish changing keyboard size and position")));
        }
        waitLabel("Open keyboard tools");
        result.putString("stream", "probe=placement-buttons PASS: resized and restored top edge without dragging\n");
        finish(0, result);
    }

    private void clipboard(Bundle result) throws Exception {
        // Starting instrumentation force-stops the IME package. Its own activity clears that
        // stopped state before an editor in another app can bind the keyboard service again.
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(
            "com.rheerkens.androidkeyboard.test", "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLabel("Switch to voice typing");
        clickLabel("Plain editor");
        clickLabel("Clear clip");
        waitLabel("Clipboard empty");
        assertNoSuggestions();
        clickLabel("Copy text");
        clickLabel("Paste clipboard text: " + ClipboardFixtureActivity.SAMPLE);
        if (!editorText().equals(ClipboardFixtureActivity.SAMPLE)) throw new AssertionError("Text paste mismatch: expected " +
            ClipboardFixtureActivity.SAMPLE.length() + " characters, received " + editorText().length());
        setEditorText("");
        clickLabel("s");
        waitLabel("Typed word s. Long-press to add to dictionary");
        if (hasClipboardAction()) throw new AssertionError("Typing must replace clipboard with word suggestions");
        clickLabel("Copy image");
        SystemClock.sleep(500);
        if (hasClipboardAction()) throw new AssertionError("New clip interrupted a word being typed");
        setEditorText("");
        clickLabel("Clipboard image. This field doesn't accept images");
        waitLabel("This field doesn't accept images");
        if (!editorText().isEmpty()) throw new AssertionError("Unsupported image pasted a URI as text");
        clickLabel("Image editor");
        waitLabel("Paste clipboard image");
        waitLabel("Clipboard image preview");
        screenshot("clipboard-image-preview.png");
        clickLabel("Paste clipboard image");
        waitLabel("Image received: 24x24; permission requested");
        if (!editorText().isEmpty()) throw new AssertionError("Image paste changed text");
        screenshot("clipboard-image-pasted.png");
        clickLabel("Reject image");
        clickLabel("Paste clipboard image");
        waitLabel("This clip couldn't be pasted");
        if (!editorText().isEmpty()) throw new AssertionError("Rejected image changed text");
        clickLabel("Plain editor");
        clickLabel("Sensitive clip");
        waitLabel("Paste copied text");
        if (nodes().stream().anyMatch(node -> String.valueOf(node.getText()).contains("secret fixture") ||
            String.valueOf(node.getContentDescription()).contains("secret fixture"))) throw new AssertionError("Sensitive clip preview exposed its contents");
        clickLabel("Paste copied text");
        if (!editorText().equals("secret fixture")) throw new AssertionError("Sensitive text paste failed");
        clickLabel("Password editor");
        clickLabel("Copy text");
        SystemClock.sleep(500);
        if (hasClipboardAction()) throw new AssertionError("Password field exposed clipboard");
        assertNoSuggestions();
        clickLabel("Private editor");
        SystemClock.sleep(500);
        if (hasClipboardAction()) throw new AssertionError("Private field exposed clipboard");
        clickLabel("Plain editor");
        clickLabel("Clear clip");
        waitLabel("Clipboard empty");
        clickLabel("Copy text");
        waitLabel("Paste clipboard text: " + ClipboardFixtureActivity.SAMPLE);
        screenshot("clipboard-text-preview.png");
        result.putString("stream", "probe=clipboard PASS: idle/typing transitions, live clip changes, literal text, image thumbnail, image commit with URI permission, unsupported/rejected editors, sensitive clips, password/private fields, clipboard clear\n");
        finish(0,result);
    }
    /**
     * Opens each fixture field with a real tap and types a typical entry the way a person would:
     * when a character is not on the keys shown, switch layers first. Reports which keys each
     * field opened on, the taps the entry took, and the size of the first digit key used.
     */
    private void numberFields(Bundle result) throws Exception {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(
            "com.rheerkens.androidkeyboard.test", "com.rheerkens.androidkeyboard.test.NumberFieldsFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Number fields fixture");
        String[] samples = {"ok", "-12.5", "+31 6 12345678", "16/11/2026", "4826"};
        float density = getTargetContext().getResources().getDisplayMetrics().density;
        int screen = getTargetContext().getResources().getDisplayMetrics().widthPixels;
        StringBuilder report = new StringBuilder("probe=number-fields\n");
        int taps = 0, chars = 0;
        boolean ok = true;
        for (int i = 0; i < samples.length; i++) {
            String name = NumberFieldsFixtureActivity.FIELDS[i];
            tap(bounds(waitLabel(name)));
            waitLabel("Switch to voice typing");
            SystemClock.sleep(1200);
            String opened = keyFor("q") != null ? "letters" : keyFor("More symbols") != null ? "symbols"
                : keyFor("Letters") != null && keyFor("Numbers and symbols") != null ? "number pad" : "other";
            screenshot("number-fields-" + i + ".png");
            Rect[] digit = new Rect[1];
            int used = typeByKeys(samples[i], digit);
            SystemClock.sleep(400);
            AccessibilityNodeInfo field = waitLabel(name); field.refresh();
            String typed = String.valueOf(field.getText());
            boolean same = typed.equalsIgnoreCase(samples[i]);
            boolean match = same && opened.equals(i == 0 ? "letters" : "number pad");
            ok &= match;
            if (i == 2 && opened.equals("number pad")) layerCycle();
            taps += used; chars += samples[i].length();
            report.append(String.format(java.util.Locale.ROOT, "%s opened=%s chars=%d taps=%d digitKey=%s typed=%s%s\n",
                name, opened, samples[i].length(), used,
                digit[0] == null ? "-" : String.format(java.util.Locale.ROOT, "%.0fx%.0fdp(%.0f%%)",
                    digit[0].width() / density, digit[0].height() / density, 100f * digit[0].width() / screen),
                same ? "ok" : "'" + typed + "'", match ? "" : " FAIL"));
        }
        report.append("total chars=").append(chars).append(" taps=").append(taps).append('\n');
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /**
     * In a field with a number pad: ?123 opens the symbols, whose 123 key returns to the pad; ABC
     * opens the letters, whose ?123 key opens the symbols again; Space there returns to the pad.
     */
    private void layerCycle() {
        tapKey("Numbers and symbols");
        expectLayer("symbols with 123", keyFor("More symbols") != null && keyFor("Number pad") != null && keyFor("Letters") == null);
        tapKey("Number pad");
        expectLayer("number pad", keyFor("Letters") != null && keyFor("Numbers and symbols") != null && keyFor("More symbols") == null);
        tapKey("Letters");
        expectLayer("letters", keyFor("q") != null);
        tapKey("Numbers and symbols");
        expectLayer("symbols with 123", keyFor("Number pad") != null);
        tapKey(" ");
        expectLayer("number pad after Space", keyFor("Letters") != null && keyFor("More symbols") == null && keyFor("q") == null);
    }
    private void tapKey(String label) {
        AccessibilityNodeInfo key = keyFor(label);
        if (key == null) throw new AssertionError("No key " + label);
        tap(bounds(key));
        SystemClock.sleep(500);
    }
    private void expectLayer(String name, boolean shown) {
        if (!shown) throw new AssertionError("Expected the " + name);
    }
    /** Types [text] by tapping keys, switching layers when a character isn't shown. Returns the taps. */
    private int typeByKeys(String text, Rect[] firstDigit) {
        int taps = 0;
        for (char ch : text.toCharArray()) {
            String c = String.valueOf(ch);
            for (int switches = 0; ; switches++) {
                AccessibilityNodeInfo key = keyFor(c);
                if (key != null) {
                    Rect r = bounds(key);
                    if (Character.isDigit(ch) && firstDigit[0] == null) firstDigit[0] = r;
                    tap(r); taps++; SystemClock.sleep(300);
                    break;
                }
                if (switches == 3) throw new AssertionError("No key types '" + c + "'");
                AccessibilityNodeInfo layer = null;
                for (String name : Character.isLetter(ch) ? new String[]{"Letters"}
                        : new String[]{"Number pad", "Numbers and symbols", "More symbols"}) {
                    layer = keyFor(name);
                    if (layer != null) break;
                }
                if (layer == null) throw new AssertionError("No layer has '" + c + "'");
                tap(bounds(layer)); taps++; SystemClock.sleep(500);
            }
        }
        return taps;
    }
    /** The keyboard's key that types [label] (" " is Space), or a key with that description. */
    private AccessibilityNodeInfo keyFor(String label) {
        for (AccessibilityWindowInfo w : ui.getWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
            List<AccessibilityNodeInfo> out = new ArrayList<>();
            walk(w.getRoot(), out);
            for (AccessibilityNodeInfo n : out) {
                // Letter keys show capitals while Shift is on.
                String d = String.valueOf(n.getContentDescription()).toLowerCase(java.util.Locale.ROOT);
                String l = label.toLowerCase(java.util.Locale.ROOT);
                if (l.equals(" ") ? d.startsWith("space") : l.equals(",") ? d.equals(",") || d.startsWith("comma.")
                        : d.equals(l) || d.startsWith(l + ". long-press")) return n;
            }
        }
        return null;
    }
    /**
     * Copies a marker while a password field, a private field and a plain field have focus, plus
     * a 30,000-character text, then reads which of them the minimized bar offers to paste.
     */
    private void clipHygiene(Bundle result) throws Exception {
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        String run = "r" + SystemClock.uptimeMillis();
        getTargetContext().startActivity(new Intent().setClassName(
            "com.rheerkens.androidkeyboard.test", "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
            .putExtra("run", run)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Clipboard integration fixture");
        waitLabel("Switch to voice typing");
        keyboardAction("Show keyboard");
        clickLabel("Plain editor");
        clickLabel("Clear clip");
        clickLabel("Password editor");
        clickLabel("Copy marker");
        SystemClock.sleep(600);
        clickLabel("Private editor");
        clickLabel("Copy marker");
        SystemClock.sleep(600);
        clickLabel("Plain editor");
        SystemClock.sleep(800);
        // The private field's clip is still the system clip: the strip may offer it, without a preview.
        boolean previewed = descriptionContains("marker from private field " + run);
        boolean hidden = nodes().stream().anyMatch(n -> "Paste copied text".equals(String.valueOf(n.getContentDescription())));
        screenshot("clip-strip-private.png");
        clickLabel("Copy long text");
        SystemClock.sleep(600);
        clickLabel("Copy marker");
        SystemClock.sleep(600);
        // A plain clip is still offered with its preview (as the system clip or a history chip), and pastes.
        AccessibilityNodeInfo plain = null;
        for (int i = 0; i < 40 && plain == null; i++) {
            for (AccessibilityNodeInfo n : nodes()) {
                String d = String.valueOf(n.getContentDescription());
                if (d.equals("Paste clipboard text: marker from plain field " + run) || d.equals("Paste copied text: marker from plain field " + run)) plain = n;
            }
            if (plain == null) SystemClock.sleep(100);
        }
        if (plain == null) throw new AssertionError("Plain clip not offered in the strip");
        tap(bounds(plain));
        SystemClock.sleep(500);
        if (!editorText().equals("marker from plain field " + run)) throw new AssertionError("Plain clip paste: " + editorText());
        setEditorText("");
        java.util.Set<String> offered = new java.util.TreeSet<>();
        try {
            if (!keyboardAction("Minimize keyboard")) throw new AssertionError("No Minimize keyboard action");
            screenshot("clip-hygiene.png");
            for (int page = 0; page < 4; page++) {
                AccessibilityNodeInfo scroller = null;
                for (AccessibilityNodeInfo n : nodes()) {
                    String d = String.valueOf(n.getContentDescription());
                    if (d.startsWith("Paste copied text: ")) offered.add(d.substring("Paste copied text: ".length()));
                    if (n.isScrollable() && n.getChildCount() > 0 && String.valueOf(n.getChild(0).getContentDescription()).startsWith("Paste")) scroller = n;
                }
                if (scroller == null || !scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break;
                SystemClock.sleep(300);
            }
        } finally {
            keyboardAction("Show keyboard");
        }
        StringBuilder report = new StringBuilder("probe=clip-hygiene\n");
        report.append("private clip previewed in a plain field's strip: ").append(previewed ? "yes" : "no")
            .append(" expected=no; offered without preview: ").append(hidden ? "yes" : "no").append('\n');
        report.append("plain clip offered in the strip and pasted: yes\n");
        String[][] clips = {{"marker from password field", "no"}, {"marker from private field", "no"},
            {"long fixture", "no"}, {"marker from plain field", "yes"}};
        boolean ok = !previewed;
        for (String[] clip : clips) {
            boolean kept = offered.stream().anyMatch(o -> o.startsWith(clip[0] + " " + run));
            ok &= kept == clip[1].equals("yes");
            report.append(clip[0].trim()).append(": offered=").append(kept ? "yes" : "no")
                .append(" expected=").append(clip[1]).append('\n');
        }
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /** Performs the keyboard's accessibility action [label], if offered. */
    private boolean keyboardAction(String label) {
        for (AccessibilityNodeInfo n : nodes()) {
            for (AccessibilityNodeInfo.AccessibilityAction action : n.getActionList()) {
                if (label.contentEquals(String.valueOf(action.getLabel())) && n.performAction(action.getId())) {
                    SystemClock.sleep(1000);
                    return true;
                }
            }
        }
        return false;
    }
    /**
     * English (US) keyboard with Dutch also on: Dutch typos after Dutch words are fixed in Dutch,
     * while the same typo on its own (no context) is a close call left alone.
     */
    private void contextLanguage(Bundle result) {
        String[][] cases = {
            {"probleen", "probleen "},
            {"ik heb het al gezien maar probleen", "ik heb het al gezien maar probleem "},
            {"wpord", "wpord "},
            {"dat is een heel lang wpord", "dat is een heel lang woord "},
        };
        StringBuilder report = new StringBuilder("probe=context-language\n");
        boolean ok = true;
        for (String[] c : cases) {
            setEditorText(c[0], 2500);
            tap(bounds(waitLabel("Space")));
            SystemClock.sleep(600);
            String actual = editorText();
            boolean match = actual.equals(c[1]);
            ok &= match;
            report.append("'").append(c[0]).append("' + Space -> '").append(actual).append("'").append(match ? "" : " FAIL expected '" + c[1] + "'").append('\n');
        }
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /**
     * With learning on: words typed with Space are learned, and the strip then predicts the next
     * word after the same words, which a tap inserts. Forgets it all afterwards.
     */
    private void learning(Bundle result) {
        try {
            for (String text : new String[]{"I will send", "Then I will send"}) {
                setEditorText(text, 1500);
                tap(bounds(waitLabel("Space")));
                SystemClock.sleep(800);
            }
            setEditorText("Ok. I will", 1500);
            tap(bounds(waitLabel("Space")));
            SystemClock.sleep(1500);
            boolean predicted = descriptionContains("Insert send");
            String report = "probe=learning predicted 'send' after 'I will': " + (predicted ? "yes" : "no");
            if (predicted) {
                clickLabel("Insert send");
                SystemClock.sleep(500);
                report += "; tapped -> '" + editorText() + "'";
            }
            result.putString("stream", report + "\n");
            if (!predicted || !editorText().equals("Ok. I will send ")) throw new AssertionError(report);
            finish(0, result);
        } finally {
            runOnMainSync(TypingProbeConfig::forgetLearning);
        }
    }
    /**
     * Sliding a finger left from the pointing stick (the red nub on G's corner) moves the cursor; a tap
     * on it types the key under the finger. G itself only types: a slide from it doesn't move the cursor, and taps on it type g, also
     * when they drift a little, overlap the next key or are held still. Space doesn't slide.
     * Keyboard tools' editing row selects, copies, pastes and undoes in the field.
     */
    private void trackpadEdit(Bundle result) throws Exception {
        float dp = getTargetContext().getResources().getDisplayMetrics().density;
        StringBuilder report = new StringBuilder("probe=trackpad-edit\n");
        boolean ok = true;
        setEditorText("hello world", 1500);
        AccessibilityNodeInfo field = waitEditable(); field.refresh();

        Rect nub = bounds(waitLabel("Pointing stick"));
        float x = nub.centerX(), y = nub.centerY();
        long down = SystemClock.uptimeMillis();
        touchAt(down, MotionEvent.ACTION_DOWN, x, y);
        // At the default speed: 25 dp start the slide (2 characters), the next 20 dp move 2 a step (4 more).
        for (int i = 1; i <= 9; i++) { SystemClock.sleep(25); touchAt(down, MotionEvent.ACTION_MOVE, x - i * 5 * dp, y); }
        SystemClock.sleep(25);
        touchAt(down, MotionEvent.ACTION_UP, x - 45 * dp, y);
        SystemClock.sleep(600);
        String text = editorText();
        // The field doesn't report its cursor to accessibility: a typed letter shows where it is.
        tap(bounds(waitLabel("x")));
        SystemClock.sleep(600);
        String marked = editorText();
        boolean slid = text.equals("hello world") && marked.length() == 12 && marked.indexOf('x') >= 3 && marked.indexOf('x') <= 7;
        ok &= slid;
        report.append("slide 45 dp left from the nub, then x: '").append(text).append("' -> '").append(marked).append("'")
            .append(slid ? "" : " FAIL").append('\n');

        // A slide from the middle of G is no slide: the cursor stays at the end (G may type its g).
        setEditorText("hello world", 1200);
        Rect g = bounds(waitLabel("g"));
        x = g.centerX(); y = g.centerY();
        long fromG = SystemClock.uptimeMillis();
        touchAt(fromG, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 1; i <= 13; i++) { SystemClock.sleep(25); touchAt(fromG, MotionEvent.ACTION_MOVE, x - i * 5 * dp, y); }
        SystemClock.sleep(25);
        touchAt(fromG, MotionEvent.ACTION_UP, x - 65 * dp, y);
        SystemClock.sleep(600);
        tap(bounds(waitLabel("x")));
        SystemClock.sleep(600);
        String gSlid = editorText();
        boolean gStill = gSlid.startsWith("hello world") && gSlid.endsWith("x");
        ok &= gStill;
        report.append("slide 65 dp left from G, then x: '").append(gSlid).append("'").append(gStill ? "" : " FAIL").append('\n');

        // A tap on the dot types the key it lands on (one of the four around it); a tap beside it, in H's
        // corner and still on the stick, types h.
        setEditorText("", 1200);
        tap(nub); SystemClock.sleep(400);
        float hx = nub.centerX() + 8 * dp, hy = nub.centerY() - 8 * dp;
        long beside = SystemClock.uptimeMillis();
        touchAt(beside, MotionEvent.ACTION_DOWN, hx, hy);
        SystemClock.sleep(40);
        touchAt(beside, MotionEvent.ACTION_UP, hx, hy);
        SystemClock.sleep(600);
        String nubTaps = editorText();
        boolean nubTap = nubTaps.length() == 2 && "ghvb".indexOf(Character.toLowerCase(nubTaps.charAt(0))) >= 0
            && Character.toLowerCase(nubTaps.charAt(1)) == 'h';
        ok &= nubTap;
        report.append("tap on the dot, then 8 dp up-right of it: '").append(nubTaps).append("'").append(nubTap ? "" : " FAIL").append('\n');

        // Taps on G type g: a still tap, one that drifts 8 dp, one held still past
        // the long-press time (G has no accents in English), and one overlapped by the next key.
        setEditorText("", 1200);
        tap(g); SystemClock.sleep(300);
        long drift = SystemClock.uptimeMillis();
        touchAt(drift, MotionEvent.ACTION_DOWN, x, y);
        SystemClock.sleep(30); touchAt(drift, MotionEvent.ACTION_MOVE, x + 4 * dp, y + 3 * dp);
        SystemClock.sleep(30); touchAt(drift, MotionEvent.ACTION_MOVE, x + 8 * dp, y + 4 * dp);
        SystemClock.sleep(30); touchAt(drift, MotionEvent.ACTION_UP, x + 8 * dp, y + 4 * dp);
        SystemClock.sleep(300);
        long held = SystemClock.uptimeMillis();
        touchAt(held, MotionEvent.ACTION_DOWN, x, y);
        SystemClock.sleep(800);
        touchAt(held, MotionEvent.ACTION_UP, x, y);
        SystemClock.sleep(300);
        Rect h = bounds(waitLabel("h"));
        long both = SystemClock.uptimeMillis();
        touchAt(both, MotionEvent.ACTION_DOWN, new int[]{0}, new float[][]{{x, y}});
        SystemClock.sleep(40);
        touchAt(both, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0, 1},
            new float[][]{{x, y}, {h.centerX(), h.centerY()}});
        SystemClock.sleep(40);
        touchAt(both, MotionEvent.ACTION_POINTER_UP, new int[]{0, 1}, new float[][]{{x, y}, {h.centerX(), h.centerY()}});
        SystemClock.sleep(40);
        touchAt(both, MotionEvent.ACTION_UP, new int[]{1}, new float[][]{{h.centerX(), h.centerY()}});
        SystemClock.sleep(600);
        String taps = editorText();
        // The empty field capitalizes the first letter.
        boolean gTyped = taps.equalsIgnoreCase("ggggh");
        ok &= gTyped;
        report.append("G taps (still, drifting, held, overlapped by h): '").append(taps).append("'").append(gTyped ? "" : " FAIL").append('\n');

        // Space only types: a slide along it moves nothing and types one space.
        // An empty field, so autocorrect has no word to change on Space.
        setEditorText("", 1200);
        Rect space = bounds(waitLabel("Space"));
        float sx = space.left + space.width() * 0.75f, sy = space.centerY();
        long spaceDown = SystemClock.uptimeMillis();
        touchAt(spaceDown, MotionEvent.ACTION_DOWN, sx, sy);
        for (int i = 1; i <= 6; i++) { SystemClock.sleep(25); touchAt(spaceDown, MotionEvent.ACTION_MOVE, sx - i * 5 * dp, sy); }
        touchAt(spaceDown, MotionEvent.ACTION_UP, sx - 30 * dp, sy);
        SystemClock.sleep(600);
        String spaced = editorText();
        boolean spaceTypes = spaced.equals(" ");
        ok &= spaceTypes;
        report.append("slide 30 dp on Space: '' -> '").append(spaced).append("'").append(spaceTypes ? "" : " FAIL").append('\n');

        // A selecting slide whose nub goes away (another finger opens the symbols) still ends:
        // back on the letters, the next slide without Shift moves without selecting.
        setEditorText("hello world", 1200);
        tap(bounds(waitLabel("Shift"))); SystemClock.sleep(300);
        nub = bounds(waitLabel("Pointing stick")); x = nub.centerX(); y = nub.centerY();
        Rect symbols = bounds(waitLabel("Numbers and symbols"));
        long sel = SystemClock.uptimeMillis();
        touchAt(sel, MotionEvent.ACTION_DOWN, new int[]{0}, new float[][]{{x, y}});
        // About eleven characters selected at the default speed, more than the plain slide below moves.
        for (int i = 1; i <= 14; i++) { SystemClock.sleep(25); touchAt(sel, MotionEvent.ACTION_MOVE, new int[]{0}, new float[][]{{x - i * 5 * dp, y}}); }
        float fx = x - 70 * dp;
        touchAt(sel, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0, 1},
            new float[][]{{fx, y}, {symbols.centerX(), symbols.centerY()}});
        SystemClock.sleep(60);
        touchAt(sel, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0, 1},
            new float[][]{{fx, y}, {symbols.centerX(), symbols.centerY()}});
        SystemClock.sleep(400);
        touchAt(sel, MotionEvent.ACTION_UP, new int[]{0}, new float[][]{{fx, y}});
        SystemClock.sleep(500);
        boolean switched = keyFor("Letters") != null;
        if (switched) tapKey("Letters");
        SystemClock.sleep(500);
        // An ordinary slide (no Shift) must only move: a slide left unfinished would keep selecting.
        nub = bounds(waitLabel("Pointing stick")); x = nub.centerX(); y = nub.centerY();
        long plain = SystemClock.uptimeMillis();
        touchAt(plain, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 1; i <= 6; i++) { SystemClock.sleep(25); touchAt(plain, MotionEvent.ACTION_MOVE, x + i * 5 * dp, y); }
        touchAt(plain, MotionEvent.ACTION_UP, x + 30 * dp, y);
        SystemClock.sleep(600);
        // Selected text would be replaced by x.
        tap(bounds(waitLabel("x")));
        SystemClock.sleep(600);
        String afterSlide = editorText();
        boolean ended = switched && afterSlide.length() == 12;
        ok &= ended;
        report.append("selecting slide, symbols opened mid-slide, back to letters, plain slide right and x: switched=").append(switched)
            .append(" -> '").append(afterSlide).append("'").append(ended ? "" : " FAIL").append('\n');
        setEditorText("hello world", 1200);
        // Editing row under Keyboard tools (hold the microphone).
        Rect mic = bounds(waitLabel("Switch to voice typing"));
        long hold = SystemClock.uptimeMillis();
        touchAt(hold, MotionEvent.ACTION_DOWN, mic.centerX(), mic.centerY());
        SystemClock.sleep(800);
        touchAt(hold, MotionEvent.ACTION_UP, mic.centerX(), mic.centerY());
        SystemClock.sleep(800);
        screenshot("trackpad-tools.png");
        boolean tools = descriptionContains("Select all");
        report.append("editing row in Keyboard tools: ").append(tools ? "yes" : "no").append('\n');
        if (tools) {
            // Where the buttons are, read once: the accessibility tree can lag behind after an edit.
            java.util.Map<String, Rect> button = new java.util.HashMap<>();
            for (String label : new String[]{"Select all", "Cut", "Copy", "Paste", "Undo"}) button.put(label, bounds(waitLabel(label)));
            tap(button.get("Select all")); SystemClock.sleep(500);
            field = waitEditable(); field.refresh();
            boolean all = field.getTextSelectionStart() == 0 && field.getTextSelectionEnd() == 11 || field.getTextSelectionStart() < 0;
            tap(button.get("Copy")); SystemClock.sleep(500);
            tap(button.get("Cut")); SystemClock.sleep(500);
            boolean cut = editorText().isEmpty();
            tap(button.get("Paste")); SystemClock.sleep(500);
            tap(button.get("Paste")); SystemClock.sleep(500);
            boolean pasted = editorText().equals("hello worldhello world");
            tap(button.get("Undo")); SystemClock.sleep(500);
            String undone = editorText();
            report.append("select all ").append(all).append(", cut -> '").append(cut ? "" : editorText()).append("' ").append(cut)
                .append(", paste twice ").append(pasted).append(", undo in this Compose field -> '").append(undone).append("'").append('\n');
            ok &= all && cut && pasted;
            keyboardTools("Show keyboard");
            // Undo in an ordinary Android text field (the clipboard test app's).
            getTargetContext().startActivity(new Intent().setClassName(
                "com.rheerkens.androidkeyboard.test", "com.rheerkens.androidkeyboard.test.ClipboardFixtureActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            waitLabel("Clipboard integration fixture");
            waitLabel("Switch to voice typing");
            clickLabel("Plain editor");
            for (String k : new String[]{"a", "b"}) { tap(bounds(waitLabel(k))); SystemClock.sleep(400); }
            String typed = editorText();
            Rect mic2 = bounds(waitLabel("Switch to voice typing"));
            long hold2 = SystemClock.uptimeMillis();
            touchAt(hold2, MotionEvent.ACTION_DOWN, mic2.centerX(), mic2.centerY());
            SystemClock.sleep(800);
            touchAt(hold2, MotionEvent.ACTION_UP, mic2.centerX(), mic2.centerY());
            SystemClock.sleep(800);
            tap(bounds(waitLabel("Undo"))); SystemClock.sleep(600);
            String afterUndo = editorText();
            boolean undid = afterUndo.length() < typed.length();
            report.append("undo in an Android text field: '").append(typed).append("' -> '").append(afterUndo).append("'")
                .append(undid ? "" : " FAIL").append('\n');
            ok &= undid;
            keyboardTools("Show keyboard");
        } else ok = false;
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /** Closes Keyboard tools if open: its own tile, or Android's Back. */
    private void keyboardTools(String close) {
        for (AccessibilityNodeInfo n : nodes()) {
            if (close.equals(String.valueOf(n.getContentDescription())) || "Close keyboard tools".equals(String.valueOf(n.getContentDescription()))) {
                n.performAction(AccessibilityNodeInfo.ACTION_CLICK); SystemClock.sleep(400); return;
            }
        }
    }
    /** Dutch keyboard: a compound the word list lacks stays, and a slip in one of its parts is repaired. */
    private void compounds(Bundle result) {
        String[][] cases = {
            {"thuiswerkdag", "thuiswerkdag "},
            {"toetsenbordinstellingen", "toetsenbordinstellingen "},
            {"toetsenbrodinstellingen", "toetsenbordinstellingen "},
            {"klembordgeschiedenus", "klembordgeschiedenis "},
        };
        StringBuilder report = new StringBuilder("probe=compounds\n");
        boolean ok = true;
        for (String[] c : cases) {
            setEditorText(c[0], 3000);
            tap(bounds(waitLabel("Space")));
            SystemClock.sleep(700);
            String actual = editorText();
            boolean match = actual.equals(c[1]);
            ok &= match;
            report.append("'").append(c[0]).append("' + Space -> '").append(actual).append("'").append(match ? "" : " FAIL").append('\n');
        }
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /** Shift turns on at a sentence start and off elsewhere, as the editor's own caps mode says. */
    private void caps(Bundle result) {
        String[][] cases = {{"", "A"}, {"hello. ", "hello. A"}, {"hello ", "hello a"},
            {"Mr. Smith said e.g. ", "Mr. Smith said e.g. a"}, {"line one\n", "line one\nA"}};
        StringBuilder report = new StringBuilder("probe=caps\n");
        boolean ok = true;
        for (String[] c : cases) {
            setEditorText(c[0], 1200);
            tap(bounds(waitLabel("a")));
            SystemClock.sleep(600);
            String actual = editorText();
            boolean match = actual.equals(c[1]);
            ok &= match;
            report.append("'").append(c[0].replace("\n", "\\n")).append("' + a -> '").append(actual.replace("\n", "\\n")).append("'")
                .append(match ? "" : " FAIL").append('\n');
        }
        result.putString("stream", report.toString());
        if (!ok) throw new AssertionError(report.toString());
        finish(0, result);
    }
    /**
     * Dictates each debug test clip: the clip plays, then 2.5 s of quiet as a speaker pauses before
     * Stop. Reports whether words showed before Stop and how long the text took after it.
     */
    private void dictation(Bundle result) {
        int count = Integer.parseInt(arguments.getString("count", "4"));
        StringBuilder report = new StringBuilder("probe=dictation\n");
        long[] waits = new long[count];
        for (int i = 0; i < count; i++) {
            setEditorText("", 800);
            tap(bounds(waitLabel("Switch to voice typing")));
            Rect stop = bounds(waitLabel("Stop and insert text"));
            SystemClock.sleep(6_500 + 2_500);
            String beforeStop = editorText();
            long stopAt = SystemClock.uptimeMillis();
            tap(stop);
            String text = "";
            while (SystemClock.uptimeMillis() - stopAt < 30_000) {
                if (!descriptionContains("Stop and insert text") && !(text = editorText()).isEmpty()) break;
                SystemClock.sleep(20);
            }
            waits[i] = SystemClock.uptimeMillis() - stopAt;
            report.append("clip ").append(i + 1).append(": before Stop '").append(beforeStop).append("'; ")
                .append(waits[i]).append(" ms after Stop -> '").append(text).append("'\n");
            SystemClock.sleep(1_000);
        }
        java.util.Arrays.sort(waits);
        report.append("median wait after Stop ").append(waits[count / 2]).append(" ms\n");
        result.putString("stream", report.toString());
        finish(0, result);
    }

    private void dictationRecovery(Bundle result, boolean reject) {
        boolean shortcut = arguments.getString("probe").equals("dictation-shortcut");
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(
            getContext().getPackageName(), "com.rheerkens.androidkeyboard.test.LatencyFixtureActivity")
            .putExtra("readDelayMs", 0).putExtra("voiceFixture", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Latency fixture");
        expandKeyboard();
        setEditorText("Fixture marker");
        if (shortcut) {
            keyboardEvent(KeyEvent.KEYCODE_D, LOWKEY_CHORD);
            waitLabel("Stop and insert text");
            keyboardEvent(KeyEvent.KEYCODE_D, LOWKEY_CHORD | KeyEvent.META_SHIFT_ON);
            waitLabel("Switch to voice typing");
            waitEditorText("Fixture marker");
            keyboardEvent(KeyEvent.KEYCODE_D, LOWKEY_CHORD);
        } else tap(bounds(waitLabel("Switch to voice typing")));
        waitLabel("Stop and insert text");
        if (!reject) clickLabel("Restart input connection");
        SystemClock.sleep(8_500);
        if (reject) clickLabel("Move cursor on final check");
        if (shortcut) keyboardEvent(KeyEvent.KEYCODE_D, LOWKEY_CHORD);
        else tap(bounds(waitLabel("Stop and insert text")));
        if (reject) {
            AccessibilityNodeInfo insert = waitLabel("Insert recovered dictation");
            waitEditorText("Fixture marker");
            if (shortcut) keyboardEvent(KeyEvent.KEYCODE_R, LOWKEY_CHORD);
            else tap(bounds(insert));
        }
        for (int i = 0; i < 80 && "Fixture marker".equals(editorText()); i++) SystemClock.sleep(100);
        if (editorText().trim().equals("Fixture marker") ||
                !(reject ? editorText().endsWith(" Fixture marker") : editorText().startsWith("Fixture marker "))) {
            throw new AssertionError("Dictation was not inserted at the selected caret");
        }
        SystemClock.sleep(200);
        if (descriptionContains("Insert recovered dictation")) throw new AssertionError("Recovery wasn't consumed");
        result.putString("stream", shortcut
            ? "probe=dictation-shortcut PASS: started, cancelled, stopped and recovered using only shortcut keys\n" : reject
            ? "probe=dictation-recovery PASS: moved caret, manual insertion, consumed once\n"
            : "probe=dictation-restart PASS: same editor restarted, dictation inserted normally\n");
        finish(0, result);
    }

    private void selectEditor(int start, int end) {
        Bundle selection = new Bundle();
        selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start);
        selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end);
        if (!waitEditable().performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)) {
            throw new AssertionError("Could not move cursor");
        }
    }
    /**
     * The keyboard as the system's font size and layout direction leave it: saves a screenshot and
     * checks that the letters run left to right (q left of p, a left of l).
     */
    private void layout(Bundle result) throws Exception {
        // The latency test app's editor gets the keyboard at once, whatever the app's own screens look like.
        startActivitySync(new Intent().setClassName(getTargetContext(),
            "com.rheerkens.androidkeyboard.companion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        getTargetContext().startActivity(new Intent().setClassName(
            getContext().getPackageName(), "com.rheerkens.androidkeyboard.test.LatencyFixtureActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitLabel("Latency fixture");
        waitLabel("Switch to voice typing");
        SystemClock.sleep(1500);
        Rect q = bounds(waitLabel("q")), p = bounds(waitLabel("p")), a = bounds(waitLabel("a")), l = bounds(waitLabel("l"));
        screenshot("keyboard-layout.png");
        android.content.res.Configuration config = getTargetContext().getResources().getConfiguration();
        boolean ltr = q.centerX() < p.centerX() && a.centerX() < l.centerX();
        String report = "probe=layout fontScale=" + config.fontScale + " systemDirection=" +
            (config.getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL ? "rtl" : "ltr") +
            " q=" + q.centerX() + " p=" + p.centerX() + " keys " + (ltr ? "left to right" : "MIRRORED");
        result.putString("stream", report + "\n");
        if (!ltr) throw new AssertionError(report);
        finish(0, result);
    }
    private void clickLabel(String label) {
        AccessibilityNodeInfo node = waitLabel(label);
        while (node != null && !node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) node = node.getParent();
        if (node == null) throw new AssertionError("Cannot click " + label);
        SystemClock.sleep(180);
    }
    private void setEditorText(String text) {
        setEditorText(text, 300);
    }
    private void setEditorText(String text, long settleMs) {
        Bundle value = new Bundle(); value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (!waitEditable().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, value)) throw new AssertionError("Cannot edit fixture");
        SystemClock.sleep(settleMs);
    }
    private boolean hasClipboardAction() {
        return nodes().stream().anyMatch(node -> String.valueOf(node.getContentDescription()).startsWith("Paste clipboard") ||
            String.valueOf(node.getContentDescription()).startsWith("Clipboard image.") ||
            String.valueOf(node.getContentDescription()).equals("Paste copied text"));
    }
    private void assertNoSuggestions() {
        if (nodes().stream().anyMatch(node -> String.valueOf(node.getContentDescription()).startsWith("Insert ") ||
            String.valueOf(node.getContentDescription()).startsWith("Typed word "))) throw new AssertionError("Idle strip still shows dictionary suggestions");
    }
    private void screenshot(String filename) throws Exception {
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(getTargetContext().getCacheDir(), filename))) {
            ui.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream);
        }
    }
    private void autocomplete(Bundle result) throws Exception {
        if (arguments.getString("probe", "").equals("autocomplete-edit")) {
            setEditorText("Meeting, tomorrow");
            selectEditor(4, 4);
            tap(bounds(waitLabel("Insert Meeting")));
            waitEditorText("Meeting, tomorrow");
            setEditorText("Meetings tomorrow");
            selectEditor(4, 4);
            tap(bounds(waitLabel("Insert Meeting")));
            waitEditorText("Meeting tomorrow");
            setEditorText("Hello");
            selectEditor(2, 5);
            SystemClock.sleep(300);
            assertNoSuggestions();
            tap(bounds(waitLabel(".")));
            waitEditorText("He.");

            getTargetContext().startActivity(new Intent().setClassName(
                getContext().getPackageName(), "com.rheerkens.androidkeyboard.test.NumberFieldsFixtureActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            waitLabel("Number fields fixture");
            for (String field : new String[]{"URL field", "No suggestions field"}) {
                tap(bounds(waitLabel(field)));
                expandKeyboard();
                typeByKeys("dont.", new Rect[1]);
                AccessibilityNodeInfo editor = waitLabel(field);
                editor.refresh();
                if (!"dont.".equals(String.valueOf(editor.getText()))) {
                    throw new AssertionError("Literal field changed the typed address: " + editor.getText());
                }
                if (descriptionContains("Insert Don't") || descriptionContains("Insert don't")) {
                    throw new AssertionError("Literal field exposed a correction");
                }
            }
            result.putString("stream", "probe=autocomplete-edit PASS: whole word, selection, punctuation, existing space, and literal editors\n");
            finish(0, result);
            return;
        }
        if (arguments.getString("probe", "").equals("autocomplete-undo")) {
            // First word: the personal model has nothing to unlearn, but undo must still work.
            setEditorText("Tyoing");
            waitLabel("Insert Typing");
            tap(bounds(waitLabel("Space")));
            waitEditorText("Typing ");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("Tyoing");
            tap(bounds(waitLabel("Space")));
            waitEditorText("Tyoing ");

            // Simulate the host app clearing a sent message without switching input fields.
            setEditorText("Fucntion");
            waitLabel("Insert Function");
            tap(bounds(waitLabel("Space")));
            waitEditorText("Function ");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("Fucntion");
            setEditorText("");
            setEditorText("Teh");
            waitLabel("Insert The");
            tap(bounds(waitLabel("Space")));
            waitEditorText("The ");

            // Both "teh" and "tehe" would normally be corrected to "the".
            setEditorText("please teh");
            waitLabel("Insert the");
            tap(bounds(waitLabel("Space")));
            waitEditorText("please the ");
            if (!TypingProbeConfig.learnedAfter("please", "the")) throw new AssertionError("Correction was not learned");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("please teh");
            if (TypingProbeConfig.learnedAfter("please", "the")) throw new AssertionError("Undone correction is still learned");
            tap(bounds(waitLabel("e")));
            waitEditorText("please tehe");
            waitLabel("Insert the");
            tap(bounds(waitLabel("Space")));
            waitEditorText("please tehe ");

            for (char c : "recieve".toCharArray()) tap(bounds(waitLabel(String.valueOf(c))));
            waitLabel("Insert receive");
            tap(bounds(waitLabel("Space")));
            waitEditorText("please tehe receive ");

            setEditorText("please adress");
            waitLabel("Insert address");
            tap(bounds(waitLabel(".")));
            waitEditorText("please address.");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("please adress");
            tap(bounds(waitLabel("s")));
            waitLabel("Insert address");
            tap(bounds(waitLabel(".")));
            waitEditorText("please adresss.");

            // Undoing a double-space period after a number must not reject or unlearn a word.
            byte[] modelBefore = TypingProbeConfig.learningSnapshot();
            setEditorText("5");
            Rect space = bounds(waitLabel("Space"));
            tap(space);
            tap(space);
            waitEditorText("5. ");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("5 ");
            if (!java.util.Arrays.equals(modelBefore, TypingProbeConfig.learningSnapshot())) {
                throw new AssertionError("Double-space period changed learned words or rejections");
            }
            result.putString("stream", "probe=autocomplete-undo PASS: sentence start, host reset, continued edit, next word, punctuation, and double-space period\n");
            finish(0, result);
            return;
        }
        if (arguments.getString("probe", "").equals("autocomplete-miss")) {
            setEditorText("please ");
            try (AutoCloseable blocked = TypingProbeConfig.blockSuggestions()) {
                setEditorText("please recieve");
                tap(bounds(waitLabel("Space")));
                waitEditorText("please recieve ");
            }
            SystemClock.sleep(500);
            waitEditorText("please recieve ");
            result.putString("stream", "probe=autocomplete-miss PASS: no synchronous correction with workers blocked; no late replacement\n");
            finish(0, result);
            return;
        }
        if (arguments.getString("probe", "").equals("autocomplete-stale")) {
            for (String previous : new String[]{"please recieve", "please functon", "please tyoing"}) {
                setEditorText(previous, 0);
                setEditorText("please hello", 0);
                SystemClock.sleep(500);
                tap(bounds(waitLabel("Space")));
                waitEditorText("please hello ");
            }
            setEditorText("please recieve known");
            Bundle selection = new Bundle();
            selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 14);
            selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 14);
            if (!waitEditable().performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection))
                throw new AssertionError("Could not move cursor");
            waitLabel("Insert receive");
            tap(bounds(waitLabel("Space")));
            waitEditorText("please receive  known");
            tap(bounds(waitLabel("Backspace")));
            waitEditorText("please recieve known");
            result.putString("stream", "probe=autocomplete-stale PASS: replaced input and cursor move invalidate stale work; middle-of-text correction undo\n");
            finish(0, result);
            return;
        }
        if (arguments.getString("probe", "").equals("autocomplete-boundaries")) {
            for (String[] example : new String[][]{{"teh", "the", "."}, {"recieve", "receive", ","}, {"tyoing", "typing", "."}}) {
                setEditorText("please " + example[0]);
                // This is the cache-hit test. Cache misses intentionally preserve the word.
                waitLabel("Insert " + example[1]);
                tap(bounds(waitLabel(example[2])));
                waitEditorText("please " + example[1] + example[2]);
                tap(bounds(waitLabel("Backspace")));
                waitEditorText("please " + example[0]);
                tap(bounds(waitLabel(example[2])));
                waitEditorText("please " + example[0] + example[2]);
            }
            for (String keep : new String[]{"their", "kotlin", "ViewModel", "https://teh", "user@teh"}) {
                setEditorText("please " + keep);
                tap(bounds(waitLabel(".")));
                waitEditorText("please " + keep + ".");
            }
            result.putString("stream", "probe=autocomplete-boundaries PASS: punctuation correction, immediate undo, rejection, known words, code and URLs\n");
            finish(0, result);
            return;
        }
        if (arguments.getString("probe", "").equals("autocomplete-refresh")) {
            completionRefresh();
            result.putString("stream", "probe=autocomplete-refresh PASS: completion tap survives a refresh with the same word and candidate\n");
            finish(0, result);
            return;
        }
        String[][] cases = {{"teh", "the"}, {"recieve", "receive"}, {"fucntion", "function"},
            {"autoxomplete", "autocomplete"}, {"autocoreecrs", "autocorrects"}, {"tyoing", "typing"},
            {"omputer", "computer"}, {"acomputer", "computer"}};
        java.util.Map<Character, Rect> keys = new java.util.HashMap<>();
        setEditorText("please ");
        for (String letter : "abcdefghijklmnopqrstuvwxyz".split("")) {
            keys.put(letter.charAt(0), bounds(waitLabel(letter)));
        }
        Rect space = bounds(waitLabel("Space"));
        int interval = Integer.parseInt(arguments.getString("interval", "100"));
        for (String[] example : cases) {
            setEditorText("please ");
            for (char letter : example[0].toCharArray()) { tap(keys.get(letter)); SystemClock.sleep(interval); }
            if (interval >= 50) waitLabel("Insert " + example[1]);
            tap(space);
            waitEditorText("please " + example[1] + " ");
        }
        setEditorText("please ");
        for (char letter : "receiv".toCharArray()) { tap(keys.get(letter)); SystemClock.sleep(interval); }
        tap(bounds(waitLabel("Insert receive")));
        waitEditorText("please receive ");
        result.putString("stream", "probe=autocomplete PASS: real key taps, eight Space corrections, and tapping a word completion; interval=" + interval + "ms\n");
        finish(0, result);
    }
    private void completionRefresh() {
        cleanupAutocompleteProbeTerms();
        setEditorText("please receiv");
        Rect suggestion = bounds(waitLabel("Insert receive"));
        long down = SystemClock.uptimeMillis();
        touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{suggestion});
        SystemClock.sleep(50);
        try {
            runOnMainSync(() -> {
                com.rheerkens.androidkeyboard.AppGraph.INSTANCE.getDictionary().addTerm("zzAutocompleteProbe" + down);
            });
            SystemClock.sleep(200);
            // Release before querying accessibility; querying every node can turn a short
            // touch into an unrelated long-press on slower emulators.
            touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{suggestion});
            if (!waitEditable().isFocused()) throw new AssertionError("Editor changed during refresh");
            waitEditorText("please receive ");
        } finally {
            cleanupAutocompleteProbeTerms();
        }
    }
    private void cleanupAutocompleteProbeTerms() {
        runOnMainSync(() -> {
            com.rheerkens.androidkeyboard.dictionary.DictionaryStore dictionary = com.rheerkens.androidkeyboard.AppGraph.INSTANCE.getDictionary();
            for (com.rheerkens.androidkeyboard.dictionary.PersonalTerm term : dictionary.getState().getValue().getTerms()) {
                if (term.getText().matches("zzAutocompleteProbe[0-9]+")) dictionary.deleteTerm(term.getId());
            }
            // Instrumentation finish force-stops the app, so wait for pending apply() writes.
            if (!getTargetContext().getSharedPreferences("dictionary", 0).edit().commit()) {
                throw new AssertionError("Could not flush temporary dictionary cleanup");
            }
        });
    }
    private void tap(Rect key) {
        long down = SystemClock.uptimeMillis();
        touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{key});
        SystemClock.sleep(20);
        touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{key});
    }
    private void waitEditorText(String expected) {
        for (int i = 0; i < 80; i++) {
            if (editorText().equals(expected)) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Autocomplete expected '" + expected + "', actual '" + editorText() + "'");
    }
    private void numbers(Bundle result) throws Exception {
        StringBuilder expected = new StringBuilder();
        String letters = "qwertyuiop", digits = "1234567890";
        for (int i=0;i<10;i++) {
            Rect key = bounds(waitLabel(String.valueOf(letters.charAt(i))));
            long down = SystemClock.uptimeMillis();
            touch(down,MotionEvent.ACTION_DOWN,new int[]{0},new Rect[]{key});
            SystemClock.sleep(650);
            boolean preview = false;
            for(AccessibilityNodeInfo n:nodes()) { n.refresh(); if(String.valueOf(n.getContentDescription()).contains("Number preview: "+digits.charAt(i))) preview=true; }
            if(!preview) throw new AssertionError("Number preview absent for "+digits.charAt(i));
            if(!editorText().equals(expected.toString())) throw new AssertionError("Number committed before release");
            if(i==1) try (java.io.FileOutputStream f = new java.io.FileOutputStream(new java.io.File(getTargetContext().getCacheDir(), "number-preview.png"))) { ui.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,f); }
            touch(down,MotionEvent.ACTION_UP,new int[]{0},new Rect[]{key});
            expected.append(digits.charAt(i)); SystemClock.sleep(150);
            if(!editorText().equals(expected.toString())) throw new AssertionError("Wrong number after release: "+editorText());
            for(AccessibilityNodeInfo n:nodes()) { n.refresh(); if(String.valueOf(n.getContentDescription()).contains("Number preview:")) throw new AssertionError("Preview remained after release"); }
        }
        Rect q = bounds(waitLabel("q"));
        long down=SystemClock.uptimeMillis();
        touch(down,MotionEvent.ACTION_DOWN,new int[]{0},new Rect[]{q}); SystemClock.sleep(650);
        touch(down,MotionEvent.ACTION_CANCEL,new int[]{0},new Rect[]{q}); SystemClock.sleep(150);
        if(!editorText().equals(expected.toString())) throw new AssertionError("Cancelled hold inserted a number");
        result.putString("stream","probe=numbers expected="+expected+" actual="+editorText()+" preview and cancellation verified\n"); finish(0,result);
    }
    /** Long-presses a letter, slides to its visible accent cell, and checks the choice. */
    private void accent(String letter, boolean below, String opened, String chosen) {
        Rect key = bounds(waitLabel(letter));
        float x = key.centerX(), y = key.centerY();
        long down = SystemClock.uptimeMillis();
        touchAt(down, MotionEvent.ACTION_DOWN, x, y);
        SystemClock.sleep(650);
        if (!descriptionContains(opened)) throw new AssertionError("Popup for "+letter+" missing "+opened);
        float toX, toY;
        if (below) {
            toX = x; toY = key.bottom + 2 * key.height();
        } else {
            String glyph = chosen.substring("Accent: ".length());
            if (glyph.isEmpty()) glyph = "é";
            Rect cell = bounds(waitLabel(glyph));
            toX = cell.centerX(); toY = cell.centerY();
        }
        for (int step=1; step<=6; step++) { touchAt(down, MotionEvent.ACTION_MOVE, x+(toX-x)*step/6, y+(toY-y)*step/6); SystemClock.sleep(60); }
        SystemClock.sleep(250);
        if (!descriptionContains(chosen)) throw new AssertionError("Slide on "+letter+" did not select "+chosen+"; saw "+popupDescriptions());
        if (!below) assertHighlightUnder(toX, toY, key);
        touchAt(down, MotionEvent.ACTION_UP, toX, toY);
        SystemClock.sleep(250);
    }
    private void accents(Bundle result) throws Exception {
        accent("e", false, "Number preview: 3", "Accent: ");
        accent("e", false, "Number preview: 3", "Accent: ë");
        accent("a", false, "Accent: á", "Accent: á");
        accent("o", false, "Number preview: 9", "Accent: ó");
        accent("n", true, "Accent: ñ", "Slide back to choose");
        String before = editorText();
        tap(bounds(waitLabel("Shift"))); SystemClock.sleep(300);
        accent("e", false, "Number preview: 3", "Accent: É");
        String actual = editorText();
        try (java.io.FileOutputStream f = new java.io.FileOutputStream(new java.io.File(getTargetContext().getCacheDir(), "accents.png"))) { ui.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,f); }
        String report = "probe=accents before-shift="+before+" actual="+actual;
        result.putString("stream", report+"\n");
        if (!before.toLowerCase(java.util.Locale.ROOT).equals("éëáó") || !actual.equals(before+"É")) throw new AssertionError(report);
        finish(0, result);
    }
    /** The highlighted popup cell must be centred under the finger in its actual grid row. */
    private void assertHighlightUnder(float x, float atY, Rect key) {
        Rect enter = bounds(waitLabel("Enter, new line"));
        android.graphics.Bitmap shot = ui.takeScreenshot();
        float dp = getTargetContext().getResources().getDisplayMetrics().density;
        // Popup selections use the Enter colour. Sample the current theme rather than
        // hard-coding the palette from an older release.
        int highlight = shot.getPixel(enter.left + Math.round(10 * dp), enter.top + Math.round(10 * dp));
        int y = Math.round(atY), min = -1, max = -1;
        for (int px=0; px<shot.getWidth(); px++) {
            int c = shot.getPixel(px, y);
            if (near(c, highlight)) { if (min < 0) min = px; max = px; }
        }
        shot.recycle();
        if (min < 0) throw new AssertionError("No highlighted popup cell drawn above "+key);
        float center = (min+max)/2f;
        if (Math.abs(center-x) > key.width()/4f) throw new AssertionError("Highlighted cell "+min+".."+max+" is not under finger x="+x);
    }
    private static boolean near(int a, int b) {
        return Math.abs(((a>>16)&255)-((b>>16)&255)) < 12 && Math.abs(((a>>8)&255)-((b>>8)&255)) < 12 && Math.abs((a&255)-(b&255)) < 12;
    }
    private String popupDescriptions() {
        StringBuilder out = new StringBuilder();
        for (AccessibilityNodeInfo n:nodes()) { String d = String.valueOf(n.getContentDescription()); if (d.contains("Accent") || d.contains("preview") || d.contains("Shift") || d.contains("Slide")) out.append('[').append(d).append(']'); }
        return out.toString();
    }
    private boolean descriptionContains(String text) {
        for (AccessibilityNodeInfo n:nodes()) { n.refresh(); if (String.valueOf(n.getContentDescription()).contains(text)) return true; }
        return false;
    }
    private void touchAt(long down, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        if (!ui.injectInputEvent(event, false)) throw new AssertionError("Touch injection refused");
        event.recycle();
    }
    /** The keyboard stays minimized to its slim bar when a hardware keyboard is present (emulator). */
    private void expandKeyboard() {
        for (int i=0; i<30; i++) {
            if (descriptionContains("Numbers and symbols")) return;
            for (AccessibilityNodeInfo n:nodes()) {
                String d = String.valueOf(n.getContentDescription());
                if (d.equals("Show keyboard") || d.equals("Swipe up to show keyboard")) {
                    tap(bounds(n)); SystemClock.sleep(800);
                    return;
                }
            }
            for (AccessibilityNodeInfo n:nodes()) {
                if ("Switch to voice typing".equals(String.valueOf(n.getContentDescription()))) {
                    n.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
                    SystemClock.sleep(300);
                    break;
                }
            }
            SystemClock.sleep(100);
        }
    }
    private String editorText() { AccessibilityNodeInfo field=waitEditable(); field.refresh(); return field.getText() == null ? "" : field.getText().toString(); }
    private void correctionBudget(Bundle result) {
        com.rheerkens.androidkeyboard.AppGraph graph = com.rheerkens.androidkeyboard.AppGraph.INSTANCE;
        com.rheerkens.androidkeyboard.keyboard.TypingKeyboard keyboard = com.rheerkens.androidkeyboard.keyboard.TypingKeyboard.Companion.parse("en_US", graph.getLanguages());
        com.rheerkens.androidkeyboard.dictionary.KeyboardLanguage layout = keyboard.getLanguage();
        for(int i=0;i<100 && graph.lexicon(layout).getSize()<100000;i++) SystemClock.sleep(100);
        if (graph.lexicon(layout).getSize()<100000) throw new AssertionError("Full word list not ready");
        long[] times = new long[6];
        String[] words = {"recieve", "functon", "langauge", "typng", "keybord", "recieve"};
        for(int i=0;i<words.length;i++) {
            final int index=i;
            runOnMainSync(() -> {
                long start=SystemClock.elapsedRealtimeNanos();
                graph.suggester(keyboard).autocorrection(words[index], java.util.Collections.emptyList(), true);
                times[index]=(SystemClock.elapsedRealtimeNanos()-start)/1000000;
            });
        }
        String report="probe=correction wordCount="+graph.lexicon(layout).getSize()+" mainThreadMs="+java.util.Arrays.toString(times);
        result.putString("stream",report+"\n");
        if(java.util.Arrays.stream(times).max().orElse(0)>50) throw new AssertionError(report+" exceeds 50ms budget");
        finish(0,result);
    }
    /**
     * The image editor's blur, rendered by the export code: covered text must be replaced (also on
     * a transparent image), stripped of detail however large it is, and 20 blurs must stay fast.
     */
    private void blur(Bundle result) throws Exception {
        StringBuilder report = new StringBuilder("probe=blur");
        java.io.File dir = getTargetContext().getCacheDir();
        // Black text on a transparent PNG, under a filled blur rectangle.
        android.graphics.Bitmap clear = textImage(900, 300, 0, "ACCOUNT 1234 5678", 64f);
        android.graphics.RectF box = new android.graphics.RectF(20, 90, 880, 210);
        android.graphics.Bitmap a = blurred(clear, box);
        int seeThrough = 0;
        for (int y=(int)box.top+8; y<box.bottom-8; y++) for (int x=(int)box.left+8; x<box.right-8; x++) if ((a.getPixel(x,y)>>>24) < 255) seeThrough++;
        double ea = edges(onWhite(clear), box), eb = edges(a, box);
        report.append(" transparent: seeThroughPx=").append(seeThrough).append(String.format(" edge %.2f->%.2f", ea, eb));
        if (seeThrough > 0 || eb > ea * 0.05) throw new AssertionError(report + " transparent text not replaced");
        save(a, new java.io.File(dir, "probe-blur-transparent.png"));
        // 170 px "SECRET" on an opaque phone-sized screenshot.
        android.graphics.Bitmap big = textImage(1080, 2400, 0xFFFFFFFF, "SECRET", 170f);
        android.graphics.RectF bigBox = new android.graphics.RectF(30, 60, 1050, 280);
        android.graphics.Bitmap b = blurred(big, bigBox);
        double ba = edges(big, bigBox), bb = edges(b, bigBox);
        report.append(String.format(" large: edge %.2f->%.2f", ba, bb));
        if (bb > ba * 0.05) throw new AssertionError(report + " large text keeps detail");
        save(b.copy(android.graphics.Bitmap.Config.ARGB_8888,false), new java.io.File(dir, "probe-blur-large.png"));
        // 20 blur strokes on a 2560 x 2560 image, rendered for export.
        android.graphics.Bitmap huge = textImage(2560, 2560, 0xFFFFFFFF, "1234 5678 9012", 120f);
        List<com.rheerkens.androidkeyboard.editor.Mark> marks = new ArrayList<>();
        for (int i=0;i<20;i++) {
            List<kotlin.Pair<Float,Float>> pts = new ArrayList<>();
            pts.add(new kotlin.Pair<>(100f, 100f+i*120f)); pts.add(new kotlin.Pair<>(2400f, 100f+i*120f));
            marks.add(new com.rheerkens.androidkeyboard.editor.Mark.Stroke(pts, com.rheerkens.androidkeyboard.editor.ImageMarkupKt.BLUR, 80f, 255));
        }
        long t0 = SystemClock.elapsedRealtime();
        com.rheerkens.androidkeyboard.editor.ImageMarkupKt.renderEdit(huge, marks, new android.graphics.RectF(0,0,2560,2560));
        report.append(" export20BlursMs=").append(SystemClock.elapsedRealtime()-t0);
        result.putString("stream", report + " PASS\n");
        finish(0, result);
    }
    private android.graphics.Bitmap textImage(int w, int h, int background, String text, float size) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        c.drawColor(background, android.graphics.PorterDuff.Mode.SRC);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000); p.setTextSize(size); p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        c.drawText(text, 40, 100 + size * 0.75f, p);
        return b;
    }
    private android.graphics.Bitmap blurred(android.graphics.Bitmap source, android.graphics.RectF box) {
        List<com.rheerkens.androidkeyboard.editor.Mark> marks = new ArrayList<>();
        marks.add(new com.rheerkens.androidkeyboard.editor.Mark.Shape(com.rheerkens.androidkeyboard.editor.ShapeKind.RECTANGLE,
            box.left, box.top, box.right, box.bottom, com.rheerkens.androidkeyboard.editor.ImageMarkupKt.BLUR, 8f, true, 0f));
        return com.rheerkens.androidkeyboard.editor.ImageMarkupKt.renderEdit(source, marks,
            new android.graphics.RectF(0, 0, source.getWidth(), source.getHeight()));
    }
    private android.graphics.Bitmap onWhite(android.graphics.Bitmap b) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(b.getWidth(), b.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out); c.drawColor(0xFFFFFFFF); c.drawBitmap(b, 0, 0, null);
        return out;
    }
    /** Mean horizontal luminance step inside [box], after putting the image on white: text detail. */
    private double edges(android.graphics.Bitmap b, android.graphics.RectF box) {
        android.graphics.Bitmap w = onWhite(b);
        double sum = 0; long n = 0;
        for (int y=(int)box.top+8; y<box.bottom-8; y++) {
            int prev = -1;
            for (int x=(int)box.left+8; x<box.right-8; x++) {
                int p = w.getPixel(x, y), l = ((p>>16)&255)*299 + ((p>>8)&255)*587 + (p&255)*114;
                if (prev >= 0) { sum += Math.abs(l - prev) / 1000.0; n++; }
                prev = l;
            }
        }
        return n == 0 ? 0 : sum / n;
    }
    private void save(android.graphics.Bitmap b, java.io.File f) throws java.io.IOException {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); }
    }
    /**
     * Fast-typing taps that used to be lost, [count] of each (default 10): a finger that drifts
     * half a key while pressing; taps in the half-key strips beside A and L; Shift overlapping a
     * letter (letter first, then Shift first); and a letter still held when ?123 is tapped. Reports
     * how many arrived as typed, and fails unless all did.
     */
    private void taps(Bundle result) throws Exception {
        int count = Integer.parseInt(arguments.getString("count", "10"));
        setEditorText("ok ");
        Rect s = bounds(waitLabel("s")), d = bounds(waitLabel("d")), k = bounds(waitLabel("k"));
        Rect shift = bounds(waitLabel("Shift")), symbols = bounds(waitLabel("Numbers and symbols"));
        float pitch = d.centerX() - s.centerX();
        // The strips beside A and L: half a key wide, measured from S and K, which never move.
        float leftGap = s.centerX() - pitch * 1.5f - pitch * 0.25f, rightGap = k.centerX() + pitch * 1.5f + pitch * 0.25f;
        float row = s.centerY();

        // A finger that lands on the right part of S and slides half a key, over the edge into D.
        setEditorText("ok ");
        for (int i = 0; i < count; i++) {
            long down = SystemClock.uptimeMillis();
            float x = s.centerX() + pitch * 0.3f;
            touchAt(down, MotionEvent.ACTION_DOWN, new int[]{0}, new float[][]{{x, row}});
            for (int step = 1; step <= 3; step++) {
                SystemClock.sleep(12);
                touchAt(down, MotionEvent.ACTION_MOVE, new int[]{0}, new float[][]{{x + pitch * 0.5f * step / 3f, row}});
            }
            touchAt(down, MotionEvent.ACTION_UP, new int[]{0}, new float[][]{{x + pitch * 0.5f, row}});
            SystemClock.sleep(120);
        }
        SystemClock.sleep(400);
        int drift = occurrences(editorText().substring(3), 's');

        // Taps in the strips left of A and right of L.
        setEditorText("ok ");
        for (int i = 0; i < count; i++) { tapAt(leftGap, row); SystemClock.sleep(120); }
        for (int i = 0; i < count; i++) { tapAt(rightGap, row); SystemClock.sleep(120); }
        SystemClock.sleep(400);
        String strips = editorText().substring(3);
        int left = occurrences(strips, 'a'), right = occurrences(strips, 'l');

        // Letter pressed, Shift pressed, Shift released, letter released, then d: "sD".
        int letterFirst = 0, shiftFirst = 0, layer = 0;
        String sampleLetterFirst = null, sampleShiftFirst = null, sampleLayer = null;
        for (int i = 0; i < count; i++) {
            setEditorText("ok ");
            overlap(s, shift);
            tap(d); SystemClock.sleep(300);
            if (sampleLetterFirst == null) sampleLetterFirst = editorText();
            if (editorText().equals("ok sD")) letterFirst++;
        }
        // Shift held while a letter is tapped, then d: "Sd".
        for (int i = 0; i < count; i++) {
            setEditorText("ok ");
            overlap(shift, s);
            tap(d); SystemClock.sleep(300);
            if (sampleShiftFirst == null) sampleShiftFirst = editorText();
            if (editorText().equals("ok Sd")) shiftFirst++;
        }
        // A letter still held when ?123 is tapped: it is typed before the layer changes.
        for (int i = 0; i < count; i++) {
            setEditorText("ok ");
            overlap(s, symbols);
            SystemClock.sleep(300);
            if (sampleLayer == null) sampleLayer = editorText();
            if (editorText().equals("ok s")) layer++;
            clickLabel("Letters");
            SystemClock.sleep(200);
        }
        String report = "probe=taps of " + count + ": drift=" + drift + " leftStrip=" + left + " rightStrip=" + right +
            " letterThenShift=" + letterFirst + " shiftThenLetter=" + shiftFirst + " letterOverLayer=" + layer +
            " (first results: '" + sampleLetterFirst + "' '" + sampleShiftFirst + "' '" + sampleLayer + "')";
        result.putString("stream", report + "\n");
        if (drift + left + right + letterFirst + shiftFirst + layer != 6 * count) throw new AssertionError(report);
        finish(0, result);
    }
    private static int occurrences(String text, char c) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) if (Character.toLowerCase(text.charAt(i)) == c) n++;
        return n;
    }
    /** [first] goes down, [second] is tapped while [first] is held, then [first] lifts. */
    private void overlap(Rect first, Rect second) {
        long down = SystemClock.uptimeMillis();
        Rect[] both = {first, second};
        touch(down, MotionEvent.ACTION_DOWN, new int[]{0}, new Rect[]{first});
        SystemClock.sleep(30);
        touch(down, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0, 1}, both);
        SystemClock.sleep(30);
        touch(down, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), new int[]{0, 1}, both);
        SystemClock.sleep(30);
        touch(down, MotionEvent.ACTION_UP, new int[]{0}, new Rect[]{first});
        SystemClock.sleep(150);
    }
    private void tapAt(float x, float y) {
        long down = SystemClock.uptimeMillis();
        touchAt(down, MotionEvent.ACTION_DOWN, new int[]{0}, new float[][]{{x, y}});
        SystemClock.sleep(20);
        touchAt(down, MotionEvent.ACTION_UP, new int[]{0}, new float[][]{{x, y}});
    }
    private void touchAt(long down, int action, int[] ids, float[][] points) {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i=0;i<ids.length;i++) {
            props[i]=new MotionEvent.PointerProperties(); props[i].id=ids[i]; props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords(); coords[i].x=points[i][0]; coords[i].y=points[i][1]; coords[i].pressure=1; coords[i].size=1;
        }
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,ids.length,props,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        if (!ui.injectInputEvent(event,false)) throw new AssertionError("Touch injection refused");
        event.recycle();
    }
    private void cancelPointers() {
        MotionEvent event = MotionEvent.obtain(SystemClock.uptimeMillis(),SystemClock.uptimeMillis(),MotionEvent.ACTION_CANCEL,0f,0f,0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        ui.injectInputEvent(event, true);
        event.recycle();
    }
    private void touch(long down, int action, int[] ids, Rect[] keys) {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i=0;i<ids.length;i++) {
            props[i]=new MotionEvent.PointerProperties(); props[i].id=ids[i]; props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords(); coords[i].x=keys[i].centerX(); coords[i].y=keys[i].centerY(); coords[i].pressure=1; coords[i].size=1;
        }
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,ids.length,props,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        if (!ui.injectInputEvent(event,false)) throw new AssertionError("Touch injection refused");
        event.recycle();
    }
    private Rect bounds(AccessibilityNodeInfo n) { Rect r=new Rect(); n.getBoundsInScreen(r); return r; }
    private List<AccessibilityNodeInfo> nodes() {
        List<AccessibilityNodeInfo> out=new ArrayList<>();
        for (AccessibilityWindowInfo w:ui.getWindows()) walk(w.getRoot(),out);
        return out;
    }
    private void walk(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out) { if(n==null)return; n.refresh(); out.add(n); for(int i=0;i<n.getChildCount();i++) walk(n.getChild(i),out); }
    private AccessibilityNodeInfo waitLabel(String label) {
        for(int i=0;i<80;i++) {
            for(AccessibilityNodeInfo n:nodes()) {
                String description = String.valueOf(n.getContentDescription()), text = String.valueOf(n.getText());
                if(label.equals(description) || label.equals(text) ||
                    (label.equals("Backspace") && description.startsWith("Backspace.")) ||
                    // The pointing stick adds how to slide it.
                    (label.equals("Pointing stick") && description.startsWith("Pointing stick.")) ||
                    java.util.Arrays.asList(description.split(", ")).contains(label) ||
                    (label.length()==1 && (label.equalsIgnoreCase(description) ||
                        description.toLowerCase(java.util.Locale.ROOT).startsWith(label+". long-press") || label.equalsIgnoreCase(text)))) return n;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Missing label "+label);
    }
    private AccessibilityNodeInfo waitEditable() {
        for(int i=0;i<80;i++) { for(AccessibilityNodeInfo n:nodes()) if(n.isEditable())return n; SystemClock.sleep(100); }
        throw new AssertionError("Missing editor");
    }
}
