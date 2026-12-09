# Android accessibility coverage

Lowkey has partial evidence against [WCAG 2.2 levels A and AA](https://www.w3.org/TR/WCAG22/), interpreted for native software using [WCAG2ICT](https://www.w3.org/TR/wcag2ict-22/). Conformance has not been established. The scope includes the keyboard, companion app, editor, optional AI features, errors and recovery. The host editor and system permission dialogs are external. Check how Lowkey hands off to them and returns.

## Coverage by criterion

The table groups 39 partially evaluated criteria. Automated tests cover selected interactions and logic. The remaining checks require observation on the candidate build. See the [test plan](accessibility-test-plan.md) for reproduction steps.

| Criteria | Implemented support or checks | Verification still needed |
| --- | --- | --- |
| 1.1.1, 1.3.1, 1.3.2, 1.3.3 | Named keys, headings, action labels and control states | Inspect reading order, icons and custom actions in all panels, including when split or floating. |
| 1.3.4, 1.4.4, 1.4.10 | Layouts adapt to the input area and font scale. Long suggestions and clipboard text have a reading view. | Rotate with a focused field, read the final line, return to the opener and check compact dialogs. |
| 1.4.1, 1.4.3, 1.4.5, 1.4.11 | Theme contrast tests, text and icons for errors, distinct shift states | Sample drawn controls, focus, selection, text and system bars with each theme and photo backgrounds. |
| 1.4.13 | Inventory transient content | Check mouse hover and keyboard focus for dismissibility, pointer movement and persistence. |
| 2.1.1, 2.1.2, 2.4.3, 2.4.7, 2.4.11 | Modifier shortcuts, dialog navigation and focus return | Check real keyboards and assistive input. Verify the indicator and return destination after success, cancellation and errors. |
| 2.2.1, 2.2.2 | Adjustable recovery, longer reading time and message recall | Verify timeout controls, progress indicators and repeated messages. |
| 2.3.1 | Inspect animations and key feedback | Observe rapid input, overlays and state changes for flashing. |
| 2.4.2, 2.4.4, 2.4.6 | Screen titles, grouped controls and labeled links | Verify titles and purposes when navigated by heading or link. |
| 2.5.1, 2.5.2, 2.5.7 | Buttons for placement, selection, clipboard, cropping, shapes, notes, zoom and pan | Compare gesture and button outcomes, including cancellation. Only freehand strokes intrinsically depend on their path. |
| 2.5.3, 2.5.8 | Labels and touch geometry | Compare names against visible labels and measure actual targets and spacing. |
| 3.1.1, 3.1.2 | English, Dutch and French resources and placeholder tests | Check voices and foreign-language passages, including dynamic content. |
| 3.2.1, 3.2.2 | Explicit actions for permission recovery and file import | Check focus and context during permission denial, retries and navigation. |
| 3.3.1, 3.3.2, 3.3.3, 3.3.4, 3.3.7 | Typed errors, import review and deletion confirmation | Check all invalid inputs, message clarity, reversibility and re-entry after interruption. |
| 4.1.2, 4.1.3 | Named actions, states and live regions | Verify spoken transitions, no duplicate announcements, no sensitive content and no speech feedback into the microphone. |

## Assumptions about applicability

Revisit these 16 exclusions when the feature set or scope changes.

| Criteria | Reason |
| --- | --- |
| 1.2.1–1.2.5, 1.4.2 | No authored time-based media or automatically played audio. The microphone supplies input. |
| 1.3.5 | No fields collecting the listed personal information about the user. |
| 1.4.12 | Native Android UI without markup supporting the specified text-spacing overrides. Still test system font and display scaling. |
| 2.1.4, 2.5.4 | Shortcuts require modifiers. No device-motion commands. |
| 2.4.1, 2.4.5, 3.2.3, 3.2.4, 3.2.6 | This scope covers one software product. Reassess the set-of-software provisions if evaluating multiple products together. |
| 3.3.8 | No account sign-in or authentication challenge in Lowkey. Optional service credentials can be pasted. |

Criterion 4.1.1 was removed in WCAG 2.2. A missing device, language voice or assistive technology is a test limitation. Keep that check open.
