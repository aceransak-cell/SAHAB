# SAHAB Universal Agent Core — Phase 01 Batch 14

Date: 2026-12-31
Branch: `main`

## Scope

This batch implements the two approved source-porting tracks in order:

1. Clip Accessibility geometry to the display, owning application window, and every scrollable ancestor viewport.
2. Integrate Mozilla Readability into the existing WebView article reader while retaining the existing SAHAB extraction path as a fallback.

No new runtime dependency was added.

## Track 1 — Accessibility geometry clipping

### External source reviewed

Repository: `openatx/uiautomator2`

- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoHelper.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoDumper.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/Selector.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/AutomatorServiceImpl.java`

The reusable idea is geometry clipping against the display/window and scrollable ancestor. The instrumentation server, UiAutomation lifecycle, selector runtime, and device-control implementation were not ported.

### SAHAB files reviewed

- `AccessibilityScreenSnapshotReader.kt`
- `ScreenSemanticSnapshot.kt`
- `ScreenSemanticSnapshotTest.kt`
- `AccessibilityWindowRootPolicyTest.kt`
- `SahabDeviceAgent.kt`
- `SahabDeviceAgentTest.kt`

### Migration map

- Adapted: intersection/clipping policy, implemented as a small pure Kotlin helper.
- Adapted: the live reader now supplies each AccessibilityWindowInfo's screen bounds and accumulates the clipped bounds of scrollable ancestors during traversal.
- Preserved: existing window filtering, snapshot identity, sensitive-field redaction, depth/node limits, and action authorization/verification.
- Excluded: the external uiautomator2 Android instrumentation server and its dependencies; SAHAB is an ordinary AccessibilityService application and must not embed that test/runtime stack.

### New behavior

- Node bounds are clipped to display and owning window.
- Descendant bounds are additionally clipped to all scrollable ancestor viewports.
- Fully clipped scroll containers do not expose descendants as visible candidates.
- Fully clipped nodes are not added as visible screen elements.
- The pure clipping helper rejects invalid dimensions and empty intersections.

## Track 2 — Mozilla Readability

### External source reviewed

Repository: `mozilla/readability`, package version `0.6.0`.

- `Readability.js`
- `Readability-readerable.js`
- `test/test-readability.js`
- `package.json`
- `LICENSE.md`
- `NOTICE`

The upstream test harness and package metadata were inspected. The upstream test suite itself was not executed in this environment.

### SAHAB files reviewed

- `ArticlePageExtractorScript.kt`
- `ArticleReaderActivity.kt`
- `ArticleReadingCommandRoutingTest.kt`
- `ArticleSummaryGeneratorTest.kt`
- `app/build.gradle.kts`

### Migration map

- Ported unchanged: upstream `Readability.js` source, version 0.6.0, with its source header retained.
- Preserved: Apache-2.0 license and upstream NOTICE in `app/src/main/assets/readability/`.
- Adapted: Readability is evaluated in a private page namespace and receives `document.cloneNode(true)`; it does not mutate the visible page.
- Adapted: SAHAB consumes only the parser's plain-text result. The returned HTML is never rendered.
- Preserved: SAHAB's legacy semantic-container and JSON-LD extraction, lazy-load/read-more handling, page-stability checks, and subscription/access restriction checks.
- Added: a deterministic Kotlin selection policy. Readability is preferred when it yields at least 240 characters and retains at least 60% of the legacy semantic candidate; otherwise the legacy extraction is used.
- Bounded: Readability is configured with `maxElemsToParse: 12000`; parser exceptions or bootstrap failures fall back to the existing extractor.
- Excluded: the upstream Node.js/jsdom test runtime and npm dependencies; they are not added to the Android application.

## Tests added

- `ScreenBoundsClipperTest.kt`: partial clipping, outside-window rejection, nested scroll viewport intersection, fully clipped ancestor, and invalid viewport dimensions.
- `ArticleExtractionPolicyTest.kt`: Readability preference, fallback when Readability is substantially shorter, trimming/minimum Readability length, and parser-failure fallback.

## Verification status

- A standalone Kotlin harness compiled the two pure production policies and ran all 9 newly added test methods with lightweight JUnit-compatible assertion stubs; all 9 passed. This is not a Gradle/Android test run.
- The repository's Gradle unit tests were **not run**: this execution environment has no Gradle installation or Android SDK, and cannot resolve GitHub to clone the working tree. The user authorized targeted unit tests, but the required project test runner is unavailable here.
- The new JUnit test files were added before their production helpers, but a true Gradle RED→GREEN cycle could not be observed in this environment.
- No Android build, lint, APK build, GitHub Actions run, installation, or device test was run.
- Android compilation, AccessibilityWindowInfo bounds behavior on OEM devices, and Readability execution in Android WebView still require project-environment verification.

## Change summary

No new third-party Android dependency was added. The batch ports the selected geometry behavior into Kotlin and vendors the upstream Readability source with required license attribution. Existing action safety gates and article access restrictions remain in place.
