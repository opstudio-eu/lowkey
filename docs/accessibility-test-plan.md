# Android accessibility test plan

Use a dedicated emulator or test phone with synthetic content. Record the source revision, app and test APK hashes, Android and assistive technology versions, keyboard and display settings, app and input languages, host field and permission state. Keep logs, screenshots and recordings private. Restore the original device settings afterwards.

## Automated checks

Run `./gradlew -PuiPreview=true testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`. Install both matching preview APKs, select the preview keyboard and follow `python3 -I scripts/wcag-probes.py --help`. Use a disposable clipboard and the requested language and model fixtures. Check the installed hashes before each suite. Record each probe separately. A failed precondition is blocked. A passing probe covers only the asserted outcome.

## Manual checks

| ID | Exercise | Expected result |
| --- | --- | --- |
| TB-01 | With TalkBack, enable and select the keyboard, type in multiline, password, URL, numeric, native and browser fields. Use Shift, suggestions, undo, clipboard, language switch and emoji. | Each action fires once. Names, roles and states are meaningful. Private content never enters a preview or announcement. |
| TB-02 | In English, Dutch and French, deny microphone access twice, allow it, dictate, stop, recover, cancel a download, go offline and retry. Import a valid and invalid backup. | Hear the reason and next action once. Progress and the recording timer stay quiet. No announcement is transcribed. Distinguish speech captions from actual audio. |
| KEY-01 | Attach a physical keyboard. Toggle visibility with hardware, rotate and type, edit, select and paste in two fields. | The host receives ordinary shortcuts and repeated keys once. Tab moves between host controls. |
| KEY-02 | With and without TalkBack, use Ctrl + left Alt with D, Shift + D, R and V. Select an older clip, cancel with Escape, repeat with shortcuts disabled and in a password field. | Only enabled and applicable actions are claimed. Stop ends continuous recording. No stale clip is inserted after a field change. |
| KEY-03 | Use Tab, Shift + Tab, directional keys, Escape and Back in the test sheet, import review, editor, settings and credential dialogs. | Focus is visible, stays within a modal surface and returns to a logical destination. No trap. |
| VIEW-01 | At 320 dp width, vary font size from default through 115%, 130%, 150% and 200%. Rotate and return. Test 256 dp height for horizontal content. Repeat with French layout, dark theme and a resizing window. | Verify keyboard tools, long labels, full-text preview, update controls and the focused field. Reach all actions without losing content or scrolling panels in two directions. |
| VIS-01 | Measure text, outlines, focus, selected, error, on and off states, including the test sheet, custom themes and photos. | Check 4.5 to 1 for normal text and 3 to 1 for large text and essential non-text indicators. Sample solid pixels away from antialiased edges. Record any applicable exceptions. |
| MOTOR-01 | Check targets around their edges, cancel presses, move the mouse across hover content and use tap alternatives for drags. | Check 24 by 24 dp equivalent targets or document an exception per control. Verify pointer cancellation or a justified exception. Compare the resulting text, bounds and edits. |
| AT-01 | Validate switch input in Android first. Scan the panels, overlays and dialogs. Exercise spoken commands using visible labels. | Reach controls in a useful order, activate, escape and recover focus. Document unavailable input or voices. |

For every [criterion](accessibility-wcag-22.md), record the expected and actual result, evidence, remaining scope and any platform constraints. Keep injected events, accessibility trees, visual checks and assistive input separate. Repeat affected checks on the final candidate after any fix.
