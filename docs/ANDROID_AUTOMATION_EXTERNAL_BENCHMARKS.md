# SAHAB Android Automation — External Benchmark and Adoption Plan

**Research date:** 2026-11-26  
**Repository:** `aceransak-cell/SAHAB`  
**Target:** Android 16 / OnePlus 13  
**Implementation branch:** `main` only  
**Status:** External-source review documented; source-code adoption remains gated by call-graph review and tests.

This document records external engineering evidence used to guide SAHAB's Universal Interaction Engine. It distinguishes production Android APIs from test-only automation frameworks and HarmonyOS APIs. The purpose is to learn from proven designs without copying incompatible APIs, introducing unnecessary runtime dependencies, or violating third-party licenses.

## 1. Primary external references

| Source | What it establishes | SAHAB use |
|---|---|---|
| Android Developers — [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) | Accessibility services receive UI state events; window-content retrieval and gesture dispatch require declared capabilities. Gesture dispatch has an asynchronous completion callback. | Keep one service owner; model dispatch acceptance separately from gesture completion and task postcondition. |
| Android Developers — [AccessibilityNodeInfo actions](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction) | `ACTION_SET_TEXT` is an explicit node action with a text argument; the node should be editable and report a text-changed event. | Resolve an editable target, perform the action, then re-read the same target and verify its value. |
| Android Developers — [InputMethodService](https://developer.android.com/reference/android/inputmethodservice/InputMethodService) | A capable IME should use `InputConnection.commitText()` rather than synthesizing key events for ordinary text entry. | Keep SAHAB IME as a separate route requiring a live, valid input connection. Do not treat key injection as the normal typing route. |
| Huawei Developer — [HarmonyOS UITest guide](https://developer.huawei.com/consumer/en/doc/HarmonyOS-Guides/uitest-guidelines/) | The framework searches component trees, performs tap/swipe/text operations, records UI operation flows, and asserts expected outcomes. | Adopt the engineering pattern of locate → act → observe → assert; this is a test framework, not an Android third-party runtime API. |
| Huawei Developer — [HarmonyOS UiTest API](https://developer.huawei.com/consumer/en/doc/harmonyos-references/js-apis-uitest/) | Component matching, component attributes, click, scroll-to-find, text injection, screenshots, key injection and window operations are explicit capabilities. | Use as a capability checklist for SAHAB's own Android adapters; do not port ArkTS APIs into Kotlin Android. |
| Appium — [UiAutomator2 architecture](https://appium.github.io/appium-uiautomator2-driver/latest/overview/) | A client/driver/server split routes commands to on-device UiAutomator; native, WebView and ADB responsibilities are separated. | Preserve separation between intent/planner, action adapters, Android execution and result verification. Appium itself is not a suitable in-app production dependency. |
| Appium — [UiAutomator2 driver](https://github.com/appium/appium-uiautomator2-driver) | Exposes multi-window inspection, accessibility-tree retrieval, element attributes and stale accessibility-cache reset behavior. | Add stale-evidence invalidation and window-aware target resolution to SAHAB; avoid caching live node handles across UI changes. |
| OpenAutojs — [source repository](https://github.com/openautojs/openautojs) | Chinese-origin Android automation project describes Accessibility-based selectors, tree traversal, floating recording, screenshots/image matching, and optional root-backed operations. | Benchmark interaction concepts and selector ergonomics only. Review exact source-file licenses before copying any implementation; no root dependency is introduced. |
| Auto.js — [source repository](https://github.com/git-db-sh/hyb1996-Auto-js) | Documents selector APIs for searching, traversing, inspecting and operating UI controls through Accessibility. | Compare selector coverage and recovery patterns; do not rely on the discontinued upstream as a current maintained dependency. |

## 2. Important interpretation boundaries

1. **Android Accessibility is not unrestricted automation.** Android documents Accessibility services as assistive technology for users with disabilities. SAHAB must keep its declared purpose, consent, transparency, privacy and Play-policy posture aligned with applicable platform rules.
2. **HarmonyOS UITest is a testing reference, not an Android API.** Its component-tree and assertion concepts are useful, but the ArkTS classes and framework calls cannot be transplanted into an Android Kotlin app.
3. **Appium/UiAutomator2 is primarily a test automation stack.** Its ADB, instrumentation server and host-side driver architecture are useful for reproducible QA, but should not become SAHAB's always-on production runtime.
4. **OpenAutojs/Auto.js are reference implementations, not permission to copy code indiscriminately.** Before code reuse, inspect the exact file, upstream license, dependency licenses and compatibility. Prefer independently implementing documented behavior.
5. **Root is not the default solution.** SAHAB's normal interaction path must work within Android's supported app/service permissions. Any optional root-only diagnostics must remain explicit, separately gated and nonessential.

## 3. Concrete design rules adopted for SAHAB

### 3.1 Evidence-driven target resolution

- Resolve the active package, active window, focused editor, view ID, class, label/description, editability, visibility, enabled state, sensitivity and bounds from fresh Accessibility data.
- Prefer stable semantic selectors (view ID, unique text/description, role/class and state) over coordinates.
- Treat duplicate matches as ambiguous; do not tap the first candidate merely because it ranks highest.
- Reacquire the root and target after window/content changes. Never reuse stale node handles as if they were durable identifiers.
- Use OCR/visual matching only as a distinct evidence source with freshness, confidence and geometry; do not turn an OCR label into a guaranteed click target.

### 3.2 Execute and verify as separate stages

- A successful `performAction()` or `dispatchGesture()` return value means the request was accepted, not that the intended user-visible effect occurred.
- For gestures, wait for Android's completion callback and then inspect a fresh screen/window snapshot.
- For text, verify the expected postcondition on the same target identity and package. If the result cannot be established, classify it as ambiguous and do not blindly repeat the write.
- For send/submit, require separate explicit user intent and a separate postcondition. Typing success never implies send success.
- For scrolling, verify the viewport/content signature or target visibility changed in the requested direction; a dispatched swipe alone is insufficient.

### 3.3 Multiple input routes, one transaction owner

- Keep Accessibility text actions and SAHAB IME `InputConnection` as separate adapters selected from live target capabilities.
- Use IME `commitText()` only while the intended editor's input connection is valid.
- Use clipboard only as an explicit, policy-gated fallback with target revalidation and privacy-safe restoration.
- Serialize mutations through the existing interaction session coordinator; do not let Accessibility and IME write concurrently.
- Do not use ADB shell input as a universal production fallback.

### 3.4 Learn from outcomes, not raw user content

- Persist only privacy-minimized strategy outcomes: app/package identity where appropriate, field/interaction capability category, strategy identifier, result category, evidence type, timestamp/freshness, count and confidence.
- Never store message bodies, transcripts, passwords, OTPs, screenshots or raw screen text in navigation/skill learning.
- A single accepted action is not a successful training example. Require a verified postcondition.
- Reset operations must invalidate queued observations so late callbacks cannot repopulate cleared knowledge.

## 4. Comparison against current SAHAB source inventory

The inspected `main` tree already contains relevant owners, including:

- `SahabAccessibilityService`, `AccessibilityNodeQueries`, `AccessibilityWindowStateReader`
- `AccessibilityTextEditingController`, `AccessibilityInteractionController`, `AccessibilityActionVerifier`
- `SahabInputMethodService`, `InteractionSessionCoordinator`, `InteractionFieldResolver`
- `UniversalInteractionContract`, `UniversalInteractionActionMapper`
- `ScreenSemanticSnapshot`, `ScreenTargetMatcher`, `ScreenPerceptionFusion`
- `NavigationKnowledgeStore`, `SkillMemory`, `SkillLearningPolicy`

The presence of these files is not proof of end-to-end capability. The next engineering work must trace callers and verify that each path follows the rules above. Do not add a second Accessibility service, a second task router, or a duplicate learning store to imitate external projects.

## 5. Priority follow-up audit

| Priority | Audit item | Required evidence |
|---|---|---|
| P0 | Gesture completion and postcondition | Callback observed, fresh target/screen snapshot, verified/failed/ambiguous classification. |
| P0 | Stale node and window invalidation | Target is reacquired after content/window generation changes; stale handles are rejected. |
| P0 | Text route negotiation | Accessibility vs IME chosen from current field/session capabilities; no concurrent mutation. |
| P1 | Selector robustness | Unique semantic target resolution, duplicate handling, invisible/disabled filtering and multi-window behavior. |
| P1 | Scroll and navigation recovery | Direction-aware viewport change, bounded retries and no duplicate action after ambiguous completion. |
| P1 | Learning provenance | Only verified outcomes update aggregate strategy knowledge; reset invalidates queued observations. |
| P2 | Device/provider matrix | OnePlus/OxygenOS plus at least one AOSP reference device; record OS/provider differences without assuming vendor internals. |

## 6. Acceptance gate

A capability is not complete because an external project demonstrates it or because a SAHAB class exists. Completion requires:

1. A traced production caller path from parsed goal to the correct adapter.
2. Tests for success, rejection, duplicate target, stale target, cancellation, timeout and ambiguous postcondition.
3. Build and unit-test results explicitly recorded (not inferred).
4. Device validation for Android/provider-dependent behavior.
5. Privacy review confirming that only permitted aggregate evidence is retained.

No build, test, APK installation or device interaction was run as part of this external-source review.
